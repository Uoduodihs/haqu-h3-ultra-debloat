# Haqu H3 Ultra (Dangbei OS / CVTE MT9660) 技术分析与精简指南

> **摘要**：本文档记录对 **哈趣 H3 Ultra 高亮版**（视源 CVTE 主板 `OD.P.DBCF7.MT9660` / Android 13 `userdebug`）的系统级行为审计结果，并提供可复现、可逆的维护方案：
> 1. 审计发现预装系统应用 `com.zhixin.smarthw`（`uid=1000`）内置 `com.spctv` 组件，会在后台动态拉取原生可执行文件 `com.zhixin.smarthw.monitor` 并持续产生大量非用户触发的上行流量（实测 1.5 小时上行 `171 MB`、单条 UDP 会话 24 分钟上行 `162.7 MiB`）；
> 2. 补充审计了卸载原厂屏保后每 5 分钟触发 `com.cvte.tv.api.impl` 崩溃与假开机自动对焦的根因（以及 `screen_saver_time=00` 绕过开机强制重置的持久化修复），以及当贝投屏开机自启占用约 `208 MB` RSS 的内存问题；
> 3. 提供一款零联网权限（无 `INTERNET` 权限）的轻量离线设置面板 [apps/projector-settings/](apps/projector-settings/)（`com.haqu.settings`，约 57 KB），直连 CVTE 原生 `ITvApiManager` / `AutoProjector`，无需恢复 OTA 服务即可完成画质、对焦、梯形校正、音频与系统快捷控制；
> 4. 整理了免拆机、免刷机通过官方工厂菜单启用无线 ADB 的完整流程；
> 5. 提供跨平台（Windows / Linux / macOS）精简脚本、自动 OTA 禁用方案、纯净桌面替换以及通用的路由器 / DNS 屏蔽清单。

---

## 1. 测试设备与固件环境

| 项目 | 实测参数 |
| :--- | :--- |
| 设备型号 | 哈趣 H3 Ultra 高亮版（`ro.product.model=HQH3UP` / `HQH3UP264`） |
| 主板方案 | 视源股份（CVTE）`OD.P.DBCF7.MT9660` |
| SoC / ABI | MediaTek MT9660（`mt5873_cd` / `armeabi-v7a` 32 位用户态） |
| 系统版本 | Android 13（`SDK 33`，`mt5873_cd-userdebug`，构建号 `20260921_112637`） |
| 内存 / 存储 | 2 GB RAM / 64 GB ROM |

> 采用同类 **CVTE 主板 + 当贝 OS** 方案的 MT9660 / MT9669 机型通常具有相似的系统目录与属性结构，操作前建议先通过 `adb shell getprop` 核对具体包名与固件状态。

---

## 2. 后台 PCDN 上行行为审计摘要

完整取证数据见 [evidence/pcdn-forensics.md](evidence/pcdn-forensics.md)，核心事实如下：

1. **流量观测**：在无主动上传任务的待机/常规使用期间，`dumpsys netstats detail` 显示 `uid=1000` 在约 1.5 小时内产生 **下行 `82 MB` / 上行 `171 MB`**。路由器侧连接追踪记录到单条发往外部宽带节点（UDP `6875` 等高位端口）的会话在 24 分钟内由 `5.2 MiB` 增长至 **`162.7 MiB`**。
2. **进程归属**：经进程与线程栈核对，来源为 `/system/app/dangbei-zhixinsmarthw/dangbei-zhixinsmarthw.apk`（包名 `com.zhixin.smarthw`，版本 `1.7.9`，共享系统 `userId=1000`）。
3. **运行机制**：
   - 该 APK 对外表现为外接麦克风配件服务（`com.zhixin.micro.auth.IMicService`），内部包含 `com.spctv` 模块；
   - 主进程维持 `[PluginKeepAlive]` 线程，向 `api.zhixinsmart.com`、`capi.dtdcloud.com`、`idc.dtdcloud.com` 及硬编码 IP `123.57.11.207` 请求配置与插件文件；
   - 在 `/data/user/0/com.zhixin.smarthw/files/plugin_runtime/com.zhixin.smarthw.monitor` 拉起原生守护进程（线程命名 `APP` / `DPM` / `SM0` / `IO0`–`IO3`）执行后台 P2P/PCDN 数据分发。
4. **其他后台行为**：
   - 高频统计与日志上报：`otysdktj.tvfuwu.com`（受阻后回退至 `otysdktj.niuaniua.com`）、`*.umeng.com`、`*.cpatrk.net`、`db-burying-point.cn-shenzhen.log.aliyuncs.com`、`oslogs.oss-cn-hangzhou.aliyuncs.com`、`oslogs.qun7.com`、`dataflow.snm0516.aisee.tv`；
   - 后台静默更新与高占用组件：`com.dangbei.lerad.etna.haqu` 负责系统 A/B 分区 OTA 与桌面静默更新；`com.dangbei.lerad.rocky` 具备静默下载与自更新能力；`com.dangbei.lerad.videoposter` 内置 `libjlibtorrent` 与 `libumeng-spy.so`；`com.dangbei.screencast`（当贝投屏）开机自启常驻约 `208 MB` RSS，并带有录音/联网权限与更新残留。

---

## 3. 启用无线 ADB（免拆机 / 免刷机）

该机型出厂为 `userdebug` 构建，系统内完整保留了 `/apex/com.android.adbd/bin/adbd`，且默认配置 `ro.debuggable=1`、`ro.adb.secure=0`、`persist.adb.tcp.port=5555`。常见通用开启工具（如基于 `com.android.settings` 的跳转 APK）会因包名不匹配而失败，实际开关位于 CVTE 工厂菜单内。

### 方法 A：遥控器 / 键盘呼出工厂菜单

依据 `/system/app/cvte-tv-service/cvte-tv-service.apk` 内 `assets/hotkey.xml` 定义的热键组合：

1. 在系统主界面依次快速按下：
   - **遥控器**：`菜单键 (MENU)` → `左` → `上` → `左` → `上` → `返回 (BACK)`
   - **外接键盘**：`菜单键 (MENU)` → `1` → `1` → `4` → `7`

2. 呼出 **工厂菜单** 后界面如下（序列号、HDCP 密钥、MAC 与内网 IP 已做脱敏处理）：

   ![CVTE Factory Menu (Redacted)](assets/factory-menu-redacted.jpg)

3. 移动光标至第 6 项 **`调试诊断`** → 进入 → 将 **`ADB`** 切换为 **开（ON）**。
   > **注意**：请勿误触「工厂复位」或「屏参设置」。

4. 开启后系统会写入 `persist.sys.usb.config=adb` 并监听 TCP `5555` 端口；经冷重启实测，重启约 30 秒后 `5555` 端口自动恢复监听。

### 方法 B：U 盘空文件触发（备选）

`cvte-tv-service.apk` 中的 `MediaMountBroadcastReceiver` 在挂载外部存储时会检测根目录标志文件：
- 创建空文件 `adb_enable.txt` 置于 U 盘根目录，插入投影仪 USB 接口即可开启 ADB（对应关闭文件为 `adb_disable.txt`）。

---

## 4. 电脑端准备（Windows / Linux / macOS）

### 安装 Android Platform Tools（`adb`）

- **Windows（PowerShell）**：
  ```powershell
  winget install Google.PlatformTools
  # 或使用 Scoop: scoop install adb
  ```
- **Linux**：
  ```bash
  # Debian / Ubuntu
  sudo apt update && sudo apt install -y adb

  # Arch Linux
  sudo pacman -S android-tools

  # Fedora
  sudo dnf install -y android-tools
  ```
- **macOS**：
  ```bash
  brew install --cask android-platform-tools
  ```

### 验证连接

将 `<PROJECTOR_IP>` 替换为投影仪的局域网 IP（可在路由表或投影仪网络设置中查看）：

```bash
adb connect <PROJECTOR_IP>:5555
adb -s <PROJECTOR_IP>:5555 shell id
# 预期输出包含：uid=2000(shell) gid=2000(shell)
```

---

## 5. 系统精简、禁用自动 OTA 与替换桌面

### 关键发现 1：`pm disable-user` 在重启后会被重置

经冷重启实测，在该固件上使用 `pm disable-user --user 0 <package>` 停用的系统包，在重新开机后会被全部恢复为启用状态。

**持久化方案**：使用 `pm uninstall --user 0 <package>` 对用户 `0` 执行卸载：
- 仅移除用户 `0` 的包关联与运行数据，**不修改只读 `/system` 分区中的原始 APK**；
- 经冷重启验证，13–15 个被卸载包均保持未安装态，无一恢复；
- 任意包均可随时通过 `adb shell cmd package install-existing <package>` 无损还原。

### 关键发现 2：卸载屏保后必配 `screen_saver_time 00`（防止每 5 分钟崩溃与假开机自动对焦）

卸载 `com.dangbei.lerad.screensaver` 后，如果未关闭屏保超时，每闲置 5 分钟 `ProjectorKeystoneService` 会因找不到屏保组件抛出 `ActivityNotFoundException`，导致底层硬件服务 `com.cvte.tv.api.impl` 崩溃重启，并**反复触发假开机自动对焦**。

更隐蔽的是：直接执行 `settings put system screen_saver_time 0` 会在重启后失效——`TvApiService.onCreate()` 每次开机检查 `"0".equals(screen_saver_time)` 时会强行将其重置回 `300`。

**持久化修复方案**（已内置到下方脚本中，注意必须是两位 `00`）：
```bash
adb -s <PROJECTOR_IP>:5555 shell settings put system screen_saver_time 00
```
- `"00"` 可绕过开机字符串校验 `"0".equals(...)`，跨冷重启不反弹；
- 运行时 `CvteScreenSaverManager` 按 `Integer.parseInt("00") == 0` 解析为关闭屏保。

### 步骤 1：先安装替代桌面（如需移除原厂桌面）

> **注意**：在移除原厂桌面 `com.dangbei.leard.leradlauncher` 之前，必须先安装第三方 Launcher 并验证 `HOME` 键跳转正常，否则主页将无可用承载界面。
>
> 常见选择：开源轻量的 **Aerial**（`pengchujin/aerial-tv`，tvOS 风格，约 `3.1 MB`，自带 300s 屏保也可进一步保活画面）、**Projectivy Launcher** 或 **FLauncher**。

```bash
# 以 Aerial 为例（若使用 Projectivy / FLauncher 请替换对应 APK 与组件名）
adb -s <PROJECTOR_IP>:5555 install -r Aerial.apk
adb -s <PROJECTOR_IP>:5555 shell cmd package compile -m speed -f app.orchard.tv
adb -s <PROJECTOR_IP>:5555 shell cmd package set-home-activity app.orchard.tv/.MainActivity
adb -s <PROJECTOR_IP>:5555 shell am start -n app.orchard.tv/.MainActivity
```

> **性能提示**：`cmd package compile -m speed -f <pkg>` 会对第三方桌面做 AOT 预编译，在 2 GB 内存机型上可明显提升冷启动与切回桌面流畅度。

### 步骤 2：运行精简脚本

- **Windows（PowerShell）**：使用 [scripts/debloat.ps1](scripts/debloat.ps1)
  ```powershell
  # 仅预览将执行的操作（不修改设备）
  .\scripts\debloat.ps1 -TargetIp 192.168.1.100 -DryRun

  # 执行精简（未检测到第三方桌面时会自动保留原厂桌面）
  .\scripts\debloat.ps1 -TargetIp 192.168.1.100

  # 保留原厂桌面，仅清理 PCDN / OTA / 预装组件
  .\scripts\debloat.ps1 -TargetIp 192.168.1.100 -KeepLauncher

  # 若不需要内置无线投屏，额外卸载当贝投屏与 Miracast（节省约 208 MB 开机常驻内存）
  .\scripts\debloat.ps1 -TargetIp 192.168.1.100 -RemoveScreencast

  # 一键还原全部预装包
  .\scripts\debloat.ps1 -TargetIp 192.168.1.100 -Restore
  ```

- **Linux / macOS（或 Windows Git Bash / WSL）**：使用 [scripts/debloat.sh](scripts/debloat.sh)
  ```bash
  # 仅预览将执行的操作（不修改设备）
  ./scripts/debloat.sh 192.168.1.100 --dry-run

  # 执行精简（未检测到第三方桌面时会自动保留原厂桌面）
  ./scripts/debloat.sh 192.168.1.100

  # 保留原厂桌面，仅清理 PCDN / OTA / 预装组件
  ./scripts/debloat.sh 192.168.1.100 --keep-launcher

  # 若不需要内置无线投屏，额外卸载当贝投屏与 Miracast（节省约 208 MB 开机常驻内存）
  ./scripts/debloat.sh 192.168.1.100 --remove-screencast

  # 一键还原全部预装包
  ./scripts/debloat.sh 192.168.1.100 --restore
  ```

### 移除清单（默认 13 个，可选 +2 个投屏组件共 15 个）

| 类别 | 包名 | 职责说明 |
| :--- | :--- | :--- |
| PCDN 组件 | `com.zhixin.smarthw` | 麦克风外设服务，内嵌 `com.spctv` 与 `com.zhixin.smarthw.monitor` 后台上行分发模块 |
| 系统 OTA | `com.dangbei.lerad.etna.haqu` | 系统 A/B OTA 升级、桌面静默更新与遥控器 DFU 服务 |
| 系统 OTA | `com.android.dynsystem` | Android 动态系统更新安装服务 |
| 语音 / 推荐 | `com.dangbei.lerad.rocky` | 语音识别与内容推荐服务（具后台自更新行为） |
| 原厂桌面 | `com.dangbei.leard.leradlauncher` | 预装瀑布流桌面（**须确认已安装替代桌面后再移除**） |
| 预装媒体 | `com.dangbei.lerad.videoposter` | 自带本地播放器/海报墙（内置 `libjlibtorrent` 与 `libumeng-spy.so`） |
| 预装媒体 | `com.dangbei.dbmusic.dbos.tab` | 预装音乐客户端（含友盟 SDK） |
| 预装媒体 | `com.gitvvideo.dangbei` | 预装播控视频客户端（含 `libpingbacksdk.so`） |
| 屏保 / 反馈 | `com.dangbei.lerad.screensaver` | 联网屏保服务（卸载后需配合 `screen_saver_time=00`） |
| 屏保 / 反馈 | `com.dangbei.lerad.leradwatcher` | 日志与用户反馈收集服务 |
| 系统助手 | `com.dangbei.zhushou.os` | 后台管理与推广组件 |
| 引导 / 演示 | `com.dangbei.hqguide` | 首次开机引导应用 |
| 引导 / 演示 | `com.cvte.salesservice` | 卖场演示模式服务 |
| 无线投屏（可选） | `com.dangbei.screencast` | 当贝投屏（开机自启占约 `208 MB` RSS，含录音/联网权限与更新残留；传入 `--remove-screencast` 移除） |
| 无线投屏（可选） | `com.dangbei.miracast` | 配套 Miracast 接收插件（传入 `--remove-screencast` 一并移除） |

脚本同时写入全局属性 `auto_update_system=0`、`ota_disable_automatic_update=1` 与系统属性 `screen_saver_time=00`，并在 `sync` 等待 12 秒确保 `PackageManagerService` 状态落盘后再建议重启。

### 核心保留清单（切勿移除）

以下系统包负责投影仪光学硬件、基础系统交互与本地文件访问，请务必保留：

- `com.cvte.autoprojector` / `com.dangbei.rro.autoprojector`（自动对焦、梯形校正、智能避障及对焦界面资源叠加层）
- `com.cvte.wallcoloradapter`（墙面色彩自适应）
- `com.cvte.tv.api.impl` / `com.cvte.tv.globalui` / `com.cvte.tv.setting` / `com.cvte.fac.menu`（CVTE 底层服务、音量 OSD、工厂菜单）
- `com.cvte.tv.btaudioonly`（蓝牙音箱模式）
- `com.dangbei.haqusetting`（本机唯一具备 `android.uid.system` 权限的图形化 Wi-Fi / 蓝牙配对入口，平时无常驻后台与联网，**务必保留**）
- `com.tv.filemanager.os`（局域网 SMB / USB 文件管理器）
- `com.dangbei.screencast` / `com.dangbei.miracast`（如需 AirPlay / DLNA / 无线投屏则保持默认不删；否则可用 `--remove-screencast` 移除以释放约 `208 MB` 常驻内存）
- `com.example.user.myapplication`（开机解锁过渡期 `FallbackHome`）

---

## 6. 零联网离线投影设置面板（`apps/projector-settings/`）

移除原厂桌面与 OTA 组件后，如需一个轻量、无广告、完全离线的日常投影控制入口，仓库内置了自研开源设置面板 [apps/projector-settings/](apps/projector-settings/)（包名 `com.haqu.settings`，编译后约 `57 KB`）：

- **零权限 / 零联网**：`AndroidManifest.xml` 刻意不声明 `android.permission.INTERNET` 及任何敏感权限，100% 本地运行；
- **直连 CVTE 原生硬件接口**：通过 `cn.cvte.tv.api`（`ITvApiManager`）与 `com.cvte.autoprojector` 实现自动/手动对焦、自动/手动梯形校正与缩放重置、画质/亮度模式、音频输出与常用系统项控制；
- **接管标准设置入口**：注册 `android.settings.SETTINGS` 等标准 Intent，可直接在第三方桌面（如 Aerial / Projectivy）的「设置」入口呼出，同时保留一键跳转原厂 `com.dangbei.haqusetting`（用于 Wi-Fi / 蓝牙配对）。

### 安装与编译

可直接从 [GitHub Releases](https://github.com/Uoduodihs/haqu-h3-ultra-debloat/releases) 下载预编译的 `projector-settings.apk` 并安装：

```bash
adb -s <PROJECTOR_IP>:5555 install -r projector-settings.apk
```

如需自行从源码编译，需本机安装 Android SDK（`build-tools 34.0.0`、`platforms/android-33`）与 JDK 17：

```bash
cd apps/projector-settings
./build.sh
adb -s <PROJECTOR_IP>:5555 install -r build/projector-settings.apk
```

---

## 7. 路由器 / 网关层补充屏蔽（可选）

如果你的家用路由器支持自定义域名/IP 黑名单，或局域网内有软路由、OpenWrt、AdGuardHome、Pi-hole 等网关/DNS 设备，可以顺手加上以下规则作为网络层补充防护：

- **通用域名与 IP 列表**（适用于各类路由器防火墙 / 自定义规则）：[rules/blocklist.txt](rules/blocklist.txt)
- **dnsmasq / OpenWrt 规则**：[rules/dnsmasq-block.conf](rules/dnsmasq-block.conf)
- **AdGuardHome / Pi-hole 规则**：[rules/adguard-block.txt](rules/adguard-block.txt)

---

## 8. 远程画面查看与键鼠控制（`scrcpy`）

开启无线 ADB 后，可在任意桌面系统通过 `scrcpy` 实时查看投影画面并用键盘鼠标操作：

- **Windows（PowerShell）**：
  ```powershell
  winget install Genymobile.scrcpy
  # 或从 GitHub Releases 下载预编译包
  scrcpy -s <PROJECTOR_IP>:5555
  ```
- **Linux**：
  ```bash
  # Debian / Ubuntu / Arch / Fedora 均可通过包管理器安装
  sudo apt install -y scrcpy   # 或 pacman -S scrcpy / dnf install scrcpy
  scrcpy -s <PROJECTOR_IP>:5555
  ```
- **macOS**：
  ```bash
  brew install scrcpy
  scrcpy -s <PROJECTOR_IP>:5555
  ```

---

## 9. 精简前后实测对比（冷重启后）

| 观测维度 | 原始固件状态 | 精简并冷重启后 |
| :--- | :--- | :--- |
| PCDN 后台上行 | `com.zhixin.smarthw.monitor` 单 UDP 流 24 分钟上行 `162.7 MiB` | `0` 进程 / `0` 连接 / `0` 后台上行 |
| 预装常驻进程 | 6+ 个常驻应用进程（合计 >600 MB RSS） | `0` 个（仅按需拉起保留组件） |
| Swap 占用 | `>180 MB` | `0 MB` |
| 屏保与对焦稳定性 | 卸载原厂屏保后每 5 分钟崩掉 `com.cvte.tv.api.impl` 并触发假开机自动对焦 | 写入 `screen_saver_time=00` 跨重启持久生效，无崩溃与误对焦 |
| 开机首屏 | 预装内容瀑布流桌面 | 直接进入第三方纯净桌面（如 Aerial / Projectivy） |
| 网关活跃连接 | `13–15` 条（含外部 P2P/PCDN 与埋点连接） | 仅 `2` 条（桌面壁纸 + `48 B` NTP 对时） |
| 无线 ADB `5555` | 默认关闭 | 冷重启约 `29 s` 后自动恢复监听 |

---

## 说明

本文档内容基于自有设备的只读审计与常规 ADB 配置验证，所有个人网络信息与设备唯一标识（序列号、HDCP 密钥、MAC 地址、局域网地址）均已脱敏。系统修改存在不可预见风险，请在操作前核对机型与固件版本，谨慎对待工厂菜单中的底层选项。

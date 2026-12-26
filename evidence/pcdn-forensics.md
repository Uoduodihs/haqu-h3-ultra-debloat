# 技术取证记录（脱敏版）

本文档汇总针对 **哈趣 H3 Ultra 高亮版（`HQH3UP` / 视源 CVTE 主板 `OD.P.DBCF7.MT9660` / Android 13 `userdebug`）** 的网络流量、进程线程、APK 静态字符串与热键配置取证结果。所有个人内网地址、Wi-Fi SSID、设备序列号、HDCP 密钥及 MAC 地址均已脱敏。

---

## 1. `dumpsys netstats detail` 流量统计

在设备无主动上传任务的约 1.5 小时窗口内，统计 `uid=1000` 网络字节数：

```text
ident=[{type=1, ratType=COMBINED, wifiNetworkKey="<REDACTED>", metered=false, defaultNetwork=true}]
  uid=1000 set=FOREGROUND tag=0x0
      rb=82115209 (~82 MB rx)   tb=171399922 (~171 MB tx)
```

路由器侧同一条 UDP 会话在 24 分钟间隔内的流量增量（外部对端节点 IP 已做脱敏处理，避免 PCDN 就近调度暴露测试网络所属地区与运营商）：

```text
# T+0 min
udp <PROJECTOR_IP>:<SRC_PORT> -> <PCDN_PEER_IP_1>:6875  | down=41.5KiB  up=  5.2MiB

# T+24 min
udp <PROJECTOR_IP>:<SRC_PORT> -> <PCDN_PEER_IP_1>:6875  | down= 1.1MiB  up=162.7MiB
```

同步观测到的其他高频外部直连均为发往外部宽带节点的高位 TCP/UDP 端口（如 `6939`、`13438`、`19385`、`21367`、`43742` 等）。

---

## 2. 进程与线程栈取证

查看 `uid=1000` 下相关进程与线程：

```text
PID   TID USER   STAT   RSS COMM               ARGS
1181 1181 system S    61048 [.zhixin.smarthw]  com.zhixin.smarthw
1181 1762 system S    61048 [deviceHandler]    com.zhixin.smarthw
1181 1765 system S    61048 [FileObserver]     com.zhixin.smarthw
1181 2865 system S    61048 [PluginKeepAlive]  com.zhixin.smarthw
3434 3434 system S    16856 [APP]              /data/user/0/com.zhixin.smarthw/files/plugin_runtime/com.zhixin.smarthw.monitor
3434 3437 system S    16856 [DPM]              com.zhixin.smarthw.monitor
3434 3438 system S    16856 [SM0]              com.zhixin.smarthw.monitor
3434 3439 system S    16856 [IO0]              com.zhixin.smarthw.monitor
3434 3440 system S    16856 [IO1]              com.zhixin.smarthw.monitor
3434 3441 system S    16856 [IO2]              com.zhixin.smarthw.monitor
3434 3442 system S    16856 [IO3]              com.zhixin.smarthw.monitor
```

验证结果：对 `com.zhixin.smarthw` 执行 `pm clear` 与 `pm uninstall --user 0` 后，上述进程及对应本地 UDP 套接字（`26385`、`49759`）立即终止，后台异常上行流量归零。

---

## 3. `dangbei-zhixinsmarthw.apk` 静态分析

目标文件：`/system/app/dangbei-zhixinsmarthw/dangbei-zhixinsmarthw.apk`（`versionName=1.7.9`，`userId=1000`）。

从 DEX 提取的关键类路径与端点字符串：

- 麦克风业务类：`com.zhixin.micro.auth.IMicService`、`MicConnectStatus`、`ReverbReport`、`ExtSpeakerStatus`
- 内嵌组件包名：`com.spctv.utils.okhttp3.*`
- 动态可执行路径：`/plugin_runtime/com.zhixin.smarthw.monitor`
- 控制面端点：
  ```text
  https://api.zhixinsmart.com/js/a/zxDeviceApi/getPluginVersion
  https://api.zhixinsmart.com/js/a/zxDeviceApi/getPluginFile
  https://api.zhixinsmart.com/js/a/zxDeviceApi/getApkFile
  http://capi.dtdcloud.com/res/getPram?version=V001&PramName=serverConfig&devId=
  http://idc.dtdcloud.com/daq
  http://123.57.11.207/hzapi/configure.do
  ```

---

## 4. 高频统计与 OTA 端点汇总

40 分钟窗口内捕获的主要后台外联域名：

| 域名 | 观测次数（40 min） | 用途分类 |
| :--- | :---: | :--- |
| `otysdktj.tvfuwu.com`（及 `otysdktj.niuaniua.com`） | 95+ | 投屏 SDK 统计上报 |
| `errlog.umeng.com` / `ulogs.umeng.com` / `aaid.umeng.com` / `plbslog.umeng.com` | 67 | 友盟统计与设备标识上报 |
| `tdsdk.cpatrk.net` / `cloud.cpatrk.net` / `me.cpatrk.net` | 22 | TalkingData 埋点上报 |
| `db-burying-point.cn-shenzhen.log.aliyuncs.com` | 6 | 当贝阿里云 SLS 埋点日志 |
| `oslogs.oss-cn-hangzhou.aliyuncs.com` / `oslogs.qun7.com` | 1+ | 系统日志上传 |
| `dataflow.snm0516.aisee.tv` | 1+ | 播控数据流统计 |
| `ota.ptqy.gitv.tv` | 1+ | 播控 OTA 检测 |

---

## 5. CVTE 工厂菜单与 ADB 持久化配置摘录

### `cvte-tv-service.apk` (`assets/hotkey.xml`)

```xml
<HotKey type="SERVICE" package="fac_menu_package" class="fac_menu_class" >
    <extra key="com.cvte.fac.menu.commmand">com.cvte.fac.menu.commmand.factory_menu</extra>
    <keycode>KEYCODE_MENU</keycode>
    <keycode>KEYCODE_1</keycode>
    <keycode>KEYCODE_1</keycode>
    <keycode>KEYCODE_4</keycode>
    <keycode>KEYCODE_7</keycode>
</HotKey>
<HotKey type="SERVICE" package="fac_menu_package" class="fac_menu_class" >
    <extra key="com.cvte.fac.menu.commmand">com.cvte.fac.menu.commmand.factory_menu</extra>
    <keycode>KEYCODE_MENU</keycode>
    <keycode>KEYCODE_DPAD_LEFT</keycode>
    <keycode>KEYCODE_DPAD_UP</keycode>
    <keycode>KEYCODE_DPAD_LEFT</keycode>
    <keycode>KEYCODE_DPAD_UP</keycode>
    <keycode>KEYCODE_BACK</keycode>
</HotKey>
```

### `cvte-ui-factorymenu.apk` (`assets/fac_menu_tree.xml`)

```xml
<Menu id="MenuItem" title="str_debug_setting" >
    <Menu id="SwitchDebug" type="DEBUG_UART" />
    <Menu id="SwitchSaveLogcatDebug" type="DEBUG_LOGCAT" />
    <Menu id="ADBSwitchDebug" type="DEBUG_ADB" />
```

### `/vendor/etc/init/hw/init.mt9952.usb.rc`

```rc
on property:sys.usb.config=adb
    start adbd
    setprop sys.usb.state ${sys.usb.config}
    exec - root system drmrpc -- /vendor/bin/usb_otg_agent device

on property:persist.sys.usb.config=*
    setprop sys.usb.config ${persist.sys.usb.config}
```

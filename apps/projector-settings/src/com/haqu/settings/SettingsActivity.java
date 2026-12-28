package com.haqu.settings;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;

public class SettingsActivity extends Activity {

    private static final int TAB_OPTICS = 0;
    private static final int TAB_PICTURE = 1;
    private static final int TAB_SOUND = 2;
    private static final int TAB_SYSTEM = 3;

    private static final String[] PROJ_ENUMS = {
            "MIRROR_NONE",
            "MIRROR_UPDOWN_LEFTRIGHT",
            "MIRROR_LEFTRIGHT",
            "MIRROR_UPDOWN"
    };
    private static final String[] PROJ_LABELS = {
            "正装正投",
            "吊装正投",
            "正装背投",
            "吊装背投"
    };

    private static final String[] PIC_ENUMS = {
            "OPTION_PICTURE_MODE_STANDARD",
            "OPTION_PICTURE_MODE_MOVIE",
            "OPTION_PICTURE_MODE_VIVID",
            "OPTION_PICTURE_MODE_SOFT",
            "OPTION_PICTURE_MODE_USER"
    };
    private static final String[] PIC_LABELS = {"标准", "电影", "鲜艳", "柔和", "自定义"};

    private static final String[] ECO_ENUMS = {
            "ECO_MODE_OFF",
            "ECO_MODE_LOW",
            "ECO_MODE_MIDDLE",
            "ECO_MODE_HIGH"
    };
    private static final String[] ECO_LABELS = {"高亮", "标准", "舒适", "节能"};

    private static final String[] CT_ENUMS = {
            "OPTION_COLORTEMP_MODE_NORMAL",
            "OPTION_COLORTEMP_MODE_WARM",
            "OPTION_COLORTEMP_MODE_COOL",
            "OPTION_COLORTEMP_MODE_USER"
    };
    private static final String[] CT_LABELS = {"标准", "暖色", "冷色", "自定义"};

    private static final String[] MEMC_ENUMS = {
            "MEMC_OFF",
            "MEMC_LOW",
            "MEMC_MIDDLE",
            "MEMC_HIGH"
    };
    private static final String[] MEMC_LABELS = {"关闭", "低", "中", "高"};

    private static final String[] SOUND_MODE_ENUMS = {
            "OPTION_SOUND_MODE_STANDARD",
            "OPTION_SOUND_MODE_MOVIE",
            "OPTION_SOUND_MODE_MUSIC",
            "OPTION_SOUND_MODE_NEWS",
            "OPTION_SOUND_MODE_GAME"
    };
    private static final String[] SOUND_MODE_LABELS = {"标准", "影院", "音乐", "新闻", "游戏"};

    private static final String[] SOUND_OUT_ENUMS = {
            "OPTION_SOUND_OUT_SPEAKER",
            "OPTION_SOUND_OUT_BLUETOOTH",
            "OPTION_SOUND_OUT_ARC",
            "OPTION_SOUND_OUT_HEADPHONES"
    };
    private static final String[] SOUND_OUT_LABELS = {"本机扬声器", "蓝牙音频", "HDMI ARC", "耳机输出"};

    private static final int[] SLEEP_OPTIONS = {0, 15, 30, 60, 90, 120};

    private CvteBridge bridge;
    private int currentTab = TAB_OPTICS;
    private boolean firstBindDone = false;

    private final View[] navButtons = new View[4];
    private LinearLayout contentContainer;
    private ScrollView contentScroll;
    private TextView statusPill;
    private TextView statusFooter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        configureCenteredDialogWindow();

        bridge = new CvteBridge(this);
        setContentView(buildRootView());

        handleIncomingIntent(getIntent());
        selectTab(currentTab, true);

        bridge.setReadyListener(connected -> {
            updateStatusBadge(connected ? "CVTE 硬件直连 · 离线零联网" : "独立模式");
            if (connected) {
                boolean shouldFocusContent = !firstBindDone;
                firstBindDone = true;
                renderCurrentTab(shouldFocusContent);
            }
        });
        bridge.connect();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIncomingIntent(intent);
        selectTab(currentTab, true);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (bridge != null) {
            bridge.disconnect();
        }
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getAction() == KeyEvent.ACTION_DOWN && event.getKeyCode() == KeyEvent.KEYCODE_BACK) {
            View focused = getCurrentFocus();
            if (focused != null && !isNavButton(focused)) {
                navButtons[currentTab].requestFocus();
                return true;
            }
        }
        return super.dispatchKeyEvent(event);
    }

    private boolean isNavButton(View v) {
        for (View nb : navButtons) {
            if (nb == v) return true;
        }
        return false;
    }

    private void handleIncomingIntent(Intent intent) {
        if (intent == null || intent.getAction() == null) return;
        String act = intent.getAction();
        if ("android.settings.DISPLAY_SETTINGS".equals(act)) {
            currentTab = TAB_PICTURE;
        } else if ("android.settings.SOUND_SETTINGS".equals(act) || "android.settings.BLUETOOTH_SETTINGS".equals(act)) {
            currentTab = TAB_SOUND;
        } else if ("android.settings.DEVICE_INFO_SETTINGS".equals(act)) {
            currentTab = TAB_SYSTEM;
        } else {
            currentTab = TAB_OPTICS;
        }
    }

    private void configureCenteredDialogWindow() {
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        Window w = getWindow();
        if (w != null) {
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams lp = w.getAttributes();
            DisplayMetrics dm = getResources().getDisplayMetrics();
            lp.width = Math.round(dm.widthPixels * 0.78f);
            lp.height = Math.round(dm.heightPixels * 0.80f);
            lp.gravity = Gravity.CENTER;
            lp.dimAmount = 0.64f;
            w.setAttributes(lp);
        }
    }

    private View buildRootView() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.bg_dialog);
        card.setClipToPadding(false);

        // 1. Top Header Bar
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(24), dp(18), dp(24), dp(14));

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.ic_launcher);
        LinearLayout.LayoutParams logoLp = new LinearLayout.LayoutParams(dp(30), dp(30));
        logoLp.rightMargin = dp(12);
        logo.setLayoutParams(logoLp);
        header.addView(logo);

        TextView titleTv = new TextView(this);
        titleTv.setText("Projector Settings");
        titleTv.setTextSize(19);
        titleTv.setTextColor(UiFactory.COLOR_TEXT_PRIMARY);
        titleTv.setTypeface(Typeface.DEFAULT_BOLD);
        header.addView(titleTv);

        statusPill = new TextView(this);
        statusPill.setText("正在连接硬件服务...");
        statusPill.setTextSize(11);
        statusPill.setTextColor(0xFF93C5FD);
        statusPill.setBackgroundResource(R.drawable.bg_pill_badge);
        statusPill.setPadding(dp(10), dp(4), dp(10), dp(4));
        LinearLayout.LayoutParams pillLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pillLp.leftMargin = dp(14);
        statusPill.setLayoutParams(pillLp);
        header.addView(statusPill);

        View spacer = new View(this);
        spacer.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
        header.addView(spacer);

        TextView hintTv = new TextView(this);
        hintTv.setText("◀▶ 调节  ·  OK 确认  ·  返回退出");
        hintTv.setTextSize(11);
        hintTv.setTextColor(0x9994A3B8);
        header.addView(hintTv);

        card.addView(header);

        // Hairline divider
        View hDiv = new View(this);
        hDiv.setBackgroundColor(UiFactory.COLOR_DIVIDER);
        hDiv.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1));
        card.addView(hDiv);

        // 2. Main Split Body
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.HORIZONTAL);
        body.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // Left Navigation Rail
        LinearLayout navCol = new LinearLayout(this);
        navCol.setOrientation(LinearLayout.VERTICAL);
        navCol.setPadding(dp(14), dp(16), dp(12), dp(16));
        navCol.setLayoutParams(new LinearLayout.LayoutParams(dp(196), ViewGroup.LayoutParams.MATCH_PARENT));

        String[] navTitles = {"画面与对焦", "图像与亮度", "声音与蓝牙", "信号与系统"};
        int[] navIcons = {
                R.drawable.ic_focus_auto,
                R.drawable.ic_nav_picture,
                R.drawable.ic_nav_sound,
                R.drawable.ic_nav_system
        };
        for (int i = 0; i < 4; i++) {
            final int idx = i;
            View navItem = createNavItem(navIcons[i], navTitles[i], idx);
            navButtons[i] = navItem;
            navCol.addView(navItem);
        }
        body.addView(navCol);

        // Vertical divider
        View vDiv = new View(this);
        vDiv.setBackgroundColor(UiFactory.COLOR_DIVIDER);
        vDiv.setLayoutParams(new LinearLayout.LayoutParams(1, ViewGroup.LayoutParams.MATCH_PARENT));
        body.addView(vDiv);

        // Right Scrollable Panel
        contentScroll = new ScrollView(this);
        contentScroll.setVerticalScrollBarEnabled(false);
        contentScroll.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));

        contentContainer = new LinearLayout(this);
        contentContainer.setOrientation(LinearLayout.VERTICAL);
        contentContainer.setPadding(dp(22), dp(16), dp(22), dp(22));
        contentScroll.addView(contentContainer);
        body.addView(contentScroll);

        card.addView(body);

        // 3. Subtle Bottom Toast/Status Bar
        View fDiv = new View(this);
        fDiv.setBackgroundColor(UiFactory.COLOR_DIVIDER);
        fDiv.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1));
        card.addView(fDiv);

        statusFooter = new TextView(this);
        statusFooter.setText("就绪 · 本地投影控制台");
        statusFooter.setTextSize(12);
        statusFooter.setTextColor(0xFF94A3B8);
        statusFooter.setPadding(dp(24), dp(10), dp(24), dp(12));
        card.addView(statusFooter);

        return card;
    }

    private View createNavItem(int iconRes, String label, int tabIndex) {
        LinearLayout item = new LinearLayout(this);
        item.setOrientation(LinearLayout.HORIZONTAL);
        item.setGravity(Gravity.CENTER_VERTICAL);
        item.setFocusable(true);
        item.setClickable(true);
        item.setBackgroundResource(R.drawable.bg_nav_item);
        item.setPadding(dp(14), dp(13), dp(14), dp(13));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        item.setLayoutParams(lp);

        ImageView iv = new ImageView(this);
        iv.setImageResource(iconRes);
        LinearLayout.LayoutParams ivLp = new LinearLayout.LayoutParams(dp(20), dp(20));
        ivLp.rightMargin = dp(12);
        iv.setLayoutParams(ivLp);
        item.addView(iv);

        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextSize(14);
        tv.setTextColor(UiFactory.COLOR_TEXT_PRIMARY);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        item.addView(tv);

        item.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus && currentTab != tabIndex) {
                selectTab(tabIndex, false);
            }
        });
        item.setOnClickListener(v -> selectTab(tabIndex, true));
        item.setOnKeyListener((v, keyCode, event) -> {
            if (event.getAction() == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
                focusFirstContentItem();
                return true;
            }
            return false;
        });
        return item;
    }

    private void selectTab(int tab, boolean focusRight) {
        currentTab = tab;
        for (int i = 0; i < navButtons.length; i++) {
            navButtons[i].setSelected(i == tab);
        }
        renderCurrentTab(focusRight);
    }

    private void renderCurrentTab(boolean focusFirst) {
        contentContainer.removeAllViews();
        contentScroll.scrollTo(0, 0);
        switch (currentTab) {
            case TAB_OPTICS:
                renderOpticsTab();
                break;
            case TAB_PICTURE:
                renderPictureTab();
                break;
            case TAB_SOUND:
                renderSoundTab();
                break;
            case TAB_SYSTEM:
                renderSystemTab();
                break;
        }
        if (focusFirst) {
            contentContainer.post(this::focusFirstContentItem);
        }
    }

    private void focusFirstContentItem() {
        View target = findFirstFocusable(contentContainer);
        if (target != null) {
            target.requestFocus();
        }
    }

    private View findFirstFocusable(View v) {
        if (v.isFocusable() && v.getVisibility() == View.VISIBLE) return v;
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                View found = findFirstFocusable(vg.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    // =========================================================================
    // TAB 0: 画面与对焦 (Default landing tab)
    // =========================================================================
    private void renderOpticsTab() {
        // 2x2 Quick Action Grid
        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams r1Lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        r1Lp.bottomMargin = dp(10);
        row1.setLayoutParams(r1Lp);

        View cAutoFocus = UiFactory.createQuickCard(this, R.drawable.ic_focus_auto, 0xFF2563EB,
                "自动对焦", "摄像头图像闭环精准调焦", () -> {
                    showFooter("正在触发自动对焦...");
                    bridge.runAsync(() -> {
                        boolean ok = bridge.triggerAutoFocus();
                        bridge.postMain(() -> {
                            showFooter(ok ? "已启动自动对焦" : "启动自动对焦失败");
                            if (ok) finish();
                        });
                    });
                });
        bindLeftToNav(cAutoFocus);
        View cAutoKeystone = UiFactory.createQuickCard(this, R.drawable.ic_keystone_auto, 0xFF0891B2,
                "自动梯形校正", "全自动校正 + 对焦 + 避障入幕", () -> {
                    showFooter("正在启动全自动梯形校正...");
                    bridge.runAsync(() -> {
                        boolean ok = bridge.triggerAutoKeystoneAndFocus();
                        bridge.postMain(() -> {
                            showFooter(ok ? "已启动全自动梯形校正" : "启动自动校正失败");
                            if (ok) finish();
                        });
                    });
                });
        addPairToGrid(row1, cAutoFocus, cAutoKeystone);
        contentContainer.addView(row1);

        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams r2Lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        r2Lp.bottomMargin = dp(6);
        row2.setLayoutParams(r2Lp);

        View cManualFocus = UiFactory.createQuickCard(this, R.drawable.ic_focus_manual, 0xFF7C3AED,
                "手动对焦", "遥控器左右键微调清晰度", () -> {
                    showFooter("正在打开手动对焦...");
                    bridge.runAsync(() -> {
                        boolean ok = bridge.openManualFocus();
                        bridge.postMain(() -> {
                            if (ok) finish();
                            else showFooter("打开手动对焦失败");
                        });
                    });
                });
        bindLeftToNav(cManualFocus);
        View cManualKeystone = UiFactory.createQuickCard(this, R.drawable.ic_keystone_manual, 0xFFD97706,
                "手动梯形校正", "四点独立微调画面边角", () -> {
                    showFooter("正在打开四点梯形校正...");
                    bridge.runAsync(() -> {
                        boolean ok = bridge.openManualKeystone();
                        bridge.postMain(() -> {
                            if (ok) finish();
                            else showFooter("打开手动校正失败");
                        });
                    });
                });
        addPairToGrid(row2, cManualFocus, cManualKeystone);
        contentContainer.addView(row2);

        // Quick Tools Section
        contentContainer.addView(UiFactory.createSectionHeader(this, "画面几何与安装"));

        UiFactory.ValueRow projRow = new UiFactory.ValueRow(this, "投影方式", "按 OK 或 ◀▶ 切换正投/吊装/背投", "读取中...",
                null, null, null);
        contentContainer.addView(projRow.root);

        UiFactory.ValueRow resetRow = new UiFactory.ValueRow(this, "画面复位", "一键还原四角梯形偏移与画面缩放", "立即复位",
                () -> {
                    showFooter("正在复位画面...");
                    bridge.runAsync(() -> {
                        boolean ok = bridge.resetKeystoneAndZoom();
                        bridge.postMain(() -> showFooter(ok ? "画面与梯形已复位" : "复位请求已发送"));
                    });
                }, null, null);
        contentContainer.addView(resetRow.root);

        // Auto switches
        contentContainer.addView(UiFactory.createSectionHeader(this, "智能辅助开关"));

        UiFactory.SwitchRow swBootFocus = new UiFactory.SwitchRow(this, "开机自动对焦", "每次冷启动后自动完成对焦", false,
                val -> setPropWithToast("persist.cvte.autofocus_poweron", val, "开机自动对焦"));
        UiFactory.SwitchRow swMoveFocus = new UiFactory.SwitchRow(this, "位移自动对焦", "检测到机身移动后自动重新对焦", false,
                val -> setPropWithToast("persist.cvte.auto_focus", val, "位移自动对焦"));
        UiFactory.SwitchRow swMoveKs = new UiFactory.SwitchRow(this, "位移自动梯形校正", "检测到机身角度变化后自动方正画面", false,
                val -> setPropWithToast("persist.cvte.auto_correction", val, "位移自动梯形校正"));
        UiFactory.SwitchRow swAvoid = new UiFactory.SwitchRow(this, "智能避障", "自动校正时避开墙面开关或障碍物", false,
                val -> setPropWithToast("persist.cvte.auto_avoidance", val, "智能避障"));
        UiFactory.SwitchRow swInScreen = new UiFactory.SwitchRow(this, "自动入幕", "自动识别抗光幕布黑边并贴合入幕", false,
                val -> setPropWithToast("persist.cvte.auto_in_screen", val, "自动入幕"));
        UiFactory.SwitchRow swGiant = new UiFactory.SwitchRow(this, "巨幕模式", "允许更大范围画面拓展", false,
                val -> setPropWithToast("persist.cvte.en_giant_mode", val, "巨幕模式"));

        contentContainer.addView(swBootFocus.root);
        contentContainer.addView(swMoveFocus.root);
        contentContainer.addView(swMoveKs.root);
        contentContainer.addView(swAvoid.root);
        contentContainer.addView(swInScreen.root);
        contentContainer.addView(swGiant.root);

        // Load real values asynchronously
        bridge.runAsync(() -> {
            String pMode = bridge.getProjectionModeName();
            boolean bFocus = "1".equals(bridge.getSysProp("persist.cvte.autofocus_poweron", "1"));
            boolean mFocus = "1".equals(bridge.getSysProp("persist.cvte.auto_focus", "1"));
            boolean mKs = "1".equals(bridge.getSysProp("persist.cvte.auto_correction", "1"));
            boolean avoid = "1".equals(bridge.getSysProp("persist.cvte.auto_avoidance", "1"));
            boolean inScr = "1".equals(bridge.getSysProp("persist.cvte.auto_in_screen", "1"));
            boolean giant = "1".equals(bridge.getSysProp("persist.cvte.en_giant_mode", "1"));

            bridge.postMain(() -> {
                if (currentTab != TAB_OPTICS) return;
                int pIdx = indexOf(PROJ_ENUMS, pMode);
                projRow.setValue("◀ " + PROJ_LABELS[pIdx] + " ▶");
                bindCycleRow(projRow, PROJ_ENUMS, PROJ_LABELS, pIdx, (eName, label) -> {
                    showFooter("正在切换投影方式：" + label);
                    bridge.runAsync(() -> {
                        boolean ok = bridge.setProjectionModeName(eName);
                        bridge.postMain(() -> showFooter(ok ? "投影方式已切换为：" + label : "切换失败"));
                    });
                });
                swBootFocus.setChecked(this, bFocus);
                swMoveFocus.setChecked(this, mFocus);
                swMoveKs.setChecked(this, mKs);
                swAvoid.setChecked(this, avoid);
                swInScreen.setChecked(this, inScr);
                swGiant.setChecked(this, giant);
            });
        });
    }

    private void addPairToGrid(LinearLayout row, View left, View right) {
        LinearLayout.LayoutParams lpL = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lpL.rightMargin = dp(10);
        left.setLayoutParams(lpL);

        LinearLayout.LayoutParams lpR = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        right.setLayoutParams(lpR);

        row.addView(left);
        row.addView(right);
    }

    // =========================================================================
    // TAB 1: 图像与亮度
    // =========================================================================
    private void renderPictureTab() {
        contentContainer.addView(UiFactory.createSectionHeader(this, "光机亮度与缩放"));

        UiFactory.SliderRow blRow = new UiFactory.SliderRow(this, "光机亮度", "直接调节光机 PWM 驱动电流占空比",
                10, 100, 5, 80, "%", newVal -> {
            showFooter("光机亮度设为 " + newVal + "%");
            bridge.runAsync(() -> bridge.setBacklightDuty(newVal));
        });
        contentContainer.addView(blRow.root);

        UiFactory.ValueRow ecoRow = new UiFactory.ValueRow(this, "亮度预设模式", "一键切换高亮 / 标准 / 节能档位", "读取中...",
                null, null, null);
        contentContainer.addView(ecoRow.root);

        UiFactory.SliderRow zoomRow = new UiFactory.SliderRow(this, "画面缩放", "不移动机身等比缩小画面（50%–100%）",
                50, 100, 2, 100, "%", newVal -> {
            showFooter("画面缩放设为 " + newVal + "%");
            bridge.runAsync(() -> bridge.setScreenZoomPercent(newVal));
        });
        contentContainer.addView(zoomRow.root);

        contentContainer.addView(UiFactory.createSectionHeader(this, "色彩与运动补偿"));

        UiFactory.ValueRow picRow = new UiFactory.ValueRow(this, "图像模式", "按 OK 或 ◀▶ 切换预设画质风格", "读取中...",
                null, null, null);
        UiFactory.ValueRow ctRow = new UiFactory.ValueRow(this, "色温模式", "调整画面冷暖色调倾向", "读取中...",
                null, null, null);
        UiFactory.ValueRow memcRow = new UiFactory.ValueRow(this, "运动补偿 (MEMC)", "插帧平滑高速动态画面", "读取中...",
                null, null, null);

        contentContainer.addView(picRow.root);
        contentContainer.addView(ctRow.root);
        contentContainer.addView(memcRow.root);

        bridge.runAsync(() -> {
            int duty = bridge.getBacklightDuty();
            String eco = bridge.getEcoModeName();
            int zoom = bridge.getScreenZoomPercent();
            String pic = bridge.getPictureModeName();
            String ct = bridge.getColorTempName();
            String memc = bridge.getMemcModeName();

            bridge.postMain(() -> {
                if (currentTab != TAB_PICTURE) return;
                if (duty >= 10) blRow.setValue(this, duty);
                zoomRow.setValue(this, zoom);

                int ecoIdx = indexOf(ECO_ENUMS, eco);
                ecoRow.setValue("◀ " + ECO_LABELS[ecoIdx] + " ▶");
                bindCycleRow(ecoRow, ECO_ENUMS, ECO_LABELS, ecoIdx, (eName, label) -> {
                    showFooter("亮度模式：" + label);
                    bridge.runAsync(() -> {
                        bridge.setEcoModeName(eName);
                        int updatedDuty = bridge.getBacklightDuty();
                        bridge.postMain(() -> {
                            if (updatedDuty >= 10) blRow.setValue(this, updatedDuty);
                        });
                    });
                });

                int picIdx = indexOf(PIC_ENUMS, pic);
                picRow.setValue("◀ " + PIC_LABELS[picIdx] + " ▶");
                bindCycleRow(picRow, PIC_ENUMS, PIC_LABELS, picIdx, (eName, label) -> {
                    showFooter("图像模式：" + label);
                    bridge.runAsync(() -> bridge.setPictureModeName(eName));
                });

                int ctIdx = indexOf(CT_ENUMS, ct);
                ctRow.setValue("◀ " + CT_LABELS[ctIdx] + " ▶");
                bindCycleRow(ctRow, CT_ENUMS, CT_LABELS, ctIdx, (eName, label) -> {
                    showFooter("色温模式：" + label);
                    bridge.runAsync(() -> bridge.setColorTempName(eName));
                });

                int mIdx = indexOf(MEMC_ENUMS, memc);
                memcRow.setValue("◀ " + MEMC_LABELS[mIdx] + " ▶");
                bindCycleRow(memcRow, MEMC_ENUMS, MEMC_LABELS, mIdx, (eName, label) -> {
                    showFooter("MEMC 运动补偿：" + label);
                    bridge.runAsync(() -> bridge.setMemcModeName(eName));
                });
            });
        });
    }

    // =========================================================================
    // TAB 2: 声音与蓝牙
    // =========================================================================
    private void renderSoundTab() {
        contentContainer.addView(UiFactory.createSectionHeader(this, "声音控制"));

        int curVol = bridge.getVolumePercent();
        UiFactory.SliderRow volRow = new UiFactory.SliderRow(this, "媒体音量", "实时调节系统主音量",
                0, 100, 5, curVol, "%", newVal -> {
            bridge.setVolumePercent(newVal);
            showFooter("音量：" + newVal + "%");
        });
        contentContainer.addView(volRow.root);

        UiFactory.SwitchRow muteRow = new UiFactory.SwitchRow(this, "静音", "一键静音或恢复声音输出", bridge.isMuted(),
                val -> {
                    bridge.setMuted(val);
                    showFooter(val ? "已静音" : "已取消静音");
                });
        contentContainer.addView(muteRow.root);

        UiFactory.ValueRow sModeRow = new UiFactory.ValueRow(this, "音效模式", "切换内置 EQ 声场风格", "读取中...",
                null, null, null);
        UiFactory.ValueRow sOutRow = new UiFactory.ValueRow(this, "音频输出", "切换扬声器 / 蓝牙 / HDMI ARC / 耳机", "读取中...",
                null, null, null);
        contentContainer.addView(sModeRow.root);
        contentContainer.addView(sOutRow.root);

        contentContainer.addView(UiFactory.createSectionHeader(this, "蓝牙设备管理"));

        UiFactory.SwitchRow btSwitch = new UiFactory.SwitchRow(this, "蓝牙开关", "连接蓝牙音箱、耳机或遥控器", false,
                val -> {
                    showFooter(val ? "正在开启蓝牙..." : "正在关闭蓝牙...");
                    bridge.runAsync(() -> {
                        bridge.setBluetoothEnabled(val);
                        bridge.postMain(() -> {
                            showFooter(val ? "蓝牙已开启" : "蓝牙已关闭");
                            renderCurrentTab(false);
                        });
                    });
                });
        contentContainer.addView(btSwitch.root);

        LinearLayout btListBox = new LinearLayout(this);
        btListBox.setOrientation(LinearLayout.VERTICAL);
        contentContainer.addView(btListBox);

        UiFactory.ValueRow scanBtn = new UiFactory.ValueRow(this, "扫描附近蓝牙设备", "搜索可配对的蓝牙音箱或外设", "开始扫描",
                () -> {
                    showFooter("正在扫描附近蓝牙设备，请稍候...");
                    bridge.runAsync(() -> {
                        bridge.scanBluetoothDevices();
                        try {
                            Thread.sleep(2800);
                        } catch (InterruptedException ignored) {
                        }
                        List<CvteBridge.BtDeviceItem> paired = bridge.getBluetoothDevices(true);
                        List<CvteBridge.BtDeviceItem> nearby = bridge.getBluetoothDevices(false);
                        bridge.postMain(() -> {
                            if (currentTab != TAB_SOUND) return;
                            populateBluetoothList(btListBox, paired, nearby);
                            showFooter("扫描完成：已配对 " + paired.size() + " 台，附近 " + nearby.size() + " 台");
                        });
                    });
                }, null, null);
        contentContainer.addView(scanBtn.root);

        bridge.runAsync(() -> {
            String sm = bridge.getSoundModeName();
            String so = bridge.getSoundOutModeName();
            boolean btOn = bridge.isBluetoothEnabled();
            List<CvteBridge.BtDeviceItem> paired = btOn ? bridge.getBluetoothDevices(true) : Collections.emptyList();

            bridge.postMain(() -> {
                if (currentTab != TAB_SOUND) return;
                int smIdx = indexOf(SOUND_MODE_ENUMS, sm);
                sModeRow.setValue("◀ " + SOUND_MODE_LABELS[smIdx] + " ▶");
                bindCycleRow(sModeRow, SOUND_MODE_ENUMS, SOUND_MODE_LABELS, smIdx, (eName, label) -> {
                    showFooter("音效模式：" + label);
                    bridge.runAsync(() -> bridge.setSoundModeName(eName));
                });

                int soIdx = indexOf(SOUND_OUT_ENUMS, so);
                sOutRow.setValue("◀ " + SOUND_OUT_LABELS[soIdx] + " ▶");
                bindCycleRow(sOutRow, SOUND_OUT_ENUMS, SOUND_OUT_LABELS, soIdx, (eName, label) -> {
                    showFooter("音频输出：" + label);
                    bridge.runAsync(() -> bridge.setSoundOutModeName(eName));
                });

                btSwitch.setChecked(this, btOn);
                populateBluetoothList(btListBox, paired, Collections.emptyList());
            });
        });
    }

    private void populateBluetoothList(LinearLayout container, List<CvteBridge.BtDeviceItem> paired, List<CvteBridge.BtDeviceItem> nearby) {
        container.removeAllViews();
        for (CvteBridge.BtDeviceItem dev : paired) {
            boolean conn = dev.status.contains("CONNECTED");
            UiFactory.ValueRow row = new UiFactory.ValueRow(this, dev.name,
                    conn ? "已连接 · 按 OK 断开" : "已配对 · 按 OK 连接",
                    conn ? "已连接" : "点击连接",
                    () -> {
                        showFooter((conn ? "正在断开 " : "正在连接 ") + dev.name + "...");
                        bridge.runAsync(() -> {
                            boolean ok = bridge.toggleBluetoothDevice(dev);
                            bridge.postMain(() -> showFooter(ok ? "操作已发送：" + dev.name : "蓝牙操作失败"));
                        });
                    }, null, null);
            container.addView(row.root);
        }
        for (CvteBridge.BtDeviceItem dev : nearby) {
            UiFactory.ValueRow row = new UiFactory.ValueRow(this, dev.name,
                    "附近未配对设备 · 按 OK 配对", "配对",
                    () -> {
                        showFooter("正在配对 " + dev.name + "...");
                        bridge.runAsync(() -> {
                            boolean ok = bridge.toggleBluetoothDevice(dev);
                            bridge.postMain(() -> showFooter(ok ? "已发起配对：" + dev.name : "配对失败"));
                        });
                    }, null, null);
            container.addView(row.root);
        }
    }

    // =========================================================================
    // TAB 3: 信号与系统
    // =========================================================================
    private void renderSystemTab() {
        contentContainer.addView(UiFactory.createSectionHeader(this, "信号源与 HDMI"));

        LinearLayout srcContainer = new LinearLayout(this);
        srcContainer.setOrientation(LinearLayout.VERTICAL);
        contentContainer.addView(srcContainer);

        UiFactory.SwitchRow cecRow = new UiFactory.SwitchRow(this, "HDMI CEC 联动控制", "允许 HDMI 外设同步开关机与控制", false,
                val -> {
                    showFooter(val ? "正在开启 HDMI CEC..." : "正在关闭 HDMI CEC...");
                    bridge.runAsync(() -> {
                        boolean ok = bridge.setCecEnabled(val);
                        bridge.postMain(() -> showFooter(ok ? ("HDMI CEC 已" + (val ? "开启" : "关闭")) : "设置失败"));
                    });
                });
        contentContainer.addView(cecRow.root);

        contentContainer.addView(UiFactory.createSectionHeader(this, "网络、应用与定时"));

        UiFactory.ValueRow sleepRow = new UiFactory.ValueRow(this, "定时关机", "按 OK 切换自动休眠关机倒计时", "关闭",
                null, null, null);
        contentContainer.addView(sleepRow.root);

        boolean hasStockSettings = isPackageInstalled("com.dangbei.haqusetting");
        UiFactory.ValueRow wifiRow = new UiFactory.ValueRow(this, "Wi-Fi 网络配置",
                hasStockSettings
                        ? "本应用零联网权限 · 点击按需呼出系统 Wi-Fi 配网界面"
                        : "原厂网络设置已卸载 · 可通过 ADB / Termux 配网",
                hasStockSettings ? "打开配网" : "已精简",
                () -> {
                    if (hasStockSettings) {
                        try {
                            Intent i = new Intent();
                            i.setComponent(new android.content.ComponentName("com.dangbei.haqusetting", "com.dangbei.haqusetting.ui.HomeActivity"));
                            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                            startActivity(i);
                            finish();
                        } catch (Throwable t) {
                            showFooter("无法拉起原厂配网界面");
                        }
                    } else {
                        showFooter("原厂配网界面已卸载");
                    }
                }, null, null);
        contentContainer.addView(wifiRow.root);

        UiFactory.ValueRow appsRow = new UiFactory.ValueRow(this, "已安装应用", "快速启动投影仪中的用户应用", "查看列表",
                this::showInstalledAppsDialog, null, null);
        contentContainer.addView(appsRow.root);

        contentContainer.addView(UiFactory.createSectionHeader(this, "硬件信息与维护"));

        UiFactory.ValueRow infoRow = new UiFactory.ValueRow(this, "设备与光源信息", "正在读取板卡、固件与光源时长...", "Android " + Build.VERSION.RELEASE,
                () -> showFooter("IP: " + getLocalIpv4() + " · 离线纯净模式"), null, null);
        contentContainer.addView(infoRow.root);

        UiFactory.ValueRow facRow = new UiFactory.ValueRow(this, "CVTE 工厂菜单", "仅限调试诊断使用，切勿触碰屏参或工厂复位", "进入",
                () -> new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                        .setTitle("打开工厂菜单？")
                        .setMessage("工厂菜单含高风险选项，请勿修改「屏参设置」或点击「工厂复位」。确定进入？")
                        .setPositiveButton("确定进入", (d, w) -> bridge.runAsync(() -> {
                            boolean ok = bridge.openFactoryMenu();
                            bridge.postMain(() -> {
                                if (ok) finish();
                                else showFooter("启动工厂菜单失败");
                            });
                        }))
                        .setNegativeButton("取消", null)
                        .show(),
                null, null);
        contentContainer.addView(facRow.root);

        bridge.runAsync(() -> {
            List<CvteBridge.InputSourceItem> sources = bridge.getInputSources();
            int curSrc = bridge.getCurrentInputSourceId();
            boolean cec = bridge.isCecEnabled();
            int sleepMin = bridge.getSleepMinutes();
            String hwInfo = bridge.getBoardAndLightInfo();

            bridge.postMain(() -> {
                if (currentTab != TAB_SYSTEM) return;
                cecRow.setChecked(this, cec);
                infoRow.subtitleView.setVisibility(View.VISIBLE);
                infoRow.subtitleView.setText(hwInfo);

                // Populate HDMI/External input sources
                srcContainer.removeAllViews();
                for (CvteBridge.InputSourceItem s : sources) {
                    String up = (s.name + " " + s.category).toUpperCase();
                    if (!up.contains("HDMI") && !up.contains("AV") && !up.contains("HOME") && !up.contains("ANDROID")) {
                        continue;
                    }
                    boolean active = (s.id == curSrc);
                    UiFactory.ValueRow row = new UiFactory.ValueRow(this, "切换信号源：" + s.name,
                            active ? "当前正在使用" : "按 OK 切换至该通道",
                            active ? "当前通道" : "切换",
                            () -> {
                                showFooter("正在切换到 " + s.name + "...");
                                bridge.runAsync(() -> {
                                    boolean ok = bridge.setInputSource(s.id);
                                    bridge.postMain(() -> {
                                        if (ok) finish();
                                        else showFooter("切换失败");
                                    });
                                });
                            }, null, null);
                    srcContainer.addView(row.root);
                }

                // Sleep timer cycle
                int sIdx = 0;
                for (int i = 0; i < SLEEP_OPTIONS.length; i++) {
                    if (SLEEP_OPTIONS[i] == sleepMin) {
                        sIdx = i;
                        break;
                    }
                }
                final int[] curIdx = {sIdx};
                Runnable updateSleepLabel = () -> {
                    int m = SLEEP_OPTIONS[curIdx[0]];
                    sleepRow.setValue(m == 0 ? "◀ 关闭 ▶" : "◀ " + m + " 分钟 ▶");
                };
                updateSleepLabel.run();
                Runnable applySleep = () -> {
                    int m = SLEEP_OPTIONS[curIdx[0]];
                    updateSleepLabel.run();
                    showFooter(m == 0 ? "已关闭定时关机" : "已设置 " + m + " 分钟后关机");
                    bridge.runAsync(() -> bridge.setSleepMinutes(m));
                };
                sleepRow.root.setOnClickListener(v -> {
                    curIdx[0] = (curIdx[0] + 1) % SLEEP_OPTIONS.length;
                    applySleep.run();
                });
                sleepRow.root.setOnKeyListener((v, keyCode, event) -> {
                    if (event.getAction() != KeyEvent.ACTION_DOWN) return false;
                    if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
                        curIdx[0] = (curIdx[0] + 1) % SLEEP_OPTIONS.length;
                        applySleep.run();
                        return true;
                    }
                    if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
                        curIdx[0] = (curIdx[0] - 1 + SLEEP_OPTIONS.length) % SLEEP_OPTIONS.length;
                        applySleep.run();
                        return true;
                    }
                    return false;
                });
            });
        });
    }

    private void showInstalledAppsDialog() {
        PackageManager pm = getPackageManager();
        Intent mainIntent = new Intent(Intent.ACTION_MAIN, null);
        mainIntent.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> resolved = new ArrayList<>(pm.queryIntentActivities(mainIntent, 0));

        Intent lbIntent = new Intent(Intent.ACTION_MAIN, null);
        lbIntent.addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        for (ResolveInfo ri : pm.queryIntentActivities(lbIntent, 0)) {
            boolean exists = false;
            for (ResolveInfo ex : resolved) {
                if (ex.activityInfo.packageName.equals(ri.activityInfo.packageName)) {
                    exists = true;
                    break;
                }
            }
            if (!exists) resolved.add(ri);
        }

        List<String> labels = new ArrayList<>();
        List<String> pkgs = new ArrayList<>();
        for (ResolveInfo ri : resolved) {
            String pkg = ri.activityInfo.packageName;
            if (pkg.equals(getPackageName())) continue;
            labels.add(ri.loadLabel(pm) + "  (" + pkg + ")");
            pkgs.add(pkg);
        }

        if (labels.isEmpty()) {
            showFooter("未找到可启动应用");
            return;
        }

        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("已安装应用")
                .setItems(labels.toArray(new String[0]), (d, which) -> {
                    String pkg = pkgs.get(which);
                    Intent launch = pm.getLeanbackLaunchIntentForPackage(pkg);
                    if (launch == null) launch = pm.getLaunchIntentForPackage(pkg);
                    if (launch != null) {
                        startActivity(launch);
                        finish();
                    }
                })
                .setNegativeButton("关闭", null)
                .show();
    }

    // ---------- Helpers ----------

    private void bindLeftToNav(View v) {
        v.setOnKeyListener((view, keyCode, event) -> {
            if (event.getAction() == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
                navButtons[currentTab].requestFocus();
                return true;
            }
            return false;
        });
    }

    private void setPropWithToast(String key, boolean enabled, String label) {
        showFooter("正在" + (enabled ? "开启" : "关闭") + label + "...");
        bridge.runAsync(() -> {
            boolean ok = bridge.setSysProp(key, enabled ? "1" : "0");
            bridge.postMain(() -> showFooter(ok ? (label + "已" + (enabled ? "开启" : "关闭")) : ("写入失败：" + key)));
        });
    }

    private interface OnCycleSelected {
        void onSelected(String enumName, String label);
    }

    private void bindCycleRow(UiFactory.ValueRow row, String[] enums, String[] labels, int initialIdx, OnCycleSelected cb) {
        final int[] idx = {initialIdx};
        Runnable apply = () -> {
            row.setValue("◀ " + labels[idx[0]] + " ▶");
            cb.onSelected(enums[idx[0]], labels[idx[0]]);
        };
        row.root.setOnClickListener(v -> {
            idx[0] = (idx[0] + 1) % enums.length;
            apply.run();
        });
        row.root.setOnKeyListener((v, keyCode, event) -> {
            if (event.getAction() != KeyEvent.ACTION_DOWN) return false;
            if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
                idx[0] = (idx[0] + 1) % enums.length;
                apply.run();
                return true;
            }
            if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
                idx[0] = (idx[0] - 1 + enums.length) % enums.length;
                apply.run();
                return true;
            }
            return false;
        });
    }

    private int indexOf(String[] arr, String val) {
        if (val != null) {
            for (int i = 0; i < arr.length; i++) {
                if (arr[i].equals(val)) return i;
            }
        }
        return 0;
    }

    private boolean isPackageInstalled(String pkg) {
        try {
            getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private String getLocalIpv4() {
        try {
            Enumeration<NetworkInterface> ifaces = NetworkInterface.getNetworkInterfaces();
            while (ifaces != null && ifaces.hasMoreElements()) {
                NetworkInterface ni = ifaces.nextElement();
                if (!ni.isUp() || ni.isLoopback()) continue;
                Enumeration<InetAddress> addrs = ni.getInetAddresses();
                while (addrs.hasMoreElements()) {
                    InetAddress addr = addrs.nextElement();
                    if (addr instanceof Inet4Address && !addr.isLoopbackAddress()) {
                        return addr.getHostAddress();
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return "未连接";
    }

    private void updateStatusBadge(String text) {
        if (statusPill != null) statusPill.setText(text);
    }

    private void showFooter(String msg) {
        if (statusFooter != null) statusFooter.setText(msg);
    }

    private int dp(int v) {
        return UiFactory.dp(this, v);
    }
}

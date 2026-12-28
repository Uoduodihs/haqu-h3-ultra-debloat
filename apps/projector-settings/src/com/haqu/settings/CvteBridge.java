package com.haqu.settings;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.media.AudioManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class CvteBridge {
    private static final String TAG = "HaquSettingsBridge";

    public interface ReadyListener {
        void onTvApiReady(boolean connected);
    }

    public static class BtDeviceItem {
        public final int id;
        public final String name;
        public final String status; // CONNECTED, DISCONNECT, UNMATCHED
        public final boolean paired;

        public BtDeviceItem(int id, String name, String status, boolean paired) {
            this.id = id;
            this.name = name;
            this.status = status;
            this.paired = paired;
        }
    }

    public static class InputSourceItem {
        public final int id;
        public final String name;
        public final String category;

        public InputSourceItem(int id, String name, String category) {
            this.id = id;
            this.name = name;
            this.category = category;
        }
    }

    private final Context appContext;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private volatile Object tvApiManager;
    private volatile boolean bound = false;
    private ReadyListener readyListener;

    private final ServiceConnection connection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
            executor.execute(() -> {
                try {
                    Class<?> stubCls = Class.forName("com.cvte.tv.api.aidl.ITvApiManager$Stub");
                    Method asInterface = stubCls.getMethod("asInterface", IBinder.class);
                    tvApiManager = asInterface.invoke(null, service);
                    Log.i(TAG, "Connected to CVTE ITvApiManager: " + (tvApiManager != null));
                } catch (Throwable t) {
                    Log.e(TAG, "Failed to bind ITvApiManager", t);
                    tvApiManager = null;
                }
                notifyReady(tvApiManager != null);
            });
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            tvApiManager = null;
            notifyReady(false);
        }
    };

    public CvteBridge(Context context) {
        this.appContext = context.getApplicationContext();
    }

    public void setReadyListener(ReadyListener listener) {
        this.readyListener = listener;
    }

    public boolean isConnected() {
        return tvApiManager != null;
    }

    public void connect() {
        if (bound) return;
        try {
            Intent intent = new Intent("com.cvte.tv.api.TV_API_SERVICE");
            intent.setPackage("com.cvte.tv.api.impl");
            bound = appContext.bindService(intent, connection, Context.BIND_AUTO_CREATE);
            if (!bound) {
                notifyReady(false);
            }
        } catch (Throwable t) {
            Log.e(TAG, "bindService failed", t);
            notifyReady(false);
        }
    }

    public void disconnect() {
        if (bound) {
            try {
                appContext.unbindService(connection);
            } catch (Throwable ignored) {
            }
            bound = false;
        }
        tvApiManager = null;
        executor.shutdownNow();
    }

    public void runAsync(Runnable task) {
        if (!executor.isShutdown()) {
            executor.execute(task);
        }
    }

    public void postMain(Runnable r) {
        mainHandler.post(r);
    }

    private void notifyReady(boolean ok) {
        ReadyListener l = this.readyListener;
        if (l != null) {
            mainHandler.post(() -> l.onTvApiReady(ok));
        }
    }

    // ---------- Direct Optics / AutoProjector / GlobalUI ----------

    public boolean triggerAutoFocus() {
        try {
            Intent i = new Intent("com.cvte.autoprojector.CameraService");
            i.setPackage("com.cvte.autoprojector");
            i.putExtra("type", 0);
            i.putExtra("flag", 2);
            i.putExtra("reason", "AUTO_FOCUS_REASON_OTHER_APP");
            appContext.startService(i);
            return true;
        } catch (Throwable t) {
            Log.e(TAG, "triggerAutoFocus failed", t);
            return false;
        }
    }

    public boolean triggerAutoKeystoneAndFocus() {
        try {
            boolean avoid = "1".equals(getSysProp("persist.cvte.auto_avoidance", "0"));
            boolean inScreen = "1".equals(getSysProp("persist.cvte.auto_in_screen", "0"));
            int flag = (avoid ? 2 : 0) + (inScreen ? 4 : 0);
            Intent i = new Intent("com.cvte.autoprojector.CameraService");
            i.setPackage("com.cvte.autoprojector");
            i.putExtra("type", 2);
            i.putExtra("flag", flag);
            i.putExtra("reason", "AUTO_FOCUS_REASON_ALL_KEYSTONE");
            appContext.startService(i);
            return true;
        } catch (Throwable t) {
            Log.e(TAG, "triggerAutoKeystoneAndFocus failed", t);
            return false;
        }
    }

    public boolean triggerKeystoneOnly() {
        try {
            Intent i = new Intent("com.cvte.autoprojector.CameraService");
            i.setPackage("com.cvte.autoprojector");
            i.putExtra("type", 4);
            i.putExtra("flag", 0);
            i.putExtra("reason", "AUTO_FOCUS_REASON_ALL_KEYSTONE");
            appContext.startService(i);
            return true;
        } catch (Throwable t) {
            Log.e(TAG, "triggerKeystoneOnly failed", t);
            return false;
        }
    }

    public boolean openManualFocus() {
        try {
            Intent i = new Intent("cvte.intent.action.PROJECTION_UI");
            i.setPackage("com.cvte.tv.globalui");
            i.putExtra("projection_type", "manual_focus");
            appContext.startService(i);
            return true;
        } catch (Throwable t) {
            Log.w(TAG, "PROJECTION_UI failed, fallback to ManualFocusActivity", t);
            try {
                Intent act = new Intent("com.cvte.ACTION_MANUAL_FOCUS");
                act.setPackage("com.cvte.autoprojector");
                act.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                appContext.startActivity(act);
                return true;
            } catch (Throwable t2) {
                Log.e(TAG, "openManualFocus fallback failed", t2);
                return false;
            }
        }
    }

    public boolean openManualKeystone() {
        try {
            Intent i = new Intent("cvte.intent.action.MANUAL_KEYSTONE_UI");
            i.setPackage("com.cvte.tv.globalui");
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            appContext.startActivity(i);
            return true;
        } catch (Throwable t) {
            Log.e(TAG, "openManualKeystone failed", t);
            return false;
        }
    }

    public boolean openFactoryMenu() {
        try {
            Intent i = new Intent();
            i.setComponent(new ComponentName("com.cvte.fac.menu", "com.cvte.fac.menu.app.TvMenuWindowManagerService"));
            i.putExtra("com.cvte.fac.menu.commmand", "com.cvte.fac.menu.commmand.factory_menu");
            appContext.startService(i);
            return true;
        } catch (Throwable t) {
            Log.e(TAG, "openFactoryMenu failed", t);
            return false;
        }
    }

    // ---------- System Properties via CVTE AIDL (with Android fallback read) ----------

    public String getSysProp(String key, String def) {
        try {
            Object propApi = getSubApi("getTVApiSystemProperties");
            if (propApi != null) {
                Object res = invoke(propApi, "get", new Class<?>[]{String.class, String.class}, key, def);
                if (res instanceof String && !((String) res).isEmpty()) {
                    return (String) res;
                }
            }
        } catch (Throwable ignored) {
        }
        try {
            Class<?> sp = Class.forName("android.os.SystemProperties");
            Method get = sp.getMethod("get", String.class, String.class);
            Object v = get.invoke(null, key, def);
            return v instanceof String ? (String) v : def;
        } catch (Throwable ignored) {
            return def;
        }
    }

    public boolean setSysProp(String key, String value) {
        try {
            Object propApi = getSubApi("getTVApiSystemProperties");
            if (propApi != null) {
                Object res = invoke(propApi, "set", new Class<?>[]{String.class, String.class}, key, value);
                return Boolean.TRUE.equals(res);
            }
        } catch (Throwable t) {
            Log.e(TAG, "setSysProp failed: " + key, t);
        }
        return false;
    }

    // ---------- Keystone Reset & Projection Mode & Crop Zoom ----------

    public boolean resetKeystoneAndZoom() {
        boolean ok = false;
        try {
            Object ks = getSubApi("getTVApiScreenKeystone");
            Object resetUser = getEnum("com.cvte.tv.api.aidl.EnumResetLevel", "RESET_LEVEL_USER");
            if (ks != null && resetUser != null) {
                Object r = invoke(ks, "eventScreenKeystoneReset", new Class<?>[]{resetUser.getClass()}, resetUser);
                ok = Boolean.TRUE.equals(r);
            }
        } catch (Throwable t) {
            Log.e(TAG, "resetKeystone failed", t);
        }
        try {
            setScreenZoomPercent(100);
        } catch (Throwable ignored) {
        }
        return ok;
    }

    public String getProjectionModeName() {
        try {
            Object alpd = getSubApi("getTVApiSystemLvdsFrcAlpd");
            if (alpd != null) {
                Object m = invoke(alpd, "eventAlpdScreenMirrorGetMode");
                if (m != null) return m.toString();
            }
        } catch (Throwable ignored) {
        }
        try {
            Object mir = getSubApi("getTVApiScreenMirror");
            if (mir != null) {
                Object m = invoke(mir, "eventScreenMirrorGetMode");
                if (m != null) return m.toString();
            }
        } catch (Throwable ignored) {
        }
        return "MIRROR_NONE";
    }

    public boolean setProjectionModeName(String enumName) {
        Object val = getEnum("com.cvte.tv.api.aidl.EnumMirror", enumName);
        if (val == null) return false;
        try {
            Object alpd = getSubApi("getTVApiSystemLvdsFrcAlpd");
            if (alpd != null) {
                Object r = invoke(alpd, "eventAlpdScreenMirrorSetMode", new Class<?>[]{val.getClass()}, val);
                if (Boolean.TRUE.equals(r)) return true;
            }
        } catch (Throwable t) {
            Log.w(TAG, "eventAlpdScreenMirrorSetMode failed, trying ScreenMirror", t);
        }
        try {
            Object mir = getSubApi("getTVApiScreenMirror");
            if (mir != null) {
                Object r = invoke(mir, "eventScreenMirrorSetMode", new Class<?>[]{val.getClass()}, val);
                return Boolean.TRUE.equals(r);
            }
        } catch (Throwable t) {
            Log.e(TAG, "setProjectionModeName failed", t);
        }
        return false;
    }

    public int getScreenZoomPercent() {
        try {
            Object alpd = getSubApi("getTVApiSystemLvdsFrcAlpd");
            if (alpd != null) {
                Object crop = invoke(alpd, "eventAlpdScreenCropGetValue");
                if (crop != null) {
                    int left = getIntField(crop, "left");
                    // left ranges 0 (100%) .. 50 (50%)
                    int pct = Math.max(50, Math.min(100, 100 - left));
                    return pct;
                }
            }
        } catch (Throwable ignored) {
        }
        return 100;
    }

    public boolean setScreenZoomPercent(int percent) {
        int clamped = Math.max(50, Math.min(100, percent));
        int cropVal = 100 - clamped;
        try {
            Object alpd = getSubApi("getTVApiSystemLvdsFrcAlpd");
            if (alpd != null) {
                Class<?> cropCls = Class.forName("com.cvte.tv.api.aidl.EntityCrop");
                Object crop = cropCls.getDeclaredConstructor().newInstance();
                setIntField(crop, "left", cropVal);
                setIntField(crop, "right", cropVal);
                setIntField(crop, "up", cropVal);
                setIntField(crop, "down", cropVal);
                setIntField(crop, "hOffset", 0);
                setIntField(crop, "vOffset", 0);
                Object r = invoke(alpd, "eventAlpdScreenCropSetValue", new Class<?>[]{cropCls}, crop);
                return Boolean.TRUE.equals(r);
            }
        } catch (Throwable t) {
            Log.e(TAG, "setScreenZoomPercent failed", t);
        }
        return false;
    }

    // ---------- Picture, Backlight, ColorTemp, MEMC ----------

    public int getBacklightDuty() {
        try {
            Object bl = getSubApi("getTVApiSystemBacklight");
            if (bl != null) {
                Object r = invoke(bl, "eventSystemBacklightDimmingPWMGetDuty");
                if (r instanceof Integer) return (Integer) r;
            }
        } catch (Throwable ignored) {
        }
        return -1;
    }

    public boolean setBacklightDuty(int duty) {
        int clamped = Math.max(10, Math.min(100, duty));
        try {
            Object bl = getSubApi("getTVApiSystemBacklight");
            if (bl != null) {
                Object r = invoke(bl, "eventSystemBacklightDimmingPWMSetDuty", new Class<?>[]{int.class}, clamped);
                return Boolean.TRUE.equals(r);
            }
        } catch (Throwable t) {
            Log.e(TAG, "setBacklightDuty failed", t);
        }
        return false;
    }

    public String getEcoModeName() {
        try {
            Object eco = getSubApi("getTVApiPictureEcoMode");
            if (eco != null) {
                Object m = invoke(eco, "eventGetEcoMode");
                if (m != null) return m.toString();
            }
        } catch (Throwable ignored) {
        }
        return "ECO_MODE_OFF";
    }

    public boolean setEcoModeName(String enumName) {
        try {
            Object eco = getSubApi("getTVApiPictureEcoMode");
            Object val = getEnum("com.cvte.tv.api.aidl.EnumPictureEcoMode", enumName);
            if (eco != null && val != null) {
                Object r = invoke(eco, "eventSetEcoMode", new Class<?>[]{val.getClass()}, val);
                return Boolean.TRUE.equals(r);
            }
        } catch (Throwable t) {
            Log.e(TAG, "setEcoModeName failed", t);
        }
        return false;
    }

    public String getPictureModeName() {
        try {
            Object pc = getSubApi("getTVApiPictureControl");
            if (pc != null) {
                Object m = invoke(pc, "eventGetCurrentPictureMode");
                if (m != null) return m.toString();
            }
        } catch (Throwable ignored) {
        }
        return "OPTION_PICTURE_MODE_STANDARD";
    }

    public boolean setPictureModeName(String enumName) {
        try {
            Object pc = getSubApi("getTVApiPictureControl");
            Object val = getEnum("com.cvte.tv.api.aidl.EnumModeOptionId", enumName);
            if (pc != null && val != null) {
                Object r = invoke(pc, "eventSetCurrentPictureMode", new Class<?>[]{val.getClass()}, val);
                return Boolean.TRUE.equals(r);
            }
        } catch (Throwable t) {
            Log.e(TAG, "setPictureModeName failed", t);
        }
        return false;
    }

    public String getColorTempName() {
        try {
            Object ct = getSubApi("getTVApiPictureColorTemp");
            if (ct != null) {
                Object m = invoke(ct, "eventGetCurrentColorTempMode");
                if (m != null) return m.toString();
            }
        } catch (Throwable ignored) {
        }
        return "OPTION_COLORTEMP_MODE_NORMAL";
    }

    public boolean setColorTempName(String enumName) {
        try {
            Object ct = getSubApi("getTVApiPictureColorTemp");
            Object val = getEnum("com.cvte.tv.api.aidl.EnumModeOptionId", enumName);
            if (ct != null && val != null) {
                Object r = invoke(ct, "eventSetCurrentColorTempMode", new Class<?>[]{val.getClass()}, val);
                return Boolean.TRUE.equals(r);
            }
        } catch (Throwable t) {
            Log.e(TAG, "setColorTempName failed", t);
        }
        return false;
    }

    public String getMemcModeName() {
        try {
            Object memc = getSubApi("getTVApiScreenMemc");
            if (memc != null) {
                Object m = invoke(memc, "eventScreenMemcGetMode");
                if (m != null) return m.toString();
            }
        } catch (Throwable ignored) {
        }
        return "MEMC_OFF";
    }

    public boolean setMemcModeName(String enumName) {
        try {
            Object memc = getSubApi("getTVApiScreenMemc");
            Object val = getEnum("com.cvte.tv.api.aidl.EnumMemc", enumName);
            if (memc != null && val != null) {
                Object r = invoke(memc, "eventScreenMemcSetMode", new Class<?>[]{val.getClass()}, val);
                return Boolean.TRUE.equals(r);
            }
        } catch (Throwable t) {
            Log.e(TAG, "setMemcModeName failed", t);
        }
        return false;
    }

    // ---------- Sound & Volume & Bluetooth ----------

    public int getVolumePercent() {
        try {
            AudioManager am = (AudioManager) appContext.getSystemService(Context.AUDIO_SERVICE);
            if (am != null) {
                int max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
                int cur = am.getStreamVolume(AudioManager.STREAM_MUSIC);
                if (max > 0) return Math.round(cur * 100f / max);
            }
        } catch (Throwable ignored) {
        }
        try {
            Object spk = getSubApi("getTVApiSoundSpeakerOut");
            if (spk != null) {
                Object r = invoke(spk, "eventSoundSpeakerOutGetVolume");
                if (r instanceof Integer) return (Integer) r;
            }
        } catch (Throwable ignored) {
        }
        return 50;
    }

    public void setVolumePercent(int percent) {
        int clamped = Math.max(0, Math.min(100, percent));
        try {
            AudioManager am = (AudioManager) appContext.getSystemService(Context.AUDIO_SERVICE);
            if (am != null) {
                int max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
                int target = Math.round(clamped * max / 100f);
                am.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0);
                return;
            }
        } catch (Throwable ignored) {
        }
        try {
            Object spk = getSubApi("getTVApiSoundSpeakerOut");
            if (spk != null) {
                invoke(spk, "eventSoundSpeakerOutSetVolume", new Class<?>[]{int.class}, clamped);
            }
        } catch (Throwable ignored) {
        }
    }

    public boolean isMuted() {
        try {
            AudioManager am = (AudioManager) appContext.getSystemService(Context.AUDIO_SERVICE);
            if (am != null) return am.isStreamMute(AudioManager.STREAM_MUSIC);
        } catch (Throwable ignored) {
        }
        return false;
    }

    public void setMuted(boolean muted) {
        try {
            AudioManager am = (AudioManager) appContext.getSystemService(Context.AUDIO_SERVICE);
            if (am != null) {
                am.adjustStreamVolume(
                        AudioManager.STREAM_MUSIC,
                        muted ? AudioManager.ADJUST_MUTE : AudioManager.ADJUST_UNMUTE,
                        0
                );
            }
        } catch (Throwable ignored) {
        }
    }

    public String getSoundModeName() {
        try {
            Object eq = getSubApi("getTVApiSoundEq");
            if (eq != null) {
                Object m = invoke(eq, "eventGetCurrentSoundMode");
                if (m != null) return m.toString();
            }
        } catch (Throwable ignored) {
        }
        return "OPTION_SOUND_MODE_STANDARD";
    }

    public boolean setSoundModeName(String enumName) {
        try {
            Object eq = getSubApi("getTVApiSoundEq");
            Object val = getEnum("com.cvte.tv.api.aidl.EnumModeOptionId", enumName);
            if (eq != null && val != null) {
                Object r = invoke(eq, "eventSetCurrentSoundMode", new Class<?>[]{val.getClass()}, val);
                return Boolean.TRUE.equals(r);
            }
        } catch (Throwable t) {
            Log.e(TAG, "setSoundModeName failed", t);
        }
        return false;
    }

    public String getSoundOutModeName() {
        try {
            Object out = getSubApi("getTVApiSoundOut");
            if (out != null) {
                Object m = invoke(out, "eventGetSoundOutMode");
                if (m != null) return m.toString();
            }
        } catch (Throwable ignored) {
        }
        return "OPTION_SOUND_OUT_SPEAKER";
    }

    public boolean setSoundOutModeName(String enumName) {
        try {
            Object out = getSubApi("getTVApiSoundOut");
            Object val = getEnum("com.cvte.tv.api.aidl.EnumSoundOutMode", enumName);
            if (out != null && val != null) {
                Object r = invoke(out, "eventSetSoundOutMode", new Class<?>[]{val.getClass()}, val);
                return Boolean.TRUE.equals(r);
            }
        } catch (Throwable t) {
            Log.e(TAG, "setSoundOutModeName failed", t);
        }
        return false;
    }

    public boolean isBluetoothEnabled() {
        try {
            int on = android.provider.Settings.Global.getInt(appContext.getContentResolver(), "bluetooth_on", -1);
            if (on != -1) return on == 1;
        } catch (Throwable ignored) {
        }
        try {
            Object bt = getSubApi("getTVApiBluetooth");
            if (bt != null) {
                Object r = invoke(bt, "eventBluetoothIsEnabled");
                return Boolean.TRUE.equals(r);
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    public boolean setBluetoothEnabled(boolean enable) {
        try {
            Object bt = getSubApi("getTVApiBluetooth");
            if (bt != null) {
                Object r = invoke(bt, "eventBluetoothSetEnable", new Class<?>[]{boolean.class}, enable);
                return Boolean.TRUE.equals(r);
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    public boolean scanBluetoothDevices() {
        try {
            Object bt = getSubApi("getTVApiBluetooth");
            if (bt != null) {
                Object r = invoke(bt, "eventBluetoothScanDevices");
                return Boolean.TRUE.equals(r);
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    public List<BtDeviceItem> getBluetoothDevices(boolean paired) {
        List<BtDeviceItem> out = new ArrayList<>();
        try {
            Object bt = getSubApi("getTVApiBluetooth");
            if (bt != null) {
                Object listObj = invoke(bt, paired ? "eventBluetoothGetStoredDevicesList" : "eventBluetoothGetNewDevicesList");
                if (listObj instanceof List) {
                    for (Object item : (List<?>) listObj) {
                        if (item == null) continue;
                        int id = getIntField(item, "id");
                        String name = getStringField(item, "devName");
                        Object st = getObjField(item, "deviceStatus");
                        String stName = st != null ? st.toString() : "UNKNOWN";
                        if (name == null || name.trim().isEmpty()) name = "蓝牙设备 #" + id;
                        out.add(new BtDeviceItem(id, name, stName, paired));
                    }
                }
            }
        } catch (Throwable t) {
            Log.w(TAG, "getBluetoothDevices failed", t);
        }
        return out;
    }

    public boolean toggleBluetoothDevice(BtDeviceItem dev) {
        try {
            Object bt = getSubApi("getTVApiBluetooth");
            if (bt == null) return false;
            if (!dev.paired || dev.status.contains("UNMATCHED")) {
                return Boolean.TRUE.equals(invoke(bt, "eventBluetoothMatchToDevice", new Class<?>[]{int.class}, dev.id));
            }
            if (dev.status.contains("CONNECTED")) {
                return Boolean.TRUE.equals(invoke(bt, "eventBluetoothDisconnectToDevice", new Class<?>[]{int.class}, dev.id));
            }
            return Boolean.TRUE.equals(invoke(bt, "eventBluetoothConnectToDevice", new Class<?>[]{int.class}, dev.id));
        } catch (Throwable t) {
            Log.e(TAG, "toggleBluetoothDevice failed", t);
            return false;
        }
    }

    // ---------- Input Source, CEC, Sleep Timer, System Info ----------

    public List<InputSourceItem> getInputSources() {
        List<InputSourceItem> list = new ArrayList<>();
        try {
            Object src = getSubApi("getTVApiSystemInputSource");
            if (src != null) {
                Object raw = invoke(src, "eventSystemInputSourceGetList");
                if (raw instanceof List) {
                    for (Object item : (List<?>) raw) {
                        if (item == null) continue;
                        int id = getIntField(item, "id");
                        String name = getStringField(item, "name");
                        Object cat = getObjField(item, "category");
                        String catStr = cat != null ? cat.toString() : "";
                        if (name == null || name.isEmpty()) name = catStr;
                        list.add(new InputSourceItem(id, name, catStr));
                    }
                }
            }
        } catch (Throwable t) {
            Log.w(TAG, "getInputSources failed", t);
        }
        return list;
    }

    public int getCurrentInputSourceId() {
        try {
            Object src = getSubApi("getTVApiSystemInputSource");
            if (src != null) {
                Object cur = invoke(src, "eventSystemInputSourceGetInputSource");
                if (cur != null) return getIntField(cur, "id");
            }
        } catch (Throwable ignored) {
        }
        return -1;
    }

    public boolean setInputSource(int id) {
        try {
            Object src = getSubApi("getTVApiSystemInputSource");
            if (src != null) {
                return Boolean.TRUE.equals(invoke(src, "eventSystemInputSourceSetInputSource", new Class<?>[]{int.class}, id));
            }
        } catch (Throwable t) {
            Log.e(TAG, "setInputSource failed", t);
        }
        return false;
    }

    public boolean isCecEnabled() {
        try {
            Object cec = getSubApi("getTVApiSystemCec");
            if (cec != null) {
                return Boolean.TRUE.equals(invoke(cec, "eventSystemCecIsEnabled"));
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    public boolean setCecEnabled(boolean enable) {
        try {
            Object cec = getSubApi("getTVApiSystemCec");
            if (cec != null) {
                return Boolean.TRUE.equals(invoke(cec, "eventSystemCecSetEnable", new Class<?>[]{boolean.class}, enable));
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    public int getSleepMinutes() {
        try {
            Object sl = getSubApi("getTVApiSystemSleepTime");
            if (sl != null) {
                Object r = invoke(sl, "eventSystemSleepTimeGetSleepTime");
                if (r instanceof Integer) return (Integer) r;
            }
        } catch (Throwable ignored) {
        }
        return 0;
    }

    public boolean setSleepMinutes(int minutes) {
        try {
            Object sl = getSubApi("getTVApiSystemSleepTime");
            if (sl != null) {
                return Boolean.TRUE.equals(invoke(sl, "eventSystemSleepTimeSetSleepTime", new Class<?>[]{int.class}, minutes));
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    public String getBoardAndLightInfo() {
        String board = getSysProp("ro.cvte.boardname", "OD.P.DBCF7.MT9660");
        String model = getSysProp("ro.product.model", "HQH3UP");
        String fw = "";
        int lightHours = -1;
        try {
            Object info = getSubApi("getTVApiSystemInformation");
            if (info != null) {
                Object v = invoke(info, "eventSystemInformationGetRealFirmwareVersion");
                if (v instanceof String) fw = (String) v;
            }
        } catch (Throwable ignored) {
        }
        try {
            Object alpd = getSubApi("getTVApiSystemLvdsFrcAlpd");
            if (alpd != null) {
                Object h = invoke(alpd, "eventGetLighterWorkingTime");
                if (h instanceof Integer) lightHours = (Integer) h;
            }
        } catch (Throwable ignored) {
        }
        StringBuilder sb = new StringBuilder();
        sb.append("型号：").append(model).append("  |  板卡：").append(board);
        if (!fw.isEmpty()) sb.append("\n固件：").append(fw);
        if (lightHours >= 0) sb.append("\n光源时长：").append(lightHours).append(" 小时");
        return sb.toString();
    }

    // ---------- Reflection Helpers ----------

    private Object getSubApi(String getterName) throws Exception {
        Object mgr = tvApiManager;
        if (mgr == null) return null;
        return invoke(mgr, getterName);
    }

    private Object invoke(Object target, String method, Class<?>[] types, Object... args) throws Exception {
        Method m = target.getClass().getMethod(method, types);
        return m.invoke(target, args);
    }

    private Object invoke(Object target, String method) throws Exception {
        Method m = target.getClass().getMethod(method);
        return m.invoke(target);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private Object getEnum(String className, String enumName) {
        try {
            Class<? extends Enum> cls = (Class<? extends Enum>) Class.forName(className);
            return Enum.valueOf(cls, enumName);
        } catch (Throwable t) {
            Log.w(TAG, "getEnum failed: " + className + "." + enumName, t);
            return null;
        }
    }

    private int getIntField(Object obj, String name) {
        try {
            Field f = obj.getClass().getField(name);
            return f.getInt(obj);
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private void setIntField(Object obj, String name, int val) throws Exception {
        Field f = obj.getClass().getField(name);
        f.setInt(obj, val);
    }

    private String getStringField(Object obj, String name) {
        try {
            Field f = obj.getClass().getField(name);
            Object v = f.get(obj);
            return v instanceof String ? (String) v : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private Object getObjField(Object obj, String name) {
        try {
            Field f = obj.getClass().getField(name);
            return f.get(obj);
        } catch (Throwable ignored) {
            return null;
        }
    }
}

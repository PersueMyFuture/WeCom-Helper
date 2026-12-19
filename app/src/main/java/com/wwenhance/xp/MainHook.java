package com.wwenhance.xp;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.text.InputType;

import java.io.File;
import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public class MainHook implements IXposedHookLoadPackage {
    private static final String TAG = "WwEnhance";
    private static final String PKG_ENTERPRISE = "com.tencent.weworkenterprise";
    private static final String PKG_HYDROGEN = "com.hayden.hap.weworklocal";
    private static volatile String PKG = PKG_ENTERPRISE;
    private static final String PREFS = "wwenhance_prefs";
    private static volatile String DEBUG_FILE = "/data/user/0/" + PKG + "/files/wwenhance_debug.log";
    private static volatile String CACHE_FILE = "/data/user/0/" + PKG + "/files/wwenhance_cache.bin";
    private static final int CACHE_MAGIC = 0x57454331;
    private static final int CACHE_MAX_BYTES = 32 * 1024 * 1024;
    private static final ExecutorService CACHE_IO = Executors.newSingleThreadExecutor();
    private static volatile boolean cacheSavePending;
    private static final String KEY_ANTI = "anti_revoke";
    private static final String KEY_WM = "hide_watermark";
    private static final String KEY_ALIVE = "keep_alive";
    private static final String KEY_BLOCK_READ = "block_read_receipt";
    private static final String KEY_PC_LOGIN = "pc_auto_login";
    private static final String KEY_LOCAL_DELETE = "local_only_delete";
    private static final String KEY_HIDDEN_MSGS = "hidden_msg_ids";
    private static final String KEY_RESTORE_DELETED = "restore_deleted_on_restart";
    private static final String KEY_AUTO_DOWNLOAD = "auto_download_chat_files";
    private static final String KEY_WIFI_ONLY = "auto_download_wifi_only";
    private static final String KEY_MAX_MB = "auto_download_max_mb";
    private static final String KEY_CLOUD_CONFIG = "disable_cloud_config";
    private static final String KEY_VERSION_SPOOF = "spoof_version";
    private static final String KEY_CLIENT_TYPE = "spoof_client_type";
    private static final String SPOOF_VERSION = "9.9.9.999999";
    private static final String ROW_TAG = "wwenhance_row";

    private static volatile boolean antiRevoke = true;
    private static volatile boolean hideWatermark = true;
    private static volatile boolean keepAlive = true;
    private static volatile boolean blockReadReceipt = true;
    private static volatile boolean pcAutoLogin = true;
    private static volatile boolean localOnlyDelete = true;
    private static volatile boolean restoreDeletedOnRestart = false;
    private static volatile boolean autoDownload = false;
    private static volatile boolean wifiOnly = true;
    private static volatile int maxFileMb = 50;
    private static volatile boolean disableCloudConfig = true;
    private static volatile boolean spoofVersion = true;
    private static volatile boolean spoofClientType = true;
    private static boolean loggedReadBlock;
    private static boolean loggedPcLogin;
    private static boolean loggedCloudBlock;

    private static SharedPreferences prefs;
    private static ClassLoader appClassLoader;
    private static WeakReference<Activity> topActivity;
    private static final List<WeakReference<Activity>> ACTIVITIES = new ArrayList<>();
    private static final List<WeakReference<Object>> WATER_WINDOWS = new ArrayList<>();
    private static Handler mainHandler;
    private static Object pushInstance;
    private static boolean keepAliveStarted;
    private static boolean keepAliveLogged;
    private static boolean keepAliveOkLogged;
    private static boolean keepAliveResolveLogged;

    private static final String[] WM_VIEWS = {
            "com.tencent.wework.common.views.HiddenWaterMaskView",
            "com.tencent.wework.common.views.WaterMaskImageView",
            "com.tencent.wework.common.views.WaterMaskFrameLayout",
            "com.tencent.wework.common.views.WaterMaskLinearLayout",
            "com.tencent.wework.common.views.WaterMaskRelativeLayout",
            "com.tencent.wework.common.views.WaterMaskPhotoImageView",
            "com.tencent.wemeet.module.screenshare.view.WeworkChatWaterMarkView"
    };

    private static final String[] MESSAGE_CLASSES = {
            "com.tencent.wework.foundation.model.Message",
            "com.tencent.weworklocal.foundation.model.Message"
    };

    private static final String[] PUSH_CLASSES = {
            "com.tencent.wework.foundation.logic.PushService",
            "com.tencent.weworklocal.foundation.logic.PushService"
    };

    private static final String[] STOP_METHODS = {"stop", "Stop", "nativeStop"};
    private static final String[] START_METHODS = {"start", "Start"};

    private static final Map<View, Integer> WM_VISIBILITY =
            Collections.synchronizedMap(new WeakHashMap<View, Integer>());

    private static final Map<String, MsgCache> CACHE =
            new LinkedHashMap<String, MsgCache>(256, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, MsgCache> e) {
                    return size() > 5000;
                }
            };
    private static final Set<Long> HIDDEN_IDS =
            Collections.synchronizedSet(new HashSet<Long>());
    private static final List<WeakReference<Object>> DELETE_ADAPTERS =
            Collections.synchronizedList(new ArrayList<WeakReference<Object>>());

    @Override
    public void handleLoadPackage(final XC_LoadPackage.LoadPackageParam lpparam) {
        if (!isTargetPackage(lpparam.packageName)) return;
        PKG = lpparam.packageName;
        DEBUG_FILE = "/data/user/0/" + PKG + "/files/wwenhance_debug.log";
        CACHE_FILE = "/data/user/0/" + PKG + "/files/wwenhance_cache.bin";
        appClassLoader = lpparam.classLoader;
        log("module loaded");
        loadCache();
        try {
            XposedHelpers.findAndHookMethod(Application.class, "attach", Context.class,
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            try {
                                initPrefs((Context) param.args[0]);
                                startKeepAliveIfNeeded();
                            } catch (Throwable t) {
                                log("attach err " + t);
                            }
                        }
                    });
        } catch (Throwable t) {
            log("attach hook err " + t);
        }
        hookActivityResume();
        hookWatermark();
        hookSuperWatermark();
        hookCdsWatermark();
        hookAntiRevoke();
        hookRevokedUi();
        hookKeepAlive();
        hookSettings();
        hookReadReceipt();
        hookPcAutoLogin();
        hookCloudConfig();
        hookVersionSpoof();
        hookClientType();
        hookLocalOnlyDelete();
        startKeepAliveIfNeeded();
    }

    private static boolean isTargetPackage(String packageName) {
        return PKG_ENTERPRISE.equals(packageName) || PKG_HYDROGEN.equals(packageName);
    }

    private static void initPrefs(Context context) {
        if (prefs != null) return;
        prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        antiRevoke = prefs.getBoolean(KEY_ANTI, true);
        hideWatermark = prefs.getBoolean(KEY_WM, true);
        keepAlive = prefs.getBoolean(KEY_ALIVE, true);
        blockReadReceipt = prefs.getBoolean(KEY_BLOCK_READ, true);
        pcAutoLogin = prefs.getBoolean(KEY_PC_LOGIN, true);
        localOnlyDelete = prefs.getBoolean(KEY_LOCAL_DELETE, true);
        restoreDeletedOnRestart = prefs.getBoolean(KEY_RESTORE_DELETED, false);
        try {
            HIDDEN_IDS.clear();
            if (restoreDeletedOnRestart) {
                prefs.edit().remove(KEY_HIDDEN_MSGS).apply();
                log("restore hidden msgs on restart");
            } else {
                Set<String> saved = prefs.getStringSet(KEY_HIDDEN_MSGS, Collections.emptySet());
                if (saved != null) {
                    for (String s : saved) {
                        try {
                            HIDDEN_IDS.add(Long.parseLong(s));
                        } catch (NumberFormatException ignored) {
                        }
                    }
                }
            }
        } catch (Throwable t) {
            log("load hidden ids err " + t);
        }
        autoDownload = prefs.getBoolean(KEY_AUTO_DOWNLOAD, false);
        wifiOnly = prefs.getBoolean(KEY_WIFI_ONLY, true);
        maxFileMb = prefs.getInt(KEY_MAX_MB, 50);
        disableCloudConfig = prefs.getBoolean(KEY_CLOUD_CONFIG, true);
        spoofVersion = prefs.getBoolean(KEY_VERSION_SPOOF, true);
        spoofClientType = prefs.getBoolean(KEY_CLIENT_TYPE, true);
        log("prefs anti=" + antiRevoke + " wm=" + hideWatermark + " alive=" + keepAlive
                + " read=" + blockReadReceipt + " pc=" + pcAutoLogin + " dl=" + autoDownload
                + " ctype=" + spoofClientType + " restoreDel=" + restoreDeletedOnRestart);
    }

    private static void hookActivityResume() {
        try {
            XposedBridge.hookAllMethods(Activity.class, "onResume", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    Activity activity = (Activity) param.thisObject;
                    topActivity = new WeakReference<>(activity);
                    trackActivity(activity);
                    if (hideWatermark) {
                        try {
                            XposedHelpers.callMethod(activity, "clearWaterMaskWindow");
                        } catch (Throwable ignored) {
                        }
                    }
                    try {
                        applyWatermarkVisibility(activity.getWindow().getDecorView(), hideWatermark);
                    } catch (Throwable ignored) {
                    }
                    if (mainHandler != null) {
                        mainHandler.postDelayed(() -> {
                            try {
                                applyWatermarkVisibility(activity.getWindow().getDecorView(), hideWatermark);
                            } catch (Throwable ignored) {
                            }
                        }, 300);
                        mainHandler.postDelayed(() -> {
                            try {
                                applyWatermarkVisibility(activity.getWindow().getDecorView(), hideWatermark);
                            } catch (Throwable ignored) {
                            }
                        }, 1200);
                    }
                }
            });
        } catch (Throwable t) {
            log("activity hook err " + t);
        }
    }

    private static void hookWatermark() {
        for (String name : WM_VIEWS) {
            final Class<?> clazz = XposedHelpers.findClassIfExists(name, appClassLoader);
            if (clazz == null) continue;
            for (String method : new String[]{"onDraw", "draw", "dispatchDraw"}) {
                try {
                    XposedBridge.hookAllMethods(clazz, method, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            if (hideWatermark) param.setResult(null);
                        }
                    });
                } catch (Throwable ignored) {
                }
            }
            log("wm hooked " + name);
        }
    }

    private static void trackActivity(Activity activity) {
        synchronized (ACTIVITIES) {
            for (WeakReference<Activity> ref : ACTIVITIES) {
                if (ref.get() == activity) return;
            }
            ACTIVITIES.add(new WeakReference<>(activity));
        }
    }

    private static void applyWatermarkVisibility(View root, boolean hide) {
        if (root == null) return;
        String name = root.getClass().getName();
        if (name.contains(".WaterMask") || name.contains("HiddenWaterMask")
                || name.contains(".WaterMark")) {
            if (hide) {
                if (!WM_VISIBILITY.containsKey(root)) WM_VISIBILITY.put(root, root.getVisibility());
                if (root.getVisibility() != View.GONE) root.setVisibility(View.GONE);
            } else {
                Integer old = WM_VISIBILITY.remove(root);
                if (old != null && root.getVisibility() == View.GONE) root.setVisibility(old);
            }
        }
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                applyWatermarkVisibility(group.getChildAt(i), hide);
            }
        }
    }

    private static void hookSuperWatermark() {
        Class<?> sa = XposedHelpers.findClassIfExists(
                "com.tencent.wework.common.controller.SuperActivity", appClassLoader);
        if (sa != null) {
            for (String method : new String[]{"showWaterMaskWindow", "updateWaterMaskWindow",
                    "updateWaterMask", "updateWaterMaskMargin"}) {
                try {
                    XposedBridge.hookAllMethods(sa, method, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            if (hideWatermark) {
                                try {
                                    XposedHelpers.callMethod(param.thisObject, "clearWaterMaskWindow");
                                } catch (Throwable ignored) {
                                }
                                param.setResult(null);
                            }
                        }
                    });
                } catch (Throwable ignored) {
                }
            }
            try {
                XposedBridge.hookAllMethods(sa, "shouldShowWaterMask", new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (hideWatermark) param.setResult(false);
                    }
                });
            } catch (Throwable ignored) {
            }
            log("super watermark hooked");
        }
        for (String name : new String[]{
                "com.tencent.wework.common.views.SuperRecyclerView",
                "com.tencent.wework.common.views.SuperListView"}) {
            Class<?> clazz = XposedHelpers.findClassIfExists(name, appClassLoader);
            if (clazz == null) continue;
            try {
                XposedBridge.hookAllMethods(clazz, "setWaterMask", new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (hideWatermark) param.setResult(null);
                    }
                });
            } catch (Throwable ignored) {
            }
            try {
                XposedBridge.hookAllMethods(clazz, "setWatermarkConfig", new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (hideWatermark) param.setResult(null);
                    }
                });
            } catch (Throwable ignored) {
            }
            log("list watermark hooked " + name);
        }
        String[][] drawHooks = {
                {"com.tencent.wework.common.views.SuperRecyclerView", "R"},
                {"com.tencent.wework.common.views.SuperListView", "w"}
        };
        for (String[] entry : drawHooks) {
            try {
                Class<?> clazz = XposedHelpers.findClassIfExists(entry[0], appClassLoader);
                if (clazz == null) continue;
                XposedBridge.hookAllMethods(clazz, entry[1], new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (hideWatermark && param.args.length > 0
                                && param.args[0] instanceof Canvas) {
                            param.setResult(null);
                        }
                    }
                });
                log("list watermark draw hooked " + entry[0] + "." + entry[1]);
            } catch (Throwable ignored) {
            }
        }
    }

    private static void hookCdsWatermark() {
        Class<?> cds = null;
        try {
            Class<?> sa = XposedHelpers.findClassIfExists(
                    "com.tencent.wework.common.controller.SuperActivity", appClassLoader);
            if (sa != null) {
                for (java.lang.reflect.Field f : sa.getDeclaredFields()) {
                    if ("cds".equals(f.getType().getSimpleName())) {
                        cds = f.getType();
                        break;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        if (cds == null) cds = XposedHelpers.findClassIfExists("cds", appClassLoader);
        if (cds == null) {
            log("cds class not found");
            return;
        }
        try {
            XposedBridge.hookAllConstructors(cds, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    synchronized (WATER_WINDOWS) {
                        WATER_WINDOWS.add(new WeakReference<>(param.thisObject));
                    }
                }
            });
        } catch (Throwable t) {
            log("cds ctor hook err " + t);
        }
        for (String method : new String[]{"c", "e", "f"}) {
            try {
                XposedBridge.hookAllMethods(cds, method, new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (hideWatermark) param.setResult(null);
                    }
                });
            } catch (Throwable t) {
                log("cds hook " + method + " err " + t);
            }
        }
        log("cds watermark hooked");
    }

    private static void removeWaterWindows() {
        int removed = 0;
        synchronized (WATER_WINDOWS) {
            for (WeakReference<Object> ref : WATER_WINDOWS) {
                Object window = ref.get();
                if (window == null) continue;
                try {
                    XposedHelpers.callMethod(window, "a");
                    removed++;
                } catch (Throwable ignored) {
                }
            }
            WATER_WINDOWS.clear();
        }
        Log.i(TAG, "removed cds windows " + removed);
    }

    private static void hookAntiRevoke() {
        for (String name : MESSAGE_CLASSES) {
            final Class<?> clazz = XposedHelpers.findClassIfExists(name, appClassLoader);
            if (clazz == null) continue;
            for (String method : new String[]{"getInfo", "requestInfo", "setInfo", "replaceInfo"}) {
                try {
                    XposedBridge.hookAllMethods(clazz, method, new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            if (!antiRevoke) return;
                            try {
                                Object info = null;
                                if (param.getResult() != null && param.getResult().getClass().getName().contains("WwMessage$Message")) {
                                    info = param.getResult();
                                } else if (param.args != null && param.args.length > 0 && param.args[0] != null
                                        && param.args[0].getClass().getName().contains("WwMessage$Message")) {
                                    info = param.args[0];
                                }
                                if (info != null) handleMessage(info);
                            } catch (Throwable t) {
                                // ignore per-message errors
                            }
                        }
                    });
                } catch (Throwable ignored) {
                }
            }
            log("msg hooked " + name);
        }
    }

    private static void handleMessage(Object info) {
        boolean revoked;
        try {
            revoked = XposedHelpers.getBooleanField(info, "dbMsgRevoked");
        } catch (Throwable t) {
            return;
        }
        long id = getLong(info, "id");
        long remoteId = getLong(info, "remoteId");
        long convId = getLong(info, "conversationId");
        long seq = getLong(info, "seq");
        String[] keys = keys(id, remoteId, convId, seq);
        if (!revoked && find(keys) != null) return;
        if (!revoked && id == 0 && remoteId == 0 && seq == 0) return;

        if (revoked) {
            MsgCache c = find(keys);
            if (c == null) {
                return;
            }
            try {
                XposedHelpers.setObjectField(info, "content", c.content);
                XposedHelpers.setIntField(info, "contentType", c.contentType);
                XposedHelpers.setIntField(info, "flag", c.flag);
                XposedHelpers.setObjectField(info, "extraContent", cloneObject(c.extraContent));
                XposedHelpers.setObjectField(info, "extras", cloneObject(c.extras));
                XposedHelpers.setObjectField(info, "appinfo", c.appinfo);
                XposedHelpers.setObjectField(info, "url", c.url);
                XposedHelpers.setBooleanField(info, "dbMsgRevoked", false);
                log("restored msg " + remoteId + "/" + id);
            } catch (Throwable t) {
                log("restore err " + t);
            }
            return;
        }

        try {
            MsgCache c = new MsgCache();
            c.content = (byte[]) XposedHelpers.getObjectField(info, "content");
            c.contentType = getInt(info, "contentType");
            c.flag = getInt(info, "flag");
            c.extraContent = cloneObject(XposedHelpers.getObjectField(info, "extraContent"));
            c.extras = cloneObject(XposedHelpers.getObjectField(info, "extras"));
            c.appinfo = (byte[]) XposedHelpers.getObjectField(info, "appinfo");
            c.url = (String) XposedHelpers.getObjectField(info, "url");
            c.id = id;
            c.remoteId = remoteId;
            c.convId = convId;
            c.seq = seq;
            if (c.content == null && c.contentType == 0) return;
            boolean isNew = find(keys) == null;
            for (String k : keys) CACHE.put(k, c);
            if (isNew) {
                scheduleSaveCache();
                log("cached msg " + remoteId + "/" + id + " type=" + c.contentType + " size=" + CACHE.size());
            }
        } catch (Throwable t) {
            log("cache err " + t);
        }
    }

    private static void hookRevokedUi() {
        try {
            final Class<?> clazz = XposedHelpers.findClassIfExists(
                    "com.tencent.wework.msg.model.RevokableMessageItem", appClassLoader);
            if (clazz == null) {
                log("revoked ui class missing");
                return;
            }
            XposedBridge.hookAllMethods(clazz, "markRevoked", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (!antiRevoke) return;
                    param.setResult(null);
                }
            });
            XC_MethodHook checkHook = new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (!antiRevoke || param.args == null || param.args.length != 1) return;
                    Object arg = param.args[0];
                    if (arg instanceof Integer) return;
                    if (belongsToCachedMessage(arg)) {
                        param.setResult(false);
                        log("forced isRevoked=false");
                    }
                }
            };
            XposedBridge.hookAllMethods(clazz, "isRevoked", checkHook);
            XposedBridge.hookAllMethods(clazz, "isRevokedByAck", checkHook);
            log("revoked ui hooks installed");
        } catch (Throwable t) {
            log("revoked ui hook err " + t);
        }
    }

    private static boolean belongsToCachedMessage(Object arg) {
        if (arg == null) return false;
        try {
            String cn = arg.getClass().getName();
            if (cn.contains("WwMessage$Message")) {
                return find(keys(getLong(arg, "id"), getLong(arg, "remoteId"),
                        getLong(arg, "conversationId"), getLong(arg, "seq"))) != null;
            }
            Object info = XposedHelpers.callMethod(arg, "getInfo");
            if (info != null && info != arg && info.getClass().getName().contains("WwMessage$Message")) {
                return find(keys(getLong(info, "id"), getLong(info, "remoteId"),
                        getLong(info, "conversationId"), getLong(info, "seq"))) != null;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static String[] keys(long id, long remoteId, long convId, long seq) {
        return new String[]{
                "r:" + remoteId,
                "i:" + id,
                "s:" + convId + ":" + seq
        };
    }

    private static MsgCache find(String[] keys) {
        for (String k : keys) {
            MsgCache c = CACHE.get(k);
            if (c != null) return c;
        }
        return null;
    }

    private static long getLong(Object info, String field) {
        try {
            return XposedHelpers.getLongField(info, field);
        } catch (Throwable t) {
            return 0;
        }
    }

    private static int getInt(Object info, String field) {
        try {
            return XposedHelpers.getIntField(info, field);
        } catch (Throwable t) {
            return 0;
        }
    }

    private static String previewBytes(byte[] raw) {
        if (raw == null || raw.length == 0) return "";
        StringBuilder sb = new StringBuilder();
        int n = Math.min(raw.length, 80);
        for (int i = 0; i < n; i++) {
            int b = raw[i] & 0xff;
            if (b >= 32 && b < 127) sb.append((char) b);
            else sb.append(String.format("\\x%02x", b));
        }
        return sb.toString();
    }

    private static Object cloneObject(Object o) {
        if (o == null) return null;
        try {
            return XposedHelpers.callMethod(o, "clone");
        } catch (Throwable t) {
            return o;
        }
    }

    private static void hookKeepAlive() {
        for (String name : PUSH_CLASSES) {
            final Class<?> clazz = XposedHelpers.findClassIfExists(name, appClassLoader);
            if (clazz == null) continue;
            try {
                XposedBridge.hookAllConstructors(clazz, new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (param.thisObject != null
                                && hasKeepAliveMethod(param.thisObject.getClass())) {
                            pushInstance = param.thisObject;
                            log("push ctor instance " + name);
                        }
                    }
                });
                log("push ctor hooked " + name);
            } catch (Throwable ignored) {
            }
            for (String method : STOP_METHODS) {
                try {
                    XposedBridge.hookAllMethods(clazz, method, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            if (keepAlive) param.setResult(null);
                        }
                    });
                } catch (Throwable ignored) {
                }
            }
            for (String method : START_METHODS) {
                try {
                    XposedBridge.hookAllMethods(clazz, method, new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            if (param.thisObject != null
                                    && hasKeepAliveMethod(param.thisObject.getClass())) {
                                pushInstance = param.thisObject;
                            }
                        }
                    });
                } catch (Throwable ignored) {
                }
            }
            log("push hooked " + name);
        }
    }

    private static boolean hasKeepAliveMethod(Class<?> clazz) {
        try {
            clazz.getMethod("DoKeepAliveNow");
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void resolvePushInstance() {
        if (pushInstance != null && hasKeepAliveMethod(pushInstance.getClass())) return;
        pushInstance = null;
        try {
            Class<?> appCls = XposedHelpers.findClassIfExists(
                    "com.tencent.wework.foundation.logic.Application", appClassLoader);
            if (appCls == null) return;
            Field shared = XposedHelpers.findField(appCls, "sharedInstance");
            shared.setAccessible(true);
            Object app = shared.get(null);
            if (app == null) return;
            Object pm = XposedHelpers.callMethod(app, "GetProfileManager");
            if (pm == null) return;
            Object profile = XposedHelpers.callMethod(pm, "GetCurrentProfile");
            if (profile == null) return;
            Object sm = XposedHelpers.callMethod(profile, "getServiceManager");
            if (sm == null) return;
            Object ps = XposedHelpers.callMethod(sm, "GetPushService");
            if (ps != null && hasKeepAliveMethod(ps.getClass())) {
                pushInstance = ps;
                log("push instance resolved");
            }
        } catch (Throwable t) {
            if (!keepAliveResolveLogged) {
                keepAliveResolveLogged = true;
                log("keepalive resolve err " + t);
            }
        }
    }

    private static void startKeepAliveIfNeeded() {
        if (mainHandler == null) mainHandler = new Handler(Looper.getMainLooper());
        if (keepAlive && !keepAliveStarted) {
            keepAliveStarted = true;
            mainHandler.postDelayed(KEEP_ALIVE, 15000);
        } else if (!keepAlive && keepAliveStarted) {
            keepAliveStarted = false;
            mainHandler.removeCallbacks(KEEP_ALIVE);
        }
    }

    private static final Runnable KEEP_ALIVE = new Runnable() {
        @Override
        public void run() {
            if (!keepAlive) {
                keepAliveStarted = false;
                return;
            }
            try {
                resolvePushInstance();
                if (pushInstance != null) {
                    try {
                        XposedHelpers.callMethod(pushInstance, "DoKeepAliveNow");
                        if (!keepAliveOkLogged) {
                            keepAliveOkLogged = true;
                            log("keepalive ok");
                        }
                    } catch (Throwable t) {
                        if (!keepAliveLogged) {
                            keepAliveLogged = true;
                            log("keepalive call err " + t);
                        }
                    }
                }
            } catch (Throwable ignored) {
            }
            if (mainHandler != null && keepAlive) mainHandler.postDelayed(this, 30000);
            else keepAliveStarted = false;
        }
    };

    private static void hookReadReceipt() {
        for (String name : new String[]{
                "com.tencent.weworklocal.foundation.logic.ConversationService",
                "com.tencent.wework.foundation.logic.ConversationService"}) {
            try {
                Class<?> clazz = XposedHelpers.findClassIfExists(name, appClassLoader);
                if (clazz == null) continue;
                XposedBridge.hookAllMethods(clazz, "MarkReaded", new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (!blockReadReceipt) return;
                        param.setResult(null);
                        if (!loggedReadBlock) {
                            loggedReadBlock = true;
                            log("read receipt blocked");
                        }
                    }
                });
                log("read receipt hooked " + name);
            } catch (Throwable t) {
                log("read receipt hook err " + t);
            }
        }
    }

    private static void hookPcAutoLogin() {
        try {
            Class<?> clazz = XposedHelpers.findClassIfExists(
                    "com.tencent.wework.login.controller.LoginPcActivity", appClassLoader);
            if (clazz == null) return;
            XposedBridge.hookAllMethods(clazz, "initView", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!pcAutoLogin) return;
                    final Activity activity = (Activity) param.thisObject;
                    try {
                        Object code = XposedHelpers.getObjectField(activity, "mCode");
                        int loginType = XposedHelpers.getIntField(activity, "mLoginType");
                        int loginState = XposedHelpers.getIntField(activity, "mLoginState");
                        if (code == null || code.toString().isEmpty()
                                || loginType != 2 || loginState != -1) return;
                        Handler handler = mainHandler;
                        if (handler == null) handler = new Handler(Looper.getMainLooper());
                        handler.postDelayed(() -> {
                            try {
                                XposedHelpers.callMethod(activity, "J5");
                                if (!loggedPcLogin) {
                                    loggedPcLogin = true;
                                    log("pc login auto allowed");
                                }
                            } catch (Throwable t) {
                                log("pc login call err " + t);
                            }
                        }, 300);
                    } catch (Throwable t) {
                        log("pc login hook err " + t);
                    }
                }
            });
            log("pc login hooked");
        } catch (Throwable t) {
            log("pc login hook err " + t);
        }
    }

    private static void hookCloudConfig() {
        for (String name : new String[]{
                "com.tencent.weworklocal.foundation.logic.ProfileManager",
                "com.tencent.wework.foundation.logic.ProfileManager"}) {
            try {
                Class<?> clazz = XposedHelpers.findClassIfExists(name, appClassLoader);
                if (clazz == null) continue;
                XposedBridge.hookAllMethods(clazz, "getCorpInfoBooleanValueByKeyDefault",
                        new XC_MethodHook() {
                            @Override
                            protected void beforeHookedMethod(MethodHookParam param) {
                                if (!disableCloudConfig) return;
                                param.setResult(param.args.length > 1 ? param.args[1] : false);
                                if (!loggedCloudBlock) {
                                    loggedCloudBlock = true;
                                    log("cloud config blocked");
                                }
                            }
                        });
                try {
                    XposedBridge.hookAllMethods(clazz, "getCorpInfoStringValueByKeyDefault",
                            new XC_MethodHook() {
                                @Override
                                protected void beforeHookedMethod(MethodHookParam param) {
                                    if (!disableCloudConfig) return;
                                    param.setResult(param.args.length > 1 ? param.args[1] : "");
                                }
                            });
                } catch (Throwable ignored) {
                }
                log("cloud config hooked " + name);
            } catch (Throwable t) {
                log("cloud config hook err " + t);
            }
        }
    }

    private static void hookVersionSpoof() {
        try {
            Class<?> wwUtil = XposedHelpers.findClassIfExists(
                    "com.tencent.wework.common.utils.WwUtil", appClassLoader);
            if (wwUtil != null) {
                XposedBridge.hookAllMethods(wwUtil, "L0", new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (spoofVersion) param.setResult(SPOOF_VERSION);
                    }
                });
                log("version util hooked");
            }
        } catch (Throwable t) {
            log("version util hook err " + t);
        }
        for (String name : new String[]{
                "com.tencent.wework.foundation.logic.Application",
                "com.tencent.weworklocal.foundation.logic.Application"}) {
            try {
                Class<?> clazz = XposedHelpers.findClassIfExists(name, appClassLoader);
                if (clazz == null) continue;
                XposedBridge.hookAllMethods(clazz, "getAppVersion", new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (spoofVersion) param.setResult(SPOOF_VERSION);
                    }
                });
                log("app version hooked " + name);
            } catch (Throwable t) {
                log("app version hook err " + t);
            }
        }
    }

    private static void hookClientType() {
        if (!spoofClientType) return;
        try {
            Class<?> wwUtil = XposedHelpers.findClassIfExists(
                    "com.tencent.wework.common.utils.WwUtil", appClassLoader);
            if (wwUtil == null) {
                log("client type WwUtil missing");
                return;
            }
            XposedBridge.hookAllMethods(wwUtil, "Z", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (spoofClientType) param.setResult(2);
                }
            });
            log("client type hooked to customized non-gov(2)");
        } catch (Throwable t) {
            log("client type hook err " + t);
        }
    }

    private static void hookLocalOnlyDelete() {
        if (!localOnlyDelete) return;
        hookDeleteAdapters();
        for (String name : new String[]{
                "com.tencent.weworklocal.foundation.logic.ConversationService",
                "com.tencent.wework.foundation.logic.ConversationService"}) {
            try {
                Class<?> clazz = XposedHelpers.findClassIfExists(name, appClassLoader);
                if (clazz == null) continue;
                XposedBridge.hookAllMethods(clazz, "DeleteMsg", new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (!localOnlyDelete) return;
                        if (param.args.length < 2) return;
                        Object messagesArg = param.args[1];
                        Object[] messages;
                        if (messagesArg instanceof Object[]) {
                            messages = (Object[]) messagesArg;
                        } else if (param.args.length == 2) {
                            messages = new Object[]{messagesArg};
                        } else {
                            return;
                        }
                        List<Long> ids = new ArrayList<>();
                        for (Object msg : messages) {
                            Long id = readLongField(msg, "id");
                            if (id != null && id != 0L) ids.add(id);
                            Long localId = readLongField(msg, "localId");
                            if (localId != null && localId != 0L) ids.add(localId);
                            Long remoteId = readLongField(msg, "remoteId");
                            if (remoteId != null && remoteId != 0L) ids.add(remoteId);
                        }
                        if (ids.isEmpty()) {
                            String cls = messages.length > 0 && messages[0] != null
                                    ? messages[0].getClass().getName() : "null";
                            log("local delete no ids class=" + cls);
                            return;
                        }
                        boolean added = addHiddenIds(ids);
                        saveHiddenIds();
                        filterDeleteAdapters();
                        if (param.args.length >= 3 && param.args[2] != null) {
                            try {
                                XposedHelpers.callMethod(param.args[2], "onResult", 0);
                            } catch (Throwable t) {
                                log("local delete callback err " + t);
                            }
                        }
                        param.setResult(null);
                        log("local delete intercepted ids=" + ids + " added=" + added);
                    }
                });
                log("local only delete hooked " + name);
            } catch (Throwable t) {
                log("local delete hook err " + t);
            }
        }
    }

    private static void hookDeleteAdapters() {
        try {
            Class<?> adapterClass = XposedHelpers.findClassIfExists("zbg", appClassLoader);
            if (adapterClass == null) {
                log("delete adapter zbg missing");
                return;
            }
            XposedBridge.hookAllConstructors(adapterClass, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    Object adapter = param.thisObject;
                    if (adapter == null) return;
                    synchronized (DELETE_ADAPTERS) {
                        Iterator<WeakReference<Object>> it = DELETE_ADAPTERS.iterator();
                        while (it.hasNext()) {
                            if (it.next().get() == null) it.remove();
                        }
                        DELETE_ADAPTERS.add(new WeakReference<>(adapter));
                    }
                }
            });
            XposedBridge.hookAllMethods(adapterClass, "z0", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!localOnlyDelete) return;
                    if (filterAdapter(param.thisObject)) notifyAdapter(param.thisObject);
                }
            });
            log("delete adapter zbg hooked");
        } catch (Throwable t) {
            log("delete adapter hook err " + t);
        }
    }

    private static void filterDeleteAdapters() {
        Runnable task = () -> {
            List<WeakReference<Object>> snapshot = new ArrayList<>();
            synchronized (DELETE_ADAPTERS) {
                snapshot.addAll(DELETE_ADAPTERS);
            }
            for (WeakReference<Object> ref : snapshot) {
                Object adapter = ref.get();
                if (adapter == null) continue;
                if (filterAdapter(adapter)) notifyAdapter(adapter);
            }
        };
        if (Looper.myLooper() == Looper.getMainLooper()) {
            task.run();
        } else {
            new Handler(Looper.getMainLooper()).post(task);
        }
    }

    private static boolean filterAdapter(Object adapter) {
        if (adapter == null) return false;
        boolean changed = false;
        for (String field : new String[]{"g", "B", "t"}) {
            try {
                Object value = XposedHelpers.getObjectField(adapter, field);
                if (!(value instanceof List)) continue;
                List<?> list = (List<?>) value;
                Iterator<?> it = list.iterator();
                while (it.hasNext()) {
                    Object item = it.next();
                    Long id = readLongField(item, "id");
                    Long localId = readLongField(item, "localId");
                    Long remoteId = readLongField(item, "remoteId");
                    if ((id != null && HIDDEN_IDS.contains(id))
                            || (localId != null && HIDDEN_IDS.contains(localId))
                            || (remoteId != null && HIDDEN_IDS.contains(remoteId))) {
                        it.remove();
                        changed = true;
                        log("local delete hidden adapter item id=" + id + " localId=" + localId
                                + " remoteId=" + remoteId + " field=" + field);
                    }
                }
            } catch (Throwable t) {
                log("filter adapter " + field + " err " + t);
            }
        }
        return changed;
    }

    private static void notifyAdapter(Object adapter) {
        try {
            XposedHelpers.callMethod(adapter, "notifyDataSetChanged");
        } catch (Throwable t) {
            log("notify delete adapter err " + t);
        }
    }

    private static boolean addHiddenIds(List<Long> ids) {
        boolean added = false;
        synchronized (HIDDEN_IDS) {
            for (Long id : ids) {
                if (HIDDEN_IDS.add(id)) added = true;
            }
        }
        return added;
    }

    private static void saveHiddenIds() {
        if (prefs == null) return;
        try {
            Set<String> out = new HashSet<>();
            synchronized (HIDDEN_IDS) {
                for (Long id : HIDDEN_IDS) out.add(String.valueOf(id));
            }
            prefs.edit().putStringSet(KEY_HIDDEN_MSGS, out).apply();
        } catch (Throwable t) {
            log("save hidden ids err " + t);
        }
    }

    private static void restoreAllHiddenMessages(Activity activity) {
        synchronized (HIDDEN_IDS) {
            HIDDEN_IDS.clear();
        }
        if (prefs != null) {
            prefs.edit().remove(KEY_HIDDEN_MSGS).apply();
        }
        log("manual restore all hidden messages");
        try {
            android.widget.Toast.makeText(activity, "已恢复所有本地删除的消息",
                    android.widget.Toast.LENGTH_SHORT).show();
        } catch (Throwable ignored) {
        }
        if (activity != null) {
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                try {
                    activity.recreate();
                } catch (Throwable t) {
                    log("recreate err " + t);
                }
            }, 200);
        }
    }

    private static Long readLongField(Object obj, String field) {
        if (obj == null) return null;
        if (obj instanceof Number) return ((Number) obj).longValue();
        try {
            String getter = "get" + Character.toUpperCase(field.charAt(0)) + field.substring(1);
            Object value = XposedHelpers.callMethod(obj, getter);
            if (value instanceof Number) return ((Number) value).longValue();
        } catch (Throwable ignored) {
        }
        try {
            Object value = XposedHelpers.getObjectField(obj, field);
            if (value instanceof Number) return ((Number) value).longValue();
        } catch (Throwable ignored) {
        }
        for (String getter : new String[]{"getInfo", "getMessage", "getMessageID"}) {
            try {
                Object inner = XposedHelpers.callMethod(obj, getter);
                if (inner == null || inner == obj) continue;
                Long value = readLongField(inner, field);
                if (value != null) return value;
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static void hookSettings() {
        Class<?> clazz = XposedHelpers.findClassIfExists(
                "com.tencent.wework.setting.controller.SettingDetailActivity", appClassLoader);
        if (clazz == null) return;
        try {
            XposedBridge.hookAllMethods(clazz, "onResume", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    injectSettings((Activity) param.thisObject);
                }
            });
        } catch (Throwable t) {
            log("settings hook err " + t);
        }
        log("settings hooked");
    }

    private static void injectSettings(Activity activity) {
        try {
            View anchor = null;
            for (String field : new String[]{"mGeneral", "mHelpAndFeedback", "mPrivate"}) {
                try {
                    Object o = XposedHelpers.getObjectField(activity, field);
                    if (o instanceof View) {
                        anchor = (View) o;
                        break;
                    }
                } catch (Throwable ignored) {
                }
            }
            if (anchor == null) return;
            final ViewGroup parent = (ViewGroup) anchor.getParent();
            if (parent == null) return;
            if (parent.findViewWithTag(ROW_TAG) != null) return;

            View row;
            try {
                Class<?> civ = XposedHelpers.findClass(
                        "com.tencent.wework.common.views.CommonItemView", appClassLoader);
                row = (View) XposedHelpers.newInstance(civ, activity);
                XposedHelpers.callMethod(row, "setTitle", "增强设置");
                XposedHelpers.callMethod(row, "setContentInfo", "已读 / 防撤回 / 水印 / 电脑登录 / 下载 / 云控 / 版本");
                XposedHelpers.callMethod(row, "setDefaultNextButton");
            } catch (Throwable t) {
                log("CommonItemView fallback " + t);
                TextView tv = new TextView(activity);
                tv.setText("增强设置：已读 / 防撤回 / 水印 / 电脑登录 / 下载 / 云控 / 版本");
                tv.setTextSize(16);
                tv.setPadding(dp(activity, 24), dp(activity, 18), dp(activity, 24), dp(activity, 18));
                tv.setBackgroundColor(0xFFFFFFFF);
                row = tv;
            }
            row.setTag(ROW_TAG);
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showSettingsDialog(activity);
                }
            });

            ViewGroup.LayoutParams lp = anchor.getLayoutParams();
            ViewGroup.LayoutParams copy;
            if (lp instanceof LinearLayout.LayoutParams) {
                copy = new LinearLayout.LayoutParams((LinearLayout.LayoutParams) lp);
            } else if (lp != null) {
                copy = new ViewGroup.LayoutParams(lp);
            } else {
                copy = new ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            }
            parent.addView(row, parent.indexOfChild(anchor) + 1, copy);
            log("settings row injected");
        } catch (Throwable t) {
            log("inject err " + t);
        }
    }

    private static void showSettingsDialog(final Activity activity) {
        final SharedPreferences sp = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(activity, 20), dp(activity, 8), dp(activity, 20), dp(activity, 8));

        final CheckBox anti = new CheckBox(activity);
        anti.setText("防撤回");
        anti.setChecked(sp.getBoolean(KEY_ANTI, true));
        box.addView(anti);

        final CheckBox wm = new CheckBox(activity);
        wm.setText("隐藏姓名+手机号水印");
        wm.setChecked(sp.getBoolean(KEY_WM, true));
        box.addView(wm);

        final CheckBox alive = new CheckBox(activity);
        alive.setText("后台消息服务保活");
        alive.setChecked(sp.getBoolean(KEY_ALIVE, true));
        box.addView(alive);

        final CheckBox read = new CheckBox(activity);
        read.setText("阻止上传消息已读状态");
        read.setChecked(sp.getBoolean(KEY_BLOCK_READ, true));
        box.addView(read);

        final CheckBox pc = new CheckBox(activity);
        pc.setText("自动允许电脑登录");
        pc.setChecked(sp.getBoolean(KEY_PC_LOGIN, true));
        box.addView(pc);

        final CheckBox localDel = new CheckBox(activity);
        localDel.setText("删除消息仅本地生效");
        localDel.setChecked(sp.getBoolean(KEY_LOCAL_DELETE, true));
        box.addView(localDel);

        final CheckBox restoreDel = new CheckBox(activity);
        restoreDel.setText("重启后恢复本地删除消息");
        restoreDel.setChecked(sp.getBoolean(KEY_RESTORE_DELETED, false));
        box.addView(restoreDel);

        final Button resetDel = new Button(activity);
        resetDel.setText("手动重置所有本地删除消息");
        box.addView(resetDel);

        final CheckBox autoDl = new CheckBox(activity);
        autoDl.setText("自动下载聊天文件");
        autoDl.setChecked(sp.getBoolean(KEY_AUTO_DOWNLOAD, false));
        box.addView(autoDl);

        final CheckBox wifi = new CheckBox(activity);
        wifi.setText("自动下载仅使用 WiFi");
        wifi.setChecked(sp.getBoolean(KEY_WIFI_ONLY, true));
        box.addView(wifi);

        final TextView maxLabel = new TextView(activity);
        maxLabel.setText("自动下载单文件上限 (MB)");
        box.addView(maxLabel);
        final EditText max = new EditText(activity);
        max.setInputType(InputType.TYPE_CLASS_NUMBER);
        max.setText(String.valueOf(sp.getInt(KEY_MAX_MB, 50)));
        box.addView(max);

        final CheckBox cloud = new CheckBox(activity);
        cloud.setText("禁用云控配置");
        cloud.setChecked(sp.getBoolean(KEY_CLOUD_CONFIG, true));
        box.addView(cloud);

        final CheckBox spoof = new CheckBox(activity);
        spoof.setText("伪装版本（阻止强制更新）");
        spoof.setChecked(sp.getBoolean(KEY_VERSION_SPOOF, true));
        box.addView(spoof);

        final CheckBox clientType = new CheckBox(activity);
        clientType.setText("伪装客户端类型（绕过推送检测）");
        clientType.setChecked(sp.getBoolean(KEY_CLIENT_TYPE, true));
        box.addView(clientType);

        anti.setOnCheckedChangeListener((buttonView, isChecked) -> {
            antiRevoke = isChecked;
            sp.edit().putBoolean(KEY_ANTI, isChecked).apply();
        });
        wm.setOnCheckedChangeListener((buttonView, isChecked) -> {
            hideWatermark = isChecked;
            sp.edit().putBoolean(KEY_WM, isChecked).apply();
            refreshWatermarkUi();
        });
        alive.setOnCheckedChangeListener((buttonView, isChecked) -> {
            keepAlive = isChecked;
            sp.edit().putBoolean(KEY_ALIVE, isChecked).apply();
            startKeepAliveIfNeeded();
        });
        read.setOnCheckedChangeListener((buttonView, isChecked) -> {
            blockReadReceipt = isChecked;
            sp.edit().putBoolean(KEY_BLOCK_READ, isChecked).apply();
        });
        pc.setOnCheckedChangeListener((buttonView, isChecked) -> {
            pcAutoLogin = isChecked;
            sp.edit().putBoolean(KEY_PC_LOGIN, isChecked).apply();
        });
        localDel.setOnCheckedChangeListener((buttonView, isChecked) -> {
            localOnlyDelete = isChecked;
            sp.edit().putBoolean(KEY_LOCAL_DELETE, isChecked).apply();
        });
        restoreDel.setOnCheckedChangeListener((buttonView, isChecked) -> {
            restoreDeletedOnRestart = isChecked;
            sp.edit().putBoolean(KEY_RESTORE_DELETED, isChecked).apply();
        });
        resetDel.setOnClickListener(v -> restoreAllHiddenMessages(activity));
        autoDl.setOnCheckedChangeListener((buttonView, isChecked) -> {
            autoDownload = isChecked;
            sp.edit().putBoolean(KEY_AUTO_DOWNLOAD, isChecked).apply();
        });
        wifi.setOnCheckedChangeListener((buttonView, isChecked) -> {
            wifiOnly = isChecked;
            sp.edit().putBoolean(KEY_WIFI_ONLY, isChecked).apply();
        });
        max.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(android.text.Editable s) {
                try {
                    int v = Integer.parseInt(s.toString().trim());
                    if (v < 1) v = 1;
                    if (v > 2000) v = 2000;
                    maxFileMb = v;
                    sp.edit().putInt(KEY_MAX_MB, v).apply();
                } catch (Throwable ignored) {
                }
            }
        });
        cloud.setOnCheckedChangeListener((buttonView, isChecked) -> {
            disableCloudConfig = isChecked;
            sp.edit().putBoolean(KEY_CLOUD_CONFIG, isChecked).apply();
        });
        spoof.setOnCheckedChangeListener((buttonView, isChecked) -> {
            spoofVersion = isChecked;
            sp.edit().putBoolean(KEY_VERSION_SPOOF, isChecked).apply();
        });
        clientType.setOnCheckedChangeListener((buttonView, isChecked) -> {
            spoofClientType = isChecked;
            sp.edit().putBoolean(KEY_CLIENT_TYPE, isChecked).apply();
        });

        android.widget.ScrollView scroll = new android.widget.ScrollView(activity);
        scroll.addView(box);
        new AlertDialog.Builder(activity)
                .setTitle("企业微信增强")
                .setView(scroll)
                .setPositiveButton("关闭", null)
                .show();
    }

    private static void refreshWatermarkUi() {
        if (mainHandler == null) return;
        mainHandler.post(() -> {
            List<WeakReference<Activity>> snapshot;
            synchronized (ACTIVITIES) {
                snapshot = new ArrayList<>(ACTIVITIES);
            }
            for (WeakReference<Activity> ref : snapshot) {
                Activity a = ref.get();
                if (a == null || a.isFinishing()) continue;
                try {
                    if (hideWatermark) {
                        removeWaterWindows();
                        try {
                            XposedHelpers.callMethod(a, "clearWaterMaskWindow");
                        } catch (Throwable ignored) {
                        }
                    }
                    View decor = a.getWindow().getDecorView();
                    applyWatermarkVisibility(decor, hideWatermark);
                    decor.invalidate();
                } catch (Throwable ignored) {
                }
            }
        });
    }

    private static int dp(Context context, int value) {
        return (int) (value * context.getResources().getDisplayMetrics().density + 0.5f);
    }

    private static void loadCache() {
        File f = new File(CACHE_FILE);
        if (!f.exists()) return;
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(new FileInputStream(f)))) {
            int magic = in.readInt();
            int version = in.readInt();
            if (magic != CACHE_MAGIC || version != 1) {
                log("cache file invalid magic=" + magic + " version=" + version);
                return;
            }
            int count = in.readInt();
            if (count < 0 || count > 20000) {
                log("cache file bad count=" + count);
                return;
            }
            int loaded = 0;
            for (int i = 0; i < count; i++) {
                MsgCache c = new MsgCache();
                c.id = in.readLong();
                c.remoteId = in.readLong();
                c.convId = in.readLong();
                c.seq = in.readLong();
                c.contentType = in.readInt();
                c.flag = in.readInt();
                c.content = readCacheBytes(in);
                c.appinfo = readCacheBytes(in);
                c.url = readCacheString(in);
                c.extraContent = readCacheObject(in);
                c.extras = readCacheObject(in);
                if (c.content == null && c.contentType == 0) continue;
                for (String k : keys(c.id, c.remoteId, c.convId, c.seq)) CACHE.put(k, c);
                loaded++;
            }
            log("cache loaded " + loaded + " size=" + CACHE.size());
        } catch (Throwable t) {
            log("cache load err " + t);
        }
    }

    private static void scheduleSaveCache() {
        if (cacheSavePending) return;
        cacheSavePending = true;
        CACHE_IO.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    saveCache();
                } catch (Throwable t) {
                    log("cache save err " + t);
                } finally {
                    cacheSavePending = false;
                }
            }
        });
    }

    private static void saveCache() throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bos);
        synchronized (CACHE) {
            List<MsgCache> rows = new ArrayList<>();
            for (Map.Entry<String, MsgCache> e : CACHE.entrySet()) {
                if (e.getKey().startsWith("i:")) rows.add(e.getValue());
            }
            out.writeInt(CACHE_MAGIC);
            out.writeInt(1);
            out.writeInt(rows.size());
            for (MsgCache c : rows) {
                out.writeLong(c.id);
                out.writeLong(c.remoteId);
                out.writeLong(c.convId);
                out.writeLong(c.seq);
                out.writeInt(c.contentType);
                out.writeInt(c.flag);
                writeCacheBytes(out, c.content);
                writeCacheBytes(out, c.appinfo);
                writeCacheString(out, c.url);
                writeCacheObject(out, c.extraContent);
                writeCacheObject(out, c.extras);
            }
        }
        out.flush();
        byte[] data = bos.toByteArray();
        if (data.length > CACHE_MAX_BYTES) {
            log("cache save skipped too large " + data.length);
            return;
        }
        File f = new File(CACHE_FILE);
        File parent = f.getParentFile();
        if (parent != null) parent.mkdirs();
        File tmp = new File(CACHE_FILE + ".tmp");
        try (FileOutputStream fos = new FileOutputStream(tmp)) {
            fos.write(data);
        }
        if (!tmp.renameTo(f)) {
            try (FileOutputStream fos = new FileOutputStream(f)) {
                fos.write(data);
            }
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
        }
    }

    private static void writeCacheBytes(DataOutputStream out, byte[] b) throws IOException {
        if (b == null) {
            out.writeInt(-1);
            return;
        }
        out.writeInt(b.length);
        out.write(b);
    }

    private static byte[] readCacheBytes(DataInputStream in) throws IOException {
        int len = in.readInt();
        if (len < 0) return null;
        if (len > CACHE_MAX_BYTES) throw new IOException("cache bytes too long " + len);
        byte[] b = new byte[len];
        in.readFully(b);
        return b;
    }

    private static void writeCacheString(DataOutputStream out, String s) throws IOException {
        if (s == null) {
            out.writeInt(-1);
            return;
        }
        byte[] b = s.getBytes(StandardCharsets.UTF_8);
        out.writeInt(b.length);
        out.write(b);
    }

    private static String readCacheString(DataInputStream in) throws IOException {
        int len = in.readInt();
        if (len < 0) return null;
        if (len > 1024 * 1024) throw new IOException("cache string too long " + len);
        byte[] b = new byte[len];
        in.readFully(b);
        return new String(b, StandardCharsets.UTF_8);
    }

    private static void writeCacheObject(DataOutputStream out, Object o) throws IOException {
        if (o == null) {
            out.writeByte(0);
            return;
        }
        try {
            Method m = o.getClass().getMethod("toByteArray");
            byte[] b = (byte[]) m.invoke(o);
            out.writeByte(1);
            out.writeUTF(o.getClass().getName());
            writeCacheBytes(out, b);
        } catch (Throwable t) {
            out.writeByte(0);
        }
    }

    private static Object readCacheObject(DataInputStream in) throws IOException {
        int tag = in.readByte();
        if (tag == 0) return null;
        if (tag != 1) throw new IOException("cache object bad tag " + tag);
        String name = in.readUTF();
        byte[] b = readCacheBytes(in);
        try {
            Class<?> cl = Class.forName(name, false, appClassLoader);
            Method m = cl.getMethod("parseFrom", byte[].class);
            return m.invoke(null, b);
        } catch (Throwable t) {
            log("cache object restore err " + name + " " + t);
            return null;
        }
    }

    private static void log(String message) {
        try {
            Log.i(TAG, message);
        } catch (Throwable ignored) {
        }
        try {
            File f = new File(DEBUG_FILE);
            File parent = f.getParentFile();
            if (parent != null) parent.mkdirs();
            try (FileOutputStream out = new FileOutputStream(f, true)) {
                out.write((System.currentTimeMillis() + " " + message + "\n").getBytes(StandardCharsets.UTF_8));
            }
        } catch (Throwable ignored) {
        }
        try {
            XposedBridge.log(TAG + ": " + message);
        } catch (Throwable ignored) {
        }
    }

    private static final class MsgCache {
        long id;
        long remoteId;
        long convId;
        long seq;
        byte[] content;
        int contentType;
        int flag;
        Object extraContent;
        Object extras;
        byte[] appinfo;
        String url;
    }
}

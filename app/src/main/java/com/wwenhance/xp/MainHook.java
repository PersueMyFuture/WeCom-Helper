package com.wwenhance.xp;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Application;
import android.app.Dialog;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.drawable.GradientDrawable;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.TextView;
import android.text.InputType;
import android.text.TextWatcher;
import android.webkit.JavascriptInterface;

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
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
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
    private static final String KEY_EXITED_INFO = "exited_chat_info_clickable";
    private static final String KEY_CHAT_INPUT = "chat_input_expand";
    private static final String KEY_BROWSER_UA = "browser_user_agent";
    private static final String KEY_BROWSER_UA_DEFAULT = "browser_user_agent_default";
    private static final String KEY_LOCAL_DELETE = "local_only_delete";
    private static final String KEY_HIDDEN_MSGS = "hidden_msg_ids";
    private static final String KEY_RESTORE_DELETED = "restore_deleted_on_restart";
    private static final String KEY_AUTO_DOWNLOAD = "auto_download_chat_files";
    private static final String KEY_WIFI_ONLY = "auto_download_wifi_only";
    private static final String KEY_MAX_MB = "auto_download_max_mb";
    private static final String KEY_AUTO_DAYS = "auto_download_days";
    private static final String KEY_CLOUD_CONFIG = "disable_cloud_config";
    private static final String KEY_VERSION_SPOOF = "spoof_version";
    private static final String KEY_SPOOF_VERSION_VALUE = "spoof_version_value";
    private static final String KEY_CLIENT_TYPE = "spoof_client_type";
    private static final String SPOOF_VERSION = "9.9.9.999999";
    private static final String ROW_TAG = "wwenhance_row";
    private static final WeakHashMap<Object, Object> BROWSER_UA_BRIDGES = new WeakHashMap<>();

    private static volatile boolean antiRevoke = true;
    private static volatile boolean hideWatermark = true;
    private static volatile boolean keepAlive = true;
    private static volatile boolean blockReadReceipt = true;
    private static volatile boolean pcAutoLogin = true;
    private static volatile boolean exitedInfoEnabled = true;
    private static volatile boolean chatInputExpandEnabled = true;
    private static volatile boolean localOnlyDelete = true;
    private static volatile boolean restoreDeletedOnRestart = false;
    private static volatile boolean autoDownload = false;
    private static volatile boolean wifiOnly = true;
    private static volatile int maxFileMb = 50;
    private static volatile int autoDownloadDays = 7;
    private static volatile boolean disableCloudConfig = true;
    private static volatile boolean spoofVersion = true;
    private static volatile String spoofVersionValue = SPOOF_VERSION;
    private static volatile boolean spoofClientType = true;
    private static boolean loggedReadBlock;
    private static boolean loggedPcLogin;
    private static boolean loggedCloudBlock;

    private static SharedPreferences prefs;
    private static Context appContext;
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
    private static final Set<String> DL_DONE = Collections.synchronizedSet(new HashSet<String>());
    private static final Set<String> DL_INFLIGHT = Collections.synchronizedSet(new HashSet<String>());
    private static final Set<Long> RESTORED_REVOKED = Collections.synchronizedSet(new HashSet<Long>());
    private static final Set<Long> SYNC_RESTORED = Collections.synchronizedSet(new HashSet<Long>());
    private static final Set<String> PRED_LOGGED = Collections.synchronizedSet(new HashSet<String>());
    private static final Set<String> PROMPT_LOGONCE = Collections.synchronizedSet(new HashSet<String>());
    private static final ExecutorService DOWNLOAD_IO = Executors.newSingleThreadExecutor();
    private static Class<?> messageBaseViewClass;
    private static final java.util.Map<View, Runnable> NOTICE_POLLERS =
            new java.util.WeakHashMap<View, Runnable>();
    private static final java.util.Set<Long> NOTICE_LOGGED =
            new java.util.HashSet<Long>();
    private static final java.util.Set<Integer> NOTICE_VIEW_DUMPED =
            java.util.Collections.synchronizedSet(new java.util.HashSet<Integer>());
    private static final java.util.Set<Long> NOTICE_REVEALED =
            java.util.Collections.synchronizedSet(new java.util.HashSet<Long>());
    private static final Set<Long> NATIVE_PROMPT_IDS =
            java.util.Collections.synchronizedSet(new java.util.HashSet<Long>());
    private static final java.util.Map<View, java.util.List<View>> NOTICE_HIDDEN_CHILDREN =
            java.util.Collections.synchronizedMap(
                    new java.util.WeakHashMap<View, java.util.List<View>>());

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
    private static final java.util.Set<String> WM_LOGGED = new java.util.HashSet<>();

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
        // Do not intercept outgoing RevokeMessage: it blocks the server request
        // and leaves the sender UI stuck on "消息撤回中". Incoming recalls are
        // still observed/restored by hookIncomingRecall below.
        hookIncomingRecall();
        hookRevokedUi();
        hookRevokeNotice();
        hookKeepAlive();
        hookSettings();
        hookReadReceipt();
        hookPcAutoLogin();
        hookCloudConfig();
        hookVersionSpoof();
        hookClientType();
        hookLocalOnlyDelete();
        hookChatInput();
        hookBrowserUa();
        startKeepAliveIfNeeded();
    }

    private static boolean isTargetPackage(String packageName) {
        return PKG_ENTERPRISE.equals(packageName) || PKG_HYDROGEN.equals(packageName);
    }

    private static void initPrefs(Context context) {
        if (prefs != null) return;
        prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        appContext = context.getApplicationContext();
        if (appContext == null) appContext = context;
        antiRevoke = prefs.getBoolean(KEY_ANTI, true);
        hideWatermark = prefs.getBoolean(KEY_WM, true);
        keepAlive = prefs.getBoolean(KEY_ALIVE, true);
        blockReadReceipt = prefs.getBoolean(KEY_BLOCK_READ, true);
        pcAutoLogin = prefs.getBoolean(KEY_PC_LOGIN, true);
        exitedInfoEnabled = prefs.getBoolean(KEY_EXITED_INFO, true);
        chatInputExpandEnabled = prefs.getBoolean(KEY_CHAT_INPUT, true);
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
        try {
            Set<String> recalled = prefs.getStringSet("recalled_ids", Collections.emptySet());
            if (recalled != null) {
                for (String s : recalled) {
                    try {
                        RESTORED_REVOKED.add(Long.parseLong(s));
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
        } catch (Throwable t) {
            log("load recalled ids err " + t);
        }
        autoDownload = prefs.getBoolean(KEY_AUTO_DOWNLOAD, false);
        wifiOnly = prefs.getBoolean(KEY_WIFI_ONLY, true);
        maxFileMb = prefs.getInt(KEY_MAX_MB, 50);
        autoDownloadDays = prefs.getInt(KEY_AUTO_DAYS, 7);
        if (autoDownloadDays < 1) autoDownloadDays = 1;
        if (autoDownloadDays > 3650) autoDownloadDays = 3650;
        disableCloudConfig = prefs.getBoolean(KEY_CLOUD_CONFIG, true);
        spoofVersion = prefs.getBoolean(KEY_VERSION_SPOOF, true);
        spoofVersionValue = prefs.getString(KEY_SPOOF_VERSION_VALUE, SPOOF_VERSION);
        if (spoofVersionValue == null || spoofVersionValue.trim().isEmpty()) {
            spoofVersionValue = SPOOF_VERSION;
        }
        spoofClientType = prefs.getBoolean(KEY_CLIENT_TYPE, true);
        log("prefs anti=" + antiRevoke + " wm=" + hideWatermark + " alive=" + keepAlive
                + " read=" + blockReadReceipt + " pc=" + pcAutoLogin + " dl=" + autoDownload
                + " days=" + autoDownloadDays + " ctype=" + spoofClientType
                + " restoreDel=" + restoreDeletedOnRestart);
    }


    private static final Set<EditText> CHAT_INPUTS = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));
    private static final java.util.Map<EditText, TextView> CHAT_EXPAND_BUTTONS = new java.util.WeakHashMap<>();

    private static Activity findActivity(Context context) {
        Context c = context;
        while (c instanceof ContextWrapper) {
            if (c instanceof Activity) return (Activity) c;
            c = ((ContextWrapper) c).getBaseContext();
        }
        return null;
    }

    private static void hookChatInput() {
        try {
            XposedHelpers.findAndHookMethod(View.class, "onAttachedToWindow", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        if (!(param.thisObject instanceof EditText)) return;
                        EditText et = (EditText) param.thisObject;
                        Activity a = findActivity(et.getContext());
                        if (a != null && "MessageListActivity".equals(a.getClass().getSimpleName())) {
                            setupChatInput(et);
                        }
                    } catch (Throwable t) {
                        log("chat input attach err " + t);
                    }
                }
            });
            log("chat input hook installed");
        } catch (Throwable t) {
            log("chat input hook err " + t);
        }
    }

    private static void hookBrowserUa() {
        try {
            XposedHelpers.findAndHookMethod(
                    "com.tencent.wework.common.web.jswebkit.JsWebView",
                    appClassLoader,
                    "loadUrl",
                    String.class,
                    new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            try {
                                ensureBrowserUa(param.thisObject);
                            } catch (Throwable t) {
                                log("browser ua ensure err " + t);
                            }
                        }

                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            try {
                                String url = (String) param.args[0];
                                if (url != null && url.startsWith("javascript:")) return;
                                scheduleBrowserUaPlugin(param.thisObject);
                            } catch (Throwable t) {
                                log("browser ua schedule err " + t);
                            }
                        }
                    });
            log("browser ua hook installed");
        } catch (Throwable t) {
            log("browser ua hook err " + t);
        }
    }

    private static void ensureBrowserUa(Object webView) {
        if (webView == null) return;
        try {
            if (!BROWSER_UA_BRIDGES.containsKey(webView)) {
                Object bridge = new BrowserUaBridge(webView);
                XposedHelpers.callMethod(webView, "addJavascriptInterface", bridge, "WeComEnhanceUA");
                BROWSER_UA_BRIDGES.put(webView, Boolean.TRUE);
                log("browser ua bridge added");
            }
        } catch (Throwable t) {
            log("browser ua bridge err " + t);
        }
        try {
            Object settings = XposedHelpers.callMethod(webView, "getSettings");
            String current = String.valueOf(XposedHelpers.callMethod(settings, "getUserAgentString"));
            SharedPreferences sp = prefs;
            if (sp == null && appContext != null) sp = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            if (sp == null) return;
            if (!sp.contains(KEY_BROWSER_UA_DEFAULT) && current != null && !current.isEmpty() && !"null".equals(current)) {
                sp.edit().putString(KEY_BROWSER_UA_DEFAULT, current).apply();
            }
            String ua = sp.getString(KEY_BROWSER_UA, "");
            if (ua != null && !ua.isEmpty()) {
                XposedHelpers.callMethod(settings, "setUserAgentString", ua);
            }
        } catch (Throwable t) {
            log("browser ua apply err " + t);
        }
    }

    private static void scheduleBrowserUaPlugin(final Object webView) {
        View v = webView instanceof View ? (View) webView : null;
        for (int delay : new int[]{800, 2000, 4000, 7000}) {
            Runnable r = () -> injectBrowserUaPlugin(webView);
            try {
                if (v != null) v.postDelayed(r, delay);
                else if (mainHandler != null) mainHandler.postDelayed(r, delay);
            } catch (Throwable ignored) {
            }
        }
    }

    private static void injectBrowserUaPlugin(Object webView) {
        String js = String.join("",
                "(function(){",
                "if(window.__wecomUaPluginWatch)return;",
                "window.__wecomUaPluginWatch=true;",
                "var tries=0;",
                "function tryAdd(){",
                "tries++;",
                "try{",
                "var vc=window.vConsole||window.__VCONSOLE_INSTANCE;",
                "if(window.VConsole&&vc&&vc.addPlugin){",
                "if(vc.pluginList&&vc.pluginList['ua'])return;",
                "var p=new window.VConsole.VConsolePlugin('ua','UA');",
                "p.onRenderTab=function(cb){",
                "var d=document.createElement('div');",
                "d.style.cssText='padding:12px;font-size:14px;line-height:1.6;';",
                "var tt=document.createElement('div');tt.textContent='User-Agent';tt.style.fontWeight='bold';d.appendChild(tt);",
                "var ta=document.createElement('textarea');ta.style.cssText='width:100%;height:160px;box-sizing:border-box;font-size:12px;margin-top:8px;';",
                "try{ta.value=(window.WeComEnhanceUA&&window.WeComEnhanceUA.get)?window.WeComEnhanceUA.get():navigator.userAgent;}catch(e){ta.value=navigator.userAgent;}",
                "d.appendChild(ta);",
                "var save=document.createElement('button');save.textContent='保存并刷新';save.style.cssText='margin:10px 8px 0 0;padding:8px 14px;';",
                "save.onclick=function(){try{window.WeComEnhanceUA.set(ta.value);}catch(e){alert('设置失败: '+e);}};d.appendChild(save);",
                "var reset=document.createElement('button');reset.textContent='恢复默认';reset.style.cssText='padding:8px 14px;';",
                "reset.onclick=function(){try{window.WeComEnhanceUA.reset();}catch(e){alert('恢复失败: '+e);}};d.appendChild(reset);",
                "var tip=document.createElement('div');tip.textContent='保存后当前页面会刷新，UA 存入模块设置。';tip.style.cssText='margin-top:10px;color:#888;font-size:12px;';d.appendChild(tip);",
                "cb(d,{});",
                "};",
                "vc.addPlugin(p);",
                "try{if(vc.showPlugin)vc.showPlugin('ua');}catch(e){}",
                "return;",
                "}",
                "}catch(e){}",
                "if(tries<20)setTimeout(tryAdd,500);",
                "}",
                "tryAdd();",
                "})();"
        );
        try {
            XposedHelpers.callMethod(webView, "loadUrl", "javascript:" + js);
        } catch (Throwable t) {
            log("browser ua plugin inject err " + t);
        }
    }

    public static final class BrowserUaBridge {
        private final Object webView;

        BrowserUaBridge(Object webView) {
            this.webView = webView;
        }

        @JavascriptInterface
        public String get() {
            try {
                Object settings = XposedHelpers.callMethod(webView, "getSettings");
                Object ua = XposedHelpers.callMethod(settings, "getUserAgentString");
                return ua == null ? "" : String.valueOf(ua);
            } catch (Throwable t) {
                log("browser ua get err " + t);
                return "";
            }
        }

        @JavascriptInterface
        public void set(String ua) {
            apply(ua);
        }

        @JavascriptInterface
        public void reset() {
            apply("");
        }

        private void apply(String ua) {
            try {
                final String value = ua == null ? "" : ua.trim();
                SharedPreferences sp = prefs;
                if (sp == null && appContext != null) sp = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
                String target = value;
                if (sp != null) {
                    if (value.isEmpty()) {
                        target = sp.getString(KEY_BROWSER_UA_DEFAULT, "");
                        sp.edit().putString(KEY_BROWSER_UA, "").apply();
                    } else {
                        sp.edit().putString(KEY_BROWSER_UA, value).apply();
                    }
                }
                if (target == null || target.isEmpty()) return;
                final String finalTarget = target;
                Runnable r = () -> {
                    try {
                        Object settings = XposedHelpers.callMethod(webView, "getSettings");
                        XposedHelpers.callMethod(settings, "setUserAgentString", finalTarget);
                        XposedHelpers.callMethod(webView, "reload");
                        log("browser ua set len=" + finalTarget.length());
                    } catch (Throwable t) {
                        log("browser ua set err " + t);
                    }
                };
                if (mainHandler != null) mainHandler.post(r);
                else if (webView instanceof View) ((View) webView).post(r);
            } catch (Throwable t) {
                log("browser ua apply bridge err " + t);
            }
        }
    }

    private static void scanChatInputs(Activity activity) {
        try {
            collectAndSetupChatInputs(activity.getWindow().getDecorView());
        } catch (Throwable t) {
            log("chat input scan err " + t);
        }
    }

    private static void collectAndSetupChatInputs(View v) {
        if (v instanceof EditText) {
            setupChatInput((EditText) v);
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) collectAndSetupChatInputs(g.getChildAt(i));
        }
    }


    private static void installExpandButton(final EditText et) {
        try {
            if (!chatInputExpandEnabled) return;
            if (CHAT_EXPAND_BUTTONS.containsKey(et)) return;
            if (!(et.getParent() instanceof FrameLayout)) return;
            final FrameLayout parent = (FrameLayout) et.getParent();
            final TextView expand = new TextView(et.getContext());
            expand.setText("展开");
            expand.setTextSize(11);
            expand.setTextColor(0xFF07C160);
            expand.setGravity(Gravity.CENTER);
            expand.setPadding(10, 2, 10, 2);
            expand.setBackgroundColor(0xE6FFFFFF);
            expand.setVisibility(View.GONE);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.gravity = Gravity.TOP | Gravity.END;
            lp.topMargin = 2;
            lp.rightMargin = 2;
            parent.addView(expand, lp);
            expand.bringToFront();
            expand.setElevation(20f);
            expand.setClickable(true);
            expand.setFocusable(true);
            expand.setOnTouchListener((v, event) -> { log("expand touch action=" + event.getAction()); return false; });
            expand.setOnClickListener(v -> showFullscreenEditor(et));
            CHAT_EXPAND_BUTTONS.put(et, expand);
            updateExpandButton(et);
            expand.post(() -> { int[] loc = new int[2]; expand.getLocationOnScreen(loc); log("expand geom w=" + expand.getWidth() + " h=" + expand.getHeight() + " x=" + loc[0] + " y=" + loc[1] + " vis=" + expand.getVisibility() + " elev=" + expand.getElevation()); });
        } catch (Throwable t) {
            log("chat input expand button err " + t);
        }
    }

    private static void updateExpandButton(EditText et) {
        TextView button = CHAT_EXPAND_BUTTONS.get(et);
        if (button == null) return;
        if (!chatInputExpandEnabled) {
            button.setVisibility(View.GONE);
            return;
        }
        int len = et.getText() == null ? 0 : et.getText().length();
        int lines = et.getLineCount();
        boolean longText = len >= 60 || lines >= 3;
        button.setVisibility(longText ? View.VISIBLE : View.GONE);
        if (longText) { try { button.bringToFront(); } catch (Throwable ignored) {} }
    }

    private static void showFullscreenEditor(final EditText source) {
        try {
            final Activity activity = findActivity(source.getContext());
            if (activity == null) return;
            final Dialog dialog = new Dialog(activity, android.R.style.Theme_DeviceDefault_Light_NoActionBar);
            final LinearLayout root = new LinearLayout(activity);
            root.setOrientation(LinearLayout.VERTICAL);
            root.setBackgroundColor(0xFFFFFFFF);
            final TextView title = new TextView(activity);
            String chatTitle = findChatTitle(activity);
            if (chatTitle == null || chatTitle.isEmpty()) {
                CharSequence at = activity.getTitle();
                chatTitle = at == null ? "" : at.toString();
            }
            title.setText(chatTitle);
            title.setTextSize(16f);
            title.setTextColor(0xFF222222);
            title.setGravity(Gravity.CENTER_VERTICAL);
            title.setPadding(dp(activity, 18), dp(activity, 12), dp(activity, 18), dp(activity, 12));
            title.setSingleLine(true);
            title.setBackgroundColor(0xFFF7F7F7);
            title.setElevation(4f);
            final EditText full = new EditText(activity);
            full.setText(source.getText());
            full.setSelection(full.getText().length());
            full.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
            full.setSingleLine(false);
            full.setTag("ww_fullscreen_input");
            full.setMaxLines(Integer.MAX_VALUE);
            full.setVerticalScrollBarEnabled(true);
            full.setGravity(Gravity.TOP | Gravity.START);
            full.setBackgroundColor(0xFFFFFFFF);
            full.setTextColor(0xFF000000);
            full.setPadding(dp(activity, 16), dp(activity, 12), dp(activity, 16), dp(activity, 12));
            final LinearLayout buttons = new LinearLayout(activity);
            buttons.setOrientation(LinearLayout.HORIZONTAL);
            buttons.setGravity(Gravity.CENTER);
            buttons.setBackgroundColor(0xFFF7F7F7);
            final Button back = new Button(activity);
            back.setText("返回");
            final Button send = new Button(activity);
            send.setText("发送");
            buttons.addView(back, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            buttons.addView(send, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            root.addView(title, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            root.addView(full, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
            root.addView(buttons, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            dialog.setContentView(root);
            dialog.setCanceledOnTouchOutside(false);
            dialog.setOnShowListener(d -> {
                Window w = dialog.getWindow();
                if (w != null) {
                    w.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
                    w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
                }
            });
            back.setOnClickListener(v -> {
                source.setText(full.getText());
                source.setSelection(source.length());
                dialog.dismiss();
            });
            send.setOnClickListener(v -> {
                source.setText(full.getText());
                source.setSelection(source.length());
                dialog.dismiss();
                source.postDelayed(() -> {
                    try {
                        View sendBtn = findSendButton(activity, source);
                        if (sendBtn != null) { sendBtn.performClick(); log("fullscreen send click"); }
                        else log("fullscreen send button not found");
                    } catch (Throwable t) { log("fullscreen send err " + t); }
                }, 250);
            });
            dialog.show();
            full.requestFocus();
            log("fullscreen input shown title=" + title.getText());
        } catch (Throwable t) {
            log("fullscreen input err " + t);
        }
    }

    private static String findChatTitle(Activity activity) {
        try {
            final View decor = activity.getWindow().getDecorView();
            final int[] loc = new int[2];
            final int topLimit = (int) (activity.getResources().getDisplayMetrics().heightPixels * 0.12f);
            final String[] best = {null};
            final float[] bestSize = {0f};
            final int[] bestY = {Integer.MAX_VALUE};
            findChatTitleIn(decor, loc, topLimit, best, bestSize, bestY);
            return best[0];
        } catch (Throwable t) {
            log("chat title err " + t);
            return null;
        }
    }

    private static void findChatTitleIn(View v, int[] loc, int topLimit,
                                        String[] best, float[] bestSize, int[] bestY) {
        if (v == null || !v.isShown()) return;
        if (v instanceof TextView) {
            CharSequence cs = ((TextView) v).getText();
            if (cs != null) {
                String s = cs.toString().trim();
                if (s.length() > 0 && s.length() <= 40 && !s.equals("返回") && !s.equals("聊天信息")
                        && !s.equals("更多") && !s.equals("消息") && !s.equals("设置")
                        && !s.equals("通讯录") && !s.equals("工作台") && !s.equals("我")) {
                    v.getLocationOnScreen(loc);
                    if (loc[1] > 70 && loc[1] < topLimit) {
                        float size = ((TextView) v).getTextSize();
                        if (size > bestSize[0] || (size == bestSize[0] && loc[1] < bestY[0])) {
                            best[0] = s;
                            bestSize[0] = size;
                            bestY[0] = loc[1];
                        }
                    }
                }
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                findChatTitleIn(g.getChildAt(i), loc, topLimit, best, bestSize, bestY);
            }
        }
    }

    private static View findSendButton(Activity activity, View source) {
        View found = findSendButtonIn(source, 0, 20);
        if (found != null) return found;
        return findSendButtonIn(activity.getWindow().getDecorView(), 0, 30);
    }

    private static View findSendButtonIn(View v, int depth, int maxDepth) {
        if (v == null || depth > maxDepth) return null;
        if (v instanceof TextView) {
            CharSequence t = ((TextView) v).getText();
            if (t != null && "发送".equals(t.toString().trim()) && v.isShown()) return v;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View f = findSendButtonIn(g.getChildAt(i), depth + 1, maxDepth);
                if (f != null) return f;
            }
        }
        return null;
    }

    private static void setupChatInput(EditText et) {
        if (!chatInputExpandEnabled) return;
        if (et == null || "ww_fullscreen_input".equals(et.getTag()) || !CHAT_INPUTS.add(et)) return;
        try {
            int type = et.getInputType();
            et.setSingleLine(false);
            et.setInputType(type | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
            ViewGroup.LayoutParams lp = et.getLayoutParams();
            int lineHeight = et.getLineHeight() + et.getPaddingTop() + et.getPaddingBottom();
            int originalHeight = (lp != null && lp.height > 0) ? Math.max(lp.height, lineHeight) : lineHeight;
            et.setFocusable(true);
            et.setFocusableInTouchMode(true);
            et.setMinLines(1);
            et.setMaxLines(6);
            et.setMinHeight(originalHeight);
            et.setMinimumHeight(originalHeight);
            et.setVerticalScrollBarEnabled(true);
            if (lp != null && lp.height != ViewGroup.LayoutParams.WRAP_CONTENT) {
                lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                et.setLayoutParams(lp);
            }
            installExpandButton(et);
            et.setOnTouchListener((v, event) -> {
                if (event.getAction() == android.view.MotionEvent.ACTION_UP) {
                    int w = et.getWidth();
                    if (w > 0 && event.getX() > w - dp(et.getContext(), 58) && event.getY() <= dp(et.getContext(), 34)) {
                        View b = CHAT_EXPAND_BUTTONS.get(et);
                        if (b != null && b.getVisibility() == View.VISIBLE) { b.performClick(); return true; }
                    }
                }
                return false;
            });
            et.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
                @Override public void afterTextChanged(android.text.Editable s) {
                    et.post(() -> {
                        try { updateExpandButton(et); et.requestLayout(); } catch (Throwable ignored) {}
                    });
                }
            });
            log("chat input expand setup class=" + et.getClass().getName() + " type=" + et.getInputType() + " focus=" + et.isFocusable() + "/" + et.isFocusableInTouchMode() + " minH=" + originalHeight + " lineH=" + et.getLineHeight());
        } catch (Throwable t) {
            log("chat input setup err " + t);
        }
    }

    private static void applyChatInputEnabled() {
        try {
            java.util.List<EditText> inputs = new java.util.ArrayList<>(CHAT_INPUTS);
            for (EditText et : inputs) {
                if (chatInputExpandEnabled) {
                    et.setSingleLine(false);
                    et.setMaxLines(6);
                    et.setVerticalScrollBarEnabled(true);
                    updateExpandButton(et);
                } else {
                    TextView button = CHAT_EXPAND_BUTTONS.get(et);
                    if (button != null) button.setVisibility(View.GONE);
                    et.setSingleLine(true);
                    et.setMaxLines(1);
                    et.setVerticalScrollBarEnabled(false);
                }
            }
            if (chatInputExpandEnabled && topActivity != null) {
                Activity activity = topActivity.get();
                if (activity != null) scanChatInputs(activity);
            }
        } catch (Throwable t) {
            log("chat input toggle err " + t);
        }
    }

    private static void hookActivityResume() {
        try {
            XposedBridge.hookAllMethods(Activity.class, "onResume", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    Activity activity = (Activity) param.thisObject;
                    topActivity = new WeakReference<>(activity);
                    trackActivity(activity);
                    try {
                        if ("MessageListActivity".equals(activity.getClass().getSimpleName()) && mainHandler != null) {
                            mainHandler.postDelayed(() -> scanChatInputs(activity), 800);
                            mainHandler.postDelayed(() -> {
                                if (!exitedInfoEnabled) return;
                                try {
                                    int id = activity.getResources().getIdentifier("jpj", "id", activity.getPackageName());
                                    if (id != 0) {
                                        android.view.View info = activity.findViewById(id);
                                        if (info != null) {
                                            info.setEnabled(true);
                                            info.setClickable(true);
                                            log("chat info btn enabled id=" + id + " listener=" + info.hasOnClickListeners());
                                        }
                                    }
                                } catch (Throwable t) {
                                    log("chat info enable err " + t);
                                }
                            }, 1000);
                        }
                    } catch (Throwable ignored) {
                    }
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
            if (name.endsWith("WaterMaskRelativeLayout")) {
                try {
                    XposedBridge.hookAllMethods(clazz, "setTextWaterMaskSeq", new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            try {
                                if (hideWatermark) XposedHelpers.setObjectField(param.thisObject, "g", null);
                            } catch (Throwable ignored) {
                            }
                        }
                    });
                    log("wm layout draw preserved " + name);
                } catch (Throwable ignored) {
                }
                continue;
            }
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
        if (name.endsWith("WaterMaskRelativeLayout") && root instanceof ViewGroup) {
            try {
                StringBuilder sb = new StringBuilder();
                ViewGroup wg = (ViewGroup) root;
                for (int i = 0; i < Math.min(8, wg.getChildCount()); i++) {
                    if (i > 0) sb.append(',');
                    sb.append(wg.getChildAt(i).getClass().getSimpleName());
                }
                if (WM_LOGGED.add("layout_children")) log("wm layout children " + sb);
            } catch (Throwable ignored) {
            }
        }
        if (!name.endsWith("WaterMaskRelativeLayout") && (name.contains(".WaterMask") || name.contains("HiddenWaterMask")
                || name.contains(".WaterMark"))) {
            if (hide) {
                if (!WM_LOGGED.contains(name)) { WM_LOGGED.add(name); log("wm hide " + name); }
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
                            if (!antiRevoke && !autoDownload) return;
                            try {
                                Object info = null;
                                if (param.getResult() != null && param.getResult().getClass().getName().contains("WwMessage$Message")) {
                                    info = param.getResult();
                                } else if (param.args != null && param.args.length > 0 && param.args[0] != null
                                        && param.args[0].getClass().getName().contains("WwMessage$Message")) {
                                    info = param.args[0];
                                }
                                if (info != null) {
                                    if (antiRevoke) handleMessage(info);
                                    if (autoDownload) maybeAutoDownload(info);
                                }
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

    private static void hookRecallIntercept() {
        String[][] targets = {
                {"com.tencent.weworklocal.foundation.logic.ConversationServiceDispatcher", "RevokeMessage"},
                {"com.tencent.weworklocal.foundation.logic.ConversationService", "RevokeMessage"},
                {"com.tencent.wework.foundation.logic.ConversationService", "RevokeMessage"}
        };
        for (String[] target : targets) {
            try {
                Class<?> clazz = XposedHelpers.findClassIfExists(target[0], appClassLoader);
                if (clazz == null) continue;
                XposedBridge.hookAllMethods(clazz, target[1], new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (!antiRevoke) return;
                        try {
                            Object arg = param.args != null && param.args.length > 0 ? param.args[0] : null;
                            Object info = extractMessageObject(arg);
                            long id = info != null ? getLong(info, "id") : 0;
                            long remoteId = info != null ? getLong(info, "remoteId") : 0;
                            long convId = info != null ? getLong(info, "conversationId") : 0;
                            if (remoteId != 0) RESTORED_REVOKED.add(remoteId);
                            if (id != 0) RESTORED_REVOKED.add(id);
                            saveRecalledIds();
                            log("recall intercepted id=" + id + " remote=" + remoteId + " conv=" + convId);
                            param.setResult(null);
                        } catch (Throwable t) {
                            log("recall intercept err " + t);
                            param.setResult(null);
                        }
                    }
                });
                log("recall hook " + target[0] + "." + target[1]);
            } catch (Throwable t) {
                log("recall hook err " + target[0] + " " + t);
            }
        }
    }

    private static void hookIncomingRecall() {
        hookIncomingRecall("com.tencent.wework.msg.model.ConversationEngine$8", "onMessageUpdate");
        hookIncomingRecall("com.tencent.wework.msg.model.MessageItem", "onMsgUpdate");
        hookIncomingRecall("com.tencent.wework.foundation.model.Message$2", "onMsgUpdate");
        hookIncomingRecall("com.tencent.weworklocal.foundation.model.Conversation$2", "onMessageUpdate");
        hookIncomingRecall("com.tencent.weworklocal.foundation.model.Conversation$3", "onMessageUpdate");
        hookIncomingRecall("com.tencent.wework.foundation.model.Conversation$2", "onMessageUpdate");
        hookRecallPredicates();
    }

    private static void hookRecallPredicates() {
        try {
            Class<?>[] classes = new Class<?>[]{
                    XposedHelpers.findClassIfExists("com.tencent.wework.msg.model.MessageItem", appClassLoader),
                    XposedHelpers.findClassIfExists("com.tencent.wework.msg.model.RevokableMessageItem", appClassLoader)
            };
            for (Class<?> c : classes) {
                if (c == null) continue;
                for (String name : new String[]{"isRevokeNotrace", "isRevoked"}) {
                    XposedBridge.hookAllMethods(c, name, new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            if (!antiRevoke) return;
                            try {
                                Object result = param.getResult();
                                if (!(result instanceof Boolean) || !((Boolean) result)) return;
                                Object info = null;
                                if (param.args != null) {
                                    for (Object arg : param.args) {
                                        Object candidate = extractMessageObject(arg);
                                        if (candidate != null) { info = candidate; break; }
                                    }
                                }
                                if (info != null) {
                                    long id = getLong(info, "id");
                                    long remote = getLong(info, "remoteId");
                                    boolean cached = (id != 0 && RESTORED_REVOKED.contains(id))
                                            || (remote != 0 && RESTORED_REVOKED.contains(remote));
                                    if (cached) {
                                        if (PRED_LOGGED.add(name + ":" + id + ":" + remote)) {
                                            log("recall predicate force false " + name + " id=" + id + " remote=" + remote);
                                        }
                                        param.setResult(false);
                                        return;
                                    }
                                }
                            } catch (Throwable t) {
                                log("recall predicate err " + t);
                            }
                        }
                    });
                }
            }
            log("recall predicate hooks installed");
        } catch (Throwable t) {
            log("recall predicate hook err " + t);
        }
    }

    private static void hookIncomingRecall(String className, String methodName) {
        try {
            Class<?> clazz = XposedHelpers.findClassIfExists(className, appClassLoader);
            if (clazz == null) {
                log("incoming recall class missing " + className);
                return;
            }
            XposedBridge.hookAllMethods(clazz, methodName, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (!antiRevoke) return;
                    try {
                        StringBuilder argDesc = new StringBuilder();
                        if (param.args != null) {
                            for (Object a : param.args) argDesc.append(a == null ? "null" : a.getClass().getName()).append(";");
                        }
                        if (className.contains("Conversation") || className.contains("$8")) {
                            log("incoming call " + className + "." + methodName + " args=" + argDesc);
                        }
                        Object info = null;
                        if (param.args != null) {
                            for (Object arg : param.args) {
                                Object candidate = extractMessageObject(arg);
                                if (candidate != null) {
                                    info = candidate;
                                    break;
                                }
                            }
                        }
                        if (info == null) return;
                        boolean revoked = false;
                        try {
                            revoked = XposedHelpers.getBooleanField(info, "dbMsgRevoked");
                        } catch (Throwable ignored) {
                        }
                        int flag = getInt(info, "flag");
                        boolean revokeFlag = (flag & 0x08000000) != 0 || (flag & 0x20) != 0;
                        revoked = revoked || revokeFlag;
                        long id = getLong(info, "id");
                        long remoteId = getLong(info, "remoteId");
                        long convId = getLong(info, "conversationId");
                        long seq = getLong(info, "seq");
                        int type = getInt(info, "contentType");
                        if (className.endsWith("$8") || revoked) {
                            log("incoming probe " + className + "." + methodName
                                    + " id=" + id + " remote=" + remoteId + " flag="
                                    + Integer.toHexString(flag) + " revoked=" + revoked
                                    + " type=" + type);
                        }
                        if (!revoked) return;
                        log("incoming recall target id=" + id + " remote=" + remoteId
                                + " conv=" + convId + " seq=" + seq + " type=" + type);
                        cacheMessageFields(info);
                        if (remoteId != 0) RESTORED_REVOKED.add(remoteId);
                        if (id != 0) RESTORED_REVOKED.add(id);
                        saveRecalledIds();
                        log("incoming recall observed id=" + id + " remote=" + remoteId
                                + " via=" + className + "." + methodName + " (native prompt allowed)");
                    } catch (Throwable t) {
                        log("incoming recall err " + className + "." + methodName + " " + t);
                    }
                }
            });
            log("incoming recall hook " + className + "." + methodName);
        } catch (Throwable t) {
            log("incoming recall hook err " + className + "." + methodName + " " + t);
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
        MsgCache existing = find(keys);
        boolean wasRestored = (id != 0 && RESTORED_REVOKED.contains(id))
                || (remoteId != 0 && RESTORED_REVOKED.contains(remoteId));
        if (!revoked && wasRestored && existing != null) {
            long syncKey = remoteId != 0 ? remoteId : id;
            if (syncKey != 0 && !SYNC_RESTORED.add(syncKey)) return;
            try {
                applyCachedMessage(info, existing);
                if (remoteId != 0) RESTORED_REVOKED.add(remoteId);
                if (id != 0) RESTORED_REVOKED.add(id);
                saveRecalledIds();
                log("sync guard restore " + remoteId + "/" + id);
            } catch (Throwable t) {
                log("sync guard err " + t);
            }
            return;
        }
        if (!revoked && existing != null) return;
        if (!revoked && id == 0 && remoteId == 0 && seq == 0) return;

        if (revoked) {
            cacheMessageFields(info);
            if (remoteId != 0) RESTORED_REVOKED.add(remoteId);
            if (id != 0) RESTORED_REVOKED.add(id);
            saveRecalledIds();
            if (PROMPT_LOGONCE.add(remoteId + "/" + id)) {
                log("revoked prompt kept " + remoteId + "/" + id);
            }
            return;
        }

        try {
            MsgCache c = new MsgCache();
            c.content = (byte[]) XposedHelpers.getObjectField(info, "content");
            c.contentType = getInt(info, "contentType");
            c.flag = getInt(info, "flag") & ~0x20 & ~0x08000000;
            c.extraContent = cloneObject(XposedHelpers.getObjectField(info, "extraContent"));
            c.extras = cloneObject(XposedHelpers.getObjectField(info, "extras"));
            c.appinfo = (byte[]) XposedHelpers.getObjectField(info, "appinfo");
            c.url = (String) XposedHelpers.getObjectField(info, "url");
            c.id = id;
                c.remoteId = remoteId;
                c.convId = convId;
                c.seq = seq;
                c.sendTime = getLong(info, "sendTime");
            c.senderId = getLong(info, "sender");
            if (c.content == null && c.contentType == 0) return;
            boolean isNew = find(keys) == null;
            synchronized (CACHE) {
                for (String k : keys) CACHE.put(k, c);
            }
            if (isNew) {
                scheduleSaveCache();
                log("cached msg " + remoteId + "/" + id + " type=" + c.contentType + " size=" + CACHE.size());
            }
        } catch (Throwable t) {
            log("cache err " + t);
        }
    }

    private static void maybeAutoDownload(Object info) {
        maybeAutoDownload(info, false);
    }

    private static void maybeAutoDownload(Object info, boolean fromView) {
        String key = null;
        try {
            if (info == null || !autoDownload) return;
            if (XposedHelpers.getBooleanField(info, "dbMsgRevoked")) return;
            int contentType = getInt(info, "contentType");
            if (contentType != 15 && contentType != 48 && contentType != 17) return;
            long id = getLong(info, "id");
            long remoteId = getLong(info, "remoteId");
            long seq = getLong(info, "seq");
            if (id == 0 && remoteId == 0 && seq == 0) return;
            long convId = getLong(info, "conversationId");
            long sendTime = getLong(info, "sendTime");
            if (sendTime <= 0) {
                if (!fromView) return;
                sendTime = System.currentTimeMillis();
            }
            if (sendTime < 100000000000L) sendTime *= 1000L;
            long cutoff = System.currentTimeMillis() - autoDownloadDays * 24L * 3600L * 1000L;
            if (sendTime < cutoff) return;
            key = convId + ":" + remoteId + ":" + id + ":" + seq;
            if (DL_DONE.contains(key) || !DL_INFLIGHT.add(key)) return;
            byte[] content = (byte[]) XposedHelpers.getObjectField(info, "content");
            if (content == null || content.length == 0) {
                DL_INFLIGHT.remove(key);
                return;
            }
            final String fk = key;
            final byte[] fc = content;
            final long fid = id;
            final int fct = contentType;
            DOWNLOAD_IO.execute(() -> {
                try {
                    if (fct == 15) downloadFileMessage(fc, fk, fid);
                    else downloadMediaMessage(fc, fk, fid, fct);
                } catch (Throwable t) {
                    log("autodl err " + t);
                } finally {
                    DL_INFLIGHT.remove(fk);
                }
            });
        } catch (Throwable t) {
            if (key != null) DL_INFLIGHT.remove(key);
            log("autodl maybe err " + t);
        }
    }

    private static void downloadFileMessage(byte[] content, String key, long msgId) {
        try {
            Class<?> fmClass = null;
            String[] names = {
                    "com.tencent.wework.foundation.model.pb.WwRichmessage$FileMessage",
                    "com.tencent.weworklocal.foundation.model.pb.WwRichmessage$FileMessage",
                    "com.tencent.wework.foundation.model.pb.WwRichMessage$FileMessage"
            };
            for (String n : names) {
                fmClass = XposedHelpers.findClassIfExists(n, appClassLoader);
                if (fmClass != null) break;
            }
            if (fmClass == null) {
                log("autodl FileMessage missing");
                return;
            }
            Object fm = XposedHelpers.callStaticMethod(fmClass, "parseFrom", content);
            if (fm == null) {
                log("autodl parse null");
                return;
            }
            String fileId = bytesToString(getFieldSafe(fm, "fileId"));
            if (fileId.isEmpty()) fileId = bytesToString(getFieldSafe(fm, "wwFileid"));
            String fileName = bytesToString(getFieldSafe(fm, "fileName"));
            if (fileName.isEmpty()) fileName = "file_" + msgId;
            long size = getLong(fm, "size");
            if (size > 0 && size > maxFileMb * 1024L * 1024L) {
                log("autodl skip big " + size + " " + fileName);
                DL_DONE.add(key);
                return;
            }
            if (wifiOnly && !isWifiConnected()) {
                log("autodl skip no-wifi " + fileName);
                return;
            }
            byte[] aesKey = (byte[]) getFieldSafe(fm, "aesKey");
            byte[] encryptKey = (byte[]) getFieldSafe(fm, "encryptKey");
            byte[] randomKey = (byte[]) getFieldSafe(fm, "randomKey");
            byte[] sessionId = (byte[]) getFieldSafe(fm, "sessionId");
            String fileUrl = bytesToString(getFieldSafe(fm, "url"));
            String sourcePath = bytesToString(getFieldSafe(fm, "path"));
            File dir = new File(appContext.getFilesDir(), "autodl");
            if (!dir.exists()) dir.mkdirs();
            File out = new File(dir, safeFileName(fileName));
            if (out.exists() && size > 0 && out.length() == size) {
                log("autodl exists " + out.getAbsolutePath());
                DL_DONE.add(key);
                return;
            }
            if (out.exists()) out = new File(dir, msgId + "_" + safeFileName(fileName));
            String savePath = out.getAbsolutePath();
            String tag = "autodl/" + msgId;
            byte[] mediaKey = protoBytes(content, 8);
            Object downloadCb = newMediaCallback(
                    "com.tencent.weworklocal.foundation.callback.IWWFileDownloadCallback", tag, out, mediaKey);
            Object progressCb = newCallback(
                    "com.tencent.wework.foundation.api.callback.IFtnProgressCallback", tag + "/progress");
            Class<?> p69Class = Class.forName("p69", false, appClassLoader);
            Object p69 = XposedHelpers.callStaticMethod(p69Class, "O");
            if (fileUrl.isEmpty()) {
                XposedHelpers.callMethod(p69, "p", fileId, aesKey, 0, size,
                        savePath, encryptKey, randomKey, sessionId, downloadCb, progressCb);
                log("autodl start p " + fileId + " " + size + " -> " + savePath);
            } else {
                XposedHelpers.callMethod(p69, "q", fileId, size, sourcePath, fileUrl,
                        savePath, aesKey, downloadCb, progressCb);
                log("autodl start q " + fileId + " " + size + " -> " + savePath);
            }
            DL_DONE.add(key);
            if (DL_DONE.size() > 2000) DL_DONE.clear();
        } catch (Throwable t) {
            log("autodl call err " + t);
        }
    }

    private static void downloadMediaMessage(byte[] content, String key, long msgId, int contentType) {
        try {
            String fileId = contentType == 48 ? protoString(content, 1) : protoString(content, 2);
            String fileName = contentType == 48 ? protoString(content, 2) : protoString(content, 20);
            long size = contentType == 48 ? protoLong(content, 4) : protoLong(content, 3);
            if (fileName.isEmpty()) {
                String path = protoString(content, 1);
                int slash = Math.max(path.lastIndexOf('/'), path.lastIndexOf('\\'));
                fileName = slash >= 0 ? path.substring(slash + 1) : path;
            }
            if (fileName.isEmpty()) fileName = (contentType == 48 ? "image_" : "video_") + msgId;
            if (fileId.isEmpty()) {
                log("autodl media no-fileid " + contentType + " " + fileName);
                return;
            }
            if (size > 0 && size > maxFileMb * 1024L * 1024L) {
                log("autodl skip big " + size + " " + fileName);
                DL_DONE.add(key);
                return;
            }
            if (wifiOnly && !isWifiConnected()) {
                log("autodl skip no-wifi " + fileName);
                return;
            }
            File dir = new File(appContext.getFilesDir(), "autodl");
            if (!dir.exists()) dir.mkdirs();
            File out = new File(dir, safeFileName(fileName));
            if (out.exists() && size > 0 && out.length() == size) {
                log("autodl exists " + out.getAbsolutePath());
                DL_DONE.add(key);
                return;
            }
            if (out.exists()) out = new File(dir, msgId + "_" + safeFileName(fileName));
            String savePath = out.getAbsolutePath();
            String tag = "autodl/" + msgId;
            byte[] mediaKey = protoBytes(content, 8);
            byte[] mediaEncrypt = protoBytes(content, contentType == 48 ? 10 : 9);
            Object downloadCb = newMediaCallback(
                    "com.tencent.weworklocal.foundation.callback.IWWFileDownloadCallback", tag, out, mediaKey);
            Object progressCb = newCallback(
                    "com.tencent.wework.foundation.api.callback.IFtnProgressCallback", tag + "/progress");
            Class<?> p69Class = Class.forName("p69", false, appClassLoader);
            Object p69 = XposedHelpers.callStaticMethod(p69Class, "O");
            byte[] empty = new byte[0];
            XposedHelpers.callMethod(p69, "p", fileId, mediaKey, 0, size,
                    savePath, mediaEncrypt, empty, empty, downloadCb, progressCb);
            log("autodl media start " + contentType + " " + fileId + " " + size + " -> " + savePath);
            DL_DONE.add(key);
            if (DL_DONE.size() > 2000) DL_DONE.clear();
        } catch (Throwable t) {
            log("autodl media err " + t);
        }
    }

    private static String protoString(byte[] data, int wanted) {
        try {
            int i = 0;
            while (i < data.length) {
                int tag = 0, shift = 0, b;
                do { b = data[i++] & 255; tag |= (b & 127) << shift; shift += 7; } while ((b & 128) != 0 && i < data.length);
                int field = tag >>> 3, wire = tag & 7;
                if (wire == 0) {
                    do { b = data[i++] & 255; } while ((b & 128) != 0 && i < data.length);
                } else if (wire == 2) {
                    int len = 0; shift = 0;
                    do { b = data[i++] & 255; len |= (b & 127) << shift; shift += 7; } while ((b & 128) != 0 && i < data.length);
                    if (len < 0 || i + len > data.length) return "";
                    if (field == wanted) return bytesToString(java.util.Arrays.copyOfRange(data, i, i + len));
                    i += len;
                } else if (wire == 5) {
                    i += 4;
                } else if (wire == 1) {
                    i += 8;
                } else {
                    return "";
                }
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    private static byte[] protoBytes(byte[] data, int wanted) {
        try {
            int i = 0;
            while (i < data.length) {
                int tag = 0, shift = 0, b;
                do { b = data[i++] & 255; tag |= (b & 127) << shift; shift += 7; } while ((b & 128) != 0 && i < data.length);
                int field = tag >>> 3, wire = tag & 7;
                if (wire == 0) {
                    do { b = data[i++] & 255; } while ((b & 128) != 0 && i < data.length);
                } else if (wire == 2) {
                    int len = 0; shift = 0;
                    do { b = data[i++] & 255; len |= (b & 127) << shift; shift += 7; } while ((b & 128) != 0 && i < data.length);
                    if (len < 0 || i + len > data.length) return new byte[0];
                    if (field == wanted) return java.util.Arrays.copyOfRange(data, i, i + len);
                    i += len;
                } else if (wire == 5) {
                    i += 4;
                } else if (wire == 1) {
                    i += 8;
                } else {
                    return new byte[0];
                }
            }
        } catch (Throwable ignored) {
        }
        return new byte[0];
    }

    private static long protoLong(byte[] data, int wanted) {
        try {
            int i = 0;
            while (i < data.length) {
                int tag = 0, shift = 0, b;
                do { b = data[i++] & 255; tag |= (b & 127) << shift; shift += 7; } while ((b & 128) != 0 && i < data.length);
                int field = tag >>> 3, wire = tag & 7;
                if (wire == 0) {
                    long v = 0; shift = 0;
                    do { b = data[i++] & 255; v |= (long) (b & 127) << shift; shift += 7; } while ((b & 128) != 0 && i < data.length);
                    if (field == wanted) return v;
                } else if (wire == 2) {
                    int len = 0; shift = 0;
                    do { b = data[i++] & 255; len |= (b & 127) << shift; shift += 7; } while ((b & 128) != 0 && i < data.length);
                    if (len < 0 || i + len > data.length) return 0;
                    i += len;
                } else if (wire == 5) {
                    i += 4;
                } else if (wire == 1) {
                    i += 8;
                } else {
                    return 0;
                }
            }
        } catch (Throwable ignored) {
        }
        return 0;
    }

    private static Object newCallback(String interfaceName, final String tag) {
        try {
            Class<?> iface = Class.forName(interfaceName, false, appClassLoader);
            return Proxy.newProxyInstance(iface.getClassLoader(), new Class<?>[]{iface},
                    new InvocationHandler() {
                        @Override
                        public Object invoke(Object proxy, Method method, Object[] args) {
                            String name = method.getName();
                            if ("toString".equals(name)) return tag;
                            if ("hashCode".equals(name)) return System.identityHashCode(proxy);
                            if ("equals".equals(name)) return proxy == (args != null && args.length > 0 ? args[0] : null);
                            String lower = name.toLowerCase();
                            if (!lower.contains("progress")) {
                                log(tag + " cb " + name + (args == null ? "" : " args=" + args.length));
                            }
                            Class<?> rt = method.getReturnType();
                            if (rt == boolean.class) return false;
                            if (rt == int.class) return 0;
                            if (rt == long.class) return 0L;
                            if (rt == float.class) return 0f;
                            if (rt == double.class) return 0d;
                            if (rt == short.class) return (short) 0;
                            if (rt == byte.class) return (byte) 0;
                            if (rt == char.class) return (char) 0;
                            return null;
                        }
                    });
        } catch (Throwable t) {
            log("autodl proxy err " + interfaceName + " " + t);
            return null;
        }
    }

    private static Object newMediaCallback(String interfaceName, final String tag,
                                           final File out, final byte[] key) {
        try {
            Class<?> iface = Class.forName(interfaceName, false, appClassLoader);
            return Proxy.newProxyInstance(iface.getClassLoader(), new Class<?>[]{iface},
                    new InvocationHandler() {
                        @Override
                        public Object invoke(Object proxy, Method method, Object[] args) {
                            String name = method.getName();
                            if ("toString".equals(name)) return tag;
                            if ("hashCode".equals(name)) return System.identityHashCode(proxy);
                            if ("equals".equals(name)) return proxy == (args != null && args.length > 0 ? args[0] : null);
                            String lower = name.toLowerCase();
                            if (lower.contains("result") || lower.contains("complete")) {
                                try { decryptMediaFile(out, key); } catch (Throwable t) { log("decrypt err " + t); }
                            }
                            if (!lower.contains("progress")) log(tag + " cb " + name + (args == null ? "" : " args=" + args.length));
                            Class<?> rt = method.getReturnType();
                            if (rt == boolean.class) return false;
                            if (rt == int.class) return 0;
                            if (rt == long.class) return 0L;
                            if (rt == float.class) return 0f;
                            if (rt == double.class) return 0d;
                            if (rt == short.class) return (short) 0;
                            if (rt == byte.class) return (byte) 0;
                            if (rt == char.class) return (char) 0;
                            return null;
                        }
                    });
        } catch (Throwable t) {
            log("autodl media proxy err " + interfaceName + " " + t);
            return null;
        }
    }

    private static void decryptMediaFile(File file, byte[] key) throws Exception {
        if (file == null || !file.exists() || key == null || key.length != 16) return;
        byte[] head = new byte[8];
        try (java.io.FileInputStream in = new java.io.FileInputStream(file)) {
            if (in.read(head) < 8) return;
        }
        if ((head[0] & 255) == 0x89 && head[1] == 'P' && head[2] == 'N' && head[3] == 'G'
                && head[4] == '\r' && head[5] == '\n' && head[6] == 0x1a && head[7] == '\n') return;
        if ((head[0] & 255) == 0xFF && (head[1] & 255) == 0xD8 && (head[2] & 255) == 0xFF) return;
        if (head[0] == 'G' && head[1] == 'I' && head[2] == 'F' && head[3] == '8') return;
        if (head[0] == 'B' && head[1] == 'M') return;
        if (head[0] == 'R' && head[1] == 'I' && head[2] == 'F' && head[3] == 'F') return;
        if (head[4] == 'f' && head[5] == 't' && head[6] == 'y' && head[7] == 'p') return;
        File tmp = new File(file.getParentFile(), file.getName() + ".dec");
        try {
            javax.crypto.Cipher cipher = javax.crypto.Cipher.getInstance("AES/CBC/PKCS5Padding");
            javax.crypto.spec.SecretKeySpec sk = new javax.crypto.spec.SecretKeySpec(key, "AES");
            cipher.init(javax.crypto.Cipher.DECRYPT_MODE, sk, new javax.crypto.spec.IvParameterSpec(key));
            try (java.io.InputStream in = new java.io.FileInputStream(file);
                 java.io.OutputStream out = new java.io.FileOutputStream(tmp)) {
                byte[] buf = new byte[65536];
                int n;
                while ((n = in.read(buf)) > 0) out.write(cipher.update(buf, 0, n));
                byte[] last = cipher.doFinal();
                if (last != null) out.write(last);
            }
            if (tmp.length() > 0) {
                if (!file.delete() || !tmp.renameTo(file)) {
                    log("decrypt rename failed " + file);
                } else {
                    log("decrypt ok " + file.getName() + " " + file.length());
                }
            }
        } finally {
            if (tmp.exists()) tmp.delete();
        }
    }

    private static boolean isWifiConnected() {
        try {
            ConnectivityManager cm = (ConnectivityManager) appContext.getSystemService(Context.CONNECTIVITY_SERVICE);
            NetworkInfo ni = cm == null ? null : cm.getActiveNetworkInfo();
            return ni != null && ni.isConnected() && ni.getType() == ConnectivityManager.TYPE_WIFI;
        } catch (Throwable t) {
            return true;
        }
    }

    private static String safeFileName(String name) {
        if (name == null) return "file";
        String s = name.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_").trim();
        if (s.isEmpty()) s = "file";
        if (s.length() > 120) s = s.substring(0, 120);
        return s;
    }

    private static String bytesToString(byte[] raw) {
        if (raw == null || raw.length == 0) return "";
        try {
            return new String(raw, StandardCharsets.UTF_8).trim();
        } catch (Throwable t) {
            return "";
        }
    }

    private static String bytesToString(Object raw) {
        if (raw == null) return "";
        if (raw instanceof byte[]) return bytesToString((byte[]) raw);
        return String.valueOf(raw).trim();
    }

    private static Object getFieldSafe(Object o, String field) {
        try {
            return XposedHelpers.getObjectField(o, field);
        } catch (Throwable t) {
            return null;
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
            // Do not suppress markRevoked/isRevoked: the native recall prompt must
            // render (and cover the original row). Original content is preserved in
            // MsgCache/RESTORED_REVOKED and restored by the sync guard instead.
            log("revoked ui hooks installed");
        } catch (Throwable t) {
            log("revoked ui hook err " + t);
        }
    }

    private static void hookRevokeNotice() {
        try {
            final Class<?> clazz = XposedHelpers.findClassIfExists(
                    "com.tencent.wework.msg.views.MessageListBaseItemView", appClassLoader);
            if (clazz == null) {
                log("revoke notice base view missing");
                return;
            }
            messageBaseViewClass = clazz;
            View.OnAttachStateChangeListener attach = new View.OnAttachStateChangeListener() {
                @Override
                public void onViewAttachedToWindow(final View v) {
                    maybeAddRestoredNotice(v);
                }

                @Override
                public void onViewDetachedFromWindow(View v) {
                    if (v instanceof ViewGroup) {
                        ViewGroup vg = (ViewGroup) v;
                        View old = vg.findViewWithTag("ww_revoked_notice");
                        if (old != null) removeRevokedNotice(vg, old);
                    }
                }
            };
            XposedBridge.hookAllConstructors(clazz, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!(param.thisObject instanceof View)) return;
                    View v = (View) param.thisObject;
                    v.addOnAttachStateChangeListener(attach);
                    maybeAddRestoredNotice(v);
                }
            });
            XposedBridge.hookAllMethods(clazz, "setMessageItem", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (param.args != null && param.args.length > 0) {
                        restoreMessageIfNeeded(param.args[0], "base setMessageItem");
                    }
                }

                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.thisObject instanceof View) {
                        maybeAutoDownloadFromView((View) param.thisObject);
                        maybeAddRestoredNotice((View) param.thisObject);
                    }
                }
            });
            try {
                Class<?> revokedView = XposedHelpers.findClassIfExists(
                        "com.tencent.wework.msg.views.MessageListRevokedMessageItemView", appClassLoader);
                if (revokedView != null) {
                    XposedBridge.hookAllMethods(revokedView, "setMessageItem", new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            if (param.args != null && param.args.length > 0) {
                                restoreMessageIfNeeded(param.args[0], "revoked setMessageItem");
                            }
                        }
                    });
                }
            } catch (Throwable t) {
                log("native revoked view hook err " + t);
            }
            log("revoke notice hooks installed");
        } catch (Throwable t) {
            log("revoke notice hook err " + t);
        }
    }

    private static void maybeAddRestoredNotice(View view) {
        if (!antiRevoke || !(view instanceof ViewGroup)) return;
        ViewGroup vg = (ViewGroup) view;
        try {
            Object item = null;
            try {
                item = XposedHelpers.callMethod(view, "getMessageItem");
            } catch (Throwable ignored) {
            }
            long remoteId = 0;
            long id = 0;
            Object raw = item != null ? XposedHelpers.getObjectField(item, "t2") : null;
            if (raw != null) {
                remoteId = getLong(raw, "remoteId");
                id = getLong(raw, "id");
                // Keep revoked flag for native prompt rendering; original text comes from cache.
            }
            long viewId = getLong(view, "y");
            long viewRemote = getLong(view, "v");
            String rowClassName = view.getClass().getSimpleName();
            if (rowClassName.contains("InfoItemView")) return;
            long matchId = remoteId != 0 ? remoteId : viewRemote;
            long matchLocal = id != 0 ? id : viewId;
            boolean revoked = (remoteId != 0 && RESTORED_REVOKED.contains(remoteId))
                    || (id != 0 && RESTORED_REVOKED.contains(id))
                    || (viewRemote != 0 && RESTORED_REVOKED.contains(viewRemote))
                    || (viewId != 0 && RESTORED_REVOKED.contains(viewId));
            if (!revoked && raw != null) {
                int flag = getInt(raw, "flag");
                revoked = (flag & 0x20) != 0 || (flag & 0x08000000) != 0;
            }
            if ((matchId != 0 || matchLocal != 0)
                    && NOTICE_VIEW_DUMPED.add(System.identityHashCode(view))) {
                log("notice view " + view.getClass().getSimpleName()
                        + " t2=" + remoteId + "/" + id
                        + " field=" + viewRemote + "/" + viewId
                        + " revoked=" + revoked);
            }
            if (revoked && NOTICE_LOGGED.add(matchId)) {
                log("notice candidate " + matchId + "/" + matchLocal
                        + " view=" + view.getClass().getName());
            }
            String viewName = view.getClass().getSimpleName();
            if (!viewName.contains("Revoked")) {
                rememberSender(view, item, raw, matchId, matchLocal);
            }
            if (!revoked && (viewName.contains("Revoked"))
                    && (matchId != 0 || matchLocal != 0)) {
                revoked = true;
            }
            if (revoked && viewName.contains("Revoked")) {
                if (matchId != 0) NATIVE_PROMPT_IDS.add(matchId);
                if (matchLocal != 0) NATIVE_PROMPT_IDS.add(matchLocal);
                applyNativeNoticeRow(vg, item, raw, matchId, matchLocal);
                return;
            }
            View old = vg.findViewWithTag("ww_revoked_notice");
            final long highlightId = matchId != 0 ? matchId : matchLocal;
            boolean revealed = highlightId != 0 && NOTICE_REVEALED.contains(highlightId);
            if (!revoked) {
                removeRevokedNotice(vg, old);
                return;
            }
            if (old != null && revealed) {
                old.setVisibility(View.VISIBLE);
                old.setAlpha(0.35f);
                restoreOriginalChildren(vg);
                return;
            }
            if (old != null && old.getVisibility() == View.VISIBLE) {
                old.setAlpha(1f);
                return;
            }
            if (old != null) {
                removeRevokedNotice(vg, old);
            }
            TextView notice = new TextView(vg.getContext());
            notice.setText(noticeText(view.getContext(), item, raw, matchId, matchLocal));
            notice.setTextColor(0xFF666666);
            notice.setTextSize(14f);
            notice.setGravity(android.view.Gravity.CENTER);
            int pad = (int) (24 * vg.getResources().getDisplayMetrics().density);
            notice.setPadding(0, pad, 0, pad);
            notice.setBackgroundColor(0xFFFFFFFF);
            notice.setTag("ww_revoked_notice");
            notice.setClickable(true);
            notice.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(final View v) {
                    try {
                        boolean nowRevealed = NOTICE_REVEALED.contains(highlightId);
                        if (nowRevealed) {
                            NOTICE_REVEALED.remove(highlightId);
                            v.setVisibility(View.VISIBLE);
                            v.setAlpha(1f);
                            restoreOriginalChildren(vg);
                            hideOriginalChildren(vg);
                            log("toggle cover " + highlightId);
                            return;
                        }
                        NOTICE_REVEALED.add(highlightId);
                        restoreOriginalChildren(vg);
                        v.setVisibility(View.VISIBLE);
                        v.setAlpha(0.35f);
                        log("toggle fade " + highlightId);
                    } catch (Throwable t) {
                        log("highlight err " + t);
                    }
                }
            });
            restoreOriginalChildren(vg);
            notice.setAlpha(1f);
            RelativeLayout.LayoutParams lp = new RelativeLayout.LayoutParams(
                    RelativeLayout.LayoutParams.MATCH_PARENT,
                    RelativeLayout.LayoutParams.MATCH_PARENT);
            int pl = vg.getPaddingLeft();
            int pt = vg.getPaddingTop();
            int pr = vg.getPaddingRight();
            int pb = vg.getPaddingBottom();
            if (pl != 0 || pt != 0 || pr != 0 || pb != 0) {
                vg.setClipChildren(false);
                vg.setClipToPadding(false);
                lp.setMargins(-pl, -pt, -pr, -pb);
            }
            vg.addView(notice, lp);
            hideOriginalChildren(vg);
            log("notice added " + highlightId);
        } catch (Throwable t) {
            log("notice err " + t);
        }
    }

    private static volatile long SELF_ID = 0L;

    private static String findSenderNameById(long senderId) {
        if (senderId == 0) return null;
        synchronized (CACHE) {
            for (MsgCache c : CACHE.values()) {
                if (c != null && c.senderId == senderId && c.senderName != null
                        && !c.senderName.isEmpty()) return c.senderName;
            }
        }
        return null;
    }

    private static void rememberSender(View view, Object item, Object raw, long matchId, long matchLocal) {
        try {
            long senderId = 0;
            String senderName = null;
            if (raw != null) senderId = getLong(raw, "sender");
            String viewName = view != null ? view.getClass().getSimpleName() : "";
            if (item != null) {
                if (senderId == 0) {
                    try {
                        Object s = XposedHelpers.callMethod(item, "getSenderId");
                        if (s instanceof Number) senderId = ((Number) s).longValue();
                    } catch (Throwable ignored) {
                    }
                }
                for (String method : new String[]{"getSenderName", "getMessageItemName", "getName"}) {
                    try {
                        Object n = XposedHelpers.callMethod(item, method);
                        if (n instanceof String && !((String) n).isEmpty()) {
                            senderName = (String) n;
                            break;
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }
            if (view != null) {
                if (senderId == 0) {
                    for (String method : new String[]{"getSenderId"}) {
                        try {
                            Object s = XposedHelpers.callMethod(view, method);
                            if (s instanceof Number) senderId = ((Number) s).longValue();
                        } catch (Throwable ignored) {
                        }
                    }
                }
                if (senderName == null || senderName.isEmpty()) {
                    for (String method : new String[]{"getSenderName", "getMessageItemName", "getName"}) {
                        try {
                            Object n = XposedHelpers.callMethod(view, method);
                            if (n instanceof String && !((String) n).isEmpty()) {
                                senderName = (String) n;
                                break;
                            }
                        } catch (Throwable ignored) {
                        }
                    }
                }
                if (senderName == null || senderName.isEmpty()) {
                    try {
                        Object tv = XposedHelpers.callMethod(view, "getSenderNameView");
                        if (tv instanceof android.widget.TextView) {
                            CharSequence cs = ((android.widget.TextView) tv).getText();
                            if (cs != null && cs.length() > 0) senderName = cs.toString();
                        }
                    } catch (Throwable ignored) {
                    }
                }
                if (senderName == null || senderName.isEmpty()) {
                    senderName = findNameInView(view);
                }
            }
            if (senderId != 0 && viewName.contains("Outgoing")) SELF_ID = senderId;
            log("remember sender view=" + viewName + " id=" + senderId + " name=" + senderName);
            if (senderId == 0 && senderName == null) return;
            boolean changed = false;
            synchronized (CACHE) {
                for (MsgCache c : CACHE.values()) {
                    if (c == null) continue;
                    if ((matchId != 0 && (c.remoteId == matchId || c.id == matchId))
                            || (matchLocal != 0 && (c.id == matchLocal || c.remoteId == matchLocal))) {
                        if (senderId != 0 && c.senderId == 0) {
                            c.senderId = senderId;
                            changed = true;
                        }
                        if (senderName != null && !senderName.isEmpty()
                                && (c.senderName == null || !senderName.equals(c.senderName))) {
                            c.senderName = senderName;
                            changed = true;
                        }
                    }
                }
            }
            if (changed) scheduleSaveCache();
        } catch (Throwable ignored) {
        }
    }

    private static String findNameInView(View view) {
        try {
            java.util.List<String> texts = new java.util.ArrayList<>();
            collectViewTexts(view, texts);
            StringBuilder all = new StringBuilder();
            for (String s : texts) all.append(s).append("|");
            log("remember texts " + view.getClass().getSimpleName() + " [" + all + "]");
            for (String raw : texts) {
                if (raw == null) continue;
                String s = raw.trim();
                if (s.isEmpty() || s.length() > 16) continue;
                if (s.matches("[0-9:：/\\-.\\s]+")) continue;
                if (s.equals("已读") || s.equals("未读") || s.equals("发送中")
                        || s.equals("正在输入") || s.contains("撤回")) continue;
                return s;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static void collectViewTexts(View v, java.util.List<String> out) {
        if (v == null || out.size() > 40) return;
        if (v instanceof android.widget.TextView) {
            CharSequence cs = ((android.widget.TextView) v).getText();
            if (cs != null) out.add(cs.toString());
        }
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) collectViewTexts(g.getChildAt(i), out);
        }
    }

    private static void maybeAutoDownloadFromView(View view) {
        if (!autoDownload) return;
        try {
            Object item = XposedHelpers.callMethod(view, "getMessageItem");
            Object raw = item != null ? XposedHelpers.getObjectField(item, "t2") : null;
            if (raw != null) maybeAutoDownload(raw, true);
        } catch (Throwable ignored) {
        }
    }

    private static void applyNativeNoticeRow(ViewGroup vg, Object item, Object raw,
                                             long matchId, long matchLocal) {
        try {
            if (vg.getVisibility() != View.VISIBLE) vg.setVisibility(View.VISIBLE);
        } catch (Throwable ignored) {
        }
        log("prompt ids " + matchId + "/" + matchLocal + " vg=" + vg.getClass().getSimpleName());
        View target = null;
        try {
            Object content = XposedHelpers.callMethod(vg, "getContentItemView");
            if (content instanceof View) {
                try {
                    Object tv = XposedHelpers.callMethod(content, "getContentTV");
                    if (tv instanceof View && isShown((View) tv)) target = (View) tv;
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
        if (target == null) target = findShownTextView(vg);
        if (target == null) target = findAttachedTextView(vg);
        if (target == null) target = findFirstTextView(vg);
        if (target == null) return;
        final View textView = target;
        final long highlightId = matchId != 0 ? matchId : matchLocal;
        String notice = noticeText(vg.getContext(), item, raw, matchId, matchLocal);
        if (notice == null || notice.trim().isEmpty()) notice = "你撤回了一条消息";
        String original = cachedMessageText(matchId, matchLocal);
        if (original == null || original.trim().isEmpty()) {
            original = contentText(item, raw);
        }
        if (original == null || original.isEmpty()) original = notice;
        final String originalText = original;
        final String noticeText = notice;
        log("native row " + vg.getClass().getSimpleName() + " target=" + textView.getClass().getSimpleName()
                + " attached=" + isAttached(textView) + " shown=" + isShown(textView)
                + " vgVis=" + vg.getVisibility() + " vgShown=" + isShown(vg)
                + " notice=" + noticeText + " original=" + originalText);
        if (!"ww_tree_logged".equals(vg.getTag(0x7f990003))) {
            vg.setTag(0x7f990003, "ww_tree_logged");
            dumpViewTree(vg, 0);
        }
        textView.setClickable(true);
        if (!"ww_revoked_native_text".equals(textView.getTag())) {
            textView.setTag("ww_revoked_native_text");
        }
        final String initialText = NOTICE_REVEALED.contains(highlightId) ? originalText : noticeText;
        if (!viewText(textView).equals(initialText)) {
            setViewContent(textView, initialText);
        }
        if (!"ww_native_logged".equals(textView.getTag(0x7f990001))) {
            textView.setTag(0x7f990001, "ww_native_logged");
            new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(new Runnable() {
                @Override
                public void run() {
                    try {
                        View parent = textView.getParent() instanceof View ? (View) textView.getParent() : null;
                        log("native row state vg=" + vg.getClass().getSimpleName()
                                + " vgVis=" + vg.getVisibility() + " vgSize=" + vg.getWidth() + "x" + vg.getHeight()
                                + " vgShown=" + isShown(vg)
                                + " attached=" + isAttached(textView) + " shown=" + isShown(textView)
                                + " tvVis=" + textView.getVisibility() + " tvSize=" + textView.getWidth() + "x" + textView.getHeight()
                                + " alpha=" + textView.getAlpha()
                                + " parent=" + (parent == null ? "null" : parent.getClass().getSimpleName())
                                + " parentVis=" + (parent == null ? "?" : parent.getVisibility())
                                + " text=" + viewText(textView));
                    } catch (Throwable ignored) {
                    }
                }
            }, 300);
        }
        textView.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (NOTICE_REVEALED.contains(highlightId)) {
                    NOTICE_REVEALED.remove(highlightId);
                    if (v instanceof TextView) restoreNoticeStyle((TextView) v, noticeText);
                    else {
                        setViewContent(v, noticeText);
                        v.setBackgroundColor(0x00000000);
                        v.setAlpha(1f);
                        v.setVisibility(View.VISIBLE);
                    }
                    hideRevealedOriginal(v.getRootView(), vg, originalText);
                    log("toggle cover " + highlightId);
                } else {
                    NOTICE_REVEALED.add(highlightId);
                    v.setVisibility(View.VISIBLE);
                    boolean shown = showRevealedOriginal(v.getRootView(), vg, originalText);
                    if (!shown && v instanceof TextView) {
                        applyOriginalBubble((TextView) v, originalText, noticeText.contains("你撤回"));
                    }
                    log("toggle reveal " + highlightId + " style=" + (shown ? "bubble" : "text"));
                }
            }
        });
        if (NOTICE_REVEALED.contains(highlightId)) {
            boolean shown = showRevealedOriginal(textView.getRootView(), vg, originalText);
            textView.setVisibility(View.VISIBLE);
            if (!shown && textView instanceof TextView) {
                applyOriginalBubble((TextView) textView, originalText, noticeText.contains("你撤回"));
            }
        } else {
            try {
                hideRevealedOriginal(textView.getRootView(), vg, originalText);
            } catch (Throwable ignored) {
            }
            if (textView instanceof TextView) restoreNoticeStyle((TextView) textView, noticeText);
            else {
                textView.setAlpha(1f);
                textView.setVisibility(View.VISIBLE);
                textView.setBackgroundColor(0x00000000);
            }
        }
    }

    private static boolean isAttached(View view) {
        if (view == null) return false;
        try {
            return view.isAttachedToWindow();
        } catch (Throwable ignored) {
            return view.getParent() != null;
        }
    }

    private static boolean isShown(View view) {
        if (view == null) return false;
        try {
            return view.isShown();
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static TextView findShownTextView(ViewGroup vg) {
        for (int i = 0; i < vg.getChildCount(); i++) {
            View child = vg.getChildAt(i);
            if (child instanceof TextView && isShown(child)) return (TextView) child;
            if (child instanceof ViewGroup) {
                TextView found = findShownTextView((ViewGroup) child);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static TextView findAttachedTextView(ViewGroup vg) {
        for (int i = 0; i < vg.getChildCount(); i++) {
            View child = vg.getChildAt(i);
            if (child instanceof TextView && isAttached(child)) return (TextView) child;
            if (child instanceof ViewGroup) {
                TextView found = findAttachedTextView((ViewGroup) child);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static void dumpClickableViews(View view, int depth) {
        if (view == null || depth > 14) return;
        if (view.isClickable() || !view.isEnabled() || view.getContentDescription() != null) {
            String id = "";
            try {
                if (view.getId() != View.NO_ID) id = view.getResources().getResourceEntryName(view.getId());
            } catch (Throwable ignored) {
            }
            log("click " + view.getClass().getSimpleName() + " id=" + id
                    + " click=" + view.isClickable() + " enabled=" + view.isEnabled()
                    + " vis=" + view.getVisibility() + " w=" + view.getWidth() + " h=" + view.getHeight()
                    + " desc=" + view.getContentDescription()
                    + (view instanceof TextView ? " text=" + ((TextView) view).getText() : ""));
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) dumpClickableViews(group.getChildAt(i), depth + 1);
        }
    }

    private static void dumpViewTree(View view, int depth) {
        if (depth > 8) return;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < depth; i++) sb.append("  ");
        sb.append(view.getClass().getSimpleName()).append(" vis=").append(view.getVisibility())
                .append(" size=").append(view.getWidth()).append("x").append(view.getHeight());
        if (view instanceof TextView) sb.append(" text=").append(((TextView) view).getText());
        log("tree " + sb);
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                dumpViewTree(group.getChildAt(i), depth + 1);
            }
        }
    }

    private static String viewText(View view) {
        if (view instanceof TextView) return String.valueOf(((TextView) view).getText());
        return "";
    }

    private static void setViewContent(View view, String text) {
        if (view instanceof TextView) {
            ((TextView) view).setText(text);
            return;
        }
        try {
            XposedHelpers.callMethod(view, "setContent", text);
        } catch (Throwable ignored) {
        }
    }

    private static TextView findFirstTextView(ViewGroup vg) {
        for (int i = 0; i < vg.getChildCount(); i++) {
            View child = vg.getChildAt(i);
            if (child instanceof TextView) return (TextView) child;
            if (child instanceof ViewGroup) {
                TextView found = findFirstTextView((ViewGroup) child);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static String contentText(Object item, Object raw) {
        try {
            if (raw != null) {
                String s = decodeText(XposedHelpers.getObjectField(raw, "content"));
                if (s != null && !s.isEmpty()) return s;
            }
        } catch (Throwable ignored) {
        }
        try {
            if (item != null) {
                Object c = XposedHelpers.callMethod(item, "getContent");
                String s = decodeText(c);
                if (s != null && !s.isEmpty()) return s;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static String decodeText(Object value) {
        if (value instanceof byte[]) return extractPrintableText((byte[]) value, 0);
        return bytesToString(value);
    }

    private static String extractPrintableText(byte[] data, int depth) {
        if (data == null || data.length == 0 || depth > 8 || data.length > 2000000) return null;
        String whole = new String(data, StandardCharsets.UTF_8);
        if (isReadableText(whole)) return whole;
        String best = null;
        int pos = 0;
        while (pos < data.length) {
            int tag = 0;
            int shift = 0;
            while (true) {
                if (pos >= data.length || shift > 28) return best;
                int b = data[pos++] & 0xff;
                tag |= (b & 0x7f) << shift;
                if ((b & 0x80) == 0) break;
                shift += 7;
            }
            int wire = tag & 7;
            if (wire == 0) {
                while (true) {
                    if (pos >= data.length) return best;
                    int b = data[pos++] & 0xff;
                    if ((b & 0x80) == 0) break;
                }
            } else if (wire == 1) {
                pos += 8;
            } else if (wire == 5) {
                pos += 4;
            } else if (wire == 2) {
                int len = 0;
                shift = 0;
                while (true) {
                    if (pos >= data.length || shift > 28) return best;
                    int b = data[pos++] & 0xff;
                    len |= (b & 0x7f) << shift;
                    if ((b & 0x80) == 0) break;
                    shift += 7;
                }
                if (len < 0 || pos + len > data.length) return best;
                byte[] val = new byte[len];
                System.arraycopy(data, pos, val, 0, len);
                pos += len;
                String s = extractPrintableText(val, depth + 1);
                if (s != null && (best == null || s.length() > best.length())) best = s;
            } else {
                return best;
            }
            if (pos > data.length) return best;
        }
        return best;
    }

    private static boolean isReadableText(String s) {
        if (s == null || s.isEmpty()) return false;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '\n' || ch == '\r' || ch == '\t') continue;
            if (ch < 32 || ch == 0x7f) return false;
        }
        return true;
    }

    private static String cachedMessageText(long remoteId, long localId) {
        try {
            for (MsgCache c : CACHE.values()) {
                if (c == null) continue;
                boolean match = (remoteId != 0 && (c.remoteId == remoteId || c.id == remoteId))
                        || (localId != 0 && (c.id == localId || c.remoteId == localId));
                if (!match) continue;
                String s = extractPrintableText(c.content, 0);
                if (s != null && !s.trim().isEmpty()) return s;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static void cacheMessageFields(Object info) {
        try {
            if (info == null) return;
            long id = getLong(info, "id");
            long remoteId = getLong(info, "remoteId");
            long convId = getLong(info, "conversationId");
            long seq = getLong(info, "seq");
            String[] keys = keys(id, remoteId, convId, seq);
            MsgCache existing = find(keys);
            long senderId = getLong(info, "sender");
            if (existing != null && existing.content != null) {
                if (senderId != 0 && existing.senderId == 0) {
                    existing.senderId = senderId;
                    scheduleSaveCache();
                }
                return;
            }
            MsgCache c = new MsgCache();
            c.content = (byte[]) XposedHelpers.getObjectField(info, "content");
            c.contentType = getInt(info, "contentType");
            c.flag = getInt(info, "flag") & ~0x20 & ~0x08000000;
            c.extraContent = cloneObject(XposedHelpers.getObjectField(info, "extraContent"));
            c.extras = cloneObject(XposedHelpers.getObjectField(info, "extras"));
            c.appinfo = (byte[]) XposedHelpers.getObjectField(info, "appinfo");
            c.url = (String) XposedHelpers.getObjectField(info, "url");
            c.id = id;
            c.remoteId = remoteId;
            c.convId = convId;
            c.seq = seq;
            c.sendTime = getLong(info, "sendTime");
            c.senderId = senderId;
            if (c.content == null && c.contentType == 0) return;
            boolean isNew = find(keys) == null;
            synchronized (CACHE) {
                for (String k : keys) CACHE.put(k, c);
            }
            if (isNew) {
                scheduleSaveCache();
                log("cached recalled msg " + remoteId + "/" + id + " type=" + c.contentType + " size=" + CACHE.size());
            }
        } catch (Throwable t) {
            log("cache recalled err " + t);
        }
    }

    private static String buildOriginalRecallText(Context ctx, Object item, Object raw,
                                                  long matchId, long matchLocal) {
        String name = "你";
        try {
            long senderId = 0;
            String senderName = null;
            if (raw != null) senderId = getLong(raw, "sender");
            if (item != null) {
                if (senderId == 0) {
                    try {
                        Object sender = XposedHelpers.callMethod(item, "getSenderId");
                        if (sender instanceof Number) senderId = ((Number) sender).longValue();
                    } catch (Throwable ignored) {
                    }
                }
                try {
                    Object n = XposedHelpers.callMethod(item, "getSenderName");
                    if (n instanceof String) senderName = (String) n;
                } catch (Throwable ignored) {
                }
            }
            MsgCache cached = find(new String[]{"r:" + matchId, "i:" + matchLocal});
            if (cached != null) {
                if (cached.senderId != 0) senderId = cached.senderId;
                if (cached.senderName != null && !cached.senderName.isEmpty()) {
                    senderName = cached.senderName;
                }
            }
            if (senderName == null || senderName.isEmpty()) {
                senderName = findSenderNameById(senderId);
            }
            long me = SELF_ID;
            try {
                Class<?> qza = Class.forName("qza");
                Object account = XposedHelpers.callStaticMethod(qza, "a");
                Object uid = XposedHelpers.callMethod(account, "getLoginUserId");
                if (uid instanceof Number && ((Number) uid).longValue() != 0) {
                    me = ((Number) uid).longValue();
                } else if (uid != null && !String.valueOf(uid).isEmpty()) {
                    try {
                        long parsed = Long.parseLong(String.valueOf(uid));
                        if (parsed != 0) me = parsed;
                    } catch (Throwable ignored) {}
                }
            } catch (Throwable ignored) {
            }
            log("recall sender id=" + senderId + " me=" + me + " name=" + senderName
                    + " cached=" + (cached != null ? cached.senderName : null));
            if (senderId != 0 && (me == 0 || senderId != me)) {
                name = (senderName != null && !senderName.isEmpty()) ? senderName : "对方";
            }
        } catch (Throwable ignored) {
        }
        try {
            int id = 0x7f1344b6; // original app string: %1$s撤回了一条消息
            return ctx.getResources().getString(id, name);
        } catch (Throwable t) {
            return name + "撤回了一条消息";
        }
    }

    private static String noticeText(Context ctx, Object item, Object raw,
                                     long matchId, long matchLocal) {
        String text = buildOriginalRecallText(ctx, item, raw, matchId, matchLocal);
        long sendTime = raw != null ? getLong(raw, "sendTime") : 0L;
        if (sendTime == 0L) {
            try {
                MsgCache c = find(new String[]{"r:" + matchId, "i:" + matchLocal});
                if (c != null) sendTime = c.sendTime;
            } catch (Throwable ignored) {
            }
        }
        String ts = formatSendTime(sendTime);
        if (!ts.isEmpty()) text = ts + "\n" + text;
        return text;
    }

    private static String formatSendTime(long t) {
        if (t <= 0L) return "";
        if (t < 100000000000L) t *= 1000L;
        try {
            java.util.Calendar msg = java.util.Calendar.getInstance();
            msg.setTimeInMillis(t);
            java.util.Calendar now = java.util.Calendar.getInstance();
            java.text.SimpleDateFormat hm = new java.text.SimpleDateFormat(
                    "H:mm", java.util.Locale.getDefault());
            boolean sameYear = msg.get(java.util.Calendar.YEAR) == now.get(java.util.Calendar.YEAR);
            int dayDiff = now.get(java.util.Calendar.DAY_OF_YEAR) - msg.get(java.util.Calendar.DAY_OF_YEAR);
            if (sameYear && dayDiff == 0) return hm.format(msg.getTime());
            if (sameYear && dayDiff == 1) return "昨天 " + hm.format(msg.getTime());
            return new java.text.SimpleDateFormat("MM-dd HH:mm",
                    java.util.Locale.getDefault()).format(msg.getTime());
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static void hideOriginalChildren(ViewGroup vg) {
        java.util.List<View> hidden = new java.util.ArrayList<>();
        for (int i = 0; i < vg.getChildCount(); i++) {
            View child = vg.getChildAt(i);
            if (child != null && child.getVisibility() == View.VISIBLE
                    && !"ww_revoked_notice".equals(child.getTag())) {
                child.setVisibility(View.GONE);
                hidden.add(child);
            }
        }
        NOTICE_HIDDEN_CHILDREN.put(vg, hidden);
    }

    private static void restoreOriginalChildren(ViewGroup vg) {
        java.util.List<View> hidden = NOTICE_HIDDEN_CHILDREN.remove(vg);
        if (hidden == null) return;
        for (View child : hidden) {
            if (child != null) child.setVisibility(View.VISIBLE);
        }
    }

    private static void removeRevokedNotice(ViewGroup vg, View old) {
        if (old != null) {
            try {
                vg.removeView(old);
            } catch (Throwable ignored) {
            }
        }
        restoreOriginalChildren(vg);
    }

    private static void saveRecalledIds() {
        if (prefs == null) return;
        try {
            Set<String> ids = new HashSet<>();
            synchronized (RESTORED_REVOKED) {
                for (Long v : RESTORED_REVOKED) {
                    if (v != null && v != 0) ids.add(String.valueOf(v));
                }
            }
            prefs.edit().putStringSet("recalled_ids", ids).apply();
        } catch (Throwable t) {
            log("save recalled ids err " + t);
        }
    }

    private static boolean belongsToCachedMessage(Object arg) {
        if (arg == null) return false;
        try {
            Object info = extractMessageObject(arg);
            if (info != null) {
                return find(keys(getLong(info, "id"), getLong(info, "remoteId"),
                        getLong(info, "conversationId"), getLong(info, "seq"))) != null;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static void applyCachedMessage(Object msg, MsgCache c) {
        XposedHelpers.setObjectField(msg, "content", c.content);
        XposedHelpers.setIntField(msg, "contentType", c.contentType);
        XposedHelpers.setIntField(msg, "flag", c.flag & ~0x20 & ~0x08000000);
        XposedHelpers.setObjectField(msg, "extraContent", cloneObject(c.extraContent));
        XposedHelpers.setObjectField(msg, "extras", cloneObject(c.extras));
        XposedHelpers.setObjectField(msg, "appinfo", c.appinfo);
        XposedHelpers.setObjectField(msg, "url", c.url);
        XposedHelpers.setBooleanField(msg, "dbMsgRevoked", false);
    }

    private static Object extractMessageObject(Object obj) {
        Object cur = obj;
        for (int i = 0; i < 4 && cur != null; i++) {
            if (cur.getClass().getName().contains("WwMessage$Message")) return cur;
            Object next = null;
            try {
                next = XposedHelpers.getObjectField(cur, "t2");
            } catch (Throwable ignored) {
            }
            if (next == null) {
                try {
                    next = XposedHelpers.callMethod(cur, "getInfo");
                } catch (Throwable ignored) {
                }
            }
            if (next == null) {
                try {
                    next = XposedHelpers.getObjectField(cur, "mInfo");
                } catch (Throwable ignored) {
                }
            }
            if (next == cur) break;
            cur = next;
        }
        if (cur != null && cur.getClass().getName().contains("WwMessage$Message")) return cur;
        return null;
    }

    private static boolean restoreMessageIfNeeded(Object obj, String tag) {
        try {
            Object msg = extractMessageObject(obj);
            if (msg == null) return false;
            long id = getLong(msg, "id");
            long remoteId = getLong(msg, "remoteId");
            long convId = getLong(msg, "conversationId");
            long seq = getLong(msg, "seq");
            MsgCache c = find(keys(id, remoteId, convId, seq));
            if (c == null) return false;
            if (c.content == null && c.contentType == 0) return false;
            boolean revoked = false;
            try {
                revoked = XposedHelpers.getBooleanField(msg, "dbMsgRevoked");
            } catch (Throwable ignored) {
            }
            Object content = null;
            try {
                content = XposedHelpers.getObjectField(msg, "content");
            } catch (Throwable ignored) {
            }
            if (!revoked && content instanceof byte[] && ((byte[]) content).length > 0) return false;
            XposedHelpers.setObjectField(msg, "content", c.content);
            XposedHelpers.setIntField(msg, "contentType", c.contentType);
            XposedHelpers.setIntField(msg, "flag", c.flag & ~0x20 & ~0x08000000);
            XposedHelpers.setObjectField(msg, "extraContent", cloneObject(c.extraContent));
            XposedHelpers.setObjectField(msg, "extras", cloneObject(c.extras));
            XposedHelpers.setObjectField(msg, "appinfo", c.appinfo);
            XposedHelpers.setObjectField(msg, "url", c.url);
            XposedHelpers.setBooleanField(msg, "dbMsgRevoked", false);
            if (remoteId != 0) RESTORED_REVOKED.add(remoteId);
            if (id != 0) RESTORED_REVOKED.add(id);
            saveRecalledIds();
            log(tag + " restored msg " + remoteId + "/" + id);
            return true;
        } catch (Throwable t) {
            log(tag + " restore err " + t);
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
        synchronized (CACHE) {
            for (String k : keys) {
                MsgCache c = CACHE.get(k);
                if (c != null) return c;
            }
        }
        return null;
    }

    private static long getLong(Object info, String field) {
        try {
            Object v = XposedHelpers.getObjectField(info, field);
            if (v instanceof Number) return ((Number) v).longValue();
        } catch (Throwable t) {
        }
        try {
            return XposedHelpers.getLongField(info, field);
        } catch (Throwable ignored) {
        }
        try {
            return XposedHelpers.getIntField(info, field);
        } catch (Throwable ignored) {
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
                        if (spoofVersion) param.setResult(spoofVersionValue);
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
                        if (spoofVersion) param.setResult(spoofVersionValue);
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
                XposedHelpers.callMethod(row, "setDefaultNextButton");
            } catch (Throwable t) {
                log("CommonItemView fallback " + t);
                TextView tv = new TextView(activity);
                tv.setText("增强设置");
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

    private static void restartApp(final Activity activity) {
        try {
            Context ctx = activity.getApplicationContext();
            android.content.Intent launch = ctx.getPackageManager().getLaunchIntentForPackage(ctx.getPackageName());
            if (launch != null) {
                launch.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK
                        | android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK);
                android.app.PendingIntent pi = android.app.PendingIntent.getActivity(ctx, 0, launch,
                        android.app.PendingIntent.FLAG_UPDATE_CURRENT
                                | android.app.PendingIntent.FLAG_IMMUTABLE);
                android.app.AlarmManager am = (android.app.AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
                if (am != null) {
                    am.set(android.app.AlarmManager.RTC_WAKEUP,
                            System.currentTimeMillis() + 800L, pi);
                }
            }
            android.widget.Toast.makeText(activity, "正在重启…", android.widget.Toast.LENGTH_SHORT).show();
        } catch (Throwable t) {
            log("restart err " + t);
        }
        new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
            @Override
            public void run() {
                android.os.Process.killProcess(android.os.Process.myPid());
            }
        }, 350L);
    }

    private static void showSettingsDialog(final Activity activity) {
        final SharedPreferences sp = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(activity, 20), dp(activity, 8), dp(activity, 20), dp(activity, 8));

        final Button restart = new Button(activity);
        restart.setText("重启软件");
        restart.setAllCaps(false);
        restart.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                restartApp(activity);
            }
        });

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

        final CheckBox exitedInfo = new CheckBox(activity);
        exitedInfo.setText("退群后仍可查看聊天信息");
        exitedInfo.setChecked(sp.getBoolean(KEY_EXITED_INFO, true));
        box.addView(exitedInfo);

        final CheckBox chatInput = new CheckBox(activity);
        chatInput.setText("聊天输入框长文本展开");
        chatInput.setChecked(sp.getBoolean(KEY_CHAT_INPUT, true));
        box.addView(chatInput);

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

        final TextView daysLabel = new TextView(activity);
        daysLabel.setText("自动下载最近天数");
        box.addView(daysLabel);
        final EditText days = new EditText(activity);
        days.setInputType(InputType.TYPE_CLASS_NUMBER);
        days.setText(String.valueOf(sp.getInt(KEY_AUTO_DAYS, 7)));
        box.addView(days);

        final CheckBox cloud = new CheckBox(activity);
        cloud.setText("禁用云控配置");
        cloud.setChecked(sp.getBoolean(KEY_CLOUD_CONFIG, true));
        box.addView(cloud);

        final CheckBox spoof = new CheckBox(activity);
        spoof.setText("伪装版本（阻止强制更新）");
        spoof.setChecked(sp.getBoolean(KEY_VERSION_SPOOF, true));
        box.addView(spoof);

        final TextView versionLabel = new TextView(activity);
        versionLabel.setText("伪装版本号");
        box.addView(versionLabel);
        final EditText versionInput = new EditText(activity);
        versionInput.setSingleLine(true);
        versionInput.setHint(SPOOF_VERSION);
        versionInput.setText(sp.getString(KEY_SPOOF_VERSION_VALUE, SPOOF_VERSION));
        box.addView(versionInput);
        versionInput.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(android.text.Editable s) {
                String v = s == null ? "" : s.toString().trim();
                if (v.isEmpty()) return;
                spoofVersionValue = v;
                sp.edit().putString(KEY_SPOOF_VERSION_VALUE, v).apply();
            }
        });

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
        exitedInfo.setOnCheckedChangeListener((buttonView, isChecked) -> {
            exitedInfoEnabled = isChecked;
            sp.edit().putBoolean(KEY_EXITED_INFO, isChecked).apply();
        });
        chatInput.setOnCheckedChangeListener((buttonView, isChecked) -> {
            chatInputExpandEnabled = isChecked;
            sp.edit().putBoolean(KEY_CHAT_INPUT, isChecked).apply();
            applyChatInputEnabled();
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
        days.addTextChangedListener(new android.text.TextWatcher() {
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
                    if (v > 3650) v = 3650;
                    autoDownloadDays = v;
                    sp.edit().putInt(KEY_AUTO_DAYS, v).apply();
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
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        int maxH = Math.min(dp(activity, 520),
                (int) (activity.getResources().getDisplayMetrics().heightPixels * 0.68f));
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, maxH));

        LinearLayout footer = new LinearLayout(activity);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setGravity(android.view.Gravity.CENTER_VERTICAL);
        footer.setPadding(dp(activity, 20), dp(activity, 4), dp(activity, 20), dp(activity, 8));

        final AlertDialog[] dialogHolder = new AlertDialog[1];
        restart.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        footer.addView(restart);

        Button close = new Button(activity);
        close.setText("关闭");
        close.setAllCaps(false);
        close.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        close.setOnClickListener(v -> {
            if (dialogHolder[0] != null) dialogHolder[0].dismiss();
        });
        footer.addView(close);
        root.addView(footer, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle("企业微信增强")
                .setView(root)
                .create();
        dialogHolder[0] = dialog;
        dialog.show();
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

    private static boolean containsView(View root, View target) {
        if (root == target) return true;
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                if (containsView(group.getChildAt(i), target)) return true;
            }
        }
        return false;
    }

    private static boolean containsMessage(View root, long remoteId, long localId) {
        return containsMessage(root, remoteId, localId, 0);
    }

    private static boolean containsMessage(View root, long remoteId, long localId, int depth) {
        long cv = getLong(root, "v");
        long cy = getLong(root, "y");
        if ((remoteId != 0 && (cv == remoteId || cy == remoteId))
                || (localId != 0 && (cv == localId || cy == localId))) {
            return true;
        }
        if (depth < 3 && root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                if (containsMessage(group.getChildAt(i), remoteId, localId, depth + 1)) return true;
            }
        }
        return false;
    }

    private static boolean containsText(View root, String text) {
        if (root instanceof TextView && text != null && !text.isEmpty()
                && String.valueOf(((TextView) root).getText()).contains(text)) {
            return true;
        }
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                if (containsText(group.getChildAt(i), text)) return true;
            }
        }
        return false;
    }

    private static void hideDuplicateByText(View root, View prompt, String text) {
        if (root == null || root == prompt) return;
        if (!containsView(root, prompt) && containsText(root, text)) {
            if (root.getVisibility() != View.GONE) {
                root.setVisibility(View.GONE);
                log("hide duplicate text " + root.getClass().getSimpleName());
            }
            return;
        }
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                hideDuplicateByText(group.getChildAt(i), prompt, text);
            }
        }
    }

    private static void applyOriginalBubble(TextView tv, String text, boolean outgoing) {
        try {
            tv.setText(text);
            GradientDrawable g = new GradientDrawable();
            g.setColor(0x80A9D4F5);
            g.setCornerRadius(dp(tv.getContext(), 10));
            tv.setBackground(g);
            tv.setTextColor(0xFF111111);
            tv.setAlpha(1f);
            tv.setGravity((outgoing ? Gravity.RIGHT : Gravity.LEFT) | Gravity.CENTER_VERTICAL);
            int ph = dp(tv.getContext(), 12);
            int pv = dp(tv.getContext(), 8);
            tv.setPadding(ph, pv, ph, pv);
            ViewParent parent = tv.getParent();
            int margin = dp(tv.getContext(), 56);
            if (parent instanceof FrameLayout) {
                FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                        (outgoing ? Gravity.RIGHT : Gravity.LEFT) | Gravity.CENTER_VERTICAL);
                if (outgoing) lp.rightMargin = margin; else lp.leftMargin = margin;
                tv.setLayoutParams(lp);
            } else if (parent instanceof LinearLayout) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.gravity = (outgoing ? Gravity.RIGHT : Gravity.LEFT) | Gravity.CENTER_VERTICAL;
                if (outgoing) lp.rightMargin = margin; else lp.leftMargin = margin;
                tv.setLayoutParams(lp);
            } else {
                ViewGroup.LayoutParams lp = tv.getLayoutParams();
                if (lp != null) {
                    lp.width = ViewGroup.LayoutParams.WRAP_CONTENT;
                    lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                    tv.setLayoutParams(lp);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static void restoreNoticeStyle(TextView tv, String notice) {
        try {
            tv.setText(notice);
            tv.setSingleLine(false);
            tv.setMaxLines(2);
            tv.setEllipsize(null);
            tv.setBackgroundColor(0x00000000);
            tv.setAlpha(1f);
            tv.setTextColor(0xFF888888);
            tv.setGravity(Gravity.CENTER);
            tv.setPadding(0, 0, 0, 0);
            ViewParent parent = tv.getParent();
            if (parent instanceof FrameLayout) {
                FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.gravity = Gravity.CENTER;
                tv.setLayoutParams(lp);
            } else if (parent instanceof LinearLayout) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.gravity = Gravity.CENTER;
                tv.setLayoutParams(lp);
            } else {
                ViewGroup.LayoutParams lp = tv.getLayoutParams();
                if (lp != null) {
                    lp.width = ViewGroup.LayoutParams.MATCH_PARENT;
                    lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                    tv.setLayoutParams(lp);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static View findOriginalRow(View root, View prompt, String text) {
        if (root == null || root == prompt) return null;
        String cls = root.getClass().getSimpleName();
        try {
            if ((cls.contains("OutgoingTextItemView") || cls.contains("IncomingTextItemView"))
                    && containsText(root, text)) {
                return root;
            }
        } catch (Throwable ignored) {
        }
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findOriginalRow(group.getChildAt(i), prompt, text);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static boolean showRevealedOriginal(View root, View prompt, String text) {
        try {
            View original = findOriginalRow(root, prompt, text);
            if (original == null) return false;
            original.setVisibility(View.VISIBLE);
            original.setAlpha(0.5f);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void hideRevealedOriginal(View root, View prompt, String text) {
        try {
            View original = findOriginalRow(root, prompt, text);
            if (original == null) return;
            original.setVisibility(View.GONE);
            original.setAlpha(1f);
        } catch (Throwable ignored) {
        }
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
            if (magic != CACHE_MAGIC || (version != 1 && version != 2 && version != 3)) {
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
                c.sendTime = version >= 2 ? in.readLong() : 0L;
                c.senderId = version >= 3 ? in.readLong() : 0L;
                c.senderName = version >= 3 ? readCacheString(in) : null;
                if (c.content == null && c.contentType == 0) continue;
                synchronized (CACHE) {
                    for (String k : keys(c.id, c.remoteId, c.convId, c.seq)) CACHE.put(k, c);
                }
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
            out.writeInt(3);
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
                out.writeLong(c.sendTime);
                out.writeLong(c.senderId);
                writeCacheString(out, c.senderName);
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
        long sendTime;
        long senderId;
        String senderName;
    }
}

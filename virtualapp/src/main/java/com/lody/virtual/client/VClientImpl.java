package com.lody.virtual.client;

import android.annotation.SuppressLint;
import android.app.Application;
import android.app.Instrumentation;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.ContentProviderClient;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ProviderInfo;
import android.os.Binder;
import android.os.Build;
import android.os.ConditionVariable;
import android.os.Environment;
import android.os.Handler;
import android.os.IBinder;
import android.os.IInterface;
import android.os.Looper;
import android.os.Message;
import android.os.Process;
import android.os.RemoteException;
import android.os.StrictMode;
import android.system.ErrnoException;
import android.system.Os;

import com.lody.virtual.client.core.CrashHandler;
import com.lody.virtual.client.core.InvocationStubManager;
import com.lody.virtual.client.core.VirtualCore;
import com.lody.virtual.client.env.SpecialComponentList;
import com.lody.virtual.client.env.VirtualRuntime;
import com.lody.virtual.client.fixer.ContextFixer;
import com.lody.virtual.client.hook.delegate.AppInstrumentation;
import com.lody.virtual.client.hook.providers.ProviderHook;
import com.lody.virtual.client.hook.proxies.am.HCallbackStub;
import com.lody.virtual.client.hook.secondary.ProxyServiceFactory;
import com.lody.virtual.client.ipc.VActivityManager;
import com.lody.virtual.client.ipc.VDeviceManager;
import com.lody.virtual.client.ipc.VPackageManager;
import com.lody.virtual.client.ipc.VirtualStorageManager;
import com.lody.virtual.client.stub.VASettings;
import com.lody.virtual.helper.compat.BuildCompat;
import com.lody.virtual.helper.compat.StorageManagerCompat;
import com.lody.virtual.helper.crash.GuestCrashStore;
import com.lody.virtual.helper.utils.ClonedApkFiles;
import com.lody.virtual.helper.utils.LaunchDiagnostics;
import com.lody.virtual.helper.utils.Reflect;
import com.lody.virtual.helper.utils.VLog;
import com.lody.virtual.os.VEnvironment;
import com.lody.virtual.os.VUserHandle;
import com.lody.virtual.remote.InstalledAppInfo;
import com.lody.virtual.remote.PendingResultData;
import com.lody.virtual.remote.VDeviceInfo;
import com.lody.virtual.server.interfaces.IUiCallback;

import java.io.File;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import dalvik.system.DelegateLastClassLoader;
import me.weishu.exposed.ExposedBridge;
import mirror.android.app.ActivityManagerNative;
import mirror.android.app.ActivityThread;
import mirror.android.app.ActivityThreadNMR1;
import mirror.android.app.ContextImpl;
import mirror.android.app.IActivityManager;
import mirror.android.app.LoadedApk;
import mirror.android.content.ContentProviderHolderOreo;
import mirror.android.providers.Settings;
import mirror.android.renderscript.RenderScriptCacheDir;
import mirror.android.security.net.config.ApplicationConfig;
import mirror.android.security.net.config.NetworkSecurityConfigProvider;
import mirror.android.view.HardwareRenderer;
import mirror.android.view.RenderScript;
import mirror.android.view.ThreadedRenderer;
import mirror.com.android.internal.content.ReferrerIntent;
import mirror.dalvik.system.VMRuntime;
import mirror.java.lang.ThreadGroupN;

import static com.lody.virtual.os.VUserHandle.getUserId;

/**
 * @author Lody
 */

public final class VClientImpl extends IVClient.Stub {

    private static final int NEW_INTENT = 11;
    private static final int RECEIVER = 12;

    private static final String TAG = VClientImpl.class.getSimpleName();
    @SuppressLint("StaticFieldLeak")
    private static final VClientImpl gClient = new VClientImpl();
    private final H mH = new H();
    private ConditionVariable mTempLock;
    private Instrumentation mInstrumentation = AppInstrumentation.getDefault();
    private IBinder token;
    private int vuid;
    private VDeviceInfo deviceInfo;
    private AppBindData mBoundApplication;
    private Application mInitialApplication;
    private CrashHandler crashHandler;
    private IUiCallback mUiCallback;

    public static VClientImpl get() {
        return gClient;
    }

    public boolean isBound() {
        AppBindData data = mBoundApplication;
        return data != null && data.appInfo != null;
    }

    public VDeviceInfo getDeviceInfo() {
        if (deviceInfo == null) {
            synchronized (this) {
                if (deviceInfo == null) {
                    try {
                        deviceInfo = VDeviceManager.get().getDeviceInfo(getUserId(vuid));
                    } catch (Throwable e) {
                        VLog.w(TAG, "Could not load virtual device info", e);
                    }
                }
            }
        }
        return deviceInfo;
    }

    public Application getCurrentApplication() {
        return mInitialApplication;
    }

    public String getCurrentPackage() {
        AppBindData data = mBoundApplication;
        if (data != null && data.appInfo != null && data.appInfo.packageName != null) {
            return data.appInfo.packageName;
        }
        try {
            return VPackageManager.get().getNameForUid(getVUid());
        } catch (Throwable e) {
            VLog.w(TAG, "Could not resolve current package name", e);
            return null;
        }
    }

    public ApplicationInfo getCurrentApplicationInfo() {
        AppBindData data = mBoundApplication;
        return data != null ? data.appInfo : null;
    }

    public CrashHandler getCrashHandler() {
        return crashHandler;
    }

    public void setCrashHandler(CrashHandler crashHandler) {
        this.crashHandler = crashHandler;
    }

    public int getVUid() {
        return vuid;
    }

    public int getBaseVUid() {
        return VUserHandle.getAppId(vuid);
    }

    /**
     * Returns the LoadedApk from the bound application's context.
     * Used by TransactionHandlerProxy to set the correct LoadedApk on ActivityClientRecords
     * instead of null, ensuring the activity uses the same Resources/AssetManager
     * that was set up during bindApplication.
     */
    public Object getLoadedApk() {
        AppBindData data = mBoundApplication;
        return data != null ? data.info : null;
    }

    public ClassLoader getClassLoader(ApplicationInfo appInfo) {
        if (appInfo != null && appInfo.packageName != null) {
            return getClassLoader(appInfo.packageName);
        }
        Application application = mInitialApplication;
        ClassLoader classLoader = application != null ? application.getClassLoader() : null;
        if (classLoader != null) {
            return classLoader;
        }
        throw new IllegalStateException("Cloned app application info is unavailable");
    }

    public ClassLoader getClassLoader(String packageName) {
        if (packageName == null || packageName.trim().isEmpty()) {
            throw new IllegalArgumentException("Package name is unavailable");
        }
        Context context = createPackageContext(packageName);
        ClassLoader classLoader = context.getClassLoader();
        if (classLoader == null) {
            throw new IllegalStateException("No class loader for cloned app " + packageName);
        }
        return classLoader;
    }

    private void sendMessage(int what, Object obj) {
        Message msg = Message.obtain();
        msg.what = what;
        msg.obj = obj;
        mH.sendMessage(msg);
    }

    @Override
    public IBinder getAppThread() {
        return ActivityThread.getApplicationThread.call(VirtualCore.mainThread());
    }

    @Override
    public IBinder getToken() {
        return token;
    }

    public void initProcess(IBinder token, int vuid) {
        this.token = token;
        this.vuid = vuid;
    }

    private void handleNewIntent(NewIntentData data) {
        Intent intent;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP_MR1) {
            intent = ReferrerIntent.ctor.newInstance(data.intent, data.creator);
        } else {
            intent = data.intent;
        }
        if (ActivityThread.performNewIntents != null) {
            ActivityThread.performNewIntents.call(
                    VirtualCore.mainThread(),
                    data.token,
                    Collections.singletonList(intent)
            );
        } else {
            if (BuildCompat.isQ()) {
                // On Android 12+ (S), handleNewIntent takes ActivityClientRecord instead of IBinder.
                // Look up the ActivityClientRecord from the token.
                if (Build.VERSION.SDK_INT >= 31) { // Android 12 (S)
                    try {
                        Object mainThread = VirtualCore.mainThread();
                        // Get the mActivities map from ActivityThread
                        Map<IBinder, ?> activities = (Map<IBinder, ?>) mirror.android.app.ActivityThread.TYPE
                                .getDeclaredField("mActivities").get(mainThread);
                        if (activities != null) {
                            Object activityClientRecord = activities.get(data.token);
                            if (activityClientRecord != null) {
                                ActivityThread.handleNewIntent.call(mainThread, activityClientRecord, Collections.singletonList(intent));
                                return;
                            }
                        }
                    } catch (Throwable e) {
                        VLog.w(TAG, "Failed to get ActivityClientRecord for handleNewIntent", e);
                    }
                }
                // Fallback for older Android versions
                ActivityThread.handleNewIntent.call(VirtualCore.mainThread(), data.token, Collections.singletonList(intent));
            } else {
                ActivityThreadNMR1.performNewIntents.call(
                        VirtualCore.mainThread(),
                        data.token,
                        Collections.singletonList(intent),
                        true);
            }
        }
    }

    public void bindApplicationForActivity(final String packageName, final String processName, final Intent intent) {
        setUiCallbackFromIntent(intent);
        bindApplication(packageName, processName);
    }

    /** Remembers the launch callback carried by a guest launch intent, if any. */
    public void setUiCallbackFromIntent(Intent intent) {
        mUiCallback = VirtualCore.getUiCallback(intent);
    }

    /**
     * Reports a launch failure with a user-presentable reason to the host UI. Safe to call from
     * any thread and when no callback was registered.
     */
    public void notifyLaunchFailed(String reason) {
        if (reason == null || reason.trim().isEmpty()) {
            reason = "The cloned app could not open";
        }
        VLog.e(TAG, "Virtual app launch failed: " + reason);
        IUiCallback callback = mUiCallback;
        if (callback == null) {
            return;
        }
        String pkg = null;
        try {
            pkg = getCurrentPackage();
        } catch (Throwable ignored) {
        }
        int userId = 0;
        try {
            userId = VUserHandle.myUserId();
        } catch (Throwable ignored) {
        }
        try {
            callback.onOpenFailedWithReason(pkg, userId, reason);
        } catch (Throwable e) {
            VLog.w(TAG, "Failed to deliver launch failure to host", e);
            try {
                callback.onOpenFailed(pkg, userId);
            } catch (Throwable ignored) {
            }
        }
    }

    public void bindApplication(final String packageName, final String processName) {
        if (Looper.getMainLooper() == Looper.myLooper()) {
            bindApplicationNoCheck(packageName, processName, new ConditionVariable());
        } else {
            final ConditionVariable lock = new ConditionVariable();
            VirtualRuntime.getUIHandler().post(new Runnable() {
                @Override
                public void run() {
                    try {
                        bindApplicationNoCheck(packageName, processName, lock);
                    } catch (Throwable e) {
                        VLog.e(TAG, "Background application bind failed for " + packageName, e);
                    } finally {
                        lock.open();
                    }
                }
            });
            lock.block();
        }
    }

    private void bindApplicationNoCheck(String packageName, String processName, ConditionVariable lock) {
        if (packageName == null || packageName.trim().isEmpty()) {
            throw new IllegalArgumentException("Cloned app package name is unavailable");
        }
        if (processName == null || processName.trim().isEmpty()) {
            processName = packageName;
        }
        mTempLock = lock;
        AppBindData data = null;
        try {
            try {
                setupUncaughtHandler();
            } catch (Throwable e) {
                VLog.w(TAG, "Could not install uncaught-exception safety net", e);
            }
            try {
                fixInstalledProviders();
            } catch (Throwable e) {
                VLog.w(TAG, "Could not patch installed providers", e);
            }

            VDeviceInfo deviceInfo = getDeviceInfo();
            if (deviceInfo == null) {
                throw new IllegalStateException("Virtual device info is unavailable");
            }
            if (deviceInfo.serial != null && mirror.android.os.Build.SERIAL != null) {
                mirror.android.os.Build.SERIAL.set(deviceInfo.serial);
            }
            if (Build.DEVICE != null && mirror.android.os.Build.DEVICE != null) {
                mirror.android.os.Build.DEVICE.set(Build.DEVICE.replace(" ", "_"));
            }
            Object mainThread = VirtualCore.mainThread();
            if (mainThread == null) {
                throw new IllegalStateException("ActivityThread is unavailable");
            }
            if (ActivityThread.mInitialApplication != null) {
                ActivityThread.mInitialApplication.set(mainThread, null);
            }

            data = new AppBindData();
            data.processName = processName;
            InstalledAppInfo info = VirtualCore.get().getInstalledAppInfo(packageName, 0);
            if (info == null) {
                throw new IllegalStateException("Cloned app is no longer installed: " + packageName);
            }
            ApplicationInfo appInfo = VPackageManager.get().getApplicationInfo(packageName, 0, getUserId(vuid));
            if (appInfo == null) {
                throw new IllegalStateException("Application info is unavailable for " + packageName);
            }
            // Android 14+ refuses to load dex from an app-writable APK. Files are normally
            // stored read-only at install time and healed when packages load; this is a final
            // guard for clones whose code files were created by older builds or restored caches.
            if (!ClonedApkFiles.hardenCodePaths(appInfo.sourceDir, appInfo.splitSourceDirs)) {
                VLog.w(TAG, "Some cloned app code files are unavailable or still writable for "
                        + packageName);
            }
            data.appInfo = appInfo;
            appInfo.processName = processName;
            try {
                data.providers = VPackageManager.get().queryContentProviders(
                        processName, getVUid(), PackageManager.GET_META_DATA);
            } catch (Throwable e) {
                VLog.w(TAG, "Could not query content providers for " + processName, e);
                data.providers = null;
            }
            VLog.i(TAG, String.format("Binding application %s, (%s)",
                    appInfo.packageName, data.processName));
            mBoundApplication = data;
            VirtualRuntime.setupRuntime(data.processName, data.appInfo);
            int targetSdkVersion = data.appInfo.targetSdkVersion;
            if (targetSdkVersion < Build.VERSION_CODES.GINGERBREAD) {
                StrictMode.ThreadPolicy newPolicy = new StrictMode.ThreadPolicy.Builder(StrictMode.getThreadPolicy()).permitNetwork().build();
                StrictMode.setThreadPolicy(newPolicy);
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP && targetSdkVersion < Build.VERSION_CODES.LOLLIPOP) {
                if (mirror.android.os.Message.updateCheckRecycle != null) {
                    mirror.android.os.Message.updateCheckRecycle.call(targetSdkVersion);
                }
            }
            if (VASettings.ENABLE_IO_REDIRECT) {
                try {
                    startIOUniformer();
                } catch (Throwable e) {
                    VLog.w(TAG, "I/O redirection unavailable for " + packageName, e);
                }
            }
            NativeEngine.launchEngine();
            NativeEngine.startDexOverride();
            Context context = createPackageContext(data.appInfo.packageName);
            try {
                // anti-virus, fuck ESET-NOD32: a variant of Android/AdDisplay.AdLock.AL potentially unwanted
                // we can make direct call... use reflect to bypass.
                // System.setProperty("java.io.tmpdir", context.getCacheDir().getAbsolutePath());
                File cacheDir = context.getCacheDir();
                if (cacheDir != null) {
                    System.class.getDeclaredMethod("setProperty", String.class, String.class)
                            .invoke(null, "java.io.tmpdir", cacheDir.getAbsolutePath());
                }
            } catch (Throwable ignored) {
                VLog.e(TAG, "set tmp dir error:", ignored);
            }

            File codeCacheDir = null;
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    codeCacheDir = context.getCodeCacheDir();
                } else {
                    codeCacheDir = context.getCacheDir();
                }
            } catch (Throwable e) {
                VLog.w(TAG, "Code cache directory unavailable for " + packageName, e);
            }
            if (codeCacheDir != null) {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
                    if (HardwareRenderer.setupDiskCache != null) {
                        HardwareRenderer.setupDiskCache.call(codeCacheDir);
                    }
                } else {
                    if (ThreadedRenderer.setupDiskCache != null) {
                        ThreadedRenderer.setupDiskCache.call(codeCacheDir);
                    }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    if (RenderScriptCacheDir.setupDiskCache != null) {
                        RenderScriptCacheDir.setupDiskCache.call(codeCacheDir);
                    }
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN) {
                    if (RenderScript.setupDiskCache != null) {
                        RenderScript.setupDiskCache.call(codeCacheDir);
                    }
                }
            }
            Object boundApp = fixBoundApp(mBoundApplication);
            data.info = ContextImpl.mPackageInfo.get(context);
            if (data.info == null) {
                throw new IllegalStateException("Cloned app package was not loaded: " + packageName);
            }
            if (boundApp != null && mirror.android.app.ActivityThread.AppBindData.info != null) {
                mirror.android.app.ActivityThread.AppBindData.info.set(boundApp, data.info);
            }
            Object vmRuntime = VMRuntime.getRuntime != null ? VMRuntime.getRuntime.call() : null;
            if (vmRuntime != null && VMRuntime.setTargetSdkVersion != null) {
                VMRuntime.setTargetSdkVersion.call(vmRuntime, data.appInfo.targetSdkVersion);
            } else {
                VLog.w(TAG, "VMRuntime unavailable; skipping target SDK override");
            }

            boolean conflict = SpecialComponentList.ConflictInstrumentation.isConflictingInstrumentation(packageName);
            if (!conflict) {
                InvocationStubManager.getInstance().checkEnv(AppInstrumentation.class);
            }

            ApplicationInfo applicationInfo = LoadedApk.mApplicationInfo.get(data.info);
            if (applicationInfo == null) {
                throw new IllegalStateException("Loaded application info is unavailable for " + packageName);
            }

            boolean enableXposed = VirtualCore.get().isXposedEnabled();
        // On Android 14+ (API 34+), Epic/SandHook may crash due to ART changes.
        // Xposed is disabled by default on API 34+ via auto-created .disable_xposed file.
        // Users can re-enable from Settings at their own risk.
        if (enableXposed) {
            VLog.i(TAG, "Xposed is enabled (API " + Build.VERSION.SDK_INT + ").");
            try {
                ClassLoader originClassLoader = context.getClassLoader();
                ExposedBridge.initOnce(context, data.appInfo, originClassLoader);
                List<InstalledAppInfo> modules = VirtualCore.get().getInstalledApps(0);
                for (InstalledAppInfo module : modules) {
                    ExposedBridge.loadModule(module.apkPath, module.getOdexFile().getParent(), module.libPath,
                            data.appInfo, originClassLoader);
                }
            } catch (Throwable e) {
                VLog.e(TAG, "Xposed initialization failed (non-fatal)", e);
            }
        } else {
            VLog.w(TAG, "Xposed is disable..");
        }

            ClassLoader cl = LoadedApk.getClassLoader != null
                    ? LoadedApk.getClassLoader.call(data.info) : null;
            if (cl == null) {
                cl = context.getClassLoader();
            }
            if (cl == null) {
                throw new IllegalStateException("Class loader is unavailable for " + packageName);
            }
            if (BuildCompat.isS()) {
                ClassLoader parent = cl.getParent();
                // Inject android.test.base into parent chain
                parent = new DelegateLastClassLoader("/system/framework/android.test.base.jar", parent);
                // Inject org.apache.http.legacy for apps that need it (targetSdk < 28 or uses-library declared)
                if (data.appInfo.sharedLibraryFiles != null) {
                    for (String lib : data.appInfo.sharedLibraryFiles) {
                        if (lib != null && lib.contains("org.apache.http.legacy")) {
                            parent = new DelegateLastClassLoader(lib, parent);
                            VLog.i(TAG, "Injected Apache HTTP legacy jar into ClassLoader: " + lib);
                            break;
                        }
                    }
                }
                try {
                    Reflect.on(cl).set("parent", parent);
                } catch (Throwable e) {
                    VLog.w(TAG, "Failed to inject compatibility libraries into parent ClassLoader", e);
                }
            }

            // Android P+ (API 28): Set the guest app's AppComponentFactory on the LoadedApk.
            // This is critical for apps using Hilt/Dagger DI, which require AppComponentFactory
            // to instantiate activities, services, etc. with injected dependencies.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && data.appInfo.appComponentFactory != null) {
                try {
                    Object factory = cl.loadClass(data.appInfo.appComponentFactory).newInstance();
                    LoadedApk.mAppComponentFactory.set(data.info, factory);
                    VLog.i(TAG, "Set AppComponentFactory: " + data.appInfo.appComponentFactory);
                } catch (Throwable e) {
                    VLog.w(TAG, "Failed to set AppComponentFactory: " + data.appInfo.appComponentFactory, e);
                }
            }

            if (Build.VERSION.SDK_INT >= 30 && ApplicationConfig.setDefaultInstance != null) {
                ApplicationConfig.setDefaultInstance.call(new Object[] { null });
            }
            mInitialApplication = LoadedApk.makeApplication.call(data.info, false, null);
            if (mInitialApplication == null) {
                throw new IllegalStateException("Cloned app could not create an Application instance");
            }
            if (Build.VERSION.SDK_INT >= 30) {
                // ActivityThread normally refreshes the process-wide network security configuration
                // when binding an application. Virtual binding bypasses that path; renew it for the
                // guest so TrustManagerFactory and per-app network security configs work.
                try {
                    if (NetworkSecurityConfigProvider.handleNewApplication != null) {
                        NetworkSecurityConfigProvider.handleNewApplication.call(mInitialApplication);
                    }
                } catch (Throwable e) {
                    VLog.w(TAG, "Failed to refresh network security configuration for " + packageName, e);
                }
            }

            // ExposedBridge.patchAppClassLoader(context);

            if (ActivityThread.mInitialApplication != null) {
                ActivityThread.mInitialApplication.set(mainThread, mInitialApplication);
            }

            // Ensure the Application's context has valid ApplicationInfo.
            // On Android 15 + virtual environments, context.getApplicationInfo() can return null
            // causing WebView/Chromium BuildInfo crash.
            try {
                ApplicationInfo appAI = mInitialApplication.getApplicationInfo();
                if (appAI == null) {
                    VLog.w(TAG, "Application has null ApplicationInfo, fixing...");
                    Context appBase = mInitialApplication.getBaseContext();
                    if (appBase != null) {
                        Object pkgInfo = ContextImpl.mPackageInfo.get(appBase);
                        if (pkgInfo != null) {
                            LoadedApk.mApplicationInfo.set(pkgInfo, data.appInfo);
                        }
                    }
                }
            } catch (Throwable e) {
                VLog.e(TAG, "Failed to check/fix ApplicationInfo", e);
            }

            try {
                ContextFixer.fixContext(mInitialApplication);
            } catch (Throwable e) {
                VLog.w(TAG, "ContextFixer failed for " + packageName, e);
            }

            if (Build.VERSION.SDK_INT >= 24 && "com.tencent.mm:recovery".equals(processName)) {
                fixWeChatRecovery(mInitialApplication);
            }
            if (data.providers != null) {
                installContentProviders(mInitialApplication, data.providers);
            }
            // Release waiters before Application.onCreate so guest code that blocks on another
            // thread entering bindApplication/acquireProviderClient cannot deadlock.
            if (lock != null) {
                if (mTempLock == lock) {
                    mTempLock = null;
                }
                lock.open();
            }
            VirtualCore.get().getComponentDelegate().beforeApplicationCreate(mInitialApplication);
            try {
                mInstrumentation.callApplicationOnCreate(mInitialApplication);
                InvocationStubManager.getInstance().checkEnv(HCallbackStub.class);
                if (conflict) {
                    InvocationStubManager.getInstance().checkEnv(AppInstrumentation.class);
                }
                Application createdApp = ActivityThread.mInitialApplication != null
                        ? ActivityThread.mInitialApplication.get(mainThread) : null;
                if (createdApp != null) {
                    mInitialApplication = createdApp;
                }
            } catch (Exception e) {
                if (!mInstrumentation.onException(mInitialApplication, e)) {
                    // 1. tell ui that do not need wait use now.
                    notifyLaunchFailed("The cloned app crashed while starting");
                    // 2. tell vams that launch finish.
                    VActivityManager.get().appDoneExecuting();

                    // 3. rethrow
                    throw new RuntimeException(
                            "Unable to create application " + (mInitialApplication == null ? " [null application] " : mInitialApplication.getClass().getName())
                                    + ": " + e.toString(), e);
                }
            }
            VActivityManager.get().appDoneExecuting();
            VirtualCore.get().getComponentDelegate().afterApplicationCreate(mInitialApplication);
        } catch (Throwable t) {
            if (mBoundApplication == data) {
                mBoundApplication = null;
            }
            mInitialApplication = null;
            VLog.e(TAG, "Failed to bind cloned app " + packageName, t);
            if (t instanceof RuntimeException) {
                throw (RuntimeException) t;
            }
            if (t instanceof Error) {
                throw (Error) t;
            }
            throw new IllegalStateException("Unable to bind cloned app " + packageName + ": " + t, t);
        } finally {
            if (lock != null) {
                if (mTempLock == lock) {
                    mTempLock = null;
                }
                lock.open();
            }
        }
    }

    private void fixWeChatRecovery(Application app) {
        try {
            Field field = app.getClassLoader().loadClass("com.tencent.recovery.Recovery").getField("context");
            field.setAccessible(true);
            if (field.get(null) != null) {
                return;
            }
            field.set(null, app.getBaseContext());
        } catch (Throwable e) {
            e.printStackTrace();
        }
    }

    private void setupUncaughtHandler() {
        // Also set a DefaultUncaughtExceptionHandler as a safety net.
        // On Android 12+, ThreadGroup internal fields may have changed,
        // causing the RootThreadGroup insertion to silently fail.
        // This ensures all uncaught exceptions (especially from WebView/Chromium
        // background threads) are caught and don't kill the virtual process.
        final Thread.UncaughtExceptionHandler previousHandler =
                Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override
            public void uncaughtException(Thread t, Throwable e) {
                recordGuestCrash(t, e);
                CrashHandler handler = VClientImpl.gClient.crashHandler;
                if (handler != null) {
                    handler.handleUncaughtException(t, e);
                } else if (previousHandler != null) {
                    previousHandler.uncaughtException(t, e);
                } else {
                    VLog.e("uncaught", e);
                    System.exit(0);
                }
            }
        });

        ThreadGroup root = Thread.currentThread().getThreadGroup();
        while (root.getParent() != null) {
            root = root.getParent();
        }
        ThreadGroup newRoot = new RootThreadGroup(root);
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
            final List<ThreadGroup> groups = mirror.java.lang.ThreadGroup.groups.get(root);
            //noinspection SynchronizationOnLocalVariableOrMethodParameter
            synchronized (groups) {
                List<ThreadGroup> newGroups = new ArrayList<>(groups);
                newGroups.remove(newRoot);
                mirror.java.lang.ThreadGroup.groups.set(newRoot, newGroups);
                groups.clear();
                groups.add(newRoot);
                mirror.java.lang.ThreadGroup.groups.set(root, groups);
                for (ThreadGroup group : newGroups) {
                    if (group == newRoot) {
                        continue;
                    }
                    mirror.java.lang.ThreadGroup.parent.set(group, newRoot);
                }
            }
        } else {
            final ThreadGroup[] groups = ThreadGroupN.groups.get(root);
            //noinspection SynchronizationOnLocalVariableOrMethodParameter
            synchronized (groups) {
                ThreadGroup[] newGroups = groups.clone();
                ThreadGroupN.groups.set(newRoot, newGroups);
                ThreadGroupN.groups.set(root, new ThreadGroup[]{newRoot});
                for (Object group : newGroups) {
                    if (group == newRoot) {
                        continue;
                    }
                    ThreadGroupN.parent.set(group, newRoot);
                }
                ThreadGroupN.ngroups.set(root, 1);
            }
        }
    }

    @SuppressLint("SdCardPath")
    private void startIOUniformer() {
        AppBindData bound = mBoundApplication;
        ApplicationInfo info = bound != null ? bound.appInfo : null;
        if (info == null || info.packageName == null || info.dataDir == null) {
            VLog.w(TAG, "Skipping I/O redirection: bound application metadata is incomplete");
            return;
        }
        int userId = VUserHandle.myUserId();
        VDeviceInfo device = getDeviceInfo();
        if (device != null) {
            File wifiFile = device.getWifiFile(userId);
            if (wifiFile != null) {
                String wifiMacAddressFile = wifiFile.getPath();
                NativeEngine.redirectDirectory("/sys/class/net/wlan0/address", wifiMacAddressFile);
                NativeEngine.redirectDirectory("/sys/class/net/eth0/address", wifiMacAddressFile);
                NativeEngine.redirectDirectory("/sys/class/net/wifi/address", wifiMacAddressFile);
            }
        }

        NativeEngine.redirectDirectory("/data/data/" + info.packageName, info.dataDir);
        NativeEngine.redirectDirectory("/data/user/0/" + info.packageName, info.dataDir);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            NativeEngine.redirectDirectory("/data/user_de/0/" + info.packageName, info.dataDir);
        }
        String libPath = VEnvironment.getAppLibDirectory(info.packageName).getAbsolutePath();
        String userLibPath = new File(VEnvironment.getUserSystemDirectory(userId), info.packageName + "/lib").getAbsolutePath();
        NativeEngine.redirectDirectory(userLibPath, libPath);
        NativeEngine.redirectDirectory("/data/data/" + info.packageName + "/lib/", libPath);
        NativeEngine.redirectDirectory("/data/user/0/" + info.packageName + "/lib/", libPath);

        File dataUserLib = new File(VEnvironment.getDataUserPackageDirectory(userId, info.packageName), "lib");
        if (!dataUserLib.exists()) {
            try {
                Os.symlink(libPath, dataUserLib.getPath());
            } catch (ErrnoException e) {
                VLog.w(TAG, "symlink error", e);
            } catch (Throwable e) {
                VLog.w(TAG, "virtual lib symlink failed", e);
            }
        }

        try {
            setupVirtualStorage(info, userId);
        } catch (Throwable e) {
            VLog.w(TAG, "setupVirtualStorage failed, skipping storage redirect", e);
        }

        NativeEngine.enableIORedirect();
    }

    private void setupVirtualStorage(ApplicationInfo info, int userId) {
        VirtualStorageManager vsManager = VirtualStorageManager.get();
        boolean enable = vsManager.isVirtualStorageEnable(info.packageName, userId);
        // Android 11, force enable storage redirect.
        if (!enable && !(Build.VERSION.SDK_INT >= 30)) {
            // There are lots of situation to deal, I am tired, disable it now.
            // such as: FileProvider.
            return;
        }

        File vsDir = VEnvironment.getVirtualStorageDir(info.packageName, userId);
        if (vsDir == null || !vsDir.exists() || !vsDir.isDirectory()) {
            VLog.w(TAG, "Virtual storage directory unavailable: " + (vsDir != null ? vsDir.getPath() : "null")
                    + " — storage redirect disabled for " + info.packageName);
            return;
        }
        VLog.i(TAG, "Virtual storage for " + info.packageName + ": " + vsDir.getPath());

        HashSet<String> storageRoots = getMountPoints();
        storageRoots.add(Environment.getExternalStorageDirectory().getAbsolutePath());

        Set<String> whiteList = new HashSet<>();
        whiteList.add(Environment.DIRECTORY_PODCASTS);
        whiteList.add(Environment.DIRECTORY_RINGTONES);
        whiteList.add(Environment.DIRECTORY_ALARMS);
        whiteList.add(Environment.DIRECTORY_NOTIFICATIONS);
        whiteList.add(Environment.DIRECTORY_PICTURES);
        whiteList.add(Environment.DIRECTORY_MOVIES);
        whiteList.add(Environment.DIRECTORY_DOWNLOADS);
        whiteList.add(Environment.DIRECTORY_DCIM);
        // Android 11, do not tryna fetch this directory directly or crash.
        // See docs below...
        if (Build.VERSION.SDK_INT < 30) {
            whiteList.add("Android/obb");
        }
        if (Build.VERSION.SDK_INT >= 19) {
            whiteList.add(Environment.DIRECTORY_DOCUMENTS);
        }

        // ensure virtual storage white directory exists.
        for (String whiteDir : whiteList) {
            File originalDir = new File(Environment.getExternalStorageDirectory(), whiteDir);
            File virtualDir = new File(vsDir, whiteDir);
            if (!originalDir.exists()) {
                continue;
            }
            //noinspection ResultOfMethodCallIgnored
            virtualDir.mkdirs();
        }

        String vsPath = vsDir.getAbsolutePath();
        NativeEngine.whitelist(vsPath, true);
        String privatePath = VEnvironment.getVirtualPrivateStorageDir(userId).getAbsolutePath();
        NativeEngine.whitelist(privatePath, true);

        for (String storageRoot : storageRoots) {
            for (String whiteDir : whiteList) {
                // white list, do not redirect
                String whitePath = new File(storageRoot, whiteDir).getAbsolutePath();
                NativeEngine.whitelist(whitePath, true);
            }

            // Android 11 -> see https://developer.android.com/training/data-storage#scoped-storage
            // 安卓11 打开这个链接看看 https://developer.android.google.cn/training/data-storage#scoped-storage
            // see https://android-opengrok.bangnimang.net/android-11.0.0_r8/xref/frameworks/base/core/java/android/os/Environment.java
            // redirect xxx/Android/data/ -> /xxx/Android/data/<host>/virtual/<user>
            NativeEngine.redirectDirectory(new File(storageRoot, "Android/data/").getAbsolutePath(), privatePath);
            // redirect xxx/Android/obb/ -> /xxx/Android/data/<host>/virtual/<user>
            NativeEngine.redirectDirectory(new File(storageRoot, "Android/obb/").getAbsolutePath(), privatePath);
            // redirect /sdcard/ -> vsdcard
            NativeEngine.redirectDirectory(storageRoot, vsPath);
        }
    }

    @SuppressLint("SdCardPath")
    private HashSet<String> getMountPoints() {
        HashSet<String> mountPoints = new HashSet<>(3);
        mountPoints.add("/mnt/sdcard/");
        mountPoints.add("/sdcard/");
        // Redmi 10X Pro, Pixel 5... More mount points?
        // 1@die.lu
        mountPoints.add("/storage/self/primary/");
        String[] points = StorageManagerCompat.getAllPoints(VirtualCore.get().getContext());
        if (points != null) {
            Collections.addAll(mountPoints, points);
        }
        return mountPoints;

    }

    private Context createPackageContext(String packageName) {
        if (packageName == null || packageName.trim().isEmpty()) {
            throw new IllegalArgumentException("Package name is unavailable");
        }
        Context hostContext = VirtualCore.get().getContext();
        if (hostContext == null) {
            throw new IllegalStateException("Host context is unavailable");
        }
        try {
            Context context = hostContext.createPackageContext(packageName,
                    Context.CONTEXT_INCLUDE_CODE | Context.CONTEXT_IGNORE_SECURITY);
            if (context == null) {
                throw new IllegalStateException("Package context was null for " + packageName);
            }
            return context;
        } catch (PackageManager.NameNotFoundException e) {
            throw new IllegalStateException("Package context unavailable for " + packageName, e);
        }
    }

    private Object fixBoundApp(AppBindData data) {
        if (data == null || data.appInfo == null) {
            return null;
        }
        Object thread = VirtualCore.mainThread();
        Object boundApp = thread != null && mirror.android.app.ActivityThread.mBoundApplication != null
                ? mirror.android.app.ActivityThread.mBoundApplication.get(thread) : null;
        if (boundApp == null) {
            VLog.w(TAG, "ActivityThread.mBoundApplication is null; skipping host bind mirror updates");
            return null;
        }
        if (mirror.android.app.ActivityThread.AppBindData.appInfo != null) {
            mirror.android.app.ActivityThread.AppBindData.appInfo.set(boundApp, data.appInfo);
        }
        if (mirror.android.app.ActivityThread.AppBindData.processName != null) {
            mirror.android.app.ActivityThread.AppBindData.processName.set(boundApp, data.processName);
        }
        if (mirror.android.app.ActivityThread.AppBindData.instrumentationName != null) {
            mirror.android.app.ActivityThread.AppBindData.instrumentationName.set(
                    boundApp,
                    new ComponentName(data.appInfo.packageName, Instrumentation.class.getName())
            );
        }
        if (ActivityThread.AppBindData.providers != null) {
            ActivityThread.AppBindData.providers.set(boundApp, data.providers);
        }
        return boundApp;
    }

    private void installContentProviders(Context app, List<ProviderInfo> providers) {
        if (app == null || providers == null) {
            return;
        }
        Object mainThread = VirtualCore.mainThread();
        if (mainThread == null || ActivityThread.installProvider == null) {
            VLog.w(TAG, "Skipping content provider installation: ActivityThread unavailable");
            return;
        }
        long origId = Binder.clearCallingIdentity();
        try {
            for (ProviderInfo cpi : providers) {
                if (cpi == null) {
                    continue;
                }
                try {
                    ActivityThread.installProvider(mainThread, app, cpi, null);
                } catch (Throwable e) {
                    VLog.w(TAG, "Failed to install provider " + cpi.authority, e);
                }
            }
        } finally {
            Binder.restoreCallingIdentity(origId);
        }
    }

    @Override
    public IBinder acquireProviderClient(ProviderInfo info) {
        if (info == null) {
            return null;
        }
        if (mTempLock != null) {
            mTempLock.block();
        }
        if (!isBound()) {
            VClientImpl.get().bindApplication(info.packageName,
                    info.processName != null ? info.processName : info.packageName);
        }
        if (!isBound() || info.authority == null || info.authority.isEmpty()) {
            return null;
        }
        IInterface provider = null;
        String[] authorities = info.authority.split(";");
        String authority = authorities.length == 0 ? info.authority : authorities[0];
        Context hostContext = VirtualCore.get().getContext();
        if (hostContext == null || authority == null || authority.isEmpty()) {
            return null;
        }
        ContentResolver resolver = hostContext.getContentResolver();
        if (resolver == null) {
            return null;
        }
        ContentProviderClient client = null;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN) {
                client = resolver.acquireUnstableContentProviderClient(authority);
            } else {
                client = resolver.acquireContentProviderClient(authority);
            }
        } catch (Throwable e) {
            VLog.e(TAG, "", e);
        }
        if (client != null) {
            provider = mirror.android.content.ContentProviderClient.mContentProvider.get(client);
            client.release();
        }
        return provider != null ? provider.asBinder() : null;
    }

    private void fixInstalledProviders() {
        clearSettingProvider();
        Object mainThread = VirtualCore.mainThread();
        if (mainThread == null || ActivityThread.mProviderMap == null) {
            return;
        }
        Map clientMap = ActivityThread.mProviderMap.get(mainThread);
        if (clientMap == null || clientMap.isEmpty()) {
            return;
        }
        List<Object> records = new ArrayList<>(clientMap.values());
        for (Object clientRecord : records) {
            if (clientRecord == null) {
                continue;
            }
            try {
                if (BuildCompat.isOreo()) {
                    IInterface provider = ActivityThread.ProviderClientRecordJB.mProvider.get(clientRecord);
                    Object holder = ActivityThread.ProviderClientRecordJB.mHolder.get(clientRecord);
                    if (holder == null) {
                        continue;
                    }
                    ProviderInfo info = ContentProviderHolderOreo.info.get(holder);
                    if (info == null || info.authority == null) {
                        continue;
                    }
                    if (!info.authority.startsWith(VASettings.STUB_CP_AUTHORITY)) {
                        provider = ProviderHook.createProxy(true, info.authority, provider);
                        ActivityThread.ProviderClientRecordJB.mProvider.set(clientRecord, provider);
                        ContentProviderHolderOreo.provider.set(holder, provider);
                    }
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN) {
                    IInterface provider = ActivityThread.ProviderClientRecordJB.mProvider.get(clientRecord);
                    Object holder = ActivityThread.ProviderClientRecordJB.mHolder.get(clientRecord);
                    if (holder == null) {
                        continue;
                    }
                    ProviderInfo info = IActivityManager.ContentProviderHolder.info.get(holder);
                    if (info == null || info.authority == null) {
                        continue;
                    }
                    if (!info.authority.startsWith(VASettings.STUB_CP_AUTHORITY)) {
                        provider = ProviderHook.createProxy(true, info.authority, provider);
                        ActivityThread.ProviderClientRecordJB.mProvider.set(clientRecord, provider);
                        IActivityManager.ContentProviderHolder.provider.set(holder, provider);
                    }
                } else {
                    String authority = ActivityThread.ProviderClientRecord.mName.get(clientRecord);
                    IInterface provider = ActivityThread.ProviderClientRecord.mProvider.get(clientRecord);
                    if (provider != null && authority != null
                            && !authority.startsWith(VASettings.STUB_CP_AUTHORITY)) {
                        provider = ProviderHook.createProxy(true, authority, provider);
                        ActivityThread.ProviderClientRecord.mProvider.set(clientRecord, provider);
                    }
                }
            } catch (Throwable e) {
                VLog.w(TAG, "Failed to wrap installed provider record", e);
            }
        }

    }

    private void clearSettingProvider() {
        Object cache;
        if (Settings.System.sNameValueCache != null) {
            cache = Settings.System.sNameValueCache.get();
            if (cache != null) {
                clearContentProvider(cache);
            }
        }
        if (Settings.Secure.sNameValueCache != null) {
            cache = Settings.Secure.sNameValueCache.get();
            if (cache != null) {
                clearContentProvider(cache);
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1
                && Settings.Global.TYPE != null && Settings.Global.sNameValueCache != null) {
            cache = Settings.Global.sNameValueCache.get();
            if (cache != null) {
                clearContentProvider(cache);
            }
        }
    }

    private static void clearContentProvider(Object cache) {
        if (BuildCompat.isOreo()) {
            Object holder = Settings.NameValueCacheOreo.mProviderHolder.get(cache);
            if (holder != null) {
                Settings.ContentProviderHolder.mContentProvider.set(holder, null);
            }
        } else {
            Settings.NameValueCache.mContentProvider.set(cache, null);
        }
    }

    @Override
    public void finishActivity(IBinder token) {
        VActivityManager.get().finishActivity(token);
    }

    @Override
    public void scheduleNewIntent(String creator, IBinder token, Intent intent) {
        NewIntentData data = new NewIntentData();
        data.creator = creator;
        data.token = token;
        data.intent = intent;
        sendMessage(NEW_INTENT, data);
    }

    @Override
    public void scheduleReceiver(String processName, ComponentName component, Intent intent, PendingResultData resultData) {
        ReceiverData receiverData = new ReceiverData();
        receiverData.resultData = resultData;
        receiverData.intent = intent;
        receiverData.component = component;
        receiverData.processName = processName;
        sendMessage(RECEIVER, receiverData);
    }

    private void handleReceiver(ReceiverData data) {
        if (data == null || data.component == null) {
            VLog.w(TAG, "Dropping broadcast receiver with missing component data");
            return;
        }
        BroadcastReceiver.PendingResult result = data.resultData != null ? data.resultData.build() : null;
        try {
            if (data.intent == null) {
                throw new IllegalArgumentException("Receiver intent is null");
            }
            if (!isBound()) {
                String packageName = data.component.getPackageName();
                String processName = data.processName != null ? data.processName : packageName;
                bindApplication(packageName, processName);
            }
            Application application = mInitialApplication;
            if (application == null) {
                throw new IllegalStateException("Application was not created before receiver dispatch");
            }
            Context context = application.getBaseContext();
            if (context == null) {
                context = application;
            }
            Context receiverContext = context;
            if (ContextImpl.getReceiverRestrictedContext != null) {
                Context restricted = ContextImpl.getReceiverRestrictedContext.call(context);
                if (restricted != null) {
                    receiverContext = restricted;
                }
            }
            ClassLoader classLoader = context.getClassLoader();
            if (classLoader == null) {
                throw new IllegalStateException("Class loader unavailable for receiver");
            }
            String className = data.component.getClassName();
            BroadcastReceiver receiver = (BroadcastReceiver) classLoader.loadClass(className).newInstance();
            if (mirror.android.content.BroadcastReceiver.setPendingResult != null) {
                mirror.android.content.BroadcastReceiver.setPendingResult.call(receiver, result);
            }
            data.intent.setExtrasClassLoader(classLoader);
            if (data.intent.getComponent() == null) {
                data.intent.setComponent(data.component);
            }
            receiver.onReceive(receiverContext, data.intent);
            if (mirror.android.content.BroadcastReceiver.getPendingResult != null
                    && mirror.android.content.BroadcastReceiver.getPendingResult.call(receiver) != null
                    && result != null) {
                result.finish();
            }
        } catch (Exception e) {
            // must be this for misjudge of anti-virus!!
            throw new RuntimeException(String.format("Unable to start receiver: %s ", data.component), e);
        }
        if (data.resultData != null) {
            VActivityManager.get().broadcastFinish(data.resultData);
        }
    }

    /**
     * Resolves the host task id for an activity token without ever unboxing null from
     * reflection. Returns -1 when the task is unknown, matching the framework's own fallback.
     */
    public static int resolveCurrentTaskId(IBinder token) {
        if (token == null) {
            return -1;
        }
        try {
            Object activityManager = ActivityManagerNative.getDefault != null
                    ? ActivityManagerNative.getDefault.call() : null;
            if (activityManager == null || IActivityManager.getTaskForActivity == null) {
                VLog.w(TAG, "ActivityManager.getTaskForActivity unavailable; using task id -1");
                return -1;
            }
            Integer taskId = IActivityManager.getTaskForActivity.callWithException(
                    activityManager, token, false);
            if (taskId == null) {
                VLog.w(TAG, "ActivityManager.getTaskForActivity returned null; using task id -1");
            }
            return LaunchDiagnostics.resolveTaskId(taskId);
        } catch (Throwable e) {
            VLog.w(TAG, "Could not resolve task id for token " + token + "; using -1", e);
            return -1;
        }
    }

    @Override
    public IBinder createProxyService(ComponentName component, IBinder binder) {
        return ProxyServiceFactory.getProxyService(getCurrentApplication(), component, binder);
    }

    @Override
    public String getDebugInfo() {
        return "process : " + VirtualRuntime.getProcessName() + "\n" +
                "initialPkg : " + VirtualRuntime.getInitialPackageName() + "\n" +
                "vuid : " + vuid;
    }

    private static class RootThreadGroup extends ThreadGroup {

        RootThreadGroup(ThreadGroup parent) {
            super(parent, "VA-Root");
        }

        @Override
        public void uncaughtException(Thread t, Throwable e) {
            recordGuestCrash(t, e);
            CrashHandler handler = VClientImpl.gClient.crashHandler;
            if (handler != null) {
                handler.handleUncaughtException(t, e);
            } else {
                VLog.e("uncaught", e);
                System.exit(0);
            }
        }
    }

    /**
     * Writes an uncaught guest exception to the host app's private crash store before the guest
     * process exits, so the vault can show the stack trace after the user returns. Never throws
     * and never lets diagnostics interfere with the engine's normal crash handling.
     */
    private static void recordGuestCrash(Thread thread, Throwable error) {
        try {
            if (error == null) {
                return;
            }
            Context host = VirtualCore.get().getContext();
            if (host == null) {
                return;
            }
            File filesDir = host.getFilesDir();
            if (filesDir == null) {
                return;
            }
            String processName = null;
            try {
                processName = VirtualRuntime.getProcessName();
            } catch (Throwable ignored) {
            }
            if (processName == null || processName.isEmpty()) {
                try {
                    processName = VirtualCore.get().getProcessName();
                } catch (Throwable ignored) {
                }
            }
            String packageName = null;
            try {
                packageName = gClient.getCurrentPackage();
            } catch (Throwable ignored) {
            }
            String threadName = thread != null ? thread.getName() : null;
            GuestCrashStore.write(filesDir, processName, packageName, threadName,
                    collectCrashContext(), error);
        } catch (Throwable ignored) {
            // Diagnostics are best-effort only.
        }
    }

    private static String[] collectCrashContext() {
        List<String> lines = new ArrayList<>();
        try {
            String hostProcess = VirtualCore.get().getProcessName();
            if (hostProcess != null && !hostProcess.isEmpty()) {
                lines.add("Host process: " + hostProcess);
            }
        } catch (Throwable ignored) {
        }
        try {
            lines.add("Device: " + Build.MANUFACTURER + " " + Build.MODEL);
            lines.add("Android: API " + Build.VERSION.SDK_INT + " (" + Build.VERSION.RELEASE + ")");
            lines.add("ABIs: " + joinValues(Build.SUPPORTED_ABIS));
        } catch (Throwable ignored) {
        }
        try {
            AppBindData data = gClient.mBoundApplication;
            ApplicationInfo ai = data != null ? data.appInfo : null;
            if (ai != null) {
                lines.add("Guest target SDK: " + ai.targetSdkVersion);
                lines.add("Guest source dir: " + ai.sourceDir);
                if (ai.splitSourceDirs != null && ai.splitSourceDirs.length > 0) {
                    lines.add("Guest splits: " + joinValues(ai.splitSourceDirs));
                }
                lines.add("Guest native library dir: " + ai.nativeLibraryDir);
            }
        } catch (Throwable ignored) {
        }
        try {
            Context host = VirtualCore.get().getContext();
            if (host != null) {
                PackageManager pm = host.getPackageManager();
                if (pm != null) {
                    android.content.pm.PackageInfo hostInfo =
                            pm.getPackageInfo(host.getPackageName(), 0);
                    if (hostInfo != null) {
                        lines.add("Host version: " + hostInfo.versionName
                                + " (" + hostInfo.versionCode + ")");
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return lines.toArray(new String[0]);
    }

    private static String joinValues(String[] values) {
        if (values == null || values.length == 0) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < values.length; i++) {
            if (i > 0) {
                sb.append(", ");
            }
            sb.append(values[i]);
        }
        return sb.toString();
    }

    private final class NewIntentData {
        String creator;
        IBinder token;
        Intent intent;
    }

    private final class AppBindData {
        String processName;
        ApplicationInfo appInfo;
        List<ProviderInfo> providers;
        Object info;
    }

    private final class ReceiverData {
        PendingResultData resultData;
        Intent intent;
        ComponentName component;
        String processName;
    }

    private class H extends Handler {

        private H() {
            super(Looper.getMainLooper());
        }

        @Override
        public void handleMessage(Message msg) {
            switch (msg.what) {
                case NEW_INTENT: {
                    handleNewIntent((NewIntentData) msg.obj);
                }
                break;
                case RECEIVER: {
                    handleReceiver((ReceiverData) msg.obj);
                }
            }
        }
    }
}

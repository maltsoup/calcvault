package com.lody.virtual.client.hook.proxies.pm;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Rect;
import android.os.Build;
import android.os.IInterface;
import android.os.UserHandle;
import android.text.TextUtils;
import android.util.Log;

import com.lody.virtual.client.core.VirtualCore;
import com.lody.virtual.client.hook.base.BinderInvocationProxy;
import com.lody.virtual.client.hook.base.DefaultMethodProxy;
import com.lody.virtual.client.hook.base.MethodProxy;
import com.lody.virtual.client.ipc.VActivityManager;
import com.lody.virtual.client.ipc.VPackageManager;
import com.lody.virtual.helper.compat.ParceledListSliceCompat;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import mirror.android.content.pm.ILauncherApps;

/**
 * Virtualizes {@code ILauncherApps} for the guest launcher.
 *
 * <p>Lawnchair (running as a guest app inside CalcVault) asks this service which apps exist.
 * Forwarding those calls to the host service would expose the phone's real launcher state, so
 * this stub never invokes the wrapped binder. Instead it reports:
 * <ul>
 *     <li>every cloned virtual app that declares a MAIN/LAUNCHER activity, and</li>
 *     <li>a small set of synthetic vault shortcuts declared by the host manifest (Images,
 *     Videos, Files, Manage Apps, Settings, Calculator).</li>
 * </ul>
 *
 * <p>The host package name, the bundled launcher itself and all other host apps are never
 * listed. Methods without a dedicated proxy fall back to {@link DefaultMethodProxy}, which
 * returns empty/neutral values instead of forwarding to the host.
 *
 * <p>API 31 changed {@code getLauncherActivities} / {@code resolveLauncherActivityInternal}
 * from {@code ResolveInfo} / {@code ActivityInfo} to {@code LauncherActivityInfoInternal};
 * the conversion happens reflectively so the engine keeps compiling against SDK 35 while
 * tolerating the API 36 constructor (which has an extra {@code supportsMultiInstance} flag).
 */
public class LauncherAppsStub extends BinderInvocationProxy {

    private static final String TAG = "LauncherAppsStub";
    private static final String BUNDLED_LAUNCHER_PKG = "app.lawnchair";
    private static final String META_VAULT_TARGET = "io.github.maltsoup.calcvault.VAULT_TARGET";
    private static final String SYSTEM_USER_TYPE = "android.os.usertype.full.SYSTEM";

    private static volatile Object sIncrementalStatesInfo;
    private static volatile boolean sIncrementalStatesFailed;
    private static volatile Constructor<?> sInternalCtor;
    private static volatile boolean sInternalCtorResolved;

    public LauncherAppsStub() {
        super(ILauncherApps.Stub.asInterface, Context.LAUNCHER_APPS_SERVICE);
    }

    @Override
    protected void onBindMethods() {
        super.onBindMethods();
        if (getInvocationStub() == null) {
            return;
        }
        getInvocationStub().setFallbackProxy(new DefaultMethodProxy());
        addMethodProxy(new GetLauncherActivities());
        addMethodProxy(new ResolveActivity());
        addMethodProxy(new ResolveLauncherActivity());
        addMethodProxy(new StartActivityAsUser());
        addMethodProxy(new ShowAppDetailsAsUser());
        addMethodProxy(new IsPackageEnabled());
        addMethodProxy(new IsActivityEnabled());
        addMethodProxy(new GetApplicationInfo());
        addMethodProxy(new AddOnAppsChangedListener());
        addMethodProxy(new RemoveOnAppsChangedListener());
        addMethodProxy(new HasShortcutHostPermission());
        addMethodProxy(new GetShortcutConfigActivities());
        addMethodProxy(new StartShortcut());
        addMethodProxy(new GetShortcutIconResId());
        addMethodProxy(new GetUserProfiles());
        addMethodProxy(new GetLauncherUserInfo());
        addMethodProxy(new GetPreInstalledSystemPackages());
    }

    // ---------------------------------------------------------------------------------------------
    // Synthetic host shortcuts
    // ---------------------------------------------------------------------------------------------

    private static final class HostShortcut {
        final ActivityInfo info;
        final String target;

        HostShortcut(ActivityInfo info, String target) {
            this.info = info;
            this.target = target;
        }
    }

    private static List<HostShortcut> loadHostShortcuts() {
        List<HostShortcut> result = new ArrayList<>();
        VirtualCore core = VirtualCore.get();
        PackageManager unhooked = core.getUnHookPackageManager();
        String host = core.getHostPkg();
        if (unhooked == null || TextUtils.isEmpty(host)) {
            return result;
        }
        try {
            PackageInfo pi = unhooked.getPackageInfo(host,
                    PackageManager.GET_ACTIVITIES | PackageManager.GET_META_DATA);
            ApplicationInfo hostApp = unhooked.getApplicationInfo(host, 0);
            if (pi == null || pi.activities == null || hostApp == null) {
                return result;
            }
            for (ActivityInfo source : pi.activities) {
                if (source == null || source.metaData == null) {
                    continue;
                }
                String target = source.metaData.getString(META_VAULT_TARGET);
                if (TextUtils.isEmpty(target)) {
                    continue;
                }
                ActivityInfo info = new ActivityInfo(source);
                info.applicationInfo = hostApp;
                info.packageName = host;
                info.name = source.name;
                info.enabled = true;
                info.exported = false;
                result.add(new HostShortcut(info, target));
            }
        } catch (Throwable t) {
            Log.w(TAG, "Could not load host vault shortcuts", t);
        }
        return result;
    }

    private static List<ResolveInfo> hostShortcutResolveInfos() {
        List<ResolveInfo> result = new ArrayList<>();
        for (HostShortcut shortcut : loadHostShortcuts()) {
            ResolveInfo ri = new ResolveInfo();
            ri.activityInfo = shortcut.info;
            ri.labelRes = shortcut.info.labelRes;
            ri.icon = shortcut.info.icon;
            ri.nonLocalizedLabel = shortcut.info.nonLocalizedLabel;
            result.add(ri);
        }
        return result;
    }

    // ---------------------------------------------------------------------------------------------
    // Guest launcher activities
    // ---------------------------------------------------------------------------------------------

    private static List<ResolveInfo> guestLauncherActivities(String packageName) {
        List<ResolveInfo> result = new ArrayList<>();
        try {
            Intent intent = new Intent(Intent.ACTION_MAIN);
            intent.addCategory(Intent.CATEGORY_LAUNCHER);
            if (!TextUtils.isEmpty(packageName)) {
                intent.setPackage(packageName);
            }
            List<ResolveInfo> resolved = VPackageManager.get()
                    .queryIntentActivities(intent, null, 0, 0);
            if (resolved == null) {
                return result;
            }
            String host = VirtualCore.get().getHostPkg();
            for (ResolveInfo ri : resolved) {
                if (ri == null || ri.activityInfo == null) {
                    continue;
                }
                ActivityInfo ai = ri.activityInfo;
                if (TextUtils.isEmpty(ai.packageName) || TextUtils.isEmpty(ai.name)) {
                    continue;
                }
                if (ai.applicationInfo == null) {
                    continue;
                }
                if (host.equals(ai.packageName) || BUNDLED_LAUNCHER_PKG.equals(ai.packageName)) {
                    continue;
                }
                if (!TextUtils.isEmpty(packageName) && !packageName.equals(ai.packageName)) {
                    continue;
                }
                result.add(ri);
            }
        } catch (Throwable t) {
            Log.w(TAG, "Could not query virtual launcher activities", t);
        }
        return result;
    }

    private static List<ResolveInfo> collectLauncherActivities(String packageName) {
        List<ResolveInfo> result = new ArrayList<>();
        String host = VirtualCore.get().getHostPkg();
        boolean filterHost = !TextUtils.isEmpty(packageName) && !host.equals(packageName);
        boolean filterGuest = !TextUtils.isEmpty(packageName) && host.equals(packageName);
        if (!filterHost) {
            result.addAll(hostShortcutResolveInfos());
        }
        if (!filterGuest) {
            result.addAll(guestLauncherActivities(packageName));
        }
        return result;
    }

    // ---------------------------------------------------------------------------------------------
    // Resolution and launches
    // ---------------------------------------------------------------------------------------------

    private static ActivityInfo resolveComponent(ComponentName component) {
        if (component == null || component.getPackageName() == null
                || component.getClassName() == null) {
            return null;
        }
        String pkg = component.getPackageName();
        String host = VirtualCore.get().getHostPkg();
        if (host.equals(pkg)) {
            for (HostShortcut shortcut : loadHostShortcuts()) {
                if (component.getClassName().equals(shortcut.info.name)) {
                    return shortcut.info;
                }
            }
            return null;
        }
        if (BUNDLED_LAUNCHER_PKG.equals(pkg)) {
            return null;
        }
        try {
            if (!VirtualCore.get().isAppInstalledAsUser(0, pkg)) {
                return null;
            }
            return VPackageManager.get().getActivityInfo(component, 0, 0);
        } catch (Throwable t) {
            Log.w(TAG, "Could not resolve virtual activity " + component, t);
            return null;
        }
    }

    private static void startComponent(ComponentName component, Rect sourceBounds) {
        if (component == null) {
            return;
        }
        String pkg = component.getPackageName();
        if (pkg == null || component.getClassName() == null) {
            return;
        }
        String host = VirtualCore.get().getHostPkg();
        if (host.equals(pkg)) {
            // Only the synthetic vault shortcuts may leave the sandbox for the host package.
            if (resolveComponent(component) == null) {
                return;
            }
        } else {
            if (BUNDLED_LAUNCHER_PKG.equals(pkg)) {
                return;
            }
            if (!VirtualCore.get().isAppInstalledAsUser(0, pkg)) {
                return;
            }
        }
        Intent intent = new Intent();
        intent.setComponent(component);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (sourceBounds != null) {
            intent.setSourceBounds(sourceBounds);
        }
        try {
            if (host.equals(pkg)) {
                // Host synthetic trampolines fall through the hooked startActivity to the real
                // activity manager with the host package as the caller.
                VirtualCore.get().getContext().startActivity(intent);
            } else {
                // Guest components stay inside the virtual task stack.
                VActivityManager.get().startActivity(intent, 0);
            }
        } catch (Throwable t) {
            Log.w(TAG, "Could not launch " + component, t);
        }
    }

    // ---------------------------------------------------------------------------------------------
    // API 31+ framework object construction
    // ---------------------------------------------------------------------------------------------

    private static UserHandle userHandle(int userId) {
        try {
            Constructor<UserHandle> ctor = UserHandle.class.getConstructor(int.class);
            return ctor.newInstance(userId);
        } catch (Throwable t) {
            return android.os.Process.myUserHandle();
        }
    }

    private static Object incrementalStatesInfo() {
        if (sIncrementalStatesInfo != null || sIncrementalStatesFailed) {
            return sIncrementalStatesInfo;
        }
        synchronized (LauncherAppsStub.class) {
            if (sIncrementalStatesInfo != null || sIncrementalStatesFailed) {
                return sIncrementalStatesInfo;
            }
            try {
                Class<?> cls = Class.forName("android.content.pm.IncrementalStatesInfo");
                Object value;
                try {
                    Constructor<?> ctor = cls.getConstructor(boolean.class, float.class, long.class);
                    value = ctor.newInstance(false, 0f, 0L);
                } catch (NoSuchMethodException e) {
                    Constructor<?> ctor = cls.getConstructor(boolean.class, float.class);
                    value = ctor.newInstance(false, 0f);
                }
                sIncrementalStatesInfo = value;
            } catch (Throwable t) {
                sIncrementalStatesFailed = true;
                Log.w(TAG, "IncrementalStatesInfo unavailable", t);
            }
            return sIncrementalStatesInfo;
        }
    }

    private static Constructor<?> launcherActivityInternalConstructor(Class<?> cls) {
        if (sInternalCtorResolved) {
            return sInternalCtor;
        }
        synchronized (LauncherAppsStub.class) {
            if (!sInternalCtorResolved) {
                for (Constructor<?> ctor : cls.getConstructors()) {
                    Class<?>[] params = ctor.getParameterTypes();
                    if (params.length == 3
                            && params[0] == ActivityInfo.class
                            && params[2] == UserHandle.class) {
                        sInternalCtor = ctor;
                        break;
                    }
                }
                if (sInternalCtor == null) {
                    for (Constructor<?> ctor : cls.getConstructors()) {
                        Class<?>[] params = ctor.getParameterTypes();
                        if (params.length == 4
                                && params[0] == ActivityInfo.class
                                && params[2] == UserHandle.class
                                && params[3] == boolean.class) {
                            sInternalCtor = ctor;
                            break;
                        }
                    }
                }
                sInternalCtorResolved = true;
            }
            return sInternalCtor;
        }
    }

    private static Object newLauncherActivityInfoInternal(ActivityInfo info, UserHandle user) {
        if (info == null) {
            return null;
        }
        Object incremental = incrementalStatesInfo();
        if (incremental == null) {
            return null;
        }
        try {
            Class<?> cls = Class.forName("android.content.pm.LauncherActivityInfoInternal");
            Constructor<?> ctor = launcherActivityInternalConstructor(cls);
            if (ctor == null) {
                return null;
            }
            if (ctor.getParameterTypes().length == 4) {
                return ctor.newInstance(info, incremental, user, false);
            }
            return ctor.newInstance(info, incremental, user);
        } catch (Throwable t) {
            Log.w(TAG, "Could not build LauncherActivityInfoInternal", t);
            return null;
        }
    }

    private static List<Object> toInternalList(List<ResolveInfo> list) {
        List<Object> result = new ArrayList<>(list.size());
        UserHandle user = userHandle(0);
        for (ResolveInfo ri : list) {
            Object internal = newLauncherActivityInfoInternal(ri.activityInfo, user);
            if (internal != null) {
                result.add(internal);
            }
        }
        return result;
    }

    private static Object launcherUserInfo() {
        try {
            Class<?> builder = Class.forName("android.content.pm.LauncherUserInfo$Builder");
            Constructor<?> ctor = builder.getConstructor(String.class, int.class);
            Object instance = ctor.newInstance(SYSTEM_USER_TYPE, 0);
            return builder.getMethod("build").invoke(instance);
        } catch (Throwable t) {
            Log.w(TAG, "LauncherUserInfo unavailable", t);
            return null;
        }
    }

    private static <T> T findArg(Object[] args, Class<T> type) {
        if (args == null) {
            return null;
        }
        for (Object arg : args) {
            if (type.isInstance(arg)) {
                return type.cast(arg);
            }
        }
        return null;
    }

    // ---------------------------------------------------------------------------------------------
    // Method proxies
    // ---------------------------------------------------------------------------------------------

    private static final class GetLauncherActivities extends MethodProxy {
        @Override
        public String getMethodName() {
            return "getLauncherActivities";
        }

        @Override
        public Object call(Object who, Method method, Object... args) throws Throwable {
            String packageName = args != null && args.length > 1 ? (String) args[1] : null;
            List<ResolveInfo> activities = collectLauncherActivities(packageName);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                return ParceledListSliceCompat.create(toInternalList(activities));
            }
            return ParceledListSliceCompat.create(activities);
        }
    }

    private static final class ResolveActivity extends MethodProxy {
        @Override
        public String getMethodName() {
            return "resolveActivity";
        }

        @Override
        public Object call(Object who, Method method, Object... args) throws Throwable {
            ComponentName component = findArg(args, ComponentName.class);
            return resolveComponent(component);
        }
    }

    private static final class ResolveLauncherActivity extends MethodProxy {
        @Override
        public String getMethodName() {
            return "resolveLauncherActivityInternal";
        }

        @Override
        public Object call(Object who, Method method, Object... args) throws Throwable {
            ComponentName component = findArg(args, ComponentName.class);
            ActivityInfo info = resolveComponent(component);
            if (info == null) {
                return null;
            }
            return newLauncherActivityInfoInternal(info, userHandle(0));
        }
    }

    private static final class StartActivityAsUser extends MethodProxy {
        @Override
        public String getMethodName() {
            return "startActivityAsUser";
        }

        @Override
        public Object call(Object who, Method method, Object... args) throws Throwable {
            ComponentName component = findArg(args, ComponentName.class);
            Rect sourceBounds = findArg(args, Rect.class);
            startComponent(component, sourceBounds);
            return null;
        }
    }

    private static final class ShowAppDetailsAsUser extends MethodProxy {
        @Override
        public String getMethodName() {
            return "showAppDetailsAsUser";
        }

        @Override
        public Object call(Object who, Method method, Object... args) throws Throwable {
            // Details screens of cloned apps live outside the virtual sandbox; ignore.
            return null;
        }
    }

    private static final class IsPackageEnabled extends MethodProxy {
        @Override
        public String getMethodName() {
            return "isPackageEnabled";
        }

        @Override
        public Object call(Object who, Method method, Object... args) throws Throwable {
            if (args == null || args.length < 2 || !(args[1] instanceof String)) {
                return false;
            }
            String pkg = (String) args[1];
            String host = VirtualCore.get().getHostPkg();
            if (host.equals(pkg) || BUNDLED_LAUNCHER_PKG.equals(pkg)) {
                return true;
            }
            try {
                return VirtualCore.get().isAppInstalledAsUser(0, pkg);
            } catch (Throwable t) {
                return false;
            }
        }
    }

    private static final class IsActivityEnabled extends MethodProxy {
        @Override
        public String getMethodName() {
            return "isActivityEnabled";
        }

        @Override
        public Object call(Object who, Method method, Object... args) throws Throwable {
            ComponentName component = findArg(args, ComponentName.class);
            return resolveComponent(component) != null;
        }
    }

    private static final class GetApplicationInfo extends MethodProxy {
        @Override
        public String getMethodName() {
            return "getApplicationInfo";
        }

        @Override
        public Object call(Object who, Method method, Object... args) throws Throwable {
            if (args == null || args.length < 3 || !(args[1] instanceof String)) {
                return null;
            }
            String pkg = (String) args[1];
            int flags = args[2] instanceof Number ? ((Number) args[2]).intValue() : 0;
            String host = VirtualCore.get().getHostPkg();
            try {
                if (host.equals(pkg)) {
                    PackageManager pm = VirtualCore.get().getUnHookPackageManager();
                    return pm != null ? pm.getApplicationInfo(pkg, flags) : null;
                }
                if (BUNDLED_LAUNCHER_PKG.equals(pkg)
                        || VirtualCore.get().isAppInstalledAsUser(0, pkg)) {
                    return VPackageManager.get().getApplicationInfo(pkg, flags, 0);
                }
            } catch (Throwable t) {
                Log.w(TAG, "Could not load application info for " + pkg, t);
            }
            return null;
        }
    }

    private static final class AddOnAppsChangedListener extends MethodProxy {
        @Override
        public String getMethodName() {
            return "addOnAppsChangedListener";
        }

        @Override
        public Object call(Object who, Method method, Object... args) throws Throwable {
            // Never register a guest listener with the host service.
            return null;
        }
    }

    private static final class RemoveOnAppsChangedListener extends MethodProxy {
        @Override
        public String getMethodName() {
            return "removeOnAppsChangedListener";
        }

        @Override
        public Object call(Object who, Method method, Object... args) throws Throwable {
            return null;
        }
    }

    private static final class HasShortcutHostPermission extends MethodProxy {
        @Override
        public String getMethodName() {
            return "hasShortcutHostPermission";
        }

        @Override
        public Object call(Object who, Method method, Object... args) throws Throwable {
            return false;
        }
    }

    private static final class GetShortcutConfigActivities extends MethodProxy {
        @Override
        public String getMethodName() {
            return "getShortcutConfigActivities";
        }

        @Override
        public Object call(Object who, Method method, Object... args) throws Throwable {
            return ParceledListSliceCompat.create(new ArrayList<>());
        }
    }

    private static final class StartShortcut extends MethodProxy {
        @Override
        public String getMethodName() {
            return "startShortcut";
        }

        @Override
        public Object call(Object who, Method method, Object... args) throws Throwable {
            return false;
        }
    }

    private static final class GetShortcutIconResId extends MethodProxy {
        @Override
        public String getMethodName() {
            return "getShortcutIconResId";
        }

        @Override
        public Object call(Object who, Method method, Object... args) throws Throwable {
            return 0;
        }
    }

    private static final class GetUserProfiles extends MethodProxy {
        @Override
        public String getMethodName() {
            return "getUserProfiles";
        }

        @Override
        public Object call(Object who, Method method, Object... args) throws Throwable {
            List<UserHandle> profiles = new ArrayList<>(1);
            profiles.add(userHandle(0));
            return profiles;
        }
    }

    private static final class GetLauncherUserInfo extends MethodProxy {
        @Override
        public String getMethodName() {
            return "getLauncherUserInfo";
        }

        @Override
        public Object call(Object who, Method method, Object... args) throws Throwable {
            return launcherUserInfo();
        }
    }

    private static final class GetPreInstalledSystemPackages extends MethodProxy {
        @Override
        public String getMethodName() {
            return "getPreInstalledSystemPackages";
        }

        @Override
        public Object call(Object who, Method method, Object... args) throws Throwable {
            return new ArrayList<String>();
        }
    }
}

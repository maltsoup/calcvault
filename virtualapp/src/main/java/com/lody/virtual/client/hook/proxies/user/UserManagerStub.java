package com.lody.virtual.client.hook.proxies.user;

import android.annotation.TargetApi;
import android.content.Context;
import android.os.Build;
import android.os.Bundle;
import android.os.UserHandle;
import android.util.Log;

import com.lody.virtual.client.hook.base.BinderInvocationProxy;
import com.lody.virtual.client.hook.base.DefaultMethodProxy;
import com.lody.virtual.client.hook.base.MethodProxy;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import mirror.android.os.IUserManager;

/**
 * Virtualizes {@code IUserManager} for guest apps (most importantly the bundled Lawnchair).
 *
 * <p>The virtual space always presents exactly one user: user 0, a full, primary, admin,
 * initialized, unlocked system user named "Admin" with serial number 0. This mirrors what a
 * normal single-user phone reports and prevents the launcher from discovering the phone's real
 * work profiles, private space or secondary users.
 *
 * <p>Methods that mutate user state are accepted as no-ops. Methods without a dedicated proxy
 * fall back to {@link DefaultMethodProxy}, so nothing reaches the host user manager.
 */
@TargetApi(Build.VERSION_CODES.JELLY_BEAN_MR1)
public class UserManagerStub extends BinderInvocationProxy {

    private static final String TAG = "UserManagerStub";
    private static final String SYSTEM_USER_TYPE = "android.os.usertype.full.SYSTEM";
    private static final int SYSTEM_USER_FLAGS =
            0x00000001 // FLAG_PRIMARY
            | 0x00000002 // FLAG_ADMIN
            | 0x00000010 // FLAG_INITIALIZED
            | 0x00000400 // FLAG_FULL
            | 0x00000800 // FLAG_SYSTEM
            | 0x00004000; // FLAG_MAIN

    private static volatile Object sUserInfo;
    private static volatile Object sUserProperties;
    private static volatile boolean sUserPropertiesTried;
    private static volatile UserHandle sUserHandle;

    public UserManagerStub() {
        super(IUserManager.Stub.asInterface, Context.USER_SERVICE);
    }

    @Override
    protected void onBindMethods() {
        super.onBindMethods();
        if (getInvocationStub() == null) {
            return;
        }
        getInvocationStub().setFallbackProxy(new DefaultMethodProxy());

        addMethodProxy(new UserInfoResult("getUserInfo"));
        addMethodProxy(new UserInfoResult("getPrimaryUser"));
        addMethodProxy(new ListResult("getUsers", true));
        addMethodProxy(new ListResult("getProfiles", true));
        addMethodProxy(new ListResult("getGuestUsers", false));
        addMethodProxy(new IntArrayResult("getProfileIds", 0));
        addMethodProxy(new IntArrayResult("getProfileIdsExcludingHidden", 0));
        addMethodProxy(new IntArrayResult("getVisibleUsers", 0));
        addMethodProxy(new EmptyStringArray("getPreInstallableSystemPackages"));
        addMethodProxy(new BundleResult("getUserRestrictions"));
        addMethodProxy(new BundleResult("getApplicationRestrictions"));
        addMethodProxy(new BundleResult("getApplicationRestrictionsForUser"));
        addMethodProxy(new BundleResult("getDefaultGuestRestrictions"));

        addMethodProxy(new IntResult("getMainUserId", 0));
        addMethodProxy(new IntResult("getCredentialOwnerProfile", 0));
        addMethodProxy(new IntResult("getProfileParentId", 0));
        addMethodProxy(new IntResult("getUserSerialNumber", 0));
        addMethodProxy(new IntResult("getUserHandle", 0));
        addMethodProxy(new IntResult("getUserSwitchability", 0));
        addMethodProxy(new IntResult("getMainDisplayIdAssignedToUser", 0));
        addMethodProxy(new IntResult("getBootUser", 0));

        addMethodProxy(new LongResult("getUserCreationTime", 0L));
        addMethodProxy(new LongResult("getUserStartRealtime", 0L));
        addMethodProxy(new LongResult("getUserUnlockRealtime", 0L));

        addMethodProxy(new BooleanResult("isUserUnlocked", true));
        addMethodProxy(new BooleanResult("isUserUnlockingOrUnlocked", true));
        addMethodProxy(new BooleanResult("isUserRunning", true));
        addMethodProxy(new BooleanResult("isUserForeground", true));
        addMethodProxy(new BooleanResult("isUserVisible", true));
        addMethodProxy(new BooleanResult("isAdminUser", true));
        addMethodProxy(new BooleanResult("isForegroundUserAdmin", true));
        addMethodProxy(new BooleanResult("isUserNameSet", true));
        addMethodProxy(new BooleanResult("isUserTypeEnabled", true));
        addMethodProxy(new BooleanResult("isSameProfileGroup", true));
        addMethodProxy(new BooleanResult("isQuietModeEnabled", false));
        addMethodProxy(new BooleanResult("requestQuietModeEnabled", false));
        addMethodProxy(new BooleanResult("isManagedProfile", false));
        addMethodProxy(new BooleanResult("isPrivateProfile", false));
        addMethodProxy(new BooleanResult("isDemoUser", false));
        addMethodProxy(new BooleanResult("isRestricted", false));
        addMethodProxy(new BooleanResult("isPreCreated", false));
        addMethodProxy(new BooleanResult("isHeadlessSystemUserMode", false));
        addMethodProxy(new BooleanResult("hasRestrictedProfiles", false));
        addMethodProxy(new BooleanResult("canHaveRestrictedProfile", false));
        addMethodProxy(new BooleanResult("canAddPrivateProfile", false));
        addMethodProxy(new BooleanResult("canAddMoreManagedProfiles", false));
        addMethodProxy(new BooleanResult("hasBadge", false));

        addMethodProxy(new StringResult("getProfileType", SYSTEM_USER_TYPE));
        addMethodProxy(new StringResult("getUserName", "Admin"));
        addMethodProxy(new UserInfoResult("getUserPropertiesCopy"));
        addMethodProxy(new UserInfoResult("getUserProperties"));
        addMethodProxy(new UserProfileTypeResult());
    }

    // ---------------------------------------------------------------------------------------------
    // Framework data holders
    // ---------------------------------------------------------------------------------------------

    private static Object userInfo() {
        Object value = sUserInfo;
        if (value != null) {
            return value;
        }
        synchronized (UserManagerStub.class) {
            if (sUserInfo == null) {
                try {
                    Class<?> cls = Class.forName("android.content.pm.UserInfo");
                    Object created = null;
                    try {
                        Constructor<?> ctor = cls.getConstructor(int.class, String.class,
                                String.class, int.class, String.class);
                        created = ctor.newInstance(0, "Admin", null, SYSTEM_USER_FLAGS,
                                SYSTEM_USER_TYPE);
                    } catch (NoSuchMethodException ignored) {
                        // Android 8-11 has no user type.
                    }
                    if (created == null) {
                        try {
                            Constructor<?> ctor = cls.getConstructor(int.class, String.class,
                                    String.class, int.class);
                            created = ctor.newInstance(0, "Admin", null, SYSTEM_USER_FLAGS);
                        } catch (NoSuchMethodException ignored) {
                            // Older Android.
                        }
                    }
                    if (created == null) {
                        Constructor<?> ctor = cls.getConstructor(int.class, String.class, int.class);
                        created = ctor.newInstance(0, "Admin",
                                0x00000001 | 0x00000002 | 0x00000010);
                    }
                    sUserInfo = created;
                } catch (Throwable t) {
                    Log.w(TAG, "Could not build UserInfo", t);
                }
            }
            return sUserInfo;
        }
    }

    private static Object userProperties() {
        if (sUserProperties != null || sUserPropertiesTried) {
            return sUserProperties;
        }
        synchronized (UserManagerStub.class) {
            if (!sUserPropertiesTried) {
                try {
                    Class<?> builder = Class.forName("android.content.pm.UserProperties$Builder");
                    Object instance = builder.getDeclaredConstructor().newInstance();
                    sUserProperties = builder.getMethod("build").invoke(instance);
                } catch (Throwable t) {
                    // Class only exists on Android 14+.
                }
                sUserPropertiesTried = true;
            }
            return sUserProperties;
        }
    }

    private static UserHandle userHandle() {
        UserHandle handle = sUserHandle;
        if (handle != null) {
            return handle;
        }
        synchronized (UserManagerStub.class) {
            if (sUserHandle == null) {
                try {
                    Constructor<UserHandle> ctor = UserHandle.class.getConstructor(int.class);
                    sUserHandle = ctor.newInstance(0);
                } catch (Throwable t) {
                    sUserHandle = android.os.Process.myUserHandle();
                }
            }
            return sUserHandle;
        }
    }

    private static boolean isSystemUser(int userId) {
        return userId == 0;
    }

    // ---------------------------------------------------------------------------------------------
    // Proxies
    // ---------------------------------------------------------------------------------------------

    private static abstract class Base extends MethodProxy {
        private final String mName;
        private final Object mValue;

        Base(String name, Object value) {
            this.mName = name;
            this.mValue = value;
        }

        @Override
        public String getMethodName() {
            return mName;
        }

        @Override
        public Object call(Object who, Method method, Object... args) throws Throwable {
            return mValue;
        }
    }

    private static final class IntResult extends Base {
        IntResult(String name, int value) {
            super(name, value);
        }
    }

    private static final class LongResult extends Base {
        LongResult(String name, long value) {
            super(name, value);
        }
    }

    private static final class BooleanResult extends Base {
        BooleanResult(String name, boolean value) {
            super(name, value);
        }
    }

    private static final class StringResult extends Base {
        StringResult(String name, String value) {
            super(name, value);
        }
    }

    private static final class IntArrayResult extends Base {
        IntArrayResult(String name, int value) {
            super(name, new int[]{value});
        }
    }

    private static final class EmptyStringArray extends Base {
        EmptyStringArray(String name) {
            super(name, new String[0]);
        }
    }

    private static final class BundleResult extends MethodProxy {
        private final String mName;

        BundleResult(String name) {
            this.mName = name;
        }

        @Override
        public String getMethodName() {
            return mName;
        }

        @Override
        public Object call(Object who, Method method, Object... args) throws Throwable {
            return new Bundle();
        }
    }

    private static final class ListResult extends MethodProxy {
        private final String mName;
        private final boolean mIncludeSystemUser;

        ListResult(String name, boolean includeSystemUser) {
            this.mName = name;
            this.mIncludeSystemUser = includeSystemUser;
        }

        @Override
        public String getMethodName() {
            return mName;
        }

        @Override
        public Object call(Object who, Method method, Object... args) throws Throwable {
            if (!mIncludeSystemUser) {
                return new ArrayList<>();
            }
            List<Object> users = new ArrayList<>(1);
            Object info = userInfo();
            if (info != null) {
                users.add(info);
            }
            return users;
        }
    }

    private static final class UserInfoResult extends MethodProxy {
        private final String mName;

        UserInfoResult(String name) {
            this.mName = name;
        }

        @Override
        public String getMethodName() {
            return mName;
        }

        @Override
        public Object call(Object who, Method method, Object... args) throws Throwable {
            if ("getUserInfo".equals(mName)) {
                // Never report a user other than the single virtual system user.
                if (args != null && args.length > 0 && args[0] instanceof Number
                        && ((Number) args[0]).intValue() != 0) {
                    return null;
                }
            }
            if ("getUserPropertiesCopy".equals(mName) || "getUserProperties".equals(mName)) {
                return userProperties();
            }
            return userInfo();
        }
    }

    private static final class UserProfileTypeResult extends MethodProxy {
        @Override
        public String getMethodName() {
            return "isUserOfType";
        }

        @Override
        public Object call(Object who, Method method, Object... args) throws Throwable {
            String type = null;
            if (args != null) {
                for (Object arg : args) {
                    if (arg instanceof String) {
                        type = (String) arg;
                    }
                }
            }
            return type == null || SYSTEM_USER_TYPE.equals(type);
        }
    }
}

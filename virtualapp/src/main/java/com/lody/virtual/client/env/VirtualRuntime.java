package com.lody.virtual.client.env;

import android.content.pm.ApplicationInfo;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.os.RemoteException;

import com.lody.virtual.client.core.VirtualCore;
import com.lody.virtual.helper.utils.VLog;

import mirror.android.ddm.DdmHandleAppName;
import mirror.android.ddm.DdmHandleAppNameJBMR1;

/**
 * @author Lody
 *         <p>
 *         <p/>
 *         Runtime Environment for App.
 */
public class VirtualRuntime {

    private static final Handler sUIHandler = new Handler(Looper.getMainLooper());

    private static String sInitialPackageName;
    private static String sProcessName;

    public static Handler getUIHandler() {
        return sUIHandler;
    }

    public static String getProcessName() {
        return sProcessName;
    }

    public static String getInitialPackageName() {
        return sInitialPackageName;
    }

    public static void setupRuntime(String processName, ApplicationInfo appInfo) {
        if (sProcessName != null) {
            return;
        }
        if (appInfo == null) {
            throw new IllegalStateException("Application info is unavailable for virtual runtime");
        }
        String effectiveProcessName = processName != null && !processName.trim().isEmpty()
                ? processName : appInfo.packageName;
        sInitialPackageName = appInfo.packageName;
        sProcessName = effectiveProcessName;
        try {
            if (mirror.android.os.Process.setArgV0 != null && effectiveProcessName != null) {
                mirror.android.os.Process.setArgV0.call(effectiveProcessName);
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1) {
                if (DdmHandleAppNameJBMR1.setAppName != null) {
                    DdmHandleAppNameJBMR1.setAppName.call(effectiveProcessName, 0);
                }
            } else if (DdmHandleAppName.setAppName != null) {
                DdmHandleAppName.setAppName.call(effectiveProcessName);
            }
        } catch (Throwable e) {
            VLog.w("VirtualRuntime", "Could not update process name mirrors", e);
        }
    }

    public static <T> T crash(RemoteException e) throws RuntimeException {
        e.printStackTrace();
        if (VirtualCore.get().isVAppProcess()) {
            Process.killProcess(Process.myPid());
            System.exit(0);
        }
        throw new DeadServerException(e);
    }


    public static boolean isArt() {
        return System.getProperty("java.vm.version").startsWith("2");
    }
}

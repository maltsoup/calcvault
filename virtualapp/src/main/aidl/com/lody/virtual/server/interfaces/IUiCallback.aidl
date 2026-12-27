// IUiCallback.aidl
package com.lody.virtual.server.interfaces;

interface IUiCallback {
    void onAppOpened(in String packageName, in int userId);
    void onOpenFailed(in String packageName, in int userId);
    /** Failure with a short reason that can be shown to the user. */
    void onOpenFailedWithReason(in String packageName, in int userId, in String reason);
}

package android.app;

import android.app.ActivityThread.ActivityClientRecord;
import android.app.servertransaction.ClientTransaction;
import android.app.servertransaction.PendingTransactionActions;
import android.app.servertransaction.TransactionExecutor;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.res.CompatibilityInfo;
import android.content.res.Configuration;
import android.os.Build;
import android.os.IBinder;
import android.util.Log;
import android.util.MergedConfiguration;
import android.view.DisplayAdjustments;
import android.view.SurfaceControl;
import android.window.ActivityWindowInfo;
import android.window.SplashScreenView$SplashScreenViewParcelable;
import android.window.WindowContextInfo;

import com.lody.virtual.client.VClientImpl;
import com.lody.virtual.client.core.VirtualCore;
import com.lody.virtual.client.ipc.VActivityManager;
import com.lody.virtual.client.ipc.VPackageManager;
import com.lody.virtual.helper.utils.ComponentUtils;
import com.lody.virtual.helper.utils.LaunchDiagnostics;
import com.lody.virtual.remote.InstalledAppInfo;
import com.lody.virtual.remote.StubActivityRecord;

import java.util.List;
import java.util.Map;

import mirror.com.android.internal.content.ReferrerIntent;


/**
 * Runtime proxy installed as {@code TransactionExecutor.mTransactionHandler} in virtual app
 * processes. It rewrites the platform's stub activity record into the guest activity record and
 * then delegates every framework callback to the original ActivityThread handler.
 *
 * <p>Every override below must match the framework's exact binary descriptor on API 28-36,
 * because virtual dispatch uses name + descriptor. {@code ClientTransactionHandler} declares the
 * union of all versions and {@code ClientTransactionHandlerSignaturesTest} locks the descriptors
 * down.</p>
 *
 * @author weishu
 * @date 2018/8/7.
 */
public class TransactionHandlerProxy extends ClientTransactionHandler {

    private static final String TAG = "TransactionHandlerProxy";

    private final ClientTransactionHandler originalHandler;

    public TransactionHandlerProxy(ClientTransactionHandler originalHandler) {
        this.originalHandler = originalHandler;
    }

    // ---------------------------------------------------------------------------------------------
    // Concrete ClientTransactionHandler methods: delegate so local transactions still execute.
    // ---------------------------------------------------------------------------------------------

    @Override
    void scheduleTransaction(ClientTransaction transaction) {
        if (transaction == null) {
            Log.w(TAG, "scheduleTransaction: null transaction");
            return;
        }
        originalHandler.scheduleTransaction(transaction);
    }

    @Override
    public void executeTransaction(ClientTransaction transaction) {
        if (transaction == null) {
            Log.w(TAG, "executeTransaction: null transaction");
            return;
        }
        originalHandler.executeTransaction(transaction);
    }

    @Override
    public boolean isExecutingLocalTransaction() {
        // The method exists on the original handler only on API 34+.
        if (Build.VERSION.SDK_INT >= 34) {
            return originalHandler.isExecutingLocalTransaction();
        }
        return false;
    }

    // ---------------------------------------------------------------------------------------------
    // Core handler plumbing.
    // ---------------------------------------------------------------------------------------------

    @Override
    TransactionExecutor getTransactionExecutor() {
        return originalHandler.getTransactionExecutor();
    }

    @Override
    void sendMessage(int what, Object obj) {
        originalHandler.sendMessage(what, obj);
    }

    @Override
    public Activity getActivity(IBinder token) {
        return originalHandler.getActivity(token);
    }

    @Override
    public void updatePendingConfiguration(Configuration config) {
        originalHandler.updatePendingConfiguration(config);
    }

    @Override
    public void updateProcessState(int processState, boolean fromIpc) {
        originalHandler.updateProcessState(processState, fromIpc);
    }

    @Override
    public void countLaunchingActivities(int num) {
        originalHandler.countLaunchingActivities(num);
    }

    @Override
    public Map getActivitiesToBeDestroyed() {
        return originalHandler.getActivitiesToBeDestroyed();
    }

    // ---------------------------------------------------------------------------------------------
    // Destroy / pause / resume / stop / restart.
    // ---------------------------------------------------------------------------------------------

    @Override
    public void handleDestroyActivity(IBinder token, boolean finishing, int configChanges,
            boolean getNonConfigInstance, String reason) {
        originalHandler.handleDestroyActivity(token, finishing, configChanges, getNonConfigInstance, reason);
    }

    @Override
    public void handleDestroyActivity(ActivityClientRecord r, boolean finishing, int configChanges,
            boolean getNonConfigInstance, String reason) {
        originalHandler.handleDestroyActivity(r, finishing, configChanges, getNonConfigInstance, reason);
    }

    @Override
    public void handleDestroyActivity(ActivityClientRecord r, boolean finishing,
            boolean getNonConfigInstance, String reason) {
        originalHandler.handleDestroyActivity(r, finishing, getNonConfigInstance, reason);
    }

    @Override
    public void handlePauseActivity(IBinder token, boolean finished, boolean userLeaving,
            int configChanges, PendingTransactionActions pendingActions, String reason) {
        originalHandler.handlePauseActivity(token, finished, userLeaving, configChanges, pendingActions, reason);
    }

    @Override
    public void handlePauseActivity(ActivityClientRecord r, boolean finished, boolean userLeaving,
            int configChanges, PendingTransactionActions pendingActions, String reason) {
        originalHandler.handlePauseActivity(r, finished, userLeaving, configChanges, pendingActions, reason);
    }

    @Override
    public void handlePauseActivity(ActivityClientRecord r, boolean finished, boolean userLeaving,
            int configChanges, boolean autoEnteringPip, PendingTransactionActions pendingActions,
            String reason) {
        originalHandler.handlePauseActivity(r, finished, userLeaving, configChanges, autoEnteringPip,
                pendingActions, reason);
    }

    @Override
    public void handlePauseActivity(ActivityClientRecord r, boolean finished, boolean userLeaving,
            boolean autoEnteringPip, PendingTransactionActions pendingActions, String reason) {
        originalHandler.handlePauseActivity(r, finished, userLeaving, autoEnteringPip, pendingActions, reason);
    }

    @Override
    public void handleResumeActivity(IBinder token, boolean finalStateRequest, boolean isForward,
            String reason) {
        originalHandler.handleResumeActivity(token, finalStateRequest, isForward, reason);
    }

    @Override
    public void handleResumeActivity(ActivityClientRecord r, boolean finalStateRequest,
            boolean isForward, String reason) {
        originalHandler.handleResumeActivity(r, finalStateRequest, isForward, reason);
    }

    @Override
    public void handleResumeActivity(ActivityClientRecord r, boolean finalStateRequest,
            boolean isForward, boolean shouldSendCompatFakeFocus, String reason) {
        originalHandler.handleResumeActivity(r, finalStateRequest, isForward,
                shouldSendCompatFakeFocus, reason);
    }

    @Override
    public void handleTopResumedActivityChanged(IBinder token, boolean isTopResumedActivity,
            String reason) {
        originalHandler.handleTopResumedActivityChanged(token, isTopResumedActivity, reason);
    }

    @Override
    public void handleTopResumedActivityChanged(ActivityClientRecord r, boolean isTopResumedActivity,
            String reason) {
        originalHandler.handleTopResumedActivityChanged(r, isTopResumedActivity, reason);
    }

    @Override
    public void handleStopActivity(IBinder token, boolean show, int configChanges,
            PendingTransactionActions pendingActions, boolean finalStateRequest, String reason) {
        originalHandler.handleStopActivity(token, show, configChanges, pendingActions, finalStateRequest, reason);
    }

    @Override
    public void handleStopActivity(IBinder token, int configChanges,
            PendingTransactionActions pendingActions, boolean finalStateRequest, String reason) {
        originalHandler.handleStopActivity(token, configChanges, pendingActions, finalStateRequest, reason);
    }

    @Override
    public void handleStopActivity(ActivityClientRecord r, int configChanges,
            PendingTransactionActions pendingActions, boolean finalStateRequest, String reason) {
        originalHandler.handleStopActivity(r, configChanges, pendingActions, finalStateRequest, reason);
    }

    @Override
    public void handleStopActivity(ActivityClientRecord r, PendingTransactionActions pendingActions,
            boolean finalStateRequest, String reason) {
        originalHandler.handleStopActivity(r, pendingActions, finalStateRequest, reason);
    }

    @Override
    public void reportStop(PendingTransactionActions pendingActions) {
        originalHandler.reportStop(pendingActions);
    }

    @Override
    public void performRestartActivity(IBinder token, boolean start) {
        originalHandler.performRestartActivity(token, start);
    }

    @Override
    public void performRestartActivity(ActivityClientRecord r, boolean start) {
        originalHandler.performRestartActivity(r, start);
    }

    @Override
    public void reportRefresh(ActivityClientRecord r) {
        originalHandler.reportRefresh(r);
    }

    // ---------------------------------------------------------------------------------------------
    // Configuration / window context.
    // ---------------------------------------------------------------------------------------------

    @Override
    public void updatePendingActivityConfiguration(IBinder token, Configuration overrideConfig) {
        originalHandler.updatePendingActivityConfiguration(token, overrideConfig);
    }

    @Override
    public void updatePendingActivityConfiguration(ActivityClientRecord r,
            Configuration overrideConfig) {
        originalHandler.updatePendingActivityConfiguration(r, overrideConfig);
    }

    @Override
    public void handleActivityConfigurationChanged(IBinder activityToken,
            Configuration overrideConfig, int displayId) {
        originalHandler.handleActivityConfigurationChanged(activityToken, overrideConfig, displayId);
    }

    @Override
    public void handleActivityConfigurationChanged(ActivityClientRecord r,
            Configuration overrideConfig, int displayId) {
        originalHandler.handleActivityConfigurationChanged(r, overrideConfig, displayId);
    }

    @Override
    public void handleActivityConfigurationChanged(ActivityClientRecord r,
            Configuration overrideConfig, int displayId, ActivityWindowInfo activityWindowInfo) {
        originalHandler.handleActivityConfigurationChanged(r, overrideConfig, displayId,
                activityWindowInfo);
    }

    @Override
    public void handleWindowContextInfoChanged(IBinder clientToken, WindowContextInfo info) {
        originalHandler.handleWindowContextInfoChanged(clientToken, info);
    }

    @Override
    public void handleWindowContextWindowRemoval(IBinder clientToken) {
        originalHandler.handleWindowContextWindowRemoval(clientToken);
    }

    @Override
    public void handleConfigurationChanged(Configuration config) {
        originalHandler.handleConfigurationChanged(config);
    }

    @Override
    public void handleConfigurationChanged(Configuration config, int deviceId) {
        originalHandler.handleConfigurationChanged(config, deviceId);
    }

    @Override
    public void handleFixedRotationAdjustments(IBinder token,
            DisplayAdjustments.FixedRotationAdjustments fixedRotationAdjustments) {
        originalHandler.handleFixedRotationAdjustments(token, fixedRotationAdjustments);
    }

    // ---------------------------------------------------------------------------------------------
    // Results, intents, multi-window, picture-in-picture.
    // ---------------------------------------------------------------------------------------------

    @Override
    public void handleSendResult(IBinder token, List results, String reason) {
        originalHandler.handleSendResult(token, results, reason);
    }

    @Override
    public void handleSendResult(ActivityClientRecord r, List results, String reason) {
        originalHandler.handleSendResult(r, results, reason);
    }

    @Override
    public void handleMultiWindowModeChanged(IBinder token, boolean isInMultiWindowMode,
            Configuration overrideConfig) {
        originalHandler.handleMultiWindowModeChanged(token, isInMultiWindowMode, overrideConfig);
    }

    @Override
    public void handleNewIntent(IBinder token, List intents, boolean andPause) {
        originalHandler.handleNewIntent(token, intents, andPause);
    }

    @Override
    public void handleNewIntent(IBinder token, List intents) {
        originalHandler.handleNewIntent(token, intents);
    }

    @Override
    public void handleNewIntent(ActivityClientRecord r, List intents) {
        originalHandler.handleNewIntent(r, intents);
    }

    @Override
    public void handlePictureInPictureModeChanged(IBinder token, boolean isInPipMode,
            Configuration overrideConfig) {
        originalHandler.handlePictureInPictureModeChanged(token, isInPipMode, overrideConfig);
    }

    @Override
    public void handlePictureInPictureRequested(IBinder token) {
        originalHandler.handlePictureInPictureRequested(token);
    }

    @Override
    public void handlePictureInPictureRequested(ActivityClientRecord r) {
        originalHandler.handlePictureInPictureRequested(r);
    }

    @Override
    public void handlePictureInPictureStateChanged(ActivityClientRecord r,
            PictureInPictureUiState pipState) {
        originalHandler.handlePictureInPictureStateChanged(r, pipState);
    }

    // ---------------------------------------------------------------------------------------------
    // Splash screen / window visibility.
    // ---------------------------------------------------------------------------------------------

    @Override
    public boolean isHandleSplashScreenExit(IBinder token) {
        return originalHandler.isHandleSplashScreenExit(token);
    }

    @Override
    public void handleAttachSplashScreenView(ActivityClientRecord r,
            SplashScreenView$SplashScreenViewParcelable parcelable) {
        originalHandler.handleAttachSplashScreenView(r, parcelable);
    }

    @Override
    public void handleAttachSplashScreenView(ActivityClientRecord r,
            SplashScreenView$SplashScreenViewParcelable parcelable,
            SurfaceControl startingWindowLeash) {
        originalHandler.handleAttachSplashScreenView(r, parcelable, startingWindowLeash);
    }

    @Override
    public void handOverSplashScreenView(ActivityClientRecord r) {
        originalHandler.handOverSplashScreenView(r);
    }

    @Override
    public void handleWindowVisibility(IBinder token, boolean show) {
        originalHandler.handleWindowVisibility(token, show);
    }

    // ---------------------------------------------------------------------------------------------
    // Activity launch: the actual VirtualApp interception point.
    // ---------------------------------------------------------------------------------------------

    @Override
    public Activity handleLaunchActivity(ActivityClientRecord r,
            PendingTransactionActions pendingActions, Intent customIntent) {
        return launchActivity(r, pendingActions, -1, customIntent, false);
    }

    @Override
    public Activity handleLaunchActivity(ActivityClientRecord r,
            PendingTransactionActions pendingActions, int deviceId, Intent customIntent) {
        return launchActivity(r, pendingActions, deviceId, customIntent, true);
    }

    private Activity launchActivity(ActivityClientRecord r,
            PendingTransactionActions pendingActions, int deviceId, Intent customIntent,
            boolean withDeviceId) {
        final String failure;
        try {
            failure = prepareLaunchActivity(r);
        } catch (Throwable t) {
            String step = t instanceof LaunchStepException
                    ? ((LaunchStepException) t).step : "prepare launch";
            Throwable cause = t instanceof LaunchStepException && t.getCause() != null
                    ? t.getCause() : t;
            Log.e(TAG, "Failed to prepare virtual activity launch at step '" + step
                    + "' for " + describeRecord(r), cause);
            notifyLaunchFailure(LaunchDiagnostics.formatPrepareFailure(step, cause));
            rethrowUnchecked(cause);
            return null;
        }
        if (failure != null) {
            Log.e(TAG, "Aborting virtual activity launch: " + failure);
            notifyLaunchFailure(failure);
            return null;
        }

        try {
            Activity activity = withDeviceId
                    ? originalHandler.handleLaunchActivity(r, pendingActions, deviceId, customIntent)
                    : originalHandler.handleLaunchActivity(r, pendingActions, customIntent);
            if (activity == null) {
                Log.e(TAG, "Original handler returned null from handleLaunchActivity");
                notifyLaunchFailure("The cloned app did not create a window");
            } else {
                Log.i(TAG, "handleLaunchActivity created " + activity.getClass().getName());
            }
            return activity;
        } catch (Throwable t) {
            Log.e(TAG, "Original handleLaunchActivity threw for " + describeRecord(r), t);
            notifyLaunchFailure(LaunchDiagnostics.formatOpenFailure(t));
            rethrowUnchecked(t);
            return null;
        }
    }

    private static void notifyLaunchFailure(String reason) {
        try {
            VClientImpl.get().notifyLaunchFailed(reason);
        } catch (Throwable e) {
            Log.w(TAG, "Could not deliver launch failure: " + reason, e);
        }
    }

    private static final class LaunchStepException extends RuntimeException {
        final String step;

        LaunchStepException(String step, Throwable cause) {
            super(step, cause);
            this.step = step;
        }
    }

    private interface LaunchStep<T> {
        T run() throws Throwable;
    }

    private static <T> T runStep(String step, LaunchStep<T> action) {
        try {
            return action.run();
        } catch (Throwable t) {
            throw new LaunchStepException(step, t);
        }
    }

    /**
     * Applies the real guest activity intent and ActivityInfo to the framework record before
     * delegating to ActivityThread.performLaunchActivity.
     *
     * @return null when the record is ready to launch, otherwise a user-presentable reason.
     */
    private String prepareLaunchActivity(ActivityClientRecord r) {
        if (r == null) {
            Log.e(TAG, "Activity launch record is null");
            return "The cloned app launch record was missing";
        }
        Intent stubIntent = runStep("read launch record", () ->
                mirror.android.app.ActivityThread.ActivityClientRecord.intent.get(r));
        if (stubIntent == null) {
            Log.e(TAG, "Stub activity record has no stub intent; record=" + describeRecord(r));
            return "The cloned app launch data was missing";
        }
        StubActivityRecord saveInstance = runStep("parse launch intent",
                () -> new StubActivityRecord(stubIntent));
        Intent intent = saveInstance.intent;
        ActivityInfo info = saveInstance.info;
        if (intent == null || info == null || info.packageName == null) {
            Log.e(TAG, "Stub activity record has no guest intent/info; record=" + describeRecord(r));
            return "The cloned app launch data was missing";
        }
        if (info.applicationInfo == null) {
            ApplicationInfo resolved = runStep("resolve activity application info", () ->
                    VPackageManager.get().getApplicationInfo(
                            info.packageName, 0, saveInstance.userId));
            if (resolved == null) {
                Log.e(TAG, "No ApplicationInfo for guest activity " + info.packageName);
                return "The cloned app activity metadata was incomplete";
            }
            info.applicationInfo = resolved;
            Log.i(TAG, "Resolved missing ActivityInfo.applicationInfo for " + info.packageName);
        }
        // Keep the host callback current even when the guest process is already bound, and even
        // if the stub record turns out to be incomplete.
        runStep("attach launch callback", () -> {
            VClientImpl.get().setUiCallbackFromIntent(intent);
            return null;
        });
        ComponentName caller = saveInstance.caller;
        IBinder token = runStep("read launch record", () ->
                mirror.android.app.ActivityThread.ActivityClientRecord.token.get(r));
        String processName = info.processName != null ? info.processName : info.packageName;
        int userId = saveInstance.userId;
        Log.i(TAG, "prepareLaunchActivity pkg=" + info.packageName + " proc=" + processName
                + " activity=" + info.name + " token=" + token + " sdk=" + Build.VERSION.SDK_INT);

        if (VClientImpl.get().getToken() == null) {
            InstalledAppInfo installedAppInfo = runStep("register process", () ->
                    VirtualCore.get().getInstalledAppInfo(info.packageName, 0));
            if (installedAppInfo == null) {
                Log.e(TAG, "Installed app info is null for " + info.packageName);
                return "This cloned app is no longer installed";
            }
            Log.i(TAG, "Virtual process has no owner record yet; requesting processRestarted");
            runStep("register process", () -> {
                VActivityManager.get().processRestarted(info.packageName, processName, userId);
                return null;
            });
            if (VClientImpl.get().getToken() == null) {
                return "The cloned app process could not be registered";
            }
        }
        if (!VClientImpl.get().isBound()) {
            Log.i(TAG, "Guest application not bound yet; binding " + info.packageName);
            runStep("bind guest application", () -> {
                VClientImpl.get().bindApplicationForActivity(info.packageName, processName, intent);
                return null;
            });
            if (!VClientImpl.get().isBound()) {
                return "The cloned app process did not start";
            }
        }

        int taskId = runStep("resolve task id", () ->
                VClientImpl.resolveCurrentTaskId(token));

        // Clear packageInfo to force the framework to re-resolve the LoadedApk from its cache.
        // The cached LoadedApk was created during bindApplicationNoCheck() with the guest APK
        // (including split APKs), so Resources/AssetManager resolve against the cloned app.
        runStep("apply launch record", () -> {
            mirror.android.app.ActivityThread.ActivityClientRecord.packageInfo.set(r, null);
            return null;
        });

        runStep("register activity", () -> {
            VActivityManager.get().onActivityCreate(ComponentUtils.toComponentName(info), caller,
                    token, info, intent, ComponentUtils.getTaskAffinity(info), taskId,
                    info.launchMode, info.flags);
            return null;
        });
        runStep("apply launch record", () -> {
            ClassLoader appClassLoader = VClientImpl.get().getClassLoader(info.applicationInfo);
            intent.setExtrasClassLoader(appClassLoader);
            mirror.android.app.ActivityThread.ActivityClientRecord.intent.set(r, intent);
            mirror.android.app.ActivityThread.ActivityClientRecord.activityInfo.set(r, info);
            return null;
        });
        return null;
    }

    private static String describeRecord(ActivityClientRecord r) {
        if (r == null) {
            return "null";
        }
        try {
            Intent intent = mirror.android.app.ActivityThread.ActivityClientRecord.intent.get(r);
            ActivityInfo info = mirror.android.app.ActivityThread.ActivityClientRecord.activityInfo.get(r);
            IBinder token = mirror.android.app.ActivityThread.ActivityClientRecord.token.get(r);
            return "token=" + token + " intent=" + (intent != null ? intent.getComponent() : null)
                    + " info=" + (info != null ? info.name : null);
        } catch (Throwable ignored) {
            return "unavailable";
        }
    }

    private static void rethrowUnchecked(Throwable t) {
        if (t instanceof RuntimeException) {
            throw (RuntimeException) t;
        }
        if (t instanceof Error) {
            throw (Error) t;
        }
        throw new RuntimeException(t);
    }

    // ---------------------------------------------------------------------------------------------
    // Start / package info.
    // ---------------------------------------------------------------------------------------------

    @Override
    public void handleStartActivity(ActivityClientRecord r, PendingTransactionActions pendingActions) {
        originalHandler.handleStartActivity(r, pendingActions);
    }

    @Override
    public void handleStartActivity(IBinder token, PendingTransactionActions pendingActions) {
        originalHandler.handleStartActivity(token, pendingActions);
    }

    @Override
    public void handleStartActivity(ActivityClientRecord r, PendingTransactionActions pendingActions,
            ActivityOptions options) {
        originalHandler.handleStartActivity(r, pendingActions, options);
    }

    @Override
    public void handleStartActivity(ActivityClientRecord r, PendingTransactionActions pendingActions,
            ActivityOptions.SceneTransitionInfo sceneTransitionInfo) {
        originalHandler.handleStartActivity(r, pendingActions, sceneTransitionInfo);
    }

    @Override
    public LoadedApk getPackageInfoNoCheck(ApplicationInfo ai, CompatibilityInfo compatInfo) {
        return originalHandler.getPackageInfoNoCheck(ai, compatInfo);
    }

    @Override
    public LoadedApk getPackageInfoNoCheck(ApplicationInfo ai) {
        return originalHandler.getPackageInfoNoCheck(ai);
    }

    // ---------------------------------------------------------------------------------------------
    // Launching activity bookkeeping / relaunch.
    // ---------------------------------------------------------------------------------------------

    @Override
    public void addLaunchingActivity(IBinder token, ActivityClientRecord activity) {
        originalHandler.addLaunchingActivity(token, activity);
    }

    @Override
    public ActivityClientRecord getLaunchingActivity(IBinder token) {
        return originalHandler.getLaunchingActivity(token);
    }

    @Override
    public void removeLaunchingActivity(IBinder token) {
        originalHandler.removeLaunchingActivity(token);
    }

    @Override
    public ActivityClientRecord getActivityClient(IBinder token) {
        return originalHandler.getActivityClient(token);
    }

    @Override
    public ActivityClientRecord prepareRelaunchActivity(IBinder token, List pendingResults,
            List pendingNewIntents, int configChanges, MergedConfiguration config,
            boolean preserveWindow) {
        return originalHandler.prepareRelaunchActivity(token, pendingResults, pendingNewIntents,
                configChanges, config, preserveWindow);
    }

    @Override
    public ActivityClientRecord prepareRelaunchActivity(IBinder token, List pendingResults,
            List pendingNewIntents, int configChanges, MergedConfiguration config,
            boolean preserveWindow, ActivityWindowInfo activityWindowInfo) {
        return originalHandler.prepareRelaunchActivity(token, pendingResults, pendingNewIntents,
                configChanges, config, preserveWindow, activityWindowInfo);
    }

    @Override
    public void handleRelaunchActivity(ActivityClientRecord r,
            PendingTransactionActions pendingActions) {
        originalHandler.handleRelaunchActivity(r, pendingActions);
    }

    @Override
    public void reportRelaunch(IBinder token, PendingTransactionActions pendingActions) {
        originalHandler.reportRelaunch(token, pendingActions);
    }

    @Override
    public void reportRelaunch(ActivityClientRecord r, PendingTransactionActions pendingActions) {
        originalHandler.reportRelaunch(r, pendingActions);
    }

    @Override
    public void reportRelaunch(ActivityClientRecord r) {
        originalHandler.reportRelaunch(r);
    }
}

/*
 * Copyright 2017 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package android.app;

import android.app.servertransaction.ClientTransaction;
import android.app.servertransaction.PendingTransactionActions;
import android.app.servertransaction.TransactionExecutor;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.res.CompatibilityInfo;
import android.content.res.Configuration;
import android.os.IBinder;
import android.util.MergedConfiguration;
import android.view.DisplayAdjustments;
import android.view.SurfaceControl;
import android.window.ActivityWindowInfo;
import android.window.SplashScreenView$SplashScreenViewParcelable;
import android.window.WindowContextInfo;

import java.util.List;
import java.util.Map;

/**
 * Compile-time stub of the hidden framework class {@code android.app.ClientTransactionHandler}.
 *
 * <p>At runtime the platform's boot-classpath class shadows this stub. The methods below are the
 * <b>union</b> of every abstract method and relevant concrete method declared by AOSP Android 9
 * through Android 16 (API 28-36). {@link TransactionHandlerProxy} implements every overload with
 * the exact binary parameter types so the runtime's virtual dispatch always finds an override,
 * regardless of which Android release the device runs. Extra overloads that the running platform
 * does not declare are harmless.</p>
 *
 * <p>Do not change a parameter type to a supertype (for example {@code Parcelable}) or replace one
 * with {@code Object}: descriptors must match the framework exactly or the proxy will appear to
 * lack an implementation and the framework throws {@code AbstractMethodError} on activity launch.
 * See {@code ClientTransactionHandlerSignaturesTest}.</p>
 */
public abstract class ClientTransactionHandler {

    // ---------------------------------------------------------------------------------------------
    // Concrete methods (the proxy overrides these to delegate to the original ActivityThread).
    // ---------------------------------------------------------------------------------------------

    /** Prepare and schedule transaction for execution. Package-private in the framework. */
    void scheduleTransaction(ClientTransaction transaction) {
    }

    /**
     * Execute transaction immediately without scheduling it. Used for local requests, including
     * activity relaunches, and must delegate to the original handler.
     */
    public void executeTransaction(ClientTransaction transaction) {
    }

    /** API 34+. Returns whether the currently executing transaction is a local request. */
    public boolean isExecutingLocalTransaction() {
        return false;
    }

    // ---------------------------------------------------------------------------------------------
    // Abstract methods: union of Android 9 (API 28) through Android 16 (API 36).
    // ---------------------------------------------------------------------------------------------

    abstract TransactionExecutor getTransactionExecutor();

    abstract void sendMessage(int what, Object obj);

    /** API 29+. */
    public abstract Activity getActivity(IBinder token);

    public abstract void updatePendingConfiguration(Configuration config);

    public abstract void updateProcessState(int processState, boolean fromIpc);

    /** API 33+ (Android 13); existed briefly on some branches. Harmless on all versions. */
    public abstract void countLaunchingActivities(int num);

    /** API 29+. Raw Map: erased descriptor is {@code ()Ljava/util/Map;} on every release. */
    public abstract Map getActivitiesToBeDestroyed();

    // --- Destroy ---------------------------------------------------------------------------------

    /** API 28-30. */
    public abstract void handleDestroyActivity(IBinder token, boolean finishing, int configChanges,
            boolean getNonConfigInstance, String reason);

    /** API 31-34. */
    public abstract void handleDestroyActivity(ActivityThread.ActivityClientRecord r,
            boolean finishing, int configChanges, boolean getNonConfigInstance, String reason);

    /** API 35-36 (configChanges removed). */
    public abstract void handleDestroyActivity(ActivityThread.ActivityClientRecord r,
            boolean finishing, boolean getNonConfigInstance, String reason);

    // --- Pause -----------------------------------------------------------------------------------

    /** API 28-30. */
    public abstract void handlePauseActivity(IBinder token, boolean finished, boolean userLeaving,
            int configChanges, PendingTransactionActions pendingActions, String reason);

    /** API 31-33. */
    public abstract void handlePauseActivity(ActivityThread.ActivityClientRecord r,
            boolean finished, boolean userLeaving, int configChanges,
            PendingTransactionActions pendingActions, String reason);

    /** API 34 (autoEnteringPip added). */
    public abstract void handlePauseActivity(ActivityThread.ActivityClientRecord r,
            boolean finished, boolean userLeaving, int configChanges, boolean autoEnteringPip,
            PendingTransactionActions pendingActions, String reason);

    /** API 35-36 (configChanges removed). */
    public abstract void handlePauseActivity(ActivityThread.ActivityClientRecord r,
            boolean finished, boolean userLeaving, boolean autoEnteringPip,
            PendingTransactionActions pendingActions, String reason);

    // --- Resume ----------------------------------------------------------------------------------

    /** API 28-30. */
    public abstract void handleResumeActivity(IBinder token, boolean finalStateRequest,
            boolean isForward, String reason);

    /** API 31-33. */
    public abstract void handleResumeActivity(ActivityThread.ActivityClientRecord r,
            boolean finalStateRequest, boolean isForward, String reason);

    /** API 34-36 (shouldSendCompatFakeFocus added). */
    public abstract void handleResumeActivity(ActivityThread.ActivityClientRecord r,
            boolean finalStateRequest, boolean isForward, boolean shouldSendCompatFakeFocus,
            String reason);

    // --- Top resumed -----------------------------------------------------------------------------

    /** API 29-30. */
    public abstract void handleTopResumedActivityChanged(IBinder token,
            boolean isTopResumedActivity, String reason);

    /** API 31+. */
    public abstract void handleTopResumedActivityChanged(ActivityThread.ActivityClientRecord r,
            boolean isTopResumedActivity, String reason);

    // --- Stop ------------------------------------------------------------------------------------

    /** API 28-29 (boolean show present). */
    public abstract void handleStopActivity(IBinder token, boolean show, int configChanges,
            PendingTransactionActions pendingActions, boolean finalStateRequest, String reason);

    /** API 30 (show removed). */
    public abstract void handleStopActivity(IBinder token, int configChanges,
            PendingTransactionActions pendingActions, boolean finalStateRequest, String reason);

    /** API 31-34. */
    public abstract void handleStopActivity(ActivityThread.ActivityClientRecord r,
            int configChanges, PendingTransactionActions pendingActions,
            boolean finalStateRequest, String reason);

    /** API 35-36 (configChanges removed). */
    public abstract void handleStopActivity(ActivityThread.ActivityClientRecord r,
            PendingTransactionActions pendingActions, boolean finalStateRequest, String reason);

    /** Report that activity was stopped to server. */
    public abstract void reportStop(PendingTransactionActions pendingActions);

    // --- Restart ---------------------------------------------------------------------------------

    /** API 28-30. */
    public abstract void performRestartActivity(IBinder token, boolean start);

    /** API 31+. */
    public abstract void performRestartActivity(ActivityThread.ActivityClientRecord r,
            boolean start);

    /** API 34+. Report that activity was refreshed to server. */
    public abstract void reportRefresh(ActivityThread.ActivityClientRecord r);

    // --- Pending / delivered configuration -------------------------------------------------------

    /** API 29-30 and API 33+. */
    public abstract void updatePendingActivityConfiguration(IBinder token,
            Configuration overrideConfig);

    /** API 31-32 only. */
    public abstract void updatePendingActivityConfiguration(ActivityThread.ActivityClientRecord r,
            Configuration overrideConfig);

    /** API 28-30. */
    public abstract void handleActivityConfigurationChanged(IBinder activityToken,
            Configuration overrideConfig, int displayId);

    /** API 31-34. */
    public abstract void handleActivityConfigurationChanged(ActivityThread.ActivityClientRecord r,
            Configuration overrideConfig, int displayId);

    /** API 35-36. */
    public abstract void handleActivityConfigurationChanged(ActivityThread.ActivityClientRecord r,
            Configuration overrideConfig, int displayId, ActivityWindowInfo activityWindowInfo);

    /** API 35-36. */
    public abstract void handleWindowContextInfoChanged(IBinder clientToken,
            WindowContextInfo info);

    /** API 35-36. */
    public abstract void handleWindowContextWindowRemoval(IBinder clientToken);

    // --- Results / new intents / multi-window / PiP ----------------------------------------------

    /** API 28-30. */
    public abstract void handleSendResult(IBinder token, List results, String reason);

    /** API 31+. */
    public abstract void handleSendResult(ActivityThread.ActivityClientRecord r,
            List results, String reason);

    /** API 28-30. */
    public abstract void handleMultiWindowModeChanged(IBinder token, boolean isInMultiWindowMode,
            Configuration overrideConfig);

    /** API 28 only. */
    public abstract void handleNewIntent(IBinder token, List intents, boolean andPause);

    /** API 29-30. */
    public abstract void handleNewIntent(IBinder token, List intents);

    /** API 31+. */
    public abstract void handleNewIntent(ActivityThread.ActivityClientRecord r, List intents);

    /** API 28-30. */
    public abstract void handlePictureInPictureModeChanged(IBinder token, boolean isInPipMode,
            Configuration overrideConfig);

    /** API 30. */
    public abstract void handlePictureInPictureRequested(IBinder token);

    /** API 31+. */
    public abstract void handlePictureInPictureRequested(ActivityThread.ActivityClientRecord r);

    /** API 31+. Exact type is {@code android.app.PictureInPictureUiState}, not Parcelable. */
    public abstract void handlePictureInPictureStateChanged(
            ActivityThread.ActivityClientRecord r, PictureInPictureUiState pipState);

    // --- Splash screen ---------------------------------------------------------------------------

    /** API 31+. */
    public abstract boolean isHandleSplashScreenExit(IBinder token);

    /** API 31 (Android 12.0) only. */
    public abstract void handleAttachSplashScreenView(ActivityThread.ActivityClientRecord r,
            SplashScreenView$SplashScreenViewParcelable parcelable);

    /** API 32-36. */
    public abstract void handleAttachSplashScreenView(ActivityThread.ActivityClientRecord r,
            SplashScreenView$SplashScreenViewParcelable parcelable,
            SurfaceControl startingWindowLeash);

    /** API 31 only. */
    public abstract void handOverSplashScreenView(ActivityThread.ActivityClientRecord r);

    // --- Window visibility -----------------------------------------------------------------------

    /** API 28-30. */
    public abstract void handleWindowVisibility(IBinder token, boolean show);

    // --- Launch / start --------------------------------------------------------------------------

    /** API 28-33. */
    public abstract Activity handleLaunchActivity(ActivityThread.ActivityClientRecord r,
            PendingTransactionActions pendingActions, Intent customIntent);

    /** API 34-36 (deviceId added). */
    public abstract Activity handleLaunchActivity(ActivityThread.ActivityClientRecord r,
            PendingTransactionActions pendingActions, int deviceId, Intent customIntent);

    /** API 28-29 (and 31-34 for the ACR overload). */
    public abstract void handleStartActivity(ActivityThread.ActivityClientRecord r,
            PendingTransactionActions pendingActions);

    /** API 30 only. */
    public abstract void handleStartActivity(IBinder token,
            PendingTransactionActions pendingActions);

    /** API 31-34. */
    public abstract void handleStartActivity(ActivityThread.ActivityClientRecord r,
            PendingTransactionActions pendingActions, ActivityOptions options);

    /** API 35-36. */
    public abstract void handleStartActivity(ActivityThread.ActivityClientRecord r,
            PendingTransactionActions pendingActions,
            ActivityOptions.SceneTransitionInfo sceneTransitionInfo);

    // --- Package info / configuration ------------------------------------------------------------

    /** API 28-33. */
    public abstract LoadedApk getPackageInfoNoCheck(ApplicationInfo ai,
            CompatibilityInfo compatInfo);

    /** API 34-36. */
    public abstract LoadedApk getPackageInfoNoCheck(ApplicationInfo ai);

    /** API 28-33. */
    public abstract void handleConfigurationChanged(Configuration config);

    /** API 34-36. */
    public abstract void handleConfigurationChanged(Configuration config, int deviceId);

    /** API 30+. */
    public abstract void handleFixedRotationAdjustments(IBinder token,
            DisplayAdjustments.FixedRotationAdjustments fixedRotationAdjustments);

    // --- Launching activity bookkeeping ----------------------------------------------------------

    /** API 31+. */
    public abstract void addLaunchingActivity(IBinder token,
            ActivityThread.ActivityClientRecord activity);

    /** API 31+. */
    public abstract ActivityThread.ActivityClientRecord getLaunchingActivity(IBinder token);

    /** API 31+. */
    public abstract void removeLaunchingActivity(IBinder token);

    // --- ActivityClientRecord lookup / relaunch --------------------------------------------------

    public abstract ActivityThread.ActivityClientRecord getActivityClient(IBinder token);

    /** API 28-34. */
    public abstract ActivityThread.ActivityClientRecord prepareRelaunchActivity(IBinder token,
            List pendingResults, List pendingNewIntents, int configChanges,
            MergedConfiguration config, boolean preserveWindow);

    /** API 35-36 (ActivityWindowInfo added). */
    public abstract ActivityThread.ActivityClientRecord prepareRelaunchActivity(IBinder token,
            List pendingResults, List pendingNewIntents, int configChanges,
            MergedConfiguration config, boolean preserveWindow,
            ActivityWindowInfo activityWindowInfo);

    public abstract void handleRelaunchActivity(ActivityThread.ActivityClientRecord r,
            PendingTransactionActions pendingActions);

    /** API 28-30. */
    public abstract void reportRelaunch(IBinder token, PendingTransactionActions pendingActions);

    /** API 31-33. */
    public abstract void reportRelaunch(ActivityThread.ActivityClientRecord r,
            PendingTransactionActions pendingActions);

    /** API 34-36. */
    public abstract void reportRelaunch(ActivityThread.ActivityClientRecord r);
}

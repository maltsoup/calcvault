package io.github.maltsoup.calcvault

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Method
import java.lang.reflect.Modifier

/**
 * Locks down the binary signatures of the ClientTransactionHandler stub and its proxy.
 *
 * The platform's ClientTransactionHandler is hidden, so TransactionHandlerProxy cannot be
 * compiled against the real framework class. Android dispatches virtual calls by exact method
 * name + descriptor; a missing or mismatched overload throws AbstractMethodError when the
 * framework sends the corresponding transaction (for example the splash screen callback that
 * broke activity launches on Android 12+).
 */
class ClientTransactionHandlerSignaturesTest {

    private val stub: Class<*> = Class.forName("android.app.ClientTransactionHandler")
    private val proxy: Class<*> = Class.forName("android.app.TransactionHandlerProxy")

    private val expected: Set<String> = setOf(
        // Concrete methods on ClientTransactionHandler that the proxy must delegate.
        "scheduleTransaction(Landroid/app/servertransaction/ClientTransaction;)V",
        "executeTransaction(Landroid/app/servertransaction/ClientTransaction;)V",
        "isExecutingLocalTransaction()Z",

        // Core handler plumbing.
        "getTransactionExecutor()Landroid/app/servertransaction/TransactionExecutor;",
        "sendMessage(ILjava/lang/Object;)V",
        "getActivity(Landroid/os/IBinder;)Landroid/app/Activity;",
        "updatePendingConfiguration(Landroid/content/res/Configuration;)V",
        "updateProcessState(IZ)V",
        "countLaunchingActivities(I)V",
        "getActivitiesToBeDestroyed()Ljava/util/Map;",

        // Destroy.
        "handleDestroyActivity(Landroid/os/IBinder;ZIZLjava/lang/String;)V",
        "handleDestroyActivity(Landroid/app/ActivityThread\$ActivityClientRecord;ZIZLjava/lang/String;)V",
        "handleDestroyActivity(Landroid/app/ActivityThread\$ActivityClientRecord;ZZLjava/lang/String;)V",

        // Pause.
        "handlePauseActivity(Landroid/os/IBinder;ZZILandroid/app/servertransaction/PendingTransactionActions;Ljava/lang/String;)V",
        "handlePauseActivity(Landroid/app/ActivityThread\$ActivityClientRecord;ZZILandroid/app/servertransaction/PendingTransactionActions;Ljava/lang/String;)V",
        "handlePauseActivity(Landroid/app/ActivityThread\$ActivityClientRecord;ZZIZLandroid/app/servertransaction/PendingTransactionActions;Ljava/lang/String;)V",
        "handlePauseActivity(Landroid/app/ActivityThread\$ActivityClientRecord;ZZZLandroid/app/servertransaction/PendingTransactionActions;Ljava/lang/String;)V",

        // Resume / top resumed.
        "handleResumeActivity(Landroid/os/IBinder;ZZLjava/lang/String;)V",
        "handleResumeActivity(Landroid/app/ActivityThread\$ActivityClientRecord;ZZLjava/lang/String;)V",
        "handleResumeActivity(Landroid/app/ActivityThread\$ActivityClientRecord;ZZZLjava/lang/String;)V",
        "handleTopResumedActivityChanged(Landroid/os/IBinder;ZLjava/lang/String;)V",
        "handleTopResumedActivityChanged(Landroid/app/ActivityThread\$ActivityClientRecord;ZLjava/lang/String;)V",

        // Stop / restart.
        "handleStopActivity(Landroid/os/IBinder;ZILandroid/app/servertransaction/PendingTransactionActions;ZLjava/lang/String;)V",
        "handleStopActivity(Landroid/os/IBinder;ILandroid/app/servertransaction/PendingTransactionActions;ZLjava/lang/String;)V",
        "handleStopActivity(Landroid/app/ActivityThread\$ActivityClientRecord;ILandroid/app/servertransaction/PendingTransactionActions;ZLjava/lang/String;)V",
        "handleStopActivity(Landroid/app/ActivityThread\$ActivityClientRecord;Landroid/app/servertransaction/PendingTransactionActions;ZLjava/lang/String;)V",
        "reportStop(Landroid/app/servertransaction/PendingTransactionActions;)V",
        "performRestartActivity(Landroid/os/IBinder;Z)V",
        "performRestartActivity(Landroid/app/ActivityThread\$ActivityClientRecord;Z)V",
        "reportRefresh(Landroid/app/ActivityThread\$ActivityClientRecord;)V",

        // Configuration / window context.
        "updatePendingActivityConfiguration(Landroid/os/IBinder;Landroid/content/res/Configuration;)V",
        "updatePendingActivityConfiguration(Landroid/app/ActivityThread\$ActivityClientRecord;Landroid/content/res/Configuration;)V",
        "handleActivityConfigurationChanged(Landroid/os/IBinder;Landroid/content/res/Configuration;I)V",
        "handleActivityConfigurationChanged(Landroid/app/ActivityThread\$ActivityClientRecord;Landroid/content/res/Configuration;I)V",
        "handleActivityConfigurationChanged(Landroid/app/ActivityThread\$ActivityClientRecord;Landroid/content/res/Configuration;ILandroid/window/ActivityWindowInfo;)V",
        "handleWindowContextInfoChanged(Landroid/os/IBinder;Landroid/window/WindowContextInfo;)V",
        "handleWindowContextWindowRemoval(Landroid/os/IBinder;)V",

        // Results / new intents / multi-window / PiP.
        "handleSendResult(Landroid/os/IBinder;Ljava/util/List;Ljava/lang/String;)V",
        "handleSendResult(Landroid/app/ActivityThread\$ActivityClientRecord;Ljava/util/List;Ljava/lang/String;)V",
        "handleMultiWindowModeChanged(Landroid/os/IBinder;ZLandroid/content/res/Configuration;)V",
        "handleNewIntent(Landroid/os/IBinder;Ljava/util/List;Z)V",
        "handleNewIntent(Landroid/os/IBinder;Ljava/util/List;)V",
        "handleNewIntent(Landroid/app/ActivityThread\$ActivityClientRecord;Ljava/util/List;)V",
        "handlePictureInPictureModeChanged(Landroid/os/IBinder;ZLandroid/content/res/Configuration;)V",
        "handlePictureInPictureRequested(Landroid/os/IBinder;)V",
        "handlePictureInPictureRequested(Landroid/app/ActivityThread\$ActivityClientRecord;)V",
        "handlePictureInPictureStateChanged(Landroid/app/ActivityThread\$ActivityClientRecord;Landroid/app/PictureInPictureUiState;)V",

        // Splash screen.
        "isHandleSplashScreenExit(Landroid/os/IBinder;)Z",
        "handleAttachSplashScreenView(Landroid/app/ActivityThread\$ActivityClientRecord;Landroid/window/SplashScreenView\$SplashScreenViewParcelable;)V",
        "handleAttachSplashScreenView(Landroid/app/ActivityThread\$ActivityClientRecord;Landroid/window/SplashScreenView\$SplashScreenViewParcelable;Landroid/view/SurfaceControl;)V",
        "handOverSplashScreenView(Landroid/app/ActivityThread\$ActivityClientRecord;)V",

        // Window visibility.
        "handleWindowVisibility(Landroid/os/IBinder;Z)V",

        // Launch / start.
        "handleLaunchActivity(Landroid/app/ActivityThread\$ActivityClientRecord;Landroid/app/servertransaction/PendingTransactionActions;Landroid/content/Intent;)Landroid/app/Activity;",
        "handleLaunchActivity(Landroid/app/ActivityThread\$ActivityClientRecord;Landroid/app/servertransaction/PendingTransactionActions;ILandroid/content/Intent;)Landroid/app/Activity;",
        "handleStartActivity(Landroid/app/ActivityThread\$ActivityClientRecord;Landroid/app/servertransaction/PendingTransactionActions;)V",
        "handleStartActivity(Landroid/os/IBinder;Landroid/app/servertransaction/PendingTransactionActions;)V",
        "handleStartActivity(Landroid/app/ActivityThread\$ActivityClientRecord;Landroid/app/servertransaction/PendingTransactionActions;Landroid/app/ActivityOptions;)V",
        "handleStartActivity(Landroid/app/ActivityThread\$ActivityClientRecord;Landroid/app/servertransaction/PendingTransactionActions;Landroid/app/ActivityOptions\$SceneTransitionInfo;)V",

        // Package info / configuration.
        "getPackageInfoNoCheck(Landroid/content/pm/ApplicationInfo;Landroid/content/res/CompatibilityInfo;)Landroid/app/LoadedApk;",
        "getPackageInfoNoCheck(Landroid/content/pm/ApplicationInfo;)Landroid/app/LoadedApk;",
        "handleConfigurationChanged(Landroid/content/res/Configuration;)V",
        "handleConfigurationChanged(Landroid/content/res/Configuration;I)V",
        "handleFixedRotationAdjustments(Landroid/os/IBinder;Landroid/view/DisplayAdjustments\$FixedRotationAdjustments;)V",

        // Launching activity bookkeeping.
        "addLaunchingActivity(Landroid/os/IBinder;Landroid/app/ActivityThread\$ActivityClientRecord;)V",
        "getLaunchingActivity(Landroid/os/IBinder;)Landroid/app/ActivityThread\$ActivityClientRecord;",
        "removeLaunchingActivity(Landroid/os/IBinder;)V",

        // ActivityClientRecord lookup / relaunch.
        "getActivityClient(Landroid/os/IBinder;)Landroid/app/ActivityThread\$ActivityClientRecord;",
        "prepareRelaunchActivity(Landroid/os/IBinder;Ljava/util/List;Ljava/util/List;ILandroid/util/MergedConfiguration;Z)Landroid/app/ActivityThread\$ActivityClientRecord;",
        "prepareRelaunchActivity(Landroid/os/IBinder;Ljava/util/List;Ljava/util/List;ILandroid/util/MergedConfiguration;ZLandroid/window/ActivityWindowInfo;)Landroid/app/ActivityThread\$ActivityClientRecord;",
        "handleRelaunchActivity(Landroid/app/ActivityThread\$ActivityClientRecord;Landroid/app/servertransaction/PendingTransactionActions;)V",
        "reportRelaunch(Landroid/os/IBinder;Landroid/app/servertransaction/PendingTransactionActions;)V",
        "reportRelaunch(Landroid/app/ActivityThread\$ActivityClientRecord;Landroid/app/servertransaction/PendingTransactionActions;)V",
        "reportRelaunch(Landroid/app/ActivityThread\$ActivityClientRecord;)V"
    )

    @Test
    fun stubDeclaresExactApi28To36Union() {
        val actual = stub.declaredMethods
            .filterNot { it.isSynthetic || it.isBridge }
            .map { methodKey(it) }
            .toSet()
        assertEquals("ClientTransactionHandler stub methods changed", expected, actual)
    }

    @Test
    fun proxyOverridesEveryUnionMethodWithExactDescriptor() {
        val publicOrPackage = proxy.declaredMethods
            .filterNot { it.isSynthetic || it.isBridge || Modifier.isPrivate(it.modifiers) }
        val actual = publicOrPackage.map { methodKey(it) }.toSet()
        assertEquals("TransactionHandlerProxy overrides changed", expected, actual)

        // Every framework-facing stub method must be concretely declared on the proxy, not
        // inherited from the no-op stub.
        for (key in expected) {
            val match = publicOrPackage.firstOrNull { methodKey(it) == key }
            assertTrue("Proxy is missing override for $key", match != null)
            assertFalse("Proxy override is abstract: $key", Modifier.isAbstract(match!!.modifiers))
            assertFalse("Proxy override is static: $key", Modifier.isStatic(match.modifiers))
        }
    }

    @Test
    fun concreteClientTransactionHandlerHooksDelegateThroughProxy() {
        val schedule = stub.getDeclaredMethod(
            "scheduleTransaction",
            Class.forName("android.app.servertransaction.ClientTransaction"),
        )
        assertFalse("stub scheduleTransaction should be concrete", Modifier.isAbstract(schedule.modifiers))
        assertFalse("stub scheduleTransaction should be package-private", Modifier.isPublic(schedule.modifiers))

        val proxySchedule = proxy.getDeclaredMethod(
            "scheduleTransaction",
            Class.forName("android.app.servertransaction.ClientTransaction"),
        )
        assertFalse(Modifier.isAbstract(proxySchedule.modifiers))
        assertFalse(Modifier.isPrivate(proxySchedule.modifiers))
        assertFalse(Modifier.isPublic(proxySchedule.modifiers))

        for (name in listOf("executeTransaction", "isExecutingLocalTransaction")) {
            val stubMethod = stub.declaredMethods.first { it.name == name }
            val proxyMethod = proxy.declaredMethods.first { it.name == name }
            assertFalse("stub $name should be concrete", Modifier.isAbstract(stubMethod.modifiers))
            assertTrue("proxy $name should be public", Modifier.isPublic(proxyMethod.modifiers))
            assertFalse("proxy $name should be concrete", Modifier.isAbstract(proxyMethod.modifiers))
        }
    }

    @Test
    fun proxyIsConcreteAndExtendsStub() {
        assertEquals(stub, proxy.superclass)
        assertFalse("TransactionHandlerProxy must not be abstract", Modifier.isAbstract(proxy.modifiers))
    }

    private fun methodKey(method: Method): String = method.name + methodDescriptor(method)

    private fun methodDescriptor(method: Method): String {
        val sb = StringBuilder("(")
        for (param in method.parameterTypes) sb.append(typeDescriptor(param))
        sb.append(')')
        sb.append(typeDescriptor(method.returnType))
        return sb.toString()
    }

    private fun typeDescriptor(type: Class<*>): String = when {
        type.isPrimitive -> when (type.name) {
            "void" -> "V"
            "boolean" -> "Z"
            "byte" -> "B"
            "char" -> "C"
            "short" -> "S"
            "int" -> "I"
            "long" -> "J"
            "float" -> "F"
            "double" -> "D"
            else -> error("Unknown primitive ${type.name}")
        }
        type.isArray -> "[" + typeDescriptor(type.componentType!!)
        else -> "L" + type.name.replace('.', '/') + ";"
    }
}

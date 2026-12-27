package mirror.android.security.net.config;

import android.content.Context;

import mirror.MethodParams;
import mirror.RefClass;
import mirror.RefStaticMethod;

/**
 * Reflection bridge for the hidden {@code NetworkSecurityConfigProvider}.
 *
 * <p>VirtualApp binds guest applications without going through
 * {@code ActivityThread.handleBindApplication}. The process-wide network security configuration
 * must be refreshed for each guest application or {@code TrustManagerFactory} can fail with
 * "TrustManagerFactory not initialized" in the guest process.</p>
 */
public class NetworkSecurityConfigProvider {
    public static Class<?> TYPE = RefClass.load(NetworkSecurityConfigProvider.class,
            "android.security.net.config.NetworkSecurityConfigProvider");

    @MethodParams({Context.class})
    public static RefStaticMethod<Void> handleNewApplication;
}

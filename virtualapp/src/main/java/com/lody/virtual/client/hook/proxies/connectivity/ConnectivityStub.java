package com.lody.virtual.client.hook.proxies.connectivity;

import android.content.Context;

import com.lody.virtual.client.hook.base.BinderInvocationProxy;
import com.lody.virtual.client.hook.base.ReplaceUidMethodProxy;

import mirror.android.net.IConnectivityManager;

/**
 * ConnectivityService validates UID arguments against the calling process UID. Guest apps
 * observe their virtual UID through Process.myUid() (hooked in LibCoreStub), so forwarding
 * that UID to the system service makes Android 16 reject calls such as getNetworkInfoForUid()
 * with a NETWORK_STACK/MAINLINE_NETWORK_STACK SecurityException. Replace guest UIDs with the
 * host app UID before the call reaches the system.
 *
 * @author legency
 */
public class ConnectivityStub extends BinderInvocationProxy {

    public ConnectivityStub() {
        super(IConnectivityManager.Stub.asInterface, Context.CONNECTIVITY_SERVICE);
    }

    @Override
    protected void onBindMethods() {
        super.onBindMethods();
        // Network getNetworkInfo(Network) -> getNetworkInfoForUid(network, Process.myUid(), false)
        addMethodProxy(new ReplaceUidMethodProxy("getNetworkInfoForUid", 1));
        addMethodProxy(new ReplaceUidMethodProxy("getActiveNetworkForUid", 0));
        addMethodProxy(new ReplaceUidMethodProxy("getActiveNetworkInfoForUid", 0));
    }
}

package com.lody.virtual.client.hook.proxies.appwidget;

import android.annotation.TargetApi;
import android.content.Context;
import android.os.Build;
import android.os.Bundle;

import com.lody.virtual.client.hook.base.BinderInvocationProxy;
import com.lody.virtual.client.hook.base.DefaultMethodProxy;
import com.lody.virtual.client.hook.base.ResultStaticMethodProxy;
import com.lody.virtual.helper.compat.ParceledListSliceCompat;

import java.util.ArrayList;

import mirror.com.android.internal.appwidget.IAppWidgetService;

/**
 * Virtualizes {@code IAppWidgetService}.
 *
 * <p>Guest apps (including the bundled Lawnchair) see no host widgets and cannot register a
 * widget host with the real system. Every method returns an empty, type-correct value:
 * {@code ParceledListSlice} for provider lists, empty arrays for id lists, and neutral values
 * for primitives. Anything not listed here is handled by {@link DefaultMethodProxy}, which also
 * covers the methods added in Android 14/15/16 ({@code setAppWidgetHidden},
 * {@code notifyProviderInheritance}, {@code setWidgetPreview}, ...). Void AIDL methods must
 * return {@code null}, never {@code 0}.
 *
 * @see android.appwidget.AppWidgetManager
 */
@TargetApi(Build.VERSION_CODES.LOLLIPOP)
public class AppWidgetManagerStub extends BinderInvocationProxy {

    public AppWidgetManagerStub() {
        super(IAppWidgetService.Stub.asInterface, Context.APPWIDGET_SERVICE);
    }

    @Override
    protected void onBindMethods() {
        super.onBindMethods();
        if (getInvocationStub() == null) {
            return;
        }
        getInvocationStub().setFallbackProxy(new DefaultMethodProxy());

        // API 26+ returns ParceledListSlice from both provider queries.
        addMethodProxy(new ResultStaticMethodProxy("startListening",
                ParceledListSliceCompat.create(new ArrayList<>())));
        addMethodProxy(new ResultStaticMethodProxy("getInstalledProvidersForProfile",
                ParceledListSliceCompat.create(new ArrayList<>())));
        addMethodProxy(new ResultStaticMethodProxy("getAppWidgetIdsForHost", new int[0]));
        addMethodProxy(new ResultStaticMethodProxy("getAppWidgetIds", new int[0]));
        addMethodProxy(new ResultStaticMethodProxy("getAppWidgetOptions", new Bundle()));
        addMethodProxy(new ResultStaticMethodProxy("allocateAppWidgetId", 0));
        addMethodProxy(new ResultStaticMethodProxy("hasBindAppWidgetPermission", false));
        addMethodProxy(new ResultStaticMethodProxy("bindAppWidgetId", false));
        addMethodProxy(new ResultStaticMethodProxy("isBoundWidgetPackage", false));
        addMethodProxy(new ResultStaticMethodProxy("isRequestPinAppWidgetSupported", false));
        addMethodProxy(new ResultStaticMethodProxy("setWidgetPreview", false));
        addMethodProxy(new ResultStaticMethodProxy("getAppWidgetViews", null));
        addMethodProxy(new ResultStaticMethodProxy("getAppWidgetInfo", null));
        addMethodProxy(new ResultStaticMethodProxy("createAppWidgetConfigIntentSender", null));
    }
}

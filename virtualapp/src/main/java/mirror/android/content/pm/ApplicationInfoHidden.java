package mirror.android.content.pm;

import android.content.pm.ApplicationInfo;

import mirror.RefClass;
import mirror.RefInt;
import mirror.RefObject;

/**
 * Hidden split metadata fields on {@link ApplicationInfo} used by LoadedApk on modern Android.
 * Missing fields on older releases simply leave the corresponding mirror entry null.
 */
public class ApplicationInfoHidden {
    public static Class<?> TYPE = RefClass.load(ApplicationInfoHidden.class, ApplicationInfo.class);
    public static RefObject<String[]> splitClassLoaderNames;
    public static RefObject<Object> splitDependencies;
    public static RefInt privateFlags;
}

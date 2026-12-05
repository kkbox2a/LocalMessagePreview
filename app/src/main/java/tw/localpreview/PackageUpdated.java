package tw.localpreview;
import android.content.*;
/** Invalidate only OTA metadata after Android replaces this package; preserve messages and settings. */
public final class PackageUpdated extends BroadcastReceiver {
    @Override public void onReceive(Context c,Intent intent){
        if(!Intent.ACTION_MY_PACKAGE_REPLACED.equals(intent.getAction()))return;
        Updater.reconcileInstalledVersion(c);Updater.schedule(c);
    }
}

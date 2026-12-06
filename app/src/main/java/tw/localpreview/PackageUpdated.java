package tw.localpreview;
import android.content.*;
/** Invalidate only OTA metadata after Android replaces this package; preserve messages and settings. */
public final class PackageUpdated extends BroadcastReceiver {
    @Override public void onReceive(Context c,Intent intent){
        if(!Intent.ACTION_MY_PACKAGE_REPLACED.equals(intent.getAction()))return;
        Updater.reconcileInstalledVersion(c);Updater.schedule(c);
        // HyperOS-like ROMs may keep the notification-access entry after replacement but never rebind the service; request a rebind explicitly.
        try{android.service.notification.NotificationListenerService.requestRebind(new ComponentName(c,CaptureService.class));}catch(Exception ignored){}
    }
}

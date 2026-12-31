package tw.localpreview;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.service.notification.*;
import android.util.*;
import java.io.*;
import java.util.*;

public final class CaptureService extends NotificationListenerService {
    @Override public void onListenerConnected() {
        Diagnostics.log(this,"通知服務連線");
        Updater.schedule(this);
        AppState.bound=true;
        AppState.prefs(this).edit().putBoolean("connected",true).apply();
        AppState.changed();
        // Retry previews that failed while permission was denied — but only for the last 5 minutes. Without the
        // horizon every HyperOS rebind (or the resume-time recover) resurrected hours-old messages into the shade.
        long retryHorizon=System.currentTimeMillis()-5*60_000;
        AppState.IO.execute(()->{try { for(Message m:VaultStore.get(this).recent()) if(m.time>=retryHorizon && !PreviewNotifications.active(this,m.id)) PreviewNotifications.post(this,m); } catch(Exception ignored){ AppState.failure(this); }});
    }
    @Override public void onListenerDisconnected() {
        Diagnostics.log(this,"通知服務離線");
        AppState.prefs(this).edit().putBoolean("connected",false).apply(); AppState.changed();
        // Some OEM ROMs keep the granted role entry but never rebind after a package update or policy disconnect; ask the system to retry. A revoked role throws and is ignored here.
        try { NotificationListenerService.requestRebind(new ComponentName(this,CaptureService.class)); } catch(Exception ignored) {}
    }
    @Override public void onNotificationPosted(StatusBarNotification sbn) {
        if(sbn==null || AppState.source(sbn.getPackageName())==null) return;
        Context app=getApplicationContext();
        AppState.IO.execute(()->receive(app,sbn));
    }
    private void receive(Context c, StatusBarNotification sbn) {
        String source=AppState.source(sbn.getPackageName());
        if(AppState.prefs(c).getBoolean("paused",false) || !AppState.prefs(c).getBoolean("capture."+source,true)) return;
        try {
            List<NotificationParser.Entry> entries=NotificationParser.parse(sbn);
            boolean any=false,allPosted=true;int count=0;
            for(NotificationParser.Entry e:entries) {
                Message m=e.message; m.avatar=avatar(c,e.icon);
                List<Long> evicted=new ArrayList<>();
                long id=VaultStore.get(c).add(m,e.token,evicted);
                for(long old:evicted) { PreviewNotifications.remove(c,old); PreviewNotifications.links.remove(old); }
                if(id<0) continue;
                any=true;count++;
                PendingIntent link=sbn.getNotification().contentIntent;
                if(link!=null && sbn.getPackageName().equals(link.getCreatorPackage())) PreviewNotifications.links.put(id,link);
                allPosted &= PreviewNotifications.post(c,m);
            }
            if(any) { AppState.prefs(c).edit().putBoolean("captureError",false).apply(); AppState.changed(); }
            boolean hidden=any && allPosted && AppState.prefs(c).getBoolean("hide."+source,false) && sbn.isClearable();
            if(hidden) cancelNotification(sbn.getKey());
            if(any) Diagnostics.log(c,"接收 "+source+" 新增 "+count+" 則"+(!allPosted?"，部分預覽通知送出失敗":"")+(hidden?"，已收起原通知":""));
        } catch(Exception ignored) { Diagnostics.log(c,"處理 "+AppState.source(sbn.getPackageName())+" 通知時發生錯誤"); AppState.failure(c); }
    }
    static String avatar(Context c,Icon icon) {
        if(icon==null) return "";
        try {
            if(icon.getType()==Icon.TYPE_URI || icon.getType()==Icon.TYPE_URI_ADAPTIVE_BITMAP) {
                if(!"content".equals(icon.getUri().getScheme())) return "";
            }
            Drawable d=icon.loadDrawable(c); if(d==null) return "";
            if(d instanceof BitmapDrawable) {
                Bitmap b=((BitmapDrawable)d).getBitmap();
                if(b.getConfig()==Bitmap.Config.HARDWARE) d=new BitmapDrawable(c.getResources(),b.copy(Bitmap.Config.ARGB_8888,false));
            }
            Bitmap bitmap=Bitmap.createBitmap(80,80,Bitmap.Config.ARGB_8888); d.setBounds(0,0,80,80); d.draw(new Canvas(bitmap));
            ByteArrayOutputStream out=new ByteArrayOutputStream(); bitmap.compress(Bitmap.CompressFormat.PNG,100,out);
            return android.util.Base64.encodeToString(out.toByteArray(),android.util.Base64.NO_WRAP);
        } catch(Exception ignored) { return ""; }
    }
}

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
            String picture=picture(c,sbn.getNotification(),sbn.getPackageName());
            boolean any=false,allPosted=true;int count=0;
            for(NotificationParser.Entry e:entries) {
                Message m=e.message; m.avatar=avatar(c,e.icon); if(!picture.isEmpty())m.image=picture;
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
            if(hidden) hideSource(sbn);
            if(any) Diagnostics.log(c,"接收 "+source+" 新增 "+count+" 則"+(!allPosted?"，部分預覽通知送出失敗":"")+(hidden?"，已收起原通知":""));
        } catch(Exception ignored) { Diagnostics.log(c,"處理 "+AppState.source(sbn.getPackageName())+" 通知時發生錯誤"); AppState.failure(c); }
    }
    /** cancelNotification 不回報成敗：收掉後驗證原通知真的離開通知欄，仍在就重試一次，失敗記錄原因供診斷。 */
    private void hideSource(StatusBarNotification sbn) {
        String source=AppState.source(sbn.getPackageName());
        try { cancelNotification(sbn.getKey()); }
        catch(Exception e) { Diagnostics.log(this,"隱藏 "+source+" 原通知失敗："+e.getMessage()); return; }
        if(sourceGone(sbn.getKey()))return;
        try { Thread.sleep(400); } catch(InterruptedException ignored) {}
        if(sourceGone(sbn.getKey()))return;
        try { cancelNotification(sbn.getKey()); } catch(Exception ignored) {}
        try { Thread.sleep(400); } catch(InterruptedException ignored) {}
        if(!sourceGone(sbn.getKey())) Diagnostics.log(this,"隱藏 "+source+" 原通知失敗：系統未移除原通知（已重試一次），可能為系統或來源 App 佔住");
    }
    private boolean sourceGone(String key) {
        android.service.notification.StatusBarNotification[] live=getActiveNotifications();
        if(live==null)return true;
        for(android.service.notification.StatusBarNotification n:live) if(key.equals(n.getKey()))return false;
        return true;
    }
    /** 附圖縮圖：EXTRA_PICTURE（LINE 放 Bitmap；也有 App 放 Icon）降採樣長邊 480px 存 WEBP；URI 型圖示僅接受來源 App 自己的 content provider。 */
    static String picture(Context c, Notification n, String sourcePackage) {
        try {
            if(n.extras==null)return "";
            Object p=n.extras.getParcelable(Notification.EXTRA_PICTURE);
            Bitmap b=null;
            if(p instanceof Bitmap) b=(Bitmap)p;
            else if(p instanceof Icon) {
                Icon ic=(Icon)p;
                if(ic.getType()==Icon.TYPE_URI || ic.getType()==Icon.TYPE_URI_ADAPTIVE_BITMAP) {
                    android.net.Uri uri=ic.getUri();
                    if(uri==null || !"content".equals(uri.getScheme()))return "";
                    android.content.pm.ProviderInfo pi=c.getPackageManager().resolveContentProvider(uri.getAuthority(),0);
                    if(pi==null || !sourcePackage.equals(pi.packageName))return "";
                }
                Drawable d=ic.loadDrawable(c);
                if(d==null)return "";
                if(d instanceof BitmapDrawable && ((BitmapDrawable)d).getBitmap()!=null) b=((BitmapDrawable)d).getBitmap();
                else {
                    int w=Math.max(1,d.getIntrinsicWidth()),h=Math.max(1,d.getIntrinsicHeight());
                    b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);d.setBounds(0,0,w,h);d.draw(new Canvas(b));
                }
            } else return "";
            if(b==null)return "";
            if(b.getConfig()==Bitmap.Config.HARDWARE) b=b.copy(Bitmap.Config.ARGB_8888,false);
            int longEdge=Math.max(b.getWidth(),b.getHeight());
            if(longEdge>480){float s=480f/longEdge;b=Bitmap.createScaledBitmap(b,Math.max(1,Math.round(b.getWidth()*s)),Math.max(1,Math.round(b.getHeight()*s)),true);}
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            @SuppressWarnings("deprecated") boolean ok=b.compress(Bitmap.CompressFormat.WEBP,75,out);
            if(!ok)return "";
            byte[] enc=out.toByteArray();
            if(enc.length>400_000)return ""; // 異常大的圖寧可不存，避免加密庫膨脹
            return android.util.Base64.encodeToString(enc,android.util.Base64.NO_WRAP);
        } catch(Exception ignored){ return ""; }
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

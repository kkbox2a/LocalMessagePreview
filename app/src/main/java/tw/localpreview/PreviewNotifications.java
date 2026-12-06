package tw.localpreview;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.util.*;

final class PreviewNotifications {
    static final String CHANNEL="local_messages";
    static final LruCache<Long,PendingIntent> links=new LruCache<>(300);
    static NotificationManager manager(Context c) { return c.getSystemService(NotificationManager.class); }
    static void setup(Context c) {
        NotificationManager manager=manager(c);
        if(manager.getNotificationChannel(CHANNEL)!=null)return; // 既有通道的重要性由使用者掌控，程式不再覆寫
        NotificationChannel channel=new NotificationChannel(CHANNEL,"訊息預覽",NotificationManager.IMPORTANCE_DEFAULT);
        channel.setDescription("在本機逐則預覽；鎖定畫面隱藏內容");
        channel.enableVibration(true);
        channel.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE); manager.createNotificationChannel(channel);
    }
    static NotificationChannel channel(Context c) { setup(c); return manager(c).getNotificationChannel(CHANNEL); }
    static boolean soundOn(Context c) { NotificationChannel ch=channel(c); return ch!=null&&ch.getImportance()>=NotificationManager.IMPORTANCE_DEFAULT&&ch.getSound()!=null; }
    static boolean vibrationOn(Context c) { NotificationChannel ch=channel(c); return ch!=null&&ch.shouldVibrate(); }
    static boolean ready(Context c) { setup(c); return manager(c).areNotificationsEnabled() && manager(c).getNotificationChannel(CHANNEL).getImportance()>0; }
    static Intent detail(Context c,long id) { return new Intent(c,MessageActivity.class).setData(android.net.Uri.parse("localpreview://message/"+id)).putExtra("id",id); }
    static String tag(long id) { return "message."+id; }
    static boolean active(Context c,long id) { for(android.service.notification.StatusBarNotification n:manager(c).getActiveNotifications()) if(tag(id).equals(n.getTag()))return true; return false; }
    static boolean post(Context c,Message m) {
        if(!ready(c)) return false;
        PendingIntent pi=PendingIntent.getActivity(c,0,detail(c,m.id),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification publicVersion=new Notification.Builder(c,CHANNEL).setSmallIcon(R.drawable.ic_notification).setContentTitle("本機訊息預覽").setContentText("解鎖後查看訊息").build();
        Notification.Builder b=new Notification.Builder(c,CHANNEL).setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(m.source+" · "+m.title).setContentText(m.displayBody())
            .setStyle(new Notification.BigTextStyle().bigText(m.displayBody())).setWhen(m.time).setShowWhen(true)
            .setVisibility(Notification.VISIBILITY_PRIVATE).setPublicVersion(publicVersion).setLocalOnly(true)
            .setContentIntent(pi).setAutoCancel(true).setOnlyAlertOnce(true);
        if(!m.avatar.isEmpty()) try { byte[] bytes=Base64.decode(m.avatar,Base64.DEFAULT); b.setLargeIcon(BitmapFactory.decodeByteArray(bytes,0,bytes.length)); } catch(Exception ignored) {}
        PendingIntent target=links.get(m.id);
        if(target!=null && AppState.packageFor(m.source).equals(target.getCreatorPackage())) b.addAction(new Notification.Action.Builder(null,"開啟聊天室",target).build());
        try { manager(c).notify(tag(m.id),1,b.build()); return true; } catch(SecurityException ignored) { return false; }
    }
    static void remove(Context c,long id) { manager(c).cancel(tag(id),1); }
    static void clear(Context c) { for(android.service.notification.StatusBarNotification n:manager(c).getActiveNotifications()) if(n.getTag()!=null && n.getTag().startsWith("message."))manager(c).cancel(n.getTag(),n.getId()); links.evictAll(); }
}

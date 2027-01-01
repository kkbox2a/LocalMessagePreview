package tw.localpreview;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.util.*;
import java.util.ArrayList;
import java.util.List;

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
    /** 群組／社群訊息在標題並列發言者，收合狀態也能辨識是誰在哪個空間發言。 */
    static String titleFor(Message m) {
        String t=m.source+" · "+m.title;
        return !m.sender.isEmpty() && !m.sender.equals(m.title) ? t+" · "+m.sender : t;
    }
    static boolean active(Context c,long id) { for(android.service.notification.StatusBarNotification n:manager(c).getActiveNotifications()) if(tag(id).equals(n.getTag()))return true; return false; }
    static boolean post(Context c,Message m) {
        if(!ready(c)) return false;
        PendingIntent pi=PendingIntent.getActivity(c,0,detail(c,m.id),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification publicVersion=new Notification.Builder(c,CHANNEL).setSmallIcon(R.drawable.ic_notification).setContentTitle("本機訊息預覽").setContentText("解鎖後查看訊息").build();
        Notification.Builder b=new Notification.Builder(c,CHANNEL).setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(titleFor(m)).setContentText(m.displayBody())
            .setStyle(new Notification.BigTextStyle().bigText(m.displayBody())).setWhen(m.time).setShowWhen(true)
            .setVisibility(Notification.VISIBILITY_PRIVATE).setPublicVersion(publicVersion).setLocalOnly(true)
            .setAutoCancel(true).setOnlyAlertOnce(true);
        if(!m.avatar.isEmpty()) try { byte[] bytes=Base64.decode(m.avatar,Base64.DEFAULT);b.setLargeIcon(BitmapFactory.decodeByteArray(bytes,0,bytes.length)); } catch(Exception ignored) {}
        PendingIntent chat=links.get(m.id);
        boolean usable=chat!=null && AppState.packageFor(m.source).equals(chat.getCreatorPackage());
        // 點擊行為依「點選通知時」設定在發送當下決定；另一動作保留為通知按鈕。
        // 外部 App 的 PendingIntent 不能直接作本 App 通知的 contentIntent，直開模式改走自有路由頁轉送。
        if(usable && AppState.prefs(c).getBoolean("openChatDirect",true)) {
            PendingIntent route=PendingIntent.getActivity(c,1,detail(c,m.id).putExtra("routeChat",true),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
            b.setContentIntent(route);
            b.addAction(new Notification.Action.Builder(null,"查看全文",pi).build());
        }
        else { b.setContentIntent(pi); if(usable) b.addAction(new Notification.Action.Builder(null,"開啟聊天室",chat).build()); }
        try { manager(c).notify(tag(m.id),1,b.build()); trimToLimit(c); return true; } catch(SecurityException ignored) { return false; }
    }
    static void remove(Context c,long id) { manager(c).cancel(tag(id),1); }
    /** 通知列保留則數（1〜40，預設 10）：超過上限時收掉最舊的預覽通知，加密紀錄不受影響。 */
    static int keepLimit(Context c) { return Math.max(1,Math.min(40,AppState.prefs(c).getInt("previewKeep",10))); }
    static void trimToLimit(Context c) {
        List<android.service.notification.StatusBarNotification> mine=new ArrayList<>();
        for(android.service.notification.StatusBarNotification n:manager(c).getActiveNotifications()) if(n.getTag()!=null && n.getTag().startsWith("message."))mine.add(n);
        int limit=keepLimit(c);
        if(mine.size()<=limit)return;
        mine.sort(java.util.Comparator.comparingLong(android.service.notification.StatusBarNotification::getPostTime));
        for(int i=0;i<mine.size()-limit;i++)manager(c).cancel(mine.get(i).getTag(),mine.get(i).getId());
    }
    static void clear(Context c) { for(android.service.notification.StatusBarNotification n:manager(c).getActiveNotifications()) if(n.getTag()!=null && n.getTag().startsWith("message."))manager(c).cancel(n.getTag(),n.getId()); links.evictAll(); }
}

package fixtures;
import android.app.*;
import android.os.Bundle;
import android.content.*;
import android.graphics.drawable.Icon;
public final class SampleSender extends Activity {
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        if(!"ranchu".equals(android.os.Build.HARDWARE) && !"goldfish".equals(android.os.Build.HARDWARE))throw new SecurityException("Disposable emulator only");
        if(!getIntent().getBooleanExtra("opened",false)){
            NotificationManager manager=getSystemService(NotificationManager.class);manager.createNotificationChannel(new NotificationChannel("fixture","Synthetic messages",NotificationManager.IMPORTANCE_LOW));
            PendingIntent open=PendingIntent.getActivity(this,1,new Intent(this,SampleSender.class).putExtra("opened",true),PendingIntent.FLAG_IMMUTABLE);
            Person me=new Person.Builder().setName("自己").build();
            Person friend=new Person.Builder().setName("測試朋友").setIcon(Icon.createWithResource(this,android.R.drawable.sym_def_app_icon)).build();
            long stamp=getIntent().getLongExtra("round",0);android.content.SharedPreferences prefs=getSharedPreferences("fixture",0);
            if(stamp==0){stamp=prefs.getLong("stamp",System.currentTimeMillis());prefs.edit().putLong("stamp",stamp+2).apply();}
            Notification n=new Notification.Builder(this,"fixture").setSmallIcon(android.R.drawable.sym_def_app_icon).setContentIntent(open)
                .setStyle(new Notification.MessagingStyle(me).setConversationTitle("整合測試聊天室").setGroupConversation(true)
                .addMessage("第一則：這是模擬通知，沒有使用真實 LINE 帳號。",stamp,friend)
                .addMessage("第二則：本機加密與逐則預覽測試。",stamp+1,friend)).build();
            manager.notify(42,n);
        }
        finish();
    }
}

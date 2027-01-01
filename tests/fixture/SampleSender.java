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
            // 附圖通知（id=43）只在 picture=true 時發送，供圖片縮圖測試，不影響既有斷言的訊息數。
            if(getIntent().getBooleanExtra("picture",false)){
                // 通知經 binder 有大小上限，真實 LINE 也只放縮圖；512x384 RGB_565 約 380KB，仍大於 480px 可驗證降採樣。
                android.graphics.Bitmap big=android.graphics.Bitmap.createBitmap(512,384,android.graphics.Bitmap.Config.RGB_565);
                android.graphics.Canvas cv=new android.graphics.Canvas(big);cv.drawColor(0xff2266aa);
                android.graphics.Paint paint=new android.graphics.Paint();paint.setColor(0xffee8833);paint.setAntiAlias(true);cv.drawOval(300f,150f,900f,750f,paint);
                android.os.Bundle pex=new android.os.Bundle();pex.putParcelable(Notification.EXTRA_PICTURE,big); // 真實 LINE 通知把 Bitmap 放 EXTRA_PICTURE
                Notification pn=new Notification.Builder(this,"fixture").setSmallIcon(android.R.drawable.sym_def_app_icon).setContentIntent(open)
                    .setExtras(pex).setStyle(new Notification.BigPictureStyle().setSummaryText("[圖片] 測試圖片訊息")).setContentTitle("測試圖片室").setContentText("[圖片] 測試圖片訊息").build();
                manager.notify(43,pn);
            }
        }
        finish();
    }
}

package tw.localpreview;
import android.app.*;
import android.content.*;
import android.os.*;
import java.util.*;
public final class CaptureTests extends Instrumentation {
    int checks;
    void expect(boolean ok,String name){if(!ok)throw new AssertionError(name);checks++;Bundle b=new Bundle();b.putString("check",name);sendStatus(0,b);}
    @Override public void onCreate(Bundle b){super.onCreate(b);start();}
    @Override public void onStart(){Bundle results=new Bundle();try{
        Context c=getTargetContext();expect("ranchu".equals(android.os.Build.HARDWARE),"dedicated emulator only");
        // Drop the listener first so no bind-time replay can interleave after the reset, then restore the system binding.
        try(android.os.ParcelFileDescriptor ignored=getUiAutomation().executeShellCommand("cmd notification disallow_listener tw.localpreview/tw.localpreview.CaptureService")){Thread.sleep(300);}
        AppState.IO.submit(()->{VaultStore.get(c).clear();VaultStore.get(c).getWritableDatabase().delete("seen",null,null);PreviewNotifications.clear(c);}).get();
        // A failed earlier run may leave the keep limit behind; every assertion below assumes the default.
        AppState.prefs(c).edit().remove("previewKeep").commit();
        try(android.os.ParcelFileDescriptor ignored=getUiAutomation().executeShellCommand("cmd notification allow_listener tw.localpreview/tw.localpreview.CaptureService")){Thread.sleep(1500);}
        // Unique per test run so NMS always dispatches an update; constant within the run so the repost dedup check still applies.
        final long round=System.currentTimeMillis();
        c.startActivity(new Intent().setClassName("jp.naver.line.android","fixtures.SampleSender").putExtra("round",round).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        List<Message> rows=new ArrayList<>();for(int i=0;i<60;i++){rows=AppState.IO.submit(()->VaultStore.get(c).recent()).get();if(rows.size()==2)break;Thread.sleep(500);}
        expect(rows.size()==2,"system listener receives two source messages; count="+rows.size()+" connected="+AppState.prefs(c).getBoolean("connected",false)+" captureError="+AppState.prefs(c).getBoolean("captureError",false));
        expect(rows.get(0).source.equals("LINE") && rows.get(0).title.equals("整合測試聊天室"),"source and room retained");
        expect(!rows.get(0).avatar.isEmpty(),"source avatar decoded and encrypted");
        expect(rows.get(0).kind.startsWith("群組"),"group notification classified");
        for(Message m:rows){expect(PreviewNotifications.active(c,m.id),"independent preview notification posted");expect(PreviewNotifications.links.get(m.id)!=null && "jp.naver.line.android".equals(PreviewNotifications.links.get(m.id).getCreatorPackage()),"original chat action retained");}
        c.startActivity(new Intent().setClassName("jp.naver.line.android","fixtures.SampleSender").putExtra("round",round).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));Thread.sleep(1200);
        expect(AppState.IO.submit(()->VaultStore.get(c).recent().size()).get()==2,"reposted batch deduplicated end to end");
        // Rebind must retry only recent previews (5-minute horizon): hours-old rows must not reappear in the shade,
        // while a fresh preview removed since delivery comes back after reconnect.
        Message stale=new Message();stale.source="LINE";stale.title="舊訊息室";stale.sender="老朋友";stale.body="兩小時前的舊訊息不應在重綁後復活";stale.time=System.currentTimeMillis()-2*3600_000;
        final long staleId=AppState.IO.submit(()->VaultStore.get(c).add(stale,"replay-stale",new ArrayList<Long>())).get().longValue();
        PreviewNotifications.remove(c,rows.get(0).id);
        try(android.os.ParcelFileDescriptor ignored=getUiAutomation().executeShellCommand("cmd notification disallow_listener tw.localpreview/tw.localpreview.CaptureService")){Thread.sleep(300);}
        try(android.os.ParcelFileDescriptor ignored=getUiAutomation().executeShellCommand("cmd notification allow_listener tw.localpreview/tw.localpreview.CaptureService")){Thread.sleep(2000);}
        expect(!PreviewNotifications.active(c,staleId),"rebind does not resurrect hours-old previews");
        expect(PreviewNotifications.active(c,rows.get(0).id),"rebind retries recent unposted previews");
        // The shade keeps only the configured number of previews; the oldest go first, records stay in the vault.
        AppState.prefs(c).edit().putInt("previewKeep",1).commit();
        PreviewNotifications.trimToLimit(c);
        android.app.NotificationManager nm=c.getSystemService(android.app.NotificationManager.class);
        long until=System.currentTimeMillis()+2000;int mine=2;
        while(System.currentTimeMillis()<until){mine=0;for(android.service.notification.StatusBarNotification n:nm.getActiveNotifications())if(n.getTag()!=null&&n.getTag().startsWith("message."))mine++;if(mine<=1)break;Thread.sleep(100);}
        expect(mine==1,"shade trimmed to the keep limit but kept "+mine);
        Message newest=rows.get(0).time>=rows.get(1).time?rows.get(0):rows.get(1);
        expect(PreviewNotifications.active(c,newest.id),"the newest preview survives the trim");
        AppState.prefs(c).edit().remove("previewKeep").commit();
        // Picture extraction: downsampled to 480px WEBP; foreign content-provider pictures are refused outright.
        android.graphics.Bitmap big=android.graphics.Bitmap.createBitmap(1200,900,android.graphics.Bitmap.Config.ARGB_8888);
        Bundle pex=new Bundle();pex.putParcelable(Notification.EXTRA_PICTURE,big); // 真實 LINE 通知把 Bitmap 放 EXTRA_PICTURE
        Notification pn=new Notification.Builder(c,"fixture").setSmallIcon(android.R.drawable.sym_def_app_icon).setExtras(pex).build();
        String b64=CaptureService.picture(c,pn,c.getPackageName());
        expect(!b64.isEmpty(),"picture extraction produces a thumbnail");
        byte[] dec=android.util.Base64.decode(b64,android.util.Base64.DEFAULT);
        android.graphics.BitmapFactory.Options opts=new android.graphics.BitmapFactory.Options();
        android.graphics.BitmapFactory.decodeByteArray(dec,0,dec.length,opts);
        expect(opts.outWidth<=480 && opts.outHeight<=480,"picture thumbnail is downsampled to 480px");
        Bundle uex=new Bundle();uex.putParcelable(Notification.EXTRA_PICTURE,android.graphics.drawable.Icon.createWithContentUri("content://com.android.contacts/contacts"));
        Notification un=new Notification.Builder(c,"fixture").setSmallIcon(android.R.drawable.sym_def_app_icon).setExtras(uex).build();
        expect(CaptureService.picture(c,un,c.getPackageName()).isEmpty(),"picture from a foreign content provider is rejected");
        Activity a=startActivitySync(new Intent(c,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));Thread.sleep(1200);waitForIdleSync();
        runOnMainSync(()->expect(((MainActivity)a).messages.size()==3,"home displays captured messages including the replay-window row"));
        // Only the test process may temporarily lift FLAG_SECURE to capture a visual review artifact.
        runOnMainSync(()->a.getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE));Thread.sleep(300);
        try(java.io.FileOutputStream out=new java.io.FileOutputStream(new java.io.File(c.getExternalFilesDir(null),"test-home.png"))){getUiAutomation().takeScreenshot().compress(android.graphics.Bitmap.CompressFormat.PNG,100,out);}
        runOnMainSync(()->a.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE));
        runOnMainSync(()->a.finish());
        // End-to-end: a captured picture notification is stored in the vault. (本模擬器框架 config_reduceNotificationImages=true，
        // NMS 送達前會移除 EXTRA_PICTURE 並標記 reduced.images——真實手機不會；縮圖內容由上方 picture() 單元斷言驗證。)
        c.startActivity(new Intent().setClassName("jp.naver.line.android","fixtures.SampleSender").putExtra("round",round+77000).putExtra("picture",true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));Thread.sleep(1500);
        Message imageRow=null;for(Message m:AppState.IO.submit(()->VaultStore.get(c).recent()).get())if(m.body.contains("測試圖片"))imageRow=m;
        expect(imageRow!=null,"picture notification is captured into the vault");
        results.putString("result","PASS "+checks+" system integration checks");finish(Activity.RESULT_OK,results);
    }catch(Throwable e){results.putString("failure",e.toString());finish(Activity.RESULT_CANCELED,results);}}
}

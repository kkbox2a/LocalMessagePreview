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
        Activity a=startActivitySync(new Intent(c,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));Thread.sleep(1200);waitForIdleSync();
        runOnMainSync(()->expect(((MainActivity)a).messages.size()==2,"home displays captured messages"));
        // Only the test process may temporarily lift FLAG_SECURE to capture a visual review artifact.
        runOnMainSync(()->a.getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE));Thread.sleep(300);
        try(java.io.FileOutputStream out=new java.io.FileOutputStream(new java.io.File(c.getExternalFilesDir(null),"test-home.png"))){getUiAutomation().takeScreenshot().compress(android.graphics.Bitmap.CompressFormat.PNG,100,out);}
        runOnMainSync(()->a.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE));
        runOnMainSync(()->a.finish());
        results.putString("result","PASS "+checks+" system integration checks");finish(Activity.RESULT_OK,results);
    }catch(Throwable e){results.putString("failure",e.toString());finish(Activity.RESULT_CANCELED,results);}}
}

package tw.localpreview;
import android.app.*;
import android.content.*;
import android.os.*;
public final class SoundStatusTests extends Instrumentation {
    int checks;
    void expect(boolean ok,String name){if(!ok)throw new AssertionError(name);checks++;Bundle b=new Bundle();b.putString("check",name);sendStatus(0,b);}
    @Override public void onCreate(Bundle b){super.onCreate(b);start();}
    @Override public void onStart(){Bundle results=new Bundle();Context c=getTargetContext();try{
        expect("ranchu".equals(Build.HARDWARE),"dedicated emulator only");
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        PreviewNotifications.setup(c);
        NotificationChannel before=nm.getNotificationChannel(PreviewNotifications.CHANNEL);
        expect(before!=null,"preview channel exists after setup");
        // 升級不得覆寫既有通道：重複 setup 前後，重要性與提示音必須完全一致。
        PreviewNotifications.setup(c);
        NotificationChannel after=nm.getNotificationChannel(PreviewNotifications.CHANNEL);
        expect(after.getImportance()==before.getImportance(),"setup never rewrites an existing channel importance");
        expect(java.util.Objects.equals(after.getSound(),before.getSound()),"setup never rewrites an existing channel sound");
        if(before.getImportance()<NotificationManager.IMPORTANCE_DEFAULT)expect(!PreviewNotifications.soundOn(c),"low importance never counts as sound on");
        // 設定頁顯示必須與通道實態一致。
        MainActivity main=(MainActivity)startActivitySync(new Intent(c,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));Thread.sleep(600);waitForIdleSync();
        final Throwable[] failure=new Throwable[1];
        runOnMainSync(()->{try{
            main.settings();
            expect(main.pageName.equals("settings"),"settings page opens");
            expect(main.soundState!=null&&main.vibrationState!=null,"settings shows the sound and vibration card");
            expect(main.soundState.getText().toString().equals(PreviewNotifications.soundOn(c)?"● 已開啟":"○ 尚未開啟"),"sound status matches the channel");
            expect(main.vibrationState.getText().toString().equals(PreviewNotifications.vibrationOn(c)?"● 已開啟":"○ 尚未開啟"),"vibration status matches the channel");
            main.home();
            expect(main.soundState==null&&main.vibrationState==null,"leaving settings releases the sound card references");
        }catch(Throwable t){failure[0]=t;}});
        if(failure[0]!=null)throw new AssertionError(failure[0].toString());
        results.putString("result","PASS "+checks+" sound-status checks on Android "+Build.VERSION.RELEASE+" API "+Build.VERSION.SDK_INT);finish(Activity.RESULT_OK,results);
    }catch(Throwable e){results.putString("failure",e.toString());finish(Activity.RESULT_CANCELED,results);}}
}

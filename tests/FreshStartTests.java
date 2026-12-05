package tw.localpreview;
import android.app.*;
import android.app.job.*;
import android.content.*;
import android.os.*;
public final class FreshStartTests extends Instrumentation {
    int checks;
    void expect(boolean ok,String name){if(!ok)throw new AssertionError(name);checks++;Bundle b=new Bundle();b.putString("check",name);sendStatus(0,b);}
    @Override public void onCreate(Bundle b){super.onCreate(b);start();}
    @Override public void onStart(){Bundle results=new Bundle();try{
        Context c=getTargetContext();expect("ranchu".equals(Build.HARDWARE),"dedicated fresh-install emulator");
        c.getSharedPreferences("settings",0).edit().clear().commit();c.getSystemService(JobScheduler.class).cancel(50);
        MainActivity main=(MainActivity)startActivitySync(new Intent(c,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));Thread.sleep(600);waitForIdleSync();
        expect(AppState.prefs(c).getBoolean("autoUpdate",true),"auto-update remains enabled by default");
        expect(c.checkSelfPermission("android.permission.ACCESS_NETWORK_STATE")==android.content.pm.PackageManager.PERMISSION_GRANTED,"scheduler network permission granted");
        JobInfo job=c.getSystemService(JobScheduler.class).getPendingJob(50);expect(job!=null,"default OTA job scheduled without crash");
        expect(job.getRequiredNetwork()!=null,"OTA job retains network requirement");expect(job.getIntervalMillis()==12*Updater.HOUR,"OTA interval 12 hours");
        expect(!AppState.prefs(c).getBoolean("updateScheduleError",false),"no scheduling error");
        runOnMainSync(()->{expect(main.pageName.equals("guide") && main.guideStep==0,"fresh install reaches first guide");main.showGuide(1);expect(main.accessState!=null && main.notificationState!=null,"permission guide opens before grants");main.showGuide(2);main.finishGuide();expect(main.page==null,"finish guide reaches home");main.settings();expect(main.pageName.equals("settings"),"settings opens with automatic updates enabled");main.home();expect(main.heading.getText().toString().equals("訊息預覽"),"home remains usable");});
        c.getSystemService(JobScheduler.class).cancel(50);Updater.schedule(c);expect(c.getSystemService(JobScheduler.class).getPendingJob(50)!=null,"background schedule can be recreated");
        Context restricted=new ContextWrapper(c){@Override public Object getSystemService(String name){if(Context.JOB_SCHEDULER_SERVICE.equals(name))throw new SecurityException("synthetic scheduler restriction");return super.getSystemService(name);}};
        Updater.schedule(restricted);expect(AppState.prefs(c).getBoolean("updateScheduleError",false),"scheduler policy failure is contained instead of crashing");
        Updater.schedule(c);expect(!AppState.prefs(c).getBoolean("updateScheduleError",true),"normal scheduling recovers after policy failure");
        runOnMainSync(()->main.finish());results.putString("result","PASS "+checks+" fresh-start checks on Android "+Build.VERSION.RELEASE+" API "+Build.VERSION.SDK_INT);finish(Activity.RESULT_OK,results);
    }catch(Throwable e){results.putString("failure",e.toString());finish(Activity.RESULT_CANCELED,results);}}
}

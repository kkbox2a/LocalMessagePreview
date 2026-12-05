package tw.localpreview;
import android.app.*;
import android.content.*;
import android.os.*;
import java.util.*;

public final class UpdateCacheTests extends Instrumentation {
    int checks;void expect(boolean ok,String name){if(!ok)throw new AssertionError(name);checks++;Bundle b=new Bundle();b.putString("check",name);sendStatus(0,b);}
    @Override public void onCreate(Bundle b){super.onCreate(b);start();}
    @Override public void onStart(){Bundle result=new Bundle();try{
        Context c=getTargetContext();expect(Build.HARDWARE.equals("ranchu"),"disposable update-cache emulator");
        long code=c.getPackageManager().getPackageInfo(c.getPackageName(),0).getLongVersionCode();String version=Updater.installedVersion(c),same="v"+version,future="v"+(Integer.parseInt(version.split("\\.")[0])+1)+".0.0";
        java.util.List<Message> before=AppState.IO.submit(()->VaultStore.get(c).recent()).get();
        android.content.SharedPreferences prefs=AppState.prefs(c);
        prefs.edit().putLong("updateInstalledCode",code-1).putLong("updateChecked",System.currentTimeMillis()).putString("updateTag",same).putString("updateNotified",same).putLong("snooze",System.currentTimeMillis()+Updater.HOUR).putBoolean("autoUpdate",false).putBoolean("welcomed",true).putBoolean(Ui.SCREEN_PROTECTION,false).commit();
        new PackageUpdated().onReceive(c,new Intent(Intent.ACTION_MY_PACKAGE_REPLACED));
        expect(prefs.getLong("updateInstalledCode",-1)==code,"replacement records current version code");expect(prefs.getString("updateTag","").isEmpty(),"replacement clears old cached candidate");expect(prefs.getLong("updateChecked",-1)==0,"replacement invalidates one-hour check cache");expect(!prefs.contains("updateNotified") && !prefs.contains("snooze"),"replacement clears old notification and snooze");
        expect(!prefs.getBoolean("autoUpdate",true) && !prefs.getBoolean(Ui.SCREEN_PROTECTION,true),"replacement preserves user settings");
        java.util.List<Message> after=AppState.IO.submit(()->VaultStore.get(c).recent()).get();expect(before.size()==after.size() && (before.isEmpty() || before.get(0).body.equals(after.get(0).body)),"replacement preserves encrypted history");
        prefs.edit().putString("updateTag",same).putString("updateNotified",same).putLong("updateChecked",System.currentTimeMillis()).commit();
        expect(Updater.availableTag(c).isEmpty(),"same-version cached update rejected");expect(!prefs.contains("updateNotified"),"same-version notification marker removed");
        prefs.edit().putString("updateTag","v1.0.0").commit();expect(Updater.availableTag(c).isEmpty(),"older cached update rejected");
        prefs.edit().putString("updateTag","broken-tag").commit();expect(Updater.availableTag(c).isEmpty(),"malformed cached update rejected");
        prefs.edit().putString("updateTag",same).putLong("snooze",System.currentTimeMillis()+Updater.HOUR).commit();
        expect(!Updater.checkNow(c,false) && !prefs.contains("updateTag"),"stale tag cleared even with auto-update disabled and snoozed");
        prefs.edit().putBoolean("autoUpdate",true).remove("snooze").putLong("updateChecked",System.currentTimeMillis()).putString("updateTag",same).commit();expect(!Updater.checkNow(c,false),"recent cache cannot return same version as available");
        prefs.edit().putString("updateTag",future).commit();expect(Updater.checkNow(c,false),"genuinely newer cached version retained without network request");
        prefs.edit().putBoolean("autoUpdate",false).putString("updateTag",same).commit();
        MainActivity main=(MainActivity)startActivitySync(new Intent(c,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));Thread.sleep(500);waitForIdleSync();
        runOnMainSync(()->{
            expect(main.banner.getChildCount()==0,"home hides same-version banner offline");
            prefs.edit().putString("updateTag",future).apply();main.showUpdate();expect(main.banner.getChildCount()==1,"home displays genuinely newer version");
            prefs.edit().putString("updateTag",same).apply();main.showUpdate();expect(main.banner.getChildCount()==0,"home immediately removes stale version banner");
            Updater.install(main,same);expect(main.banner.getChildCount()==0,"same-version install request is rejected");main.finish();
        });
        prefs.edit().putBoolean(Ui.SCREEN_PROTECTION,true).remove("updateTag").remove("snooze").commit();
        result.putString("result","PASS "+checks+" OTA cache checks");finish(Activity.RESULT_OK,result);
    }catch(Throwable e){result.putString("failure",e.toString());finish(Activity.RESULT_CANCELED,result);}}
}

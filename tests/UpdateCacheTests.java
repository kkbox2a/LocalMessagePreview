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
        // 更新說明：plain() 負責渲染；notes() 只在 tag 配對時回傳快取，替換版本時一併清除。
        expect(Updater.plain("## 本機訊息預覽 2.0.0\n\n- 新增**測試**項目\n- 支援 `inline` 標記\n\n## 附註\n- 第二節").equals("• 新增測試項目\n• 支援 inline 標記\n• 第二節"),"release notes reduced to readable bullet lines");
        expect(Updater.plain("").isEmpty(),"empty release notes render empty");
        prefs.edit().putString("updateTag",future).putString("updateNotesTag",future).putString("updateNotes","• 已渲染說明").commit();
        expect(Updater.notes(c).equals("• 已渲染說明"),"cached notes shown for matching candidate tag");
        final android.app.AlertDialog[] dlg=new android.app.AlertDialog[1];
        MainActivity notesHost=(MainActivity)startActivitySync(new Intent(c,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));Thread.sleep(500);waitForIdleSync();
        runOnMainSync(()->{dlg[0]=Updater.showNotes(notesHost,future);});
        expect(dlg[0]!=null && dlg[0].isShowing(),"update dialog opens offline from cached candidate");
        expect(((android.widget.TextView)dlg[0].findViewById(android.R.id.message)).getText().toString().contains("已渲染說明"),"update dialog shows the cached release notes");
        expect(dlg[0].getButton(DialogInterface.BUTTON_POSITIVE).getText().toString().equals("下載更新"),"update dialog offers download");
        expect(dlg[0].getButton(DialogInterface.BUTTON_NEUTRAL)!=null,"update dialog offers snooze");
        runOnMainSync(()->dlg[0].dismiss());notesHost.finish();Thread.sleep(400);
        prefs.edit().putString("updateNotesTag",same).commit();expect(Updater.notes(c).isEmpty(),"notes hidden when cached tag mismatches");
        prefs.edit().putString("updateNotesTag",future).commit();
        prefs.edit().putString("updateTag",same).commit();expect(Updater.notes(c).isEmpty(),"notes hidden when candidate version rejected");
        prefs.edit().putString("updateTag",future).putString("updateNotes","x").putString("updateNotesTag",future).putLong("updateInstalledCode",code-1).commit();
        new PackageUpdated().onReceive(c,new Intent(Intent.ACTION_MY_PACKAGE_REPLACED));
        expect(!prefs.contains("updateNotes") && !prefs.contains("updateNotesTag"),"replacement clears cached release notes");
        java.io.File leftover=new java.io.File(c.getCacheDir(),"verified-update.apk");
        try(java.io.OutputStream os=new java.io.FileOutputStream(leftover)){os.write('x');}
        expect(leftover.exists(),"leftover install package staged for cleanup check");
        prefs.edit().putLong("updateInstalledCode",-1L).commit();
        Updater.reconcileInstalledVersion(c);
        expect(!leftover.exists(),"install package removed once new version is running");
        expect(prefs.getLong("updateInstalledCode",-1)==code,"reconcile records the running version code");
        // Manual checks must bypass GitHub edge caches, otherwise the first tap after a publish reports "up to date".
        java.net.HttpURLConnection hc=(java.net.HttpURLConnection)new java.net.URL("https://api.github.com/repos/kkbox2a/LocalMessagePreview/releases/latest").openConnection();
        Updater.harden(hc);
        expect("no-cache".equals(hc.getRequestProperty("Cache-Control")),"update queries bypass GitHub edge caches");
        expect("LocalMessagePreview/1.0".equals(hc.getRequestProperty("User-Agent")),"update queries keep identifying the app");
        hc.disconnect();
        prefs.edit().putBoolean(Ui.SCREEN_PROTECTION,true).remove("updateTag").remove("snooze").putBoolean("autoUpdate",false).commit();
        result.putString("result","PASS "+checks+" OTA cache checks");finish(Activity.RESULT_OK,result);
    }catch(Throwable e){result.putString("failure",e.toString());finish(Activity.RESULT_CANCELED,result);}}
}

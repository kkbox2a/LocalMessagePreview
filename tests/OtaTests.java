package tw.localpreview;
import android.app.*;
import android.content.*;
import android.os.*;
import java.util.*;
public final class OtaTests extends Instrumentation {
    String phase;int checks;
    @Override public void onCreate(Bundle b){super.onCreate(b);phase=b.getString("phase","download");start();}
    void expect(boolean ok,String name){if(!ok)throw new AssertionError(name);checks++;Bundle b=new Bundle();b.putString("check",name);sendStatus(0,b);}
    @Override public void onStart(){Bundle results=new Bundle();try{
        Context c=getTargetContext();expect("ranchu".equals(android.os.Build.HARDWARE),"dedicated OTA emulator");
        String version=c.getPackageManager().getPackageInfo(c.getPackageName(),0).versionName;
        if(phase.equals("download")){
            expect(version.equals("1.0.0"),"test starts from released v1.0.0");
            AppState.prefs(c).edit().putBoolean("welcomed",true).putBoolean("autoUpdate",false).commit();
            AppState.IO.submit(()->{try{VaultStore.get(c).clear();Message m=new Message();m.source="LINE";m.title="OTA preservation test";m.body="Encrypted message survives 1.0.0 to 1.0.1";m.time=System.currentTimeMillis();VaultStore.get(c).add(m,"ota-"+System.nanoTime(),new ArrayList<>());}catch(Exception e){throw new RuntimeException(e);}}).get();
            expect(Updater.checkNow(c,true),"old app discovers published v1.0.1");
            MainActivity main=(MainActivity)startActivitySync(new Intent(c,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));waitForIdleSync();
            Updater.NETWORK.submit(()->Updater.download(main,"v1.0.1")).get(90,java.util.concurrent.TimeUnit.SECONDS);Thread.sleep(1500);waitForIdleSync();
            java.io.File file=new java.io.File(c.getCacheDir(),"verified-update.apk");expect(file.isFile(),"download passes SHA-256, identity, version and same-signature verification");
            android.content.pm.PackageInfo candidate=c.getPackageManager().getPackageArchiveInfo(file.getPath(),0);expect(candidate!=null && candidate.versionName.equals("1.0.1"),"verified APK is v1.0.1");
        }else{
            expect(version.equals("1.0.1"),"Android installed released v1.0.1");
            List<Message> rows=AppState.IO.submit(()->VaultStore.get(c).recent()).get();expect(rows.size()==1 && rows.get(0).body.equals("Encrypted message survives 1.0.0 to 1.0.1"),"Keystore and encrypted message preserved across OTA");
        }
        results.putString("result","PASS "+checks+" OTA "+phase+" checks");finish(Activity.RESULT_OK,results);
    }catch(Throwable e){results.putString("failure",e.toString());finish(Activity.RESULT_CANCELED,results);}}
}

package tw.localpreview;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import java.util.*;

/** Two-phase check against real released APKs, only on a disposable emulator. */
public final class OtaUpgradeProbe extends Instrumentation {
    String phase,from,to;boolean strict;
    @Override public void onCreate(Bundle b){super.onCreate(b);phase=b.getString("phase","download");from=b.getString("from","1.0.2");to=b.getString("to","1.0.3");strict="true".equals(b.getString("strict","false"));start();}
    @Override public void onStart(){Bundle result=new Bundle();try{
        Context c=getTargetContext();if(!Build.HARDWARE.equals("ranchu"))throw new AssertionError("Disposable emulator only");
        String installed=c.getPackageManager().getPackageInfo(c.getPackageName(),0).versionName;
        if(phase.equals("download")){
            if(!from.equals(installed))throw new AssertionError("Unexpected initial version "+installed);
            AppState.prefs(c).edit().putBoolean("welcomed",true).putBoolean("autoUpdate",true).commit();
            if(!Updater.checkNow(c,true))throw new AssertionError("No released update available");
            AppState.IO.submit(()->{try{VaultStore.get(c).clear();Message m=new Message();m.source="LINE";m.title="OTA regression";m.body="KEEP_ENCRYPTED_OTA_DATA";m.time=System.currentTimeMillis();VaultStore.get(c).add(m,"upgrade-"+System.nanoTime(),new ArrayList<>());}catch(Exception e){throw new RuntimeException(e);}}).get();
            MainActivity a=(MainActivity)startActivitySync(new Intent(c,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));waitForIdleSync();
            Updater.NETWORK.submit(()->Updater.download(a,"v"+to)).get(90,java.util.concurrent.TimeUnit.SECONDS);Thread.sleep(1000);
            if(!new java.io.File(c.getCacheDir(),"verified-update.apk").isFile())throw new AssertionError("No verified APK");
            result.putString("result","Downloaded verified "+to+"; cached tag="+AppState.prefs(c).getString("updateTag","")+"]; awaiting Android confirmation");
        }else{
            MainActivity a=(MainActivity)startActivitySync(new Intent(c,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));Thread.sleep(700);waitForIdleSync();
            Drawable icon=c.getPackageManager().getApplicationIcon(c.getPackageName());Bitmap b=Bitmap.createBitmap(256,256,Bitmap.Config.ARGB_8888);icon.setBounds(0,0,256,256);icon.draw(new Canvas(b));
            try(java.io.FileOutputStream out=new java.io.FileOutputStream(new java.io.File(c.getExternalFilesDir(null),"ota-upgraded-icon.png"))){b.compress(Bitmap.CompressFormat.PNG,100,out);}
            java.util.List<Message> rows=AppState.IO.submit(()->VaultStore.get(c).recent()).get();
            Drawable launcher=c.getPackageManager().getActivityInfo(new ComponentName(c,MainActivity.class),0).loadIcon(c.getPackageManager());Bitmap launcherBitmap=Bitmap.createBitmap(256,256,Bitmap.Config.ARGB_8888);launcher.setBounds(0,0,256,256);launcher.draw(new Canvas(launcherBitmap));
            try(java.io.FileOutputStream out=new java.io.FileOutputStream(new java.io.File(c.getExternalFilesDir(null),"ota-upgraded-launcher.png"))){launcherBitmap.compress(Bitmap.CompressFormat.PNG,100,out);}
            if(strict){
                if(!installed.equals(to) || a.banner.getChildCount()!=0 || !AppState.prefs(c).getString("updateTag","").isEmpty())throw new AssertionError("Installed version still shown as an update");
                if(rows.size()!=1 || !rows.get(0).body.equals("KEEP_ENCRYPTED_OTA_DATA"))throw new AssertionError("OTA data was not preserved");
                if(!(icon instanceof BitmapDrawable) || !(launcher instanceof AdaptiveIconDrawable))throw new AssertionError("Icon compatibility resources not applied after OTA");
            }
            result.putString("result","installed="+installed+" cachedTag="+AppState.prefs(c).getString("updateTag","")+" bannerChildren="+a.banner.getChildCount()+" preserved="+(rows.size()==1 && rows.get(0).body.equals("KEEP_ENCRYPTED_OTA_DATA"))+" iconId="+c.getPackageManager().getApplicationInfo(c.getPackageName(),0).icon);
            runOnMainSync(a::finish);
        }
        finish(Activity.RESULT_OK,result);
    }catch(Throwable e){result.putString("failure",e.toString());finish(Activity.RESULT_CANCELED,result);}}
}

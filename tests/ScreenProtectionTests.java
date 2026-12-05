package tw.localpreview;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;

public final class ScreenProtectionTests extends Instrumentation {
    int checks;
    void expect(boolean ok,String name){if(!ok)throw new AssertionError(name);checks++;Bundle b=new Bundle();b.putString("check",name);sendStatus(0,b);}
    boolean secure(Window w){return (w.getAttributes().flags & WindowManager.LayoutParams.FLAG_SECURE)!=0;}
    Switch findSwitch(View view){
        if(view instanceof Switch && ((Switch)view).getText().toString().equals("禁止截圖與螢幕錄影"))return (Switch)view;
        if(view instanceof ViewGroup){ViewGroup group=(ViewGroup)view;for(int i=0;i<group.getChildCount();i++){Switch result=findSwitch(group.getChildAt(i));if(result!=null)return result;}}
        return null;
    }
    int greenPixels(Bitmap bitmap){
        if(bitmap==null)return 0;int result=0;
        for(int y=bitmap.getHeight()/6;y<bitmap.getHeight()*4/5;y+=2)for(int x=bitmap.getWidth()/30;x<bitmap.getWidth()*29/30;x+=2){int color=bitmap.getPixel(x,y);if(Color.green(color)>180 && Color.red(color)>80 && Color.red(color)<220 && Color.blue(color)<120)result++;}
        return result;
    }
    void save(Context c,Bitmap bitmap,String name)throws Exception{
        try(java.io.FileOutputStream out=new java.io.FileOutputStream(new java.io.File(c.getExternalFilesDir(null),name+".png"))){bitmap.compress(Bitmap.CompressFormat.PNG,100,out);}
    }
    @Override public void onCreate(Bundle b){super.onCreate(b);start();}
    @Override public void onStart(){Bundle result=new Bundle();try{
        Context c=getTargetContext();expect(Build.HARDWARE.equals("ranchu"),"disposable screenshot test emulator");
        AppState.prefs(c).edit().remove(Ui.SCREEN_PROTECTION).putBoolean("welcomed",true).putBoolean("autoUpdate",false).remove("updateTag").commit();
        long id=AppState.IO.submit(()->{VaultStore store=VaultStore.get(c);store.clear();Message m=new Message();m.source="LINE";m.title="截圖測試聊天室";m.body="這是模擬資料。關閉保護後可截圖。";m.time=System.currentTimeMillis();return store.add(m,"screenshot-"+System.nanoTime(),new ArrayList<>());}).get();
        MainActivity main=(MainActivity)startActivitySync(new Intent(c,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));Thread.sleep(800);waitForIdleSync();
        runOnMainSync(()->{expect(secure(main.getWindow()),"main screen protected by default");main.settings();Switch control=findSwitch(main.page);expect(control!=null && control.isChecked(),"settings switch defaults on");control.setChecked(false);expect(!secure(main.getWindow()),"switch immediately allows main screenshots");});
        expect(!AppState.prefs(c).getBoolean(Ui.SCREEN_PROTECTION,true),"disabled preference saved");
        runOnMainSync(()->{Switch control=findSwitch(main.page);main.page.scrollTo(0,((View)control.getParent()).getTop()-main.dp(16));});Thread.sleep(400);waitForIdleSync();save(c,getUiAutomation().takeScreenshot(),"preview-screen-privacy");
        runOnMainSync(main::home);Thread.sleep(500);waitForIdleSync();Bitmap allowed=getUiAutomation().takeScreenshot();expect(greenPixels(allowed)>30,"actual screenshot contains source stripe when protection disabled");save(c,allowed,"screen-capture-allowed");
        MessageActivity detail=(MessageActivity)startActivitySync(PreviewNotifications.detail(c,id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));Thread.sleep(500);waitForIdleSync();
        runOnMainSync(()->expect(!secure(detail.getWindow()),"new full-text window permits capture"));
        ActivityMonitor monitor=new ActivityMonitor(MessageActivity.class.getName(),null,false);addMonitor(monitor);runOnMainSync(detail::recreate);
        MessageActivity recreated=(MessageActivity)waitForMonitorWithTimeout(monitor,5000);removeMonitor(monitor);expect(recreated!=null,"full-text activity recreated");waitForIdleSync();
        runOnMainSync(()->expect(!secure(recreated.getWindow()),"disabled state survives activity recreation"));
        final AlertDialog[] dialog=new AlertDialog[1];
        runOnMainSync(()->{
            dialog[0]=Ui.showDialog(recreated,new AlertDialog.Builder(recreated).setTitle("測試對話框").setMessage("只有合成資料").setPositiveButton("關閉",null));expect(!secure(dialog[0].getWindow()),"dialog follows capture disabled setting");
            main.settings();Switch control=findSwitch(main.page);expect(control!=null && !control.isChecked(),"settings remembers disabled switch");control.setChecked(true);
            expect(secure(main.getWindow()),"re-enable protects existing main window");expect(secure(recreated.getWindow()),"re-enable protects existing full-text window");expect(secure(dialog[0].getWindow()),"re-enable protects an existing dialog");
        });Thread.sleep(500);waitForIdleSync();Bitmap blocked=getUiAutomation().takeScreenshot();expect(greenPixels(blocked)==0,"actual screenshot masks protected app content");if(blocked!=null)save(c,blocked,"screen-capture-protected");
        runOnMainSync(()->{dialog[0].dismiss();recreated.finish();});Thread.sleep(300);waitForIdleSync();
        runOnMainSync(()->{main.home();expect(secure(main.getWindow()),"returning to home keeps protection enabled");main.finish();});
        MainActivity restarted=(MainActivity)startActivitySync(new Intent(c,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));waitForIdleSync();runOnMainSync(()->expect(secure(restarted.getWindow()),"enabled preference survives reopening app"));
        Drawable appIcon=c.getPackageManager().getApplicationIcon(c.getPackageName());expect(appIcon instanceof BitmapDrawable,"application-info icon has a compatible raster resource");
        Drawable icon=c.getPackageManager().getActivityInfo(new ComponentName(c,MainActivity.class),0).loadIcon(c.getPackageManager());expect(icon instanceof AdaptiveIconDrawable,"installed launcher icon is adaptive");
        Bitmap bitmap=Bitmap.createBitmap(512,512,Bitmap.Config.ARGB_8888);icon.setBounds(0,0,512,512);icon.draw(new Canvas(bitmap));save(c,bitmap,"preview-app-icon");
        int green=0,blue=0;for(int y=0;y<512;y++)for(int x=0;x<512;x++){int color=bitmap.getPixel(x,y);if(Color.green(color)>180 && Color.red(color)>80 && Color.blue(color)<100)green++;if(Color.blue(color)>180 && Color.red(color)<100 && Color.green(color)>100)blue++;}
        expect(green>1000 && blue>1000,"launcher icon renders both green and blue bubbles");
        if(Build.VERSION.SDK_INT>=33){Drawable monochrome=((AdaptiveIconDrawable)icon).getMonochrome();expect(monochrome!=null,"themed monochrome icon provided");Bitmap mono=Bitmap.createBitmap(512,512,Bitmap.Config.ARGB_8888);monochrome.setBounds(0,0,512,512);monochrome.draw(new Canvas(mono));save(c,mono,"preview-app-icon-monochrome");}
        runOnMainSync(restarted::finish);result.putString("result","PASS "+checks+" screenshot and icon checks on Android "+Build.VERSION.RELEASE);finish(Activity.RESULT_OK,result);
    }catch(Throwable e){result.putString("failure",e.toString());finish(Activity.RESULT_CANCELED,result);}}
}

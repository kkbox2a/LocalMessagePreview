package tw.localpreview;

import android.app.*;
import android.content.*;
import android.os.*;
import android.view.*;
import java.util.*;

public final class VisualTests extends Instrumentation {
    int checks;
    void expect(boolean ok,String name){if(!ok)throw new AssertionError(name);checks++;Bundle b=new Bundle();b.putString("check",name);sendStatus(0,b);}
    @Override public void onCreate(Bundle b){super.onCreate(b);start();}
    void screenshot(Activity a,String name)throws Exception{
        runOnMainSync(()->a.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE));Thread.sleep(250);waitForIdleSync();
        try(java.io.FileOutputStream out=new java.io.FileOutputStream(new java.io.File(getTargetContext().getExternalFilesDir(null),name+".png"))){getUiAutomation().takeScreenshot().compress(android.graphics.Bitmap.CompressFormat.PNG,100,out);}
        runOnMainSync(()->a.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE));
    }
    @Override public void onStart(){Bundle results=new Bundle();try{
        Context c=getTargetContext();expect("ranchu".equals(android.os.Build.HARDWARE),"disposable visual test emulator");
        AppState.IO.submit(()->{try{VaultStore store=VaultStore.get(c);store.clear();String batch="visual-"+System.nanoTime();
            String[] titles={"朋友","朋友","朋友","設計小組","專案小組","昨天的訊息"};String[] bodies={"我穿藍色外套。","在二號出口等你。","我到車站了！","明天十點看新版首頁。","會議筆記已經整理好了。","這則用來檢查日期分組。"};
            for(int i=0;i<6;i++){Message m=new Message();m.source=i==3||i==4?"LINE WORKS":"LINE";m.title=titles[i];m.body=bodies[i];m.time=System.currentTimeMillis()-(i==5?86400000L:i*60000L);store.add(m,batch+i,new ArrayList<>());}
        }catch(Exception e){throw new RuntimeException(e);}}).get();
        AppState.prefs(c).edit().putBoolean("welcomed",true).putBoolean("autoUpdate",false).remove("updateTag").commit();
        MainActivity main=(MainActivity)startActivitySync(new Intent(c,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));Thread.sleep(900);waitForIdleSync();
        runOnMainSync(()->{
            expect(main.messages.size()==6,"six synthetic messages displayed");expect(main.entries.size()==8,"two date headings added");expect(main.entries.get(0).equals("今天"),"today heading");
            expect(!main.feed.isEnabled(0),"date heading is not clickable");expect(main.status.getVisibility()==View.GONE,"healthy status does not crowd homepage");
            for(int pos=0;pos<main.feed.getCount();pos++)if(main.feed.getItem(pos) instanceof Message){Message m=(Message)main.feed.getItem(pos);View row=main.feed.getView(pos,null,main.list);MainActivity.Holder h=(MainActivity.Holder)row.getTag();int color=((android.graphics.drawable.GradientDrawable)h.stripe.getBackground()).getColor().getDefaultColor();expect(color==(m.source.equals("LINE")?Ui.LINE:Ui.WORKS),m.source+" source stripe color");}
        });screenshot(main,"preview-home");
        runOnMainSync(()->{main.guideReplay=true;main.showGuide(0);expect(main.pageName.equals("guide") && main.guideStep==0,"full-page guide step one");});screenshot(main,"preview-guide-1");
        runOnMainSync(()->{main.showGuide(1);expect(main.guideStep==1,"guide step two");expect(main.accessState.getText().toString().contains("已開啟"),"guide reflects notification access");expect(main.notificationState.getText().toString().contains("已開啟"),"guide reflects notification permission");});screenshot(main,"preview-guide-2");
        runOnMainSync(()->{main.showGuide(2);expect(main.guideStep==2,"guide step three");});screenshot(main,"preview-guide-3");
        runOnMainSync(()->{main.finishGuide();expect(main.pageName.equals("settings"),"replayed guide returns to settings");});screenshot(main,"preview-settings");
        runOnMainSync(()->{main.home();expect(main.page==null && main.list.getVisibility()==View.VISIBLE,"settings returns to home");main.selecting=true;main.toggle(main.messages.get(0).id);expect(main.heading.getText().toString().equals("已選 1"),"selection heading tracks records");main.selecting=false;main.selected.clear();main.renderSelection();});
        runOnMainSync(()->main.finish());results.putString("result","PASS "+checks+" visual and navigation checks");finish(Activity.RESULT_OK,results);
    }catch(Throwable e){results.putString("failure",e.toString());finish(Activity.RESULT_CANCELED,results);}}
}

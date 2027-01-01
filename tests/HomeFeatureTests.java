package tw.localpreview;
import android.app.*;
import android.content.*;
import android.os.*;

/** 1.1.0 第一波功能：搜尋比對、通知標題並列發言者、點選通知設定、診斷環形紀錄。僅限拋棄式模擬器。 */
public final class HomeFeatureTests extends Instrumentation {
    int checks;void expect(boolean ok,String name){if(!ok)throw new AssertionError(name);checks++;Bundle b=new Bundle();b.putString("check",name);sendStatus(0,b);}
    @Override public void onCreate(Bundle b){super.onCreate(b);start();}
    @Override public void onStart(){Bundle result=new Bundle();try{
        Context c=getTargetContext();
        expect(Build.HARDWARE.equals("ranchu"),"disposable feature emulator");
        android.content.SharedPreferences prefs=AppState.prefs(c);
        Message group=new Message();group.source="LINE";group.title="工作小組";group.sender="王小明";group.body="下午兩點開會 OK";group.kind="群組（通知判斷）";group.time=System.currentTimeMillis();
        expect(MainActivity.matches(group,""),"empty query keeps every record");
        expect(MainActivity.matches(group,"工作"),"query hits room name");
        expect(MainActivity.matches(group,"小明"),"query hits sender name");
        expect(MainActivity.matches(group,"開會"),"query hits message body");
        expect(MainActivity.matches(group,"ok"),"query ignores letter case");
        expect(MainActivity.matches(group,"群組"),"query hits category label");
        expect(!MainActivity.matches(group,"查無此詞"),"unmatched query hides record");
        expect(PreviewNotifications.titleFor(group).equals("LINE · 工作小組 · 王小明"),"group notification title lists sender");
        Message friend=new Message();friend.source="LINE";friend.title="李大仁";friend.sender="李大仁";friend.body="在嗎";friend.time=System.currentTimeMillis();
        expect(PreviewNotifications.titleFor(friend).equals("LINE · 李大仁"),"direct chat title keeps a single name");
        Message plain=new Message();plain.source="LINE WORKS";plain.title="公告";plain.sender="";plain.body="停電通知";plain.time=System.currentTimeMillis();
        expect(PreviewNotifications.titleFor(plain).equals("LINE WORKS · 公告"),"senderless notification title unchanged");
        prefs.edit().remove("openChatDirect").commit();
        expect(MainActivity.openDirect(c),"tapping a record opens the chat room by default");
        prefs.edit().putBoolean("openChatDirect",false).commit();
        expect(!MainActivity.openDirect(c),"preview-first setting flips tap behaviour");
        // Regression: the tap-behaviour radios must stay mutually exclusive after a tap (RadioGroup.check, not per-button setChecked).
        MainActivity ma=(MainActivity)startActivitySync(new Intent(c,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        Thread.sleep(600);runOnMainSync(ma::settings);Thread.sleep(300);
        android.widget.RadioGroup[] tapGroup=new android.widget.RadioGroup[1];
        runOnMainSync(()->tapGroup[0]=findRadioGroup(ma.getWindow().getDecorView()));
        expect(tapGroup[0]!=null,"settings page exposes the tap-behaviour group");
        expect(countChecked(tapGroup[0])==1,"tap-behaviour group starts with exactly one selection");
        int first=tapGroup[0].getChildAt(0).getId(),second=tapGroup[0].getChildAt(1).getId();
        int other=tapGroup[0].getCheckedRadioButtonId()==first?second:first;
        runOnMainSync(()->tapGroup[0].check(other));Thread.sleep(200);
        expect(countChecked(tapGroup[0])==1,"tapping the other option keeps a single selection");
        expect(MainActivity.openDirect(c)==(tapGroup[0].getCheckedRadioButtonId()==first),"tapping the option persists the setting");
        // Preview keep-limit row reflects the stored value; arming the hide switch requires confirmation.
        prefs.edit().putInt("previewKeep",5).commit();
        runOnMainSync(ma::settings);Thread.sleep(300);
        android.widget.Button[] keepBtn=new android.widget.Button[1];
        runOnMainSync(()->keepBtn[0]=findButtonWith(ma.getWindow().getDecorView(),"保留則數"));
        expect(keepBtn[0]!=null && keepBtn[0].getText().toString().contains("5"),"settings page shows the preview keep limit");
        MainActivity.lastConfirmDialog=null;
        android.widget.Switch[] hide=new android.widget.Switch[1];
        runOnMainSync(()->hide[0]=findSwitch(ma.getWindow().getDecorView(),"LINE"));
        expect(hide[0]!=null,"settings page exposes the LINE hide switch");
        runOnMainSync(()->hide[0].setChecked(true));Thread.sleep(300);
        expect(MainActivity.lastConfirmDialog!=null && MainActivity.lastConfirmDialog.isShowing(),"arming the hide switch opens a confirmation dialog");
        expect(!prefs.getBoolean("hide.LINE",false),"the hide switch stays off until confirmed");
        runOnMainSync(()->MainActivity.lastConfirmDialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick());Thread.sleep(200);
        expect(prefs.getBoolean("hide.LINE",false),"confirming arms the hide switch");
        runOnMainSync(()->hide[0].setChecked(false));Thread.sleep(200);
        expect(!prefs.getBoolean("hide.LINE",false),"turning the hide switch off takes effect immediately");
        runOnMainSync(ma::finish);
        // v1.4.1: settings exposes a share-diagnostics action; the full message body is selectable for copying.
        MainActivity ma2=(MainActivity)startActivitySync(new Intent(c,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        Thread.sleep(600);runOnMainSync(ma2::settings);Thread.sleep(300);
        android.widget.Button[] shareBtn=new android.widget.Button[1];
        runOnMainSync(()->shareBtn[0]=findButtonWith(ma2.getWindow().getDecorView(),"分享診斷紀錄"));
        expect(shareBtn[0]!=null,"settings page exposes the share-diagnostics action");
        runOnMainSync(ma2::finish);
        Message sel=new Message();sel.source="LINE";sel.title="選字測試室";sel.sender="測試者";sel.body="選字回歸內文";sel.time=System.currentTimeMillis();
        long selId=AppState.IO.submit(()->VaultStore.get(c).add(sel,"selectable-text-regression",new java.util.ArrayList<Long>())).get().longValue();
        MessageActivity sa=(MessageActivity)startActivitySync(new Intent(c,MessageActivity.class).putExtra("id",selId).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        Thread.sleep(700);
        android.widget.TextView[] selBody=new android.widget.TextView[1];
        runOnMainSync(()->selBody[0]=findSelectableText(sa.getWindow().getDecorView(),"選字回歸"));
        expect(selBody[0]!=null,"full message body is selectable for copying");
        runOnMainSync(sa::finish);
        AppState.IO.submit(()->{VaultStore.get(c).remove(java.util.Collections.singleton(selId));return null;}).get();
        prefs.edit().remove("openChatDirect").remove("previewKeep").remove("hide.LINE").commit();
        Diagnostics.clear(c);
        expect(Diagnostics.read(c).isEmpty(),"diagnostics start empty");
        for(int i=0;i<130;i++)Diagnostics.log(c,"事件 "+i);
        String log=Diagnostics.read(c);
        String[] lines=log.split("\n");
        expect(lines.length==Diagnostics.LINES,"diagnostics ring buffer caps at 120 lines");
        expect(lines[0].endsWith("事件 129"),"newest diagnostic event stays on top");
        expect(log.contains("事件 10") && !log.contains("事件 9\n"),"oldest diagnostic events are dropped");
        Diagnostics.clear(c);
        expect(Diagnostics.read(c).isEmpty(),"diagnostics can be cleared");
        prefs.edit().remove("openChatDirect").commit();
        result.putString("result","PASS "+checks+" home feature checks");finish(Activity.RESULT_OK,result);
    }catch(Throwable e){result.putString("failure",e.toString());finish(Activity.RESULT_CANCELED,result);}}
    static android.widget.RadioGroup findRadioGroup(android.view.View v){
        if(v instanceof android.widget.RadioGroup)return (android.widget.RadioGroup)v;
        if(v instanceof android.view.ViewGroup){android.view.ViewGroup g=(android.view.ViewGroup)v;for(int i=0;i<g.getChildCount();i++){android.widget.RadioGroup r=findRadioGroup(g.getChildAt(i));if(r!=null)return r;}}
        return null;
    }
    static int countChecked(android.widget.RadioGroup g){int n=0;for(int i=0;i<g.getChildCount();i++)if(g.getChildAt(i) instanceof android.widget.RadioButton && ((android.widget.RadioButton)g.getChildAt(i)).isChecked())n++;return n;}
    static android.widget.Button findButtonWith(android.view.View v,String needle){
        if(v instanceof android.widget.Button && ((android.widget.Button)v).getText().toString().contains(needle))return (android.widget.Button)v;
        if(v instanceof android.view.ViewGroup){android.view.ViewGroup g=(android.view.ViewGroup)v;for(int i=0;i<g.getChildCount();i++){android.widget.Button b=findButtonWith(g.getChildAt(i),needle);if(b!=null)return b;}}
        return null;
    }
    static android.widget.TextView findSelectableText(android.view.View v,String needle){
        if(v instanceof android.widget.TextView && ((android.widget.TextView)v).isTextSelectable() && ((android.widget.TextView)v).getText().toString().contains(needle))return (android.widget.TextView)v;
        if(v instanceof android.view.ViewGroup){android.view.ViewGroup g=(android.view.ViewGroup)v;for(int i=0;i<g.getChildCount();i++){android.widget.TextView t=findSelectableText(g.getChildAt(i),needle);if(t!=null)return t;}}
        return null;
    }
    static android.widget.Switch findSwitch(android.view.View v,String label){
        if(v instanceof android.widget.Switch && label.equals(((android.widget.Switch)v).getText().toString()))return (android.widget.Switch)v;
        if(v instanceof android.view.ViewGroup){android.view.ViewGroup g=(android.view.ViewGroup)v;for(int i=0;i<g.getChildCount();i++){android.widget.Switch s=findSwitch(g.getChildAt(i),label);if(s!=null)return s;}}
        return null;
    }
}

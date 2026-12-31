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
}

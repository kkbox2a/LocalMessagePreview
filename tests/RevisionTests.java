package tw.localpreview;
import android.app.*;
import android.content.*;
import android.os.*;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
/** 第二波：短訊→全文修訂合併、卡片 10 行截斷提示。僅限拋棄式模擬器。 */
public final class RevisionTests extends Instrumentation {
    int checks;void expect(boolean ok,String name){if(!ok)throw new AssertionError(name);checks++;Bundle b=new Bundle();b.putString("check",name);sendStatus(0,b);}
    @Override public void onCreate(Bundle b){super.onCreate(b);start();}
    static Message msg(String sender,String body,long time){Message m=new Message();m.source="LINE";m.title="修訂聊天室";m.sender=sender;m.body=body;m.time=time;return m;}
    long add(Context c,Message m,String token)throws Exception{final String t=token;final Message mm=m;return AppState.IO.submit(()->VaultStore.get(c).add(mm,t,new java.util.ArrayList<Long>())).get().longValue();}
    int size(Context c)throws Exception{return AppState.IO.submit(()->VaultStore.get(c).recent().size()).get().intValue();}
    @Override public void onStart(){Bundle result=new Bundle();try{
        Context c=getTargetContext();expect(Build.HARDWARE.equals("ranchu"),"disposable revision emulator");
        AppState.IO.submit(()->{VaultStore.get(c).clear();VaultStore.get(c).getWritableDatabase().delete("seen",null,null);PreviewNotifications.clear(c);}).get();
        long t0=System.currentTimeMillis();
        String shortBody="這是一則比較長的訊息開頭，LINE 通知只先送到這裡";String fullBody=shortBody+"，隨後補上剩餘的完整內容直到結尾。";
        long first=add(c,msg("王小明",shortBody,t0),"rev-short-1");
        expect(first>0,"short revision is stored");
        long merged=add(c,msg("王小明",fullBody,t0),"rev-full-1");
        expect(merged==first,"full text updates the original row instead of adding one");
        expect(size(c)==1,"revision merge keeps a single record");
        java.util.List<Message> rows=AppState.IO.submit(()->VaultStore.get(c).recent()).get();
        expect(rows.get(0).body.equals(fullBody),"record carries the complete body");
        add(c,msg("王小明",shortBody,t0),"rev-short-1");
        expect(size(c)==1,"redelivered short token stays deduplicated");
        add(c,msg("王小明",fullBody,t0),"rev-full-1");
        expect(size(c)==1,"redelivered full token stays deduplicated");
        // 全文先到、殘缺短版後到：保留全文，不新增。（字串需 ≥24 字才會進入修訂判斷）
        String orderFull="完整內容前半段文字足夠二十四字以上可以辨識並繼續延伸出後續的完整內容";
        String orderShort="完整內容前半段文字足夠二十四字以上可以辨識並繼續延伸";
        long fullFirst=add(c,msg("李大仁",orderFull,t0+10_000),"rev-order-full");
        add(c,msg("李大仁",orderShort,t0+10_000),"rev-order-short");
        expect(size(c)==2,"late truncated revision does not add a record");
        rows=AppState.IO.submit(()->VaultStore.get(c).recent()).get();
        boolean keptFull=false;for(Message m:rows)if(m.id==fullFirst && m.body.equals(orderFull))keptFull=true;
        expect(keptFull,"existing full body survives a late short revision");
        // 貼圖／照片：內文短於 24 字且時間接近也不合併。
        add(c,msg("貼圖朋友","[貼圖]",t0+20_000),"stick-1");add(c,msg("貼圖朋友","[貼圖]",t0+21_500),"stick-2");
        rows=AppState.IO.submit(()->VaultStore.get(c).recent()).get();int stickers=0;for(Message m:rows)if(m.body.equals("[貼圖]"))stickers++;
        expect(stickers==2,"consecutive identical sticker notices stay separate");
        // 超過時間窗不合併（內文皆 ≥24 字，確保測的是時間窗而非長度門檻）。
        add(c,msg("陳小美","超過三秒的另一則長訊息開頭文字要夠二十四字以上喔",t0+40_000),"window-a");
        add(c,msg("陳小美","超過三秒的另一則長訊息開頭文字要夠二十四字以上還接了後續內容",t0+45_000),"window-b");
        rows=AppState.IO.submit(()->VaultStore.get(c).recent()).get();int windowed=0;for(Message m:rows)if(m.sender.equals("陳小美"))windowed++;
        expect(windowed==2,"revisions beyond the time window stay separate");
        // 不同發言者不合併（內文 ≥24 字且為前綴，確保測的是發言者比對）。
        add(c,msg("甲","同樣的長訊息開頭文字超過二十四字門檻以上內容補充",t0+60_000),"who-a");
        add(c,msg("乙","同樣的長訊息開頭文字超過二十四字門檻以上內容補充還補完了後半段",t0+60_200),"who-b");
        rows=AppState.IO.submit(()->VaultStore.get(c).recent()).get();int speakers=0;for(Message m:rows)if(m.body.startsWith("同樣的長訊息"))speakers++;
        expect(speakers==2,"same body from a different sender is not merged");
        // 10 行截斷：超長內文的卡片限制 10 行並顯示小字提示。
        AppState.IO.submit(()->{VaultStore.get(c).clear();VaultStore.get(c).getWritableDatabase().delete("seen",null,null);}).get();
        StringBuilder longBody=new StringBuilder();for(int i=1;i<=40;i++)longBody.append("第").append(i).append("行內容文字。\n");
        Message legacyKind=msg("長文朋友",longBody.toString().trim(),t0);legacyKind.kind="好友／官方帳號（推測）";
        add(c,legacyKind,"long-1");
        MainActivity ma=(MainActivity)startActivitySync(new Intent(c,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        Thread.sleep(900);waitForIdleSync();Thread.sleep(400);
        TextView[] found=new TextView[2];
        runOnMainSync(()->{found[0]=findByMaxLines(ma.getWindow().getDecorView());found[1]=findByNote(ma.getWindow().getDecorView());});
        expect(found[0]!=null && found[0].getMaxLines()==10,"long card body is capped at ten lines");
        expect(found[0]!=null && found[0].getLayout()!=null && found[0].getLayout().getEllipsisCount(found[0].getLayout().getLineCount()-1)>0,"card body shows an ellipsis when truncated");
        expect(found[1]!=null && found[1].getVisibility()==View.VISIBLE,"truncation hint appears under long cards");
        rows=AppState.IO.submit(()->VaultStore.get(c).recent()).get();
        expect(rows.size()==1 && MainActivity.matches(rows.get(0),"第40行"),"search still matches text beyond the visible ten lines");
        // 舊格式 kind（含「（推測）」）在卡片上必須顯示為簡潔標籤。
        TextView[] meta=new TextView[1];
        runOnMainSync(()->meta[0]=findMeta(ma.getWindow().getDecorView()));
        expect(meta[0]!=null && meta[0].getText().toString().contains("好友／官方帳號") && !meta[0].getText().toString().contains("推測"),"legacy category label renders without the guess suffix");
        runOnMainSync(ma::finish);
        AppState.IO.submit(()->{VaultStore.get(c).clear();VaultStore.get(c).getWritableDatabase().delete("seen",null,null);PreviewNotifications.clear(c);}).get();
        result.putString("result","PASS "+checks+" revision and truncation checks");finish(Activity.RESULT_OK,result);
    }catch(Throwable e){result.putString("failure",e.toString());finish(Activity.RESULT_CANCELED,result);}}
    static TextView findByMaxLines(android.view.View v){
        if(v instanceof TextView && ((TextView)v).getMaxLines()==10 && ((TextView)v).getText().length()>100)return (TextView)v;
        if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){TextView t=findByMaxLines(g.getChildAt(i));if(t!=null)return t;}}
        return null;
    }
    static TextView findByNote(android.view.View v){
        if(v instanceof TextView && ((TextView)v).getText().toString().contains("完整內容請另進"))return (TextView)v;
        if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){TextView t=findByNote(g.getChildAt(i));if(t!=null)return t;}}
        return null;
    }
    static TextView findMeta(android.view.View v){
        if(v instanceof TextView && ((TextView)v).getText().toString().contains("好友／官方帳號"))return (TextView)v;
        if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){TextView t=findMeta(g.getChildAt(i));if(t!=null)return t;}}
        return null;
    }
}

package tw.localpreview;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.database.Cursor;
import android.os.*;
import android.service.notification.StatusBarNotification;
import java.util.*;
import java.net.URL;

/** Runs only on a disposable emulator. No real LINE account or notification data. */
public final class SmokeTests extends Instrumentation {
    int checks;
    void expect(boolean ok,String name){if(!ok)throw new AssertionError(name);checks++;Bundle b=new Bundle();b.putString("check",name);sendStatus(0,b);}
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    StatusBarNotification notification(Context c,String pkg,Notification n){return new StatusBarNotification(pkg,pkg,42,"fixture",10001,0,0,n,android.os.Process.myUserHandle(),1700000000000L);}
    @Override public void onStart(){
        Bundle results=new Bundle();
        try{
            Context c=getTargetContext();expect("ranchu".equals(android.os.Build.HARDWARE) || "goldfish".equals(android.os.Build.HARDWARE),"disposable emulator guard");
            AppState.IO.submit(()->{try{dataTests(c);}catch(Exception e){throw new RuntimeException(e);}}).get(120,java.util.concurrent.TimeUnit.SECONDS);
            expect(Updater.newer("v1.0.1","1.0.0"),"new patch update");expect(!Updater.newer("v1.0.0","1.0.0"),"same version rejected");
            expect(!Updater.newer("v0.9.9","1.0.0"),"downgrade rejected");expect(!Updater.newer("v1.0.1-evil","1.0.0"),"untrusted tag rejected");
            expect(Updater.allowed(new URL("https://github.com/kkbox2a/LocalMessagePreview")),"GitHub TLS allowed");
            expect(!Updater.allowed(new URL("http://github.com/")),"cleartext rejected");expect(!Updater.allowed(new URL("https://github.com.evil.test/")),"lookalike host rejected");
            expect(!Updater.allowed(new URL("https://user@github.com/")),"URL credentials rejected");expect(!Updater.allowed(new URL("https://github.com:444/")),"unexpected port rejected");
            expect(!Updater.sameSigners(new Signature[]{new Signature(new byte[]{1})},new Signature[]{new Signature(new byte[]{2})}),"foreign signing identity rejected");
            PackageInfo self=c.getPackageManager().getPackageInfo(c.getPackageName(),PackageManager.GET_SIGNING_CERTIFICATES);
            expect(Updater.sameSigners(self.signingInfo.getApkContentsSigners(),self.signingInfo.getApkContentsSigners()),"own signing identity accepted");
            java.security.KeyStore ks=java.security.KeyStore.getInstance("AndroidKeyStore");ks.load(null);expect(ks.getKey("localpreview.message-key.v1",null).getEncoded()==null,"Keystore key not exportable");
            // Disable automatic network queries in this synthetic-data test.
            AppState.prefs(c).edit().putBoolean("welcomed",true).putBoolean("autoUpdate",false).commit();
            Intent i=new Intent(c,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);Activity a=startActivitySync(i);waitForIdleSync();
            runOnMainSync(()->expect((a.getWindow().getAttributes().flags & android.view.WindowManager.LayoutParams.FLAG_SECURE)!=0,"screen capture protection enabled"));
            Thread.sleep(1200);waitForIdleSync();
            runOnMainSync(()->{MainActivity main=(MainActivity)a;expect(main.messages.size()==1,"home loads encrypted message");swipe(main,.2f);});waitForIdleSync();
            Thread.sleep(300);
            expect(AppState.IO.submit(()->VaultStore.get(c).recent().size()).get()==1,"short swipe preserves record");
            runOnMainSync(()->swipe((MainActivity)a,.75f));waitForIdleSync();
            Thread.sleep(300);
            expect(AppState.IO.submit(()->VaultStore.get(c).recent().size()).get()==0,"swipe past half deletes record");
            runOnMainSync(()->((MainActivity)a).settings());waitForIdleSync();
            runOnMainSync(()->a.finish());
            results.putString("result","PASS "+checks+" checks");finish(Activity.RESULT_OK,results);
        }catch(Throwable e){results.putString("failure",e.toString());finish(Activity.RESULT_CANCELED,results);}
    }
    void swipe(MainActivity main,float fraction){
        android.widget.ListView v=main.list;long now=android.os.SystemClock.uptimeMillis();float x=v.getWidth()*.9f,y=0;
        for(int pos=0;pos<main.feed.getCount();pos++)if(main.feed.getItem(pos) instanceof Message){android.view.View row=v.getChildAt(pos-v.getFirstVisiblePosition());y=row.getTop()+row.getHeight()/2f;break;}
        float end=x-v.getWidth()*fraction;
        int[] actions={android.view.MotionEvent.ACTION_DOWN,android.view.MotionEvent.ACTION_MOVE,android.view.MotionEvent.ACTION_MOVE,android.view.MotionEvent.ACTION_UP};
        float[] xs={x,x-30,end,end};
        for(int k=0;k<actions.length;k++){android.view.MotionEvent e=android.view.MotionEvent.obtain(now,now+k*80,actions[k],xs[k],y,0);v.dispatchTouchEvent(e);e.recycle();}
    }
    void dataTests(Context c)throws Exception{
        VaultStore store=VaultStore.get(c);store.clear();String batch="fixture-"+System.nanoTime();
        Message first=new Message();first.source="LINE";first.title="Fixture room";first.body="CONFIDENTIAL_TEST_"+batch;first.time=1700000000000L;
        List<Long> evicted=new ArrayList<>();long id=store.add(first,batch,evicted);expect(id>0,"encrypted insert");
        expect(first.body.equals(store.find(id).body),"AES-GCM round trip");
        try(Cursor row=store.getReadableDatabase().rawQuery("SELECT token,nonce,payload FROM messages WHERE id=?",new String[]{Long.toString(id)})){
            row.moveToFirst();expect(row.getString(0).length()==64,"dedup identifier hashed");expect(row.getBlob(1).length==12,"GCM random nonce length");expect(!new String(row.getBlob(2),java.nio.charset.StandardCharsets.ISO_8859_1).contains("CONFIDENTIAL_TEST_"),"payload not plaintext");
        }
        expect(store.add(first,batch,new ArrayList<>())==-1,"duplicate blocked");store.remove(Collections.singleton(id));expect(store.find(id)==null,"single delete");expect(store.add(first,batch,new ArrayList<>())==-1,"deleted notification replay blocked");
        for(int n=0;n<305;n++){Message m=new Message();m.source="LINE";m.title="Room";m.body="Message "+n;m.time=n;store.add(m,batch+"/"+n,evicted);}
        expect(store.recent().size()==300,"retention exactly 300");expect(evicted.size()==5,"evicted notification IDs returned");
        store.clear();expect(store.recent().isEmpty(),"clear all");
        Notification n=new Notification.Builder(c,"fixture").setSmallIcon(R.drawable.ic_notification).setContentTitle("Alice").setContentText("hello").build();
        expect(NotificationParser.parse(notification(c,"other.app",n)).isEmpty(),"other app ignored");
        List<NotificationParser.Entry> parsed=NotificationParser.parse(notification(c,"jp.naver.line.android",n));expect(parsed.size()==1 && parsed.get(0).message.body.equals("hello"),"LINE fallback text");
        expect(NotificationParser.parse(notification(c,"com.gworks.oneapp.works",n)).get(0).message.source.equals("LINE WORKS"),"LINE WORKS source");
        n.flags |= Notification.FLAG_GROUP_SUMMARY;expect(NotificationParser.parse(notification(c,"jp.naver.line.android",n)).isEmpty(),"summary ignored");n.flags &= ~Notification.FLAG_GROUP_SUMMARY;
        n.category=Notification.CATEGORY_CALL;expect(NotificationParser.parse(notification(c,"jp.naver.line.android",n)).isEmpty(),"call ignored");
        Person me=new Person.Builder().setName("Me").build();Person alice=new Person.Builder().setName("Alice").build();
        Notification messages=new Notification.Builder(c,"fixture").setSmallIcon(R.drawable.ic_notification).setStyle(new Notification.MessagingStyle(me).setConversationTitle("Team").setGroupConversation(true).addMessage("same",1700000000000L,alice).addMessage("same",1700000000000L,alice)).build();
        List<NotificationParser.Entry> entries=NotificationParser.parse(notification(c,"jp.naver.line.android",messages));
        expect(entries.size()==2,"MessagingStyle batch split");expect(!entries.get(0).token.equals(entries.get(1).token),"identical repeated messages preserved");
        expect(entries.get(0).message.title.equals("Team") && entries.get(0).message.displayBody().equals("Alice：same"),"room and sender preserved");
        Message sample=new Message();sample.source="LINE";sample.title="測試聊天室";sample.sender="測試朋友";sample.body="這是模擬器的測試訊息。\n訊息加密保存在本機。";sample.time=System.currentTimeMillis();store.add(sample,batch+"/display",new ArrayList<>());
    }
}

package tw.localpreview;

import android.app.*;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.util.*;

public final class MessageActivity extends Activity {
    LinearLayout root;Message message;long id;boolean alive,routeChat;
    final Runnable observer=this::load;
    @Override public void onCreate(Bundle b){super.onCreate(b);id=getIntent().getLongExtra("id",-1);routeChat=getIntent().getBooleanExtra("routeChat",false);root=Ui.screen(this);}
    @Override protected void onResume(){super.onResume();Ui.applyScreenProtection(this);alive=true;AppState.observers.add(observer);load();}
    @Override protected void onPause(){alive=false;AppState.observers.remove(observer);super.onPause();}
    void load(){AppState.IO.execute(()->{try{Message m=VaultStore.get(this).find(id);AppState.MAIN.post(()->{if(alive){show(m);if(routeChat&&m!=null){routeChat=false;Ui.openChat(this,m);finish();}}});}catch(Exception e){AppState.MAIN.post(()->{if(alive){root.removeAllViews();Ui.note(root,"無法解密這則訊息，請勿清除 App 資料。");}});}});}
    void show(Message m){
        message=m;root.removeAllViews();root.addView(Ui.heading(this,"訊息全文"));
        root.addView(Ui.button(this,"返回",this::finish));
        if(m==null){Ui.note(root,"這則預覽已被清除，或超過 300 則保存上限。");return;}
        Ui.note(root,m.source+" · "+java.text.DateFormat.getDateTimeInstance().format(new Date(m.time)));
        root.addView(Ui.heading(this,m.title));
        if(!m.image.isEmpty())try{byte[] ib=android.util.Base64.decode(m.image,android.util.Base64.DEFAULT);android.graphics.Bitmap bm=android.graphics.BitmapFactory.decodeByteArray(ib,0,ib.length);
            if(bm!=null){ImageView iv=new ImageView(this);iv.setAdjustViewBounds(true);iv.setScaleType(ImageView.ScaleType.FIT_START);iv.setMaxHeight(Ui.dp(this,420));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=Ui.dp(this,8);root.addView(iv,lp);iv.setImageBitmap(bm);}}catch(Exception ignored){}
        ScrollView scroll=new ScrollView(this);TextView body=Ui.text(this,m.displayBody(),18,Ui.TEXT);body.setTextIsSelectable(true);scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        root.addView(Ui.button(this,"開啟原聊天室",()->Ui.openChat(this,m)));
        root.addView(Ui.button(this,"清除此則",()->Ui.showDialog(this,new AlertDialog.Builder(this).setMessage("清除這則本機預覽？").setNegativeButton("取消",null).setPositiveButton("清除",(d,w)->AppState.IO.execute(()->{try{VaultStore.get(this).remove(Collections.singleton(id));PreviewNotifications.remove(this,id);PreviewNotifications.links.remove(id);AppState.changed();}catch(Exception e){AppState.failure(this);}})))));
    }
}

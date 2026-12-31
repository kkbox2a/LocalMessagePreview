package tw.localpreview;

import android.content.*;
import java.text.SimpleDateFormat;
import java.util.*;

/** 本機環形診斷紀錄：只存事件文字，供使用者在設定頁檢視接收與更新狀況。 */
final class Diagnostics {
    static final int LINES=120;
    private static final SimpleDateFormat stamp=new SimpleDateFormat("MM/dd HH:mm:ss",Locale.TAIWAN);
    static synchronized void log(Context c,String event){
        try{
            String all=stamp.format(new Date())+" "+event+"\n"+AppState.prefs(c).getString("diagnostics","");
            int pos=0,seen=0;
            while(seen<LINES){int next=all.indexOf('\n',pos);if(next<0)break;seen++;pos=next+1;}
            AppState.prefs(c).edit().putString("diagnostics",all.substring(0,pos)).apply();
        }catch(Exception ignored){}
    }
    static synchronized String read(Context c){return AppState.prefs(c).getString("diagnostics","");}
    static synchronized void clear(Context c){AppState.prefs(c).edit().remove("diagnostics").apply();}
}

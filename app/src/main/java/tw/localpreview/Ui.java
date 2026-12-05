package tw.localpreview;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;

final class Ui {
    static final int BG=0xff101920, PANEL=0xff1a2832, TEXT=0xffedf5f2, MUTED=0xffb2c6cc, MINT=0xff84e0bc, BLUE=0xff8cc8ff;
    static int dp(Context c,float x) { return Math.round(x*c.getResources().getDisplayMetrics().density); }
    static GradientDrawable surface(Context c,int color,int radius) { GradientDrawable d=new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(c,radius)); return d; }
    static TextView text(Context c,String s,int size,int color) { TextView t=new TextView(c); t.setText(s); t.setTextSize(size); t.setTextColor(color); return t; }
    static LinearLayout column(Context c) { LinearLayout l=new LinearLayout(c); l.setOrientation(LinearLayout.VERTICAL); return l; }
    static LinearLayout screen(Activity a) {
        a.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        LinearLayout root=column(a); root.setBackgroundColor(BG);
        root.setOnApplyWindowInsetsListener((v,insets)->{v.setPadding(dp(a,18)+insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),dp(a,18)+insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());return insets;});
        a.setContentView(root); return root;
    }
    static TextView heading(Context c,String title) { TextView t=text(c,title,27,TEXT); t.setTypeface(null,Typeface.BOLD); t.setPadding(0,dp(c,20),0,dp(c,8)); return t; }
    static Button button(Context c,String label,Runnable action) { Button b=new Button(c); b.setText(label); b.setAllCaps(false); b.setTextColor(MINT); b.setOnClickListener(v->action.run()); return b; }
    static void note(LinearLayout parent,String s) { TextView t=text(parent.getContext(),s,14,MUTED);t.setPadding(0,dp(parent.getContext(),8),0,dp(parent.getContext(),8)); parent.addView(t); }
    static void launch(Activity a,Intent i) { try { a.startActivity(i); } catch(ActivityNotFoundException | SecurityException e) { Toast.makeText(a,"請到手機系統設定開啟此項目",Toast.LENGTH_LONG).show(); } }
    static void openChat(Activity a,Message m) {
        PendingIntent target=PreviewNotifications.links.get(m.id);
        if(target==null) for(android.service.notification.StatusBarNotification n:PreviewNotifications.manager(a).getActiveNotifications()) {
            if(PreviewNotifications.tag(m.id).equals(n.getTag())) for(Notification.Action action:n.getNotification().actions==null?new Notification.Action[0]:n.getNotification().actions) {
                if(action.actionIntent!=null && AppState.packageFor(m.source).equals(action.actionIntent.getCreatorPackage())) { target=action.actionIntent;break; }
            }
        }
        if(target!=null && AppState.packageFor(m.source).equals(target.getCreatorPackage())) try {
            ActivityOptions options=ActivityOptions.makeBasic();
            if(android.os.Build.VERSION.SDK_INT>=34) options.setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED);
            target.send(a,0,null,null,null,null,options.toBundle()); return;
        } catch(PendingIntent.CanceledException | SecurityException ignored) {}
        new AlertDialog.Builder(a).setTitle("聊天室連結已失效").setMessage("舊通知的開啟動作可能已失效。仍可閱讀本機預覽，或開啟 "+m.source+"。").setNegativeButton("留在預覽",null)
            .setPositiveButton("開啟 "+m.source,(d,w)->{ Intent i=a.getPackageManager().getLaunchIntentForPackage(AppState.packageFor(m.source)); if(i!=null)launch(a,i); else Toast.makeText(a,"找不到來源 App",Toast.LENGTH_SHORT).show(); }).show();
    }
}

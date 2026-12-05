package tw.localpreview;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;

final class Ui {
    static final String SCREEN_PROTECTION="screenProtection";
    private static final java.util.Set<Activity> screens=java.util.Collections.newSetFromMap(new java.util.WeakHashMap<Activity,Boolean>());
    private static final java.util.Set<Dialog> dialogs=java.util.Collections.newSetFromMap(new java.util.WeakHashMap<Dialog,Boolean>());
    static void applyScreenProtection(Activity a){applyScreenProtection(a.getWindow(),a);}
    private static void applyScreenProtection(Window window,Context c){
        if(window==null)return;
        if(AppState.prefs(c).getBoolean(SCREEN_PROTECTION,true))window.addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
    }
    static void refreshScreenProtection(){
        for(Activity a:new java.util.ArrayList<>(screens))if(!a.isDestroyed())applyScreenProtection(a);
        for(Dialog d:new java.util.ArrayList<>(dialogs))if(d.isShowing())applyScreenProtection(d.getWindow(),d.getContext());
    }
    static AlertDialog showDialog(Activity a,AlertDialog.Builder builder){
        AlertDialog dialog=builder.create();applyScreenProtection(dialog.getWindow(),a);dialogs.add(dialog);
        dialog.setOnDismissListener(d->dialogs.remove(dialog));dialog.show();return dialog;
    }
    static final int BG=0xff000000, PANEL=0xff15171b, TEXT=0xfff4f4f4, MUTED=0xffc8cbd0, MINT=0xffb4f44c, BLUE=0xff80b7ff;
    static final int LINE=0xffa4ff30, WORKS=0xff379eff;
    static int dp(Context c,float x) { return Math.round(x*c.getResources().getDisplayMetrics().density); }
    static GradientDrawable surface(Context c,int color,int radius) { GradientDrawable d=new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(c,radius)); return d; }
    static GradientDrawable outline(Context c,int fill,int border,int radius){GradientDrawable d=surface(c,fill,radius);d.setStroke(dp(c,1),border);return d;}
    static TextView text(Context c,String s,int size,int color) { TextView t=new TextView(c); t.setText(s); t.setTextSize(size); t.setTextColor(color); return t; }
    static LinearLayout column(Context c) { LinearLayout l=new LinearLayout(c); l.setOrientation(LinearLayout.VERTICAL); return l; }
    static LinearLayout screen(Activity a) {
        screens.add(a);applyScreenProtection(a);
        LinearLayout root=column(a); root.setBackgroundColor(BG);
        root.setOnApplyWindowInsetsListener((v,insets)->{v.setPadding(dp(a,18)+insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),dp(a,18)+insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());return insets;});
        a.setContentView(root); return root;
    }
    static TextView heading(Context c,String title) { TextView t=text(c,title,30,TEXT); t.setTypeface(null,Typeface.BOLD); t.setPadding(0,dp(c,16),0,dp(c,8)); return t; }
    static Button button(Context c,String label,Runnable action) {
        Button b=new Button(c,null,android.R.attr.borderlessButtonStyle);b.setText(label);b.setAllCaps(false);b.setTextColor(TEXT);b.setTextSize(15);
        b.setMinWidth(dp(c,48));b.setMinimumWidth(dp(c,48));b.setMinHeight(dp(c,48));b.setPadding(dp(c,6),0,dp(c,6),0);b.setOnClickListener(v->action.run());return b;
    }
    static Button action(LinearLayout parent,String label,boolean primary,Runnable task){
        Context c=parent.getContext();Button b=button(c,label,task);b.setTextSize(15);b.setTypeface(null,Typeface.BOLD);b.setTextColor(primary?Color.BLACK:TEXT);
        b.setPadding(dp(c,14),dp(c,6),dp(c,14),dp(c,6));b.setBackgroundTintList(null);
        b.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x40888888),outline(c,primary?MINT:0xff282d35,primary?MINT:0xff6b727a,12),null));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(c,8);parent.addView(b,p);return b;
    }
    static LinearLayout card(LinearLayout parent,String title){
        Context c=parent.getContext();LinearLayout box=column(c);box.setPadding(dp(c,16),dp(c,14),dp(c,16),dp(c,14));box.setBackground(outline(c,PANEL,0xff303438,18));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(c,12);parent.addView(box,p);
        TextView t=text(c,title,18,TEXT);t.setTypeface(null,Typeface.BOLD);box.addView(t);return box;
    }
    static void note(LinearLayout parent,String s) { TextView t=text(parent.getContext(),s,15,MUTED);t.setPadding(0,dp(parent.getContext(),6),0,dp(parent.getContext(),6)); parent.addView(t); }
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
        showDialog(a,new AlertDialog.Builder(a).setTitle("聊天室連結已失效").setMessage("舊通知的開啟動作可能已失效。仍可閱讀本機預覽，或開啟 "+m.source+"。").setNegativeButton("留在預覽",null)
            .setPositiveButton("開啟 "+m.source,(d,w)->{ Intent i=a.getPackageManager().getLaunchIntentForPackage(AppState.packageFor(m.source)); if(i!=null)launch(a,i); else Toast.makeText(a,"找不到來源 App",Toast.LENGTH_SHORT).show(); }));
    }
}

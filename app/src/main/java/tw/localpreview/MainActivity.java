package tw.localpreview;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.view.*;
import android.widget.*;
import android.util.Base64;
import java.util.*;
import java.text.SimpleDateFormat;

public final class MainActivity extends Activity {
    LinearLayout root, toolbar, banner; TextView status,count; Button select;
    ListView list; Feed feed; final List<Message> messages=new ArrayList<>();
    final Set<Long> selected=new HashSet<>(); boolean selecting,visible; int generation;
    final Runnable observer=this::reload;
    final SimpleDateFormat date=new SimpleDateFormat("MM/dd HH:mm",Locale.TAIWAN);
    @Override public void onCreate(Bundle state) {
        super.onCreate(state); PreviewNotifications.setup(this);
        root=Ui.screen(this); root.addView(Ui.heading(this,"本機訊息預覽"));
        Ui.note(root,"LINE / LINE WORKS  ·  訊息留在你的手機");
        toolbar=new LinearLayout(this);
        select=Ui.button(this,"選取",()->{selecting=!selecting;selected.clear();renderSelection();}); toolbar.addView(select);
        toolbar.addView(Ui.button(this,"清除",this::confirmDelete));
        toolbar.addView(Ui.button(this,"設定",this::settings)); root.addView(toolbar);
        status=Ui.text(this,"正在檢查狀態…",13,Ui.MUTED); root.addView(status);
        banner=Ui.column(this);root.addView(banner);
        count=Ui.text(this,"",13,Ui.MUTED);count.setPadding(0,Ui.dp(this,10),0,Ui.dp(this,8));root.addView(count);
        list=new SwipeList(); list.setDividerHeight(Ui.dp(this,8));list.setDivider(new android.graphics.drawable.ColorDrawable(Ui.BG));
        list.setCacheColorHint(Ui.BG);feed=new Feed();list.setAdapter(feed);root.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        list.setOnItemClickListener((p,v,pos,id)->{Message m=messages.get(pos);if(selecting)toggle(m.id);else Ui.openChat(this,m);});
        list.setOnItemLongClickListener((p,v,pos,id)->{if(!selecting)startActivity(PreviewNotifications.detail(this,messages.get(pos).id));return true;});
        Ui.note(root,"點一下進聊天室 · 長按讀全文 · 左滑過半清除");
        if(state!=null){selecting=state.getBoolean("selecting");long[] ids=state.getLongArray("selected");if(ids!=null)for(long id:ids)selected.add(id);}
        renderSelection();
        if(!AppState.prefs(this).getBoolean("welcomed",false)) {
            new AlertDialog.Builder(this).setTitle("先設定，再接收通知").setMessage("1. 在設定授予「通知存取權」。\n2. 允許本 App 顯示通知。\n3. 在 LINE / LINE WORKS 開啟訊息內容預覽。\n\n只接收授權之後的新通知；最多保留 300 則，加密存於本機。\n\n通知存取權由 Android 授予，範圍涵蓋通知事件；本 App 立即篩選，只保存 LINE 與 LINE WORKS。網路僅用於你自己的 GitHub OTA 更新。")
                .setPositiveButton("開始設定",(d,w)->settings()).setNegativeButton("稍後",null).show();
            AppState.prefs(this).edit().putBoolean("welcomed",true).apply();
        }
        Updater.schedule(this);
    }
    @Override protected void onSaveInstanceState(Bundle b) {super.onSaveInstanceState(b);b.putBoolean("selecting",selecting);long[] ids=new long[selected.size()];int i=0;for(long id:selected)ids[i++]=id;b.putLongArray("selected",ids);}
    @Override protected void onResume() {super.onResume();visible=true;AppState.observers.add(observer);reload();Updater.check(this,false);}
    @Override protected void onPause() {visible=false;AppState.observers.remove(observer);super.onPause();}
    void reload() {
        if(!visible)return; final int ticket=++generation;
        if(((SwipeList)list).swiping){((SwipeList)list).pending=true;return;}
        boolean access=PreviewNotifications.manager(this).isNotificationListenerAccessGranted(new ComponentName(this,CaptureService.class));
        boolean paused=AppState.prefs(this).getBoolean("paused",false);
        status.setText(paused?"已暫停接收新訊息":!access?"尚未授予通知存取權 · 請開啟設定":!PreviewNotifications.ready(this)?"已授予存取權 · 預覽通知尚未開啟":"通知存取已授權 · 本機加密保存");
        if(AppState.prefs(this).getBoolean("captureError",false))status.append("\n處理訊息時發生錯誤，請先暫停接收並保留現有資料。");
        showUpdate();
        AppState.IO.execute(()->{
            try { List<Message> rows=VaultStore.get(this).recent();AppState.MAIN.post(()->{if(!visible || ticket!=generation)return;if(((SwipeList)list).swiping){((SwipeList)list).pending=true;return;}messages.clear();messages.addAll(rows);Set<Long> live=new HashSet<>();for(Message m:rows)live.add(m.id);selected.retainAll(live);renderSelection();}); }
            catch(Exception e){AppState.MAIN.post(()->{if(visible && ticket==generation)status.setText("無法解密本機資料。請勿清除 App 資料；可先暫停接收。");});}
        });
    }
    void showUpdate() {
        banner.removeAllViews();String tag=AppState.prefs(this).getString("updateTag","");
        if(tag.isEmpty() || Updater.snoozed(this))return;
        LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);row.setBackground(Ui.surface(this,Ui.PANEL,12));banner.addView(row);
        TextView label=Ui.text(this,"新版 "+tag,15,Ui.MINT);row.addView(label,new LinearLayout.LayoutParams(0,-2,1));
        row.addView(Ui.button(this,"更新",()->Updater.install(this,tag)));
        row.addView(Ui.button(this,"稍候",()->{Updater.snooze(this);showUpdate();}));
    }
    void toggle(long id){if(!selected.remove(id))selected.add(id);renderSelection();}
    void renderSelection(){select.setText(selecting?"取消":"選取");count.setText(selecting?"已選取 "+selected.size()+" 則":"最近 "+messages.size()+" / 300 則"+(messages.isEmpty()?" · 等待新的來源通知":""));feed.notifyDataSetChanged();}
    void confirmDelete() {
        if(selecting && selected.isEmpty()){Toast.makeText(this,"請先選取紀錄",Toast.LENGTH_SHORT).show();return;}
        Set<Long> ids=new HashSet<>(selected);boolean all=!selecting;
        new AlertDialog.Builder(this).setTitle(all?"清除全部預覽？":"清除所選 "+ids.size()+" 則？")
            .setMessage("刪除本機預覽與對應預覽通知；LINE / LINE WORKS 的聊天紀錄不受影響。")
            .setNegativeButton("取消",null).setPositiveButton("清除",(d,w)->remove(ids,all)).show();
    }
    void remove(Set<Long> ids,boolean all) {
        AppState.IO.execute(()->{try {if(all){VaultStore.get(this).clear();PreviewNotifications.clear(this);}else{VaultStore.get(this).remove(ids);for(long id:ids){PreviewNotifications.remove(this,id);PreviewNotifications.links.remove(id);}}AppState.changed();}catch(Exception e){AppState.failure(this);}});
        selecting=false;selected.clear();renderSelection();
    }
    void settingToggle(LinearLayout box,String title,String key,boolean fallback) {
        Switch s=new Switch(this);s.setText(title);s.setTextColor(Ui.TEXT);s.setMinHeight(Ui.dp(this,52));s.setChecked(AppState.prefs(this).getBoolean(key,fallback));box.addView(s);
        s.setOnCheckedChangeListener((v,on)->{AppState.prefs(this).edit().putBoolean(key,on).apply();if(key.equals("autoUpdate"))Updater.schedule(this);reload();});
    }
    void settings() {
        ScrollView scroll=new ScrollView(this);LinearLayout box=Ui.column(this);box.setPadding(Ui.dp(this,20),0,Ui.dp(this,20),0);scroll.addView(box);
        Ui.note(box,"授權後只處理 LINE / LINE WORKS。Android 13 以上側載 App 可能需先在 App 資訊右上角允許「受限制的設定」。");
        box.addView(Ui.button(this,"① 開啟通知存取設定",()->{NotificationListenerService.requestRebind(new ComponentName(this,CaptureService.class));Ui.launch(this,new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));}));
        box.addView(Ui.button(this,"② 允許顯示預覽通知",()->{
            if(Build.VERSION.SDK_INT>=33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=android.content.pm.PackageManager.PERMISSION_GRANTED) requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},30);
            else Ui.launch(this,new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()).putExtra(Settings.EXTRA_CHANNEL_ID,PreviewNotifications.CHANNEL));
        }));
        settingToggle(box,"暫停接收新訊息","paused",false);
        settingToggle(box,"接收 LINE","capture.LINE",true);settingToggle(box,"接收 LINE WORKS","capture.LINE WORKS",true);
        Ui.note(box,"隱藏原通知可能讓 LINE 桌面角標消失。預設關閉；只有預覽發送成功才收起原通知。");
        settingToggle(box,"隱藏 LINE 原通知","hide.LINE",false);settingToggle(box,"隱藏 LINE WORKS 原通知","hide.LINE WORKS",false);
        box.addView(Ui.button(this,"重新顯示保留的預覽通知",()->AppState.IO.execute(()->{try{for(Message m:VaultStore.get(this).recent())PreviewNotifications.post(this,m);}catch(Exception e){AppState.failure(this);}})));
        Ui.note(box,"如果背景接收中斷，可到 App 資訊調整電池限制。長按首頁紀錄可讀取通知提供的全文；照片、貼圖及語音不會額外下載。");
        box.addView(Ui.button(this,"App 資訊與電池設定",()->Ui.launch(this,new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,android.net.Uri.parse("package:"+getPackageName())))));
        settingToggle(box,"自動檢查 GitHub 更新","autoUpdate",true);
        box.addView(Ui.button(this,"檢查更新",()->Updater.check(this,true)));
        box.addView(Ui.button(this,"隱私與版本",()->new AlertDialog.Builder(this).setTitle("本機訊息預覽 1.0.0").setMessage("獨立實作，與 LINE、LINE WORKS 及 LinePreview 作者無隸屬關係。\n\n訊息、名稱與頭像以 AES-GCM 加密存於 App 私有資料區；金鑰由 Android Keystore 管理。最多 300 則；另保留最多 4096 筆去重雜湊，避免刪除後立即重現。\n\n本 App 不上傳通知內容、不使用廣告與分析 SDK、不讀取聯絡人。網路只用於 kkbox2a/LocalMessagePreview 的 GitHub 版本查詢與 APK 下載；GitHub 可取得 IP 與請求技術資訊。\n\n已停用備份與畫面截圖。通知內容仍會交給 Android 通知系統；鎖定畫面是否顯示亦受使用者及系統設定影響。卸載或清除資料將失去本機預覽及解密金鑰。\n\n程式更新仍需你確認安裝，不能靜默更新。").setPositiveButton("了解",null).show()));
        new AlertDialog.Builder(this).setTitle("設定").setView(scroll).setPositiveButton("完成",(d,w)->reload()).show();
    }
    @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);reload();}
    final class Holder {
        LinearLayout root,top;TextView title,body,meta;ImageView avatar;CheckBox check;
        Holder(){root=Ui.column(MainActivity.this);root.setPadding(Ui.dp(MainActivity.this,14),Ui.dp(MainActivity.this,12),Ui.dp(MainActivity.this,14),Ui.dp(MainActivity.this,12));root.setBackground(Ui.surface(MainActivity.this,Ui.PANEL,14));
            top=new LinearLayout(MainActivity.this);top.setGravity(Gravity.CENTER_VERTICAL);root.addView(top);
            check=new CheckBox(MainActivity.this);check.setClickable(false);check.setFocusable(false);top.addView(check);
            avatar=new ImageView(MainActivity.this);top.addView(avatar,new LinearLayout.LayoutParams(Ui.dp(MainActivity.this,36),Ui.dp(MainActivity.this,36)));
            meta=Ui.text(MainActivity.this,"",12,Ui.MINT);meta.setPadding(Ui.dp(MainActivity.this,8),0,0,0);top.addView(meta,new LinearLayout.LayoutParams(0,-2,1));
            title=Ui.text(MainActivity.this,"",18,Ui.TEXT);title.setTypeface(null,Typeface.BOLD);title.setPadding(0,Ui.dp(MainActivity.this,8),0,Ui.dp(MainActivity.this,4));root.addView(title);
            body=Ui.text(MainActivity.this,"",16,Ui.MUTED);body.setMaxLines(5);body.setEllipsize(android.text.TextUtils.TruncateAt.END);root.addView(body);root.setTag(this);
        }
    }
    final class Feed extends BaseAdapter {
        public int getCount(){return messages.size();} public Object getItem(int p){return messages.get(p);} public long getItemId(int p){return messages.get(p).id;}
        public boolean hasStableIds(){return true;}
        public View getView(int pos,View convert,ViewGroup parent){
            Holder h=convert==null?new Holder():(Holder)convert.getTag();Message m=messages.get(pos);
            h.root.setTranslationX(0);h.root.setAlpha(1);h.title.setText(m.title.isEmpty()?m.source:m.title);h.body.setText(m.displayBody());
            h.meta.setText(m.source+(m.kind.isEmpty()?"":" · "+m.kind)+"  ·  "+date.format(new Date(m.time)));h.meta.setTextColor("LINE".equals(m.source)?Ui.MINT:Ui.BLUE);
            h.check.setVisibility(selecting?View.VISIBLE:View.GONE);h.check.setChecked(selected.contains(m.id));
            h.avatar.setImageDrawable(null);h.avatar.setVisibility(View.GONE);
            if(!m.avatar.isEmpty())try{byte[] bytes=Base64.decode(m.avatar,Base64.DEFAULT);Bitmap b=BitmapFactory.decodeByteArray(bytes,0,bytes.length);if(b!=null){h.avatar.setImageBitmap(b);h.avatar.setVisibility(View.VISIBLE);}}catch(Exception ignored){}
            return h.root;
        }
    }
    final class SwipeList extends ListView {
        float x,y;boolean swiping,pending,eligible;View row;long id;
        final int slop=ViewConfiguration.get(MainActivity.this).getScaledTouchSlop();
        SwipeList(){super(MainActivity.this);}
        @Override public boolean dispatchTouchEvent(MotionEvent e){
            int action=e.getActionMasked();float dx=x-e.getX(),dy=Math.abs(e.getY()-y);
            if(action==MotionEvent.ACTION_DOWN){
                x=e.getX();y=e.getY();swiping=false;eligible=false;
                int pos=pointToPosition((int)x,(int)y);row=getChildAt(pos-getFirstVisiblePosition());
                if(!selecting && pos>=0 && pos<messages.size() && row!=null){id=messages.get(pos).id;eligible=true;}
            }else if(action==MotionEvent.ACTION_POINTER_DOWN){eligible=false;}
            if(action==MotionEvent.ACTION_MOVE && eligible && !swiping){
                if(dy>slop && dy>=dx || dx < -slop)eligible=false;
                else if(dx>slop && dx>dy*1.5f){MotionEvent cancel=MotionEvent.obtain(e);cancel.setAction(MotionEvent.ACTION_CANCEL);super.dispatchTouchEvent(cancel);cancel.recycle();swiping=true;}
            }
            if(swiping){
                float distance=Math.max(0,Math.min(dx,row.getWidth()));row.setTranslationX(-distance);row.setAlpha(Math.max(.25f,1-distance/Math.max(1,row.getWidth())));
                if(action==MotionEvent.ACTION_UP || action==MotionEvent.ACTION_CANCEL){
                    boolean dismiss=eligible && action==MotionEvent.ACTION_UP && distance>row.getWidth()/2f && dx>dy*1.5f;
                    row.setTranslationX(0);row.setAlpha(1);swiping=false;eligible=false;
                    if(dismiss)remove(Collections.singleton(id),false);else if(pending)reload();pending=false;
                }return true;
            }
            return super.dispatchTouchEvent(e);
        }
    }
}

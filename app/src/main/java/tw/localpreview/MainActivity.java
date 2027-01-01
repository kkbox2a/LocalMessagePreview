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
    LinearLayout root,toolbar,banner; TextView status,count,heading,accessState,notificationState,soundState,vibrationState; Button select,search; EditText queryField;
    ListView list; Feed feed; final List<Message> messages=new ArrayList<>();final List<Message> all=new ArrayList<>();final List<Object> entries=new ArrayList<>();
    final Set<Long> selected=new HashSet<>();boolean selecting,visible,searching;String query="";int generation;
    ScrollView page;String pageName="";int guideStep=-1;boolean guideReplay;
    final Runnable observer=this::reload;
    final SimpleDateFormat day=new SimpleDateFormat("yyyy/MM/dd",Locale.TAIWAN),clock=new SimpleDateFormat("HH:mm",Locale.TAIWAN);

    @Override public void onCreate(Bundle state){
        super.onCreate(state);Updater.reconcileInstalledVersion(this);PreviewNotifications.setup(this);
        // Distrust a "connected" flag left by a previous process — but only while THIS process has never
        // received onListenerConnected; erasing a live binding (service rebound before the UI opened, e.g.
        // right after an OTA update) would strand the home page on a false "not connected" warning.
        if(!AppState.bound) AppState.prefs(this).edit().putBoolean("connected",false).apply();
        // The periodic update job was previously scheduled only from onListenerConnected, so a device whose
        // listener stays unbound (HyperOS stale) never checked for updates in the background. Scheduling is
        // idempotent and honours autoUpdate, so opening the app restores it regardless of the listener state.
        Updater.schedule(this);
        root=Ui.screen(this);
        toolbar=new LinearLayout(this);toolbar.setGravity(Gravity.CENTER_VERTICAL);toolbar.setPadding(0,dp(14),0,dp(8));root.addView(toolbar);
        heading=Ui.text(this,"訊息預覽",30,Ui.TEXT);heading.setTypeface(null,Typeface.BOLD);toolbar.addView(heading,new LinearLayout.LayoutParams(0,-2,1));
        select=Ui.button(this,"選取",()->{selecting=!selecting;selected.clear();renderSelection();});
        search=Ui.button(this,"搜尋",this::toggleSearch);toolbar.addView(search);toolbar.addView(select);
        toolbar.addView(Ui.button(this,"清除",this::confirmDelete));
        View gear=new View(this){
            final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override protected void onDraw(Canvas canvas){
                super.onDraw(canvas);canvas.save();canvas.translate(getWidth()/2f,getHeight()/2f);canvas.scale(dp(1),dp(1));
                paint.setColor(Ui.TEXT);paint.setStrokeWidth(2.2f);paint.setStyle(Paint.Style.STROKE);canvas.drawCircle(0,0,8.7f,paint);canvas.drawCircle(0,0,3.8f,paint);
                for(int i=0;i<8;i++){canvas.drawLine(0,-8,0,-12,paint);canvas.rotate(45);}canvas.restore();
            }
        };gear.setContentDescription("通知設定");gear.setFocusable(true);gear.setOnClickListener(v->settings());toolbar.addView(gear,new LinearLayout.LayoutParams(dp(40),dp(48)));
        status=Ui.text(this,"",13,Ui.MUTED);status.setPadding(0,dp(4),0,dp(8));status.setOnClickListener(v->{if(hasAccess() && !AppState.prefs(this).getBoolean("connected",false)){try{NotificationListenerService.requestRebind(new ComponentName(this,CaptureService.class));}catch(Exception ignored){}}settings();});root.addView(status);
        queryField=new EditText(this);queryField.setSingleLine(true);queryField.setHint("搜尋名稱或訊息內容");queryField.setHintTextColor(0xff8a8c90);queryField.setTextColor(Ui.TEXT);
        queryField.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);queryField.setVisibility(View.GONE);queryField.setContentDescription("搜尋通知紀錄");
        queryField.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}public void onTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(android.text.Editable s){query=s.toString().trim();applyFilter();}
        });root.addView(queryField,new LinearLayout.LayoutParams(-1,-2));
        banner=Ui.column(this);root.addView(banner);
        count=Ui.text(this,"",13,Ui.MUTED);root.addView(count);
        list=new SwipeList();list.setDivider(null);list.setCacheColorHint(Color.BLACK);list.setSelector(new android.graphics.drawable.ColorDrawable(0x20303030));
        feed=new Feed();list.setAdapter(feed);root.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        list.setOnItemClickListener((p,v,pos,id)->{Object item=feed.getItem(pos);if(!(item instanceof Message))return;Message m=(Message)item;if(selecting)toggle(m.id);else if(openDirect(this))Ui.openChat(this,m);else startActivity(PreviewNotifications.detail(this,m.id));});
        list.setOnItemLongClickListener((p,v,pos,id)->{Object item=feed.getItem(pos);if(!(item instanceof Message) || selecting)return false;((SwipeList)list).eligible=false;if(openDirect(this))startActivity(PreviewNotifications.detail(this,((Message)item).id));else Ui.openChat(this,(Message)item);return true;});
        if(state!=null){selecting=state.getBoolean("selecting");searching=state.getBoolean("searching");query=state.getString("query","");long[] ids=state.getLongArray("selected");if(ids!=null)for(long id:ids)selected.add(id);}
        if(searching){queryField.setText(query);showSearchInput(false);}
        renderSelection();Updater.schedule(this);
        if(state!=null && state.getString("page","").equals("settings"))settings();
        else if(state!=null && state.getString("page","").equals("guide")){guideReplay=state.getBoolean("replay");showGuide(state.getInt("step",0));}
        else if(!AppState.prefs(this).getBoolean("welcomed",false))showGuide(Math.max(0,Math.min(2,AppState.prefs(this).getInt("guideStep",0))));
    }
    int dp(float x){return Ui.dp(this,x);}
    @Override protected void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);b.putBoolean("selecting",selecting);b.putBoolean("searching",searching);b.putString("query",query);long[] ids=new long[selected.size()];int i=0;for(long id:selected)ids[i++]=id;b.putLongArray("selected",ids);b.putString("page",pageName);b.putInt("step",guideStep);b.putBoolean("replay",guideReplay);}
    @Override protected void onResume(){super.onResume();Ui.applyScreenProtection(this);visible=true;AppState.observers.add(observer);updatePermissions();reload();Updater.check(this,false);recoverStaleListener();}
    private boolean stalePrompted;
    // HyperOS may keep the granted role but never rebind after an OTA, and its requestRebind is often ignored.
    // Ask once per resume, then offer the manual off/on path that actually recovers on those devices.
    private void recoverStaleListener(){
        if(AppState.bound){stalePrompted=false;return;}
        if(!hasAccess()||stalePrompted)return;
        try{NotificationListenerService.requestRebind(new ComponentName(this,CaptureService.class));}catch(Exception ignored){}
        AppState.MAIN.postDelayed(()->{if(!AppState.bound&&visible&&!isFinishing()&&!stalePrompted){stalePrompted=true;
            Ui.showDialog(this,new AlertDialog.Builder(this).setTitle("通知服務尚未恢復").setMessage("系統在更新後沒有自動恢復通知存取，重連請求也未生效。請到「通知存取權」把「本機訊息預覽」關掉，等幾秒再重新開啟，即可立即恢復接收。")
                .setPositiveButton("開啟通知存取設定",(d,w)->{try{NotificationListenerService.requestRebind(new ComponentName(this,CaptureService.class));}catch(Exception ignored){}Ui.launch(this,new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));})
                .setNegativeButton("稍後",null));}},8000);
    }
    @Override protected void onPause(){visible=false;AppState.observers.remove(observer);super.onPause();}
    @Override public void onBackPressed(){if(page!=null){if(pageName.equals("guide"))finishGuide();else home();}else if(searching){toggleSearch();}else if(selecting){selecting=false;selected.clear();renderSelection();}else super.onBackPressed();}
    void reload(){
        if(!visible)return;final int ticket=++generation;SwipeList swipe=(SwipeList)list;
        if(swipe.swiping || swipe.settling){swipe.pending=true;return;}
        updatePermissions();boolean access=hasAccess(),paused=AppState.prefs(this).getBoolean("paused",false),error=AppState.prefs(this).getBoolean("captureError",false),bound=AppState.prefs(this).getBoolean("connected",false);
        status.setText(error?"處理訊息時發生錯誤，請在設定暫停接收並保留現有資料。":paused?"已暫停接收新訊息":!access?"尚未開啟通知存取權，點此設定":!bound?"通知服務未連線，點此重連":!PreviewNotifications.ready(this)?"預覽通知尚未開啟，點此設定":"");
        status.setVisibility(page==null && status.length()>0?View.VISIBLE:View.GONE);showUpdate();
        AppState.IO.execute(()->{try{List<Message> rows=VaultStore.get(this).recent();AppState.MAIN.post(()->{
            if(!visible || ticket!=generation)return;if(swipe.swiping || swipe.settling){swipe.pending=true;return;}
            all.clear();all.addAll(rows);applyFilter();
        });}catch(Exception e){AppState.MAIN.post(()->{if(visible && ticket==generation){status.setText("無法解密本機資料，請勿清除 App 資料。");status.setVisibility(page==null?View.VISIBLE:View.GONE);}});}});
    }
    boolean hasAccess(){return PreviewNotifications.manager(this).isNotificationListenerAccessGranted(new ComponentName(this,CaptureService.class));}
    void showUpdate(){
        banner.removeAllViews();String tag=Updater.availableTag(this);
        banner.setVisibility(page==null?View.VISIBLE:View.GONE);if(tag.isEmpty() || Updater.snoozed(this))return;
        LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(10),dp(4),dp(4),dp(4));row.setBackground(Ui.outline(this,0xff20251b,Ui.MINT,12));banner.addView(row);
        row.addView(Ui.text(this,"有新版本 "+tag,15,Ui.MINT),new LinearLayout.LayoutParams(0,-2,1));row.addView(Ui.button(this,"更新",()->Updater.showNotes(this,tag)));row.addView(Ui.button(this,"稍候",()->{Updater.snooze(this);showUpdate();}));
    }
    void toggle(long id){if(!selected.remove(id))selected.add(id);renderSelection();}
    /** 點一下是否直接開原聊天室；關閉後改為先看本機全文，長按執行另一動作。 */
    static boolean openDirect(Context c){return AppState.prefs(c).getBoolean("openChatDirect",true);}
    void toggleSearch(){
        searching=!searching;
        if(searching)showSearchInput(true);
        else{query="";queryField.setText("");queryField.setVisibility(View.GONE);search.setText("搜尋");hideKeyboard();applyFilter();}
    }
    void showSearchInput(boolean focus){
        search.setText("收合");queryField.setVisibility(View.VISIBLE);
        if(focus){queryField.requestFocus();android.view.inputmethod.InputMethodManager imm=(android.view.inputmethod.InputMethodManager)getSystemService(Context.INPUT_METHOD_SERVICE);imm.showSoftInput(queryField,android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);}
    }
    void hideKeyboard(){android.view.inputmethod.InputMethodManager imm=(android.view.inputmethod.InputMethodManager)getSystemService(Context.INPUT_METHOD_SERVICE);imm.hideSoftInputFromWindow(queryField.getWindowToken(),0);}
    void applyFilter(){
        messages.clear();
        for(Message m:all)if(matches(m,query))messages.add(m);
        Set<Long> live=new HashSet<>();for(Message m:messages)live.add(m.id);selected.retainAll(live);renderSelection();
    }
    /** 比對群組／聊天室名稱、發言者與內文；大小寫不敏感。 */
    static boolean matches(Message m,String query){
        if(query==null||query.isEmpty())return true;
        String q=query.toLowerCase(Locale.ROOT);
        for(String field:new String[]{m.title,m.sender,m.body,m.kind,m.source})if(field.toLowerCase(Locale.ROOT).contains(q))return true;
        return false;
    }
    void renderSelection(){
        select.setText(selecting?"取消":"選取");heading.setText(selecting?"已選 "+selected.size():"訊息預覽");count.setVisibility(View.GONE);
        entries.clear();String previous="",today=day.format(new Date());
        for(Message m:messages){String key=day.format(new Date(m.time));if(!key.equals(previous)){entries.add(key.equals(today)?"今天":key);previous=key;}entries.add(m);}
        if(entries.isEmpty())entries.add(query.isEmpty()?"尚無訊息，請先完成通知設定，再接收新的訊息。":"找不到符合的紀錄，請換一個關鍵字。");feed.notifyDataSetChanged();
    }
    void confirmDelete(){
        if(selecting && selected.isEmpty()){Toast.makeText(this,"請先選取紀錄",Toast.LENGTH_SHORT).show();return;}
        Set<Long> ids=new HashSet<>(selected);boolean all=!selecting;
        Ui.showDialog(this,new AlertDialog.Builder(this).setTitle(all?"清除全部預覽？":"清除所選 "+ids.size()+" 則？").setMessage("只清除本機預覽與對應通知，不會刪除 LINE 或 LINE WORKS 的聊天紀錄。")
            .setNegativeButton("取消",null).setPositiveButton("清除",(d,w)->remove(ids,all)));
    }
    void remove(Set<Long> ids,boolean all){
        AppState.IO.execute(()->{try{if(all){VaultStore.get(this).clear();PreviewNotifications.clear(this);}else{VaultStore.get(this).remove(ids);for(long id:ids){PreviewNotifications.remove(this,id);PreviewNotifications.links.remove(id);}}AppState.changed();}catch(Exception e){AppState.failure(this);}});
        selecting=false;selected.clear();renderSelection();
    }
    LinearLayout openPage(String title,String name){
        if(page!=null)root.removeView(page);accessState=null;notificationState=null;soundState=null;vibrationState=null;
        for(int i=0;i<root.getChildCount();i++)root.getChildAt(i).setVisibility(View.GONE);
        pageName=name;page=new ScrollView(this);page.setFillViewport(false);root.addView(page,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout panel=Ui.column(this);panel.setPadding(0,dp(16),0,dp(24));page.addView(panel);
        TextView titleView=Ui.text(this,title,30,Ui.TEXT);titleView.setTypeface(null,Typeface.BOLD);panel.addView(titleView);return panel;
    }
    void home(){if(page!=null)root.removeView(page);page=null;pageName="";guideStep=-1;guideReplay=false;accessState=null;notificationState=null;soundState=null;vibrationState=null;toolbar.setVisibility(View.VISIBLE);list.setVisibility(View.VISIBLE);reload();}
    void permissionCards(LinearLayout panel){
        LinearLayout card=Ui.card(panel,"通知存取權");accessState=Ui.text(this,"",14,Ui.MINT);card.addView(accessState);
        Ui.note(card,"開啟後才能從 LINE 與 LINE WORKS 的新通知建立預覽。");
        Ui.action(card,"設定通知存取權",false,()->{NotificationListenerService.requestRebind(new ComponentName(this,CaptureService.class));Ui.launch(this,new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));});
        card=Ui.card(panel,"預覽通知");notificationState=Ui.text(this,"",14,Ui.MINT);card.addView(notificationState);Ui.note(card,"允許在通知列顯示每則訊息的預覽。");
        Ui.action(card,"設定預覽通知",false,()->{
            if(Build.VERSION.SDK_INT>=33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=android.content.pm.PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},30);
            else if(PreviewNotifications.manager(this).areNotificationsEnabled())Ui.launch(this,new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()).putExtra(Settings.EXTRA_CHANNEL_ID,PreviewNotifications.CHANNEL));
            else Ui.launch(this,new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()));
        });updatePermissions();
    }
    void updatePermissions(){if(accessState!=null)permissionStatus(accessState,hasAccess());if(notificationState!=null)permissionStatus(notificationState,PreviewNotifications.ready(this));if(soundState!=null)permissionStatus(soundState,PreviewNotifications.soundOn(this));if(vibrationState!=null)permissionStatus(vibrationState,PreviewNotifications.vibrationOn(this));}
    void permissionStatus(TextView v,boolean enabled){v.setText(enabled?"● 已開啟":"○ 尚未開啟");v.setTextColor(enabled?Ui.MINT:0xffffc382);v.setPadding(0,dp(4),0,0);}
    void settingToggle(LinearLayout box,String title,String key,boolean fallback,int color){
        Switch s=new Switch(this);s.setText(title);s.setTextColor(color);s.setMinHeight(dp(52));s.setSwitchPadding(dp(8));s.setChecked(AppState.prefs(this).getBoolean(key,fallback));box.addView(s);
        s.setOnCheckedChangeListener((v,on)->{AppState.prefs(this).edit().putBoolean(key,on).apply();if(key.equals("autoUpdate"))Updater.schedule(this);if(key.equals(Ui.SCREEN_PROTECTION))Ui.refreshScreenProtection();reload();});
    }
    /** 通知列保留則數（1〜40）：選完立即修剪超額的預覽通知。 */
    void keepCountRow(LinearLayout box){
        final Button[] kb=new Button[1];
        kb[0]=Ui.action(box,"",false,()->{
            String[] opts={"1","2","3","5","8","10","15","20","30","40"};
            Ui.showDialog(this,new AlertDialog.Builder(this).setTitle("通知列保留則數").setItems(opts,(d,i)->{
                AppState.prefs(this).edit().putInt("previewKeep",Integer.parseInt(opts[i])).apply();
                kb[0].setText(keepLabel());
                AppState.IO.execute(()->PreviewNotifications.trimToLimit(this));
            }));
        });
        kb[0].setText(keepLabel());
        Ui.note(box,"超過保留則數時，最舊的預覽通知會自動收掉；加密紀錄不受影響，仍可在首頁與搜尋查看。");
    }
    String keepLabel(){int n=PreviewNotifications.keepLimit(this);return "通知列保留則數："+n+(n==10?"（預設）":"");}
    static AlertDialog lastConfirmDialog; // 測試錨點：設定頁最近一次二次確認對話框
    /** 隱藏原通知會收起來源 App 自己的通知，開啟前必須二次確認；取消則開關退回。 */
    void hideToggle(LinearLayout box,String title,String key,int color){
        Switch s=new Switch(this);s.setText(title);s.setTextColor(color);s.setMinHeight(dp(52));s.setSwitchPadding(dp(8));
        s.setChecked(AppState.prefs(this).getBoolean(key,false));box.addView(s);
        s.setOnCheckedChangeListener((v,on)->{
            if(!on){AppState.prefs(this).edit().putBoolean(key,false).apply();return;}
            lastConfirmDialog=Ui.showDialog(this,new AlertDialog.Builder(this).setTitle("隱藏 "+title+" 原通知？")
                .setMessage("開啟後收到 "+title+" 訊息並成功產生預覽時，會收起 "+title+" 自己的通知；預覽送出失敗時原通知會保留。收起可能使桌面角標消失。")
                .setPositiveButton("確認開啟",(d,w)->AppState.prefs(this).edit().putBoolean(key,true).apply())
                .setNegativeButton("取消",(d,w)->s.setChecked(false)));
            lastConfirmDialog.setOnCancelListener(d->s.setChecked(false));
        });
    }
    void settings(){
        guideStep=-1;guideReplay=false;LinearLayout panel=openPage("通知設定","settings");permissionCards(panel);
        LinearLayout privacy=Ui.card(panel,"畫面隱私");settingToggle(privacy,"禁止截圖與螢幕錄影",Ui.SCREEN_PROTECTION,true,Ui.TEXT);
        Ui.note(privacy,"預設開啟，保護預覽內容。關閉後可截圖或錄影，最近使用的 App 畫面也可能顯示內容；變更立即生效。");
        LinearLayout box=Ui.card(panel,"聲音與震動");
        soundState=Ui.text(this,"",14,Ui.MINT);box.addView(soundState);
        vibrationState=Ui.text(this,"",14,Ui.MINT);box.addView(vibrationState);
        Ui.note(box,"新安裝的預設會響並震動；曾手動調過的設定由你保有。提示聲與震動跟系統「訊息預覽」通道設定，關閉後仍可收到無聲預覽。");
        Ui.action(box,"調整聲音與震動",false,()->{if(PreviewNotifications.manager(this).areNotificationsEnabled())Ui.launch(this,new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()).putExtra(Settings.EXTRA_CHANNEL_ID,PreviewNotifications.CHANNEL));else Ui.launch(this,new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()));});
        box=Ui.card(panel,"點選通知時");
        RadioGroup tap=new RadioGroup(this);tap.setOrientation(LinearLayout.VERTICAL);
        RadioButton direct=new RadioButton(this);direct.setText("直接開啟原聊天室（預設）");
        RadioButton previewFirst=new RadioButton(this);previewFirst.setText("先看本機全文預覽");
        direct.setTextColor(Ui.TEXT);previewFirst.setTextColor(Ui.TEXT);direct.setMinimumHeight(dp(44));previewFirst.setMinimumHeight(dp(44));
        RadioGroup.LayoutParams tapGap=new RadioGroup.LayoutParams(-1,-2);tapGap.topMargin=dp(8);previewFirst.setLayoutParams(tapGap);
        tap.addView(direct);tap.addView(previewFirst);box.addView(tap);
        // 必須經 RadioGroup.check() 建立初始選取；直接 RadioButton.setChecked 會繞過互斥，導致點擊後兩項同時顯示已選。
        tap.check(openDirect(this)?direct.getId():previewFirst.getId());
        tap.setOnCheckedChangeListener((g,which)->AppState.prefs(this).edit().putBoolean("openChatDirect",which==direct.getId()).apply());
        Ui.note(box,"首頁與搜尋結果立即套用：短按執行所選動作，長按執行另一個。通知列的預覽通知從下一則新訊息起依此設定決定點擊行為。");
        box=Ui.card(panel,"預覽通知");keepCountRow(box);
        box=Ui.card(panel,"隱藏原通知");Ui.note(box,"收起原通知可能使桌面角標消失。想保留 LINE 的未讀數字，請關閉 LINE 開關。");
        hideToggle(box,"LINE","hide.LINE",Ui.LINE);hideToggle(box,"LINE WORKS","hide.LINE WORKS",Ui.WORKS);
        box=Ui.card(panel,"接收設定");settingToggle(box,"暫停接收新訊息","paused",false,Ui.TEXT);settingToggle(box,"LINE","capture.LINE",true,Ui.LINE);settingToggle(box,"LINE WORKS","capture.LINE WORKS",true,Ui.WORKS);
        box=Ui.card(panel,"使用說明");Ui.action(box,"重看使用導覽",false,()->{guideReplay=true;showGuide(0);});
        Ui.note(box,"Android 側載限制、電池省電設定，都可能影響通知權限與背景接收。");
        Ui.action(box,"開啟 App 資訊",false,()->Ui.launch(this,new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,android.net.Uri.parse("package:"+getPackageName()))));
        Ui.action(box,"重新顯示保留的預覽通知",false,()->AppState.IO.execute(()->{try{for(Message m:VaultStore.get(this).recent())PreviewNotifications.post(this,m);}catch(Exception e){AppState.failure(this);}}));
        box=Ui.card(panel,"診斷紀錄");Ui.note(box,"記錄最近的接收、隱藏與更新事件（最多 120 行，僅存於本機，不含訊息內容）。發生接收問題時可供判斷方向。");
        Ui.action(box,"檢視診斷紀錄",false,()->{String log=Diagnostics.read(this);new AlertDialog.Builder(this).setTitle("診斷紀錄").setMessage(log.isEmpty()?"目前沒有紀錄。":log).setNeutralButton("清除",(d,w)->Diagnostics.clear(this)).setPositiveButton("關閉",null).show();});
        Ui.action(box,"分享診斷紀錄",false,()->{String log=Diagnostics.read(this);if(log.isEmpty()){Updater.toast(this,"目前沒有紀錄。");return;}
            Intent share=new Intent(Intent.ACTION_SEND);share.setType("text/plain");share.putExtra(Intent.EXTRA_TEXT,log);
            try{startActivity(Intent.createChooser(share,"分享診斷紀錄"));}catch(Exception e){Updater.toast(this,"找不到可分享的 App。");}});
        box=Ui.card(panel,"關於與更新");Ui.note(box,"目前版本 "+Updater.installedVersion(this));settingToggle(box,"自動檢查 GitHub 更新","autoUpdate",true,Ui.TEXT);Ui.action(box,"檢查更新",false,()->Updater.check(this,true));
        if(AppState.prefs(this).getBoolean("updateScheduleError",false))Ui.note(box,"系統暫時無法安排背景檢查，仍可手動檢查更新。");
        Ui.action(box,"隱私與版本",false,this::privacy);Ui.action(panel,"完成設定",true,this::home);updatePermissions();
    }
    void privacy(){String version="";try{version=getPackageManager().getPackageInfo(getPackageName(),0).versionName;}catch(Exception ignored){}
        Ui.showDialog(this,new AlertDialog.Builder(this).setTitle("本機訊息預覽 "+version).setMessage("獨立開發，與 LINE、LINE WORKS 及 LinePreview 作者無隸屬關係。\n\n訊息、名稱與頭像以 AES-GCM 加密存於本機，金鑰由 Android Keystore 管理。最多 300 則，另保留最多 4096 筆去重雜湊。\n\n不讀取聯絡人、不使用廣告或分析 SDK、不上傳通知內容。網路只用於 kkbox2a/LocalMessagePreview 的 GitHub 更新查詢與下載；GitHub 可取得連線 IP 與技術資訊。\n\n通知存取權由 Android 授予，系統可交付廣泛的通知事件；程式立即篩選兩個來源。備份已停用；可在「畫面隱私」選擇是否禁止截圖與螢幕錄影。預覽通知仍會交給 Android 通知系統。\n\n卸載或清除 App 資料將失去預覽與金鑰。更新需經你確認安裝。").setPositiveButton("了解",null));
    }
    void finishGuide(){if(guideReplay){settings();return;}AppState.prefs(this).edit().putBoolean("welcomed",true).remove("guideStep").apply();home();}
    void showGuide(int index){
        guideStep=index;if(!guideReplay)AppState.prefs(this).edit().putInt("guideStep",index).apply();
        LinearLayout panel=openPage("使用導覽","guide");TextView progress=Ui.text(this,"步驟 "+(index+1)+" / 3",14,Ui.MINT);progress.setTypeface(null,Typeface.BOLD);progress.setPadding(0,dp(12),0,0);panel.addView(progress);
        if(index==0){LinearLayout box=Ui.card(panel,"辨識訊息來源");Ui.note(box,"每則訊息分開顯示，綠色直線是 LINE，藍色直線是 LINE WORKS。");sample(box,"LINE","朋友","晚點聊！",Ui.LINE);sample(box,"LINE WORKS","工作小組","下午兩點討論",Ui.WORKS);Ui.note(box,"這裡是示範資料。實際通知只保存在手機，最多 300 則，並以本機金鑰加密。");}
        else if(index==1){permissionCards(panel);}
        else{
            LinearLayout box=Ui.card(panel,"接收一則新訊息");Ui.note(box,"在 LINE 或 LINE WORKS 開啟通知與訊息內容預覽。回到手機主畫面，再請朋友傳送新訊息。");
            box=Ui.card(panel,"閱讀與清除");Ui.note(box,"預設點一下紀錄開啟原聊天室、長按讀取通知提供的全文；可在「通知設定 → 點選通知時」對調兩種手勢。向左滑過一半可清除，也能在首頁選取多筆。\n\n通知列的預覽通知依同一設定決定點擊行為，另一動作保留為通知按鈕。保留原通知有助保留桌面角標。");
            box=Ui.card(panel,"權限提示");Ui.note(box,"若 Android 阻擋通知存取權，請到 App 資訊右上角允許「受限制的設定」。背景接收中斷時，可檢查電池限制。");
        }
        Ui.action(panel,index==2?(guideReplay?"回到設定":"開始使用"):"下一步",true,()->{if(index==2)finishGuide();else showGuide(index+1);});
        if(index>0)Ui.action(panel,"上一步",false,()->showGuide(index-1));Ui.action(panel,guideReplay?"結束導覽":"略過導覽",false,this::finishGuide);
    }
    void sample(LinearLayout parent,String source,String title,String body,int color){
        LinearLayout row=new LinearLayout(this);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(10);parent.addView(row,p);
        View stripe=new View(this);stripe.setBackground(Ui.surface(this,color,3));row.addView(stripe,new LinearLayout.LayoutParams(dp(4),-1));
        LinearLayout text=Ui.column(this);text.setPadding(dp(10),0,0,0);row.addView(text);TextView label=Ui.text(this,source,13,color);label.setTypeface(null,Typeface.BOLD);text.addView(label);text.addView(Ui.text(this,title,19,Ui.TEXT));text.addView(Ui.text(this,body,17,Ui.TEXT));
    }
    @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);reload();}

    final class Holder {
        FrameLayout root;LinearLayout front;View stripe;TextView title,body,meta,time,note;ImageView avatar,picture;CheckBox check;
        Holder(){
            root=new FrameLayout(MainActivity.this);root.setTag(this);
            TextView trash=Ui.text(MainActivity.this,"清除",14,0xffffdddd);trash.setGravity(Gravity.CENTER);FrameLayout.LayoutParams trashSize=new FrameLayout.LayoutParams(dp(64),-1,Gravity.RIGHT);root.addView(trash,trashSize);
            front=Ui.column(MainActivity.this);front.setBackgroundColor(Color.BLACK);root.addView(front,new FrameLayout.LayoutParams(-1,-2));
            LinearLayout line=new LinearLayout(MainActivity.this);line.setGravity(Gravity.CENTER_VERTICAL);line.setPadding(0,dp(14),0,dp(14));front.addView(line);
            stripe=new View(MainActivity.this);line.addView(stripe,new LinearLayout.LayoutParams(dp(4),-1));
            check=new CheckBox(MainActivity.this);check.setClickable(false);check.setFocusable(false);line.addView(check);
            avatar=new ImageView(MainActivity.this);avatar.setScaleType(ImageView.ScaleType.CENTER_CROP);avatar.setBackground(Ui.surface(MainActivity.this,0xff252525,22));avatar.setClipToOutline(true);
            LinearLayout.LayoutParams avatarSize=new LinearLayout.LayoutParams(dp(40),dp(40));avatarSize.setMarginStart(dp(8));line.addView(avatar,avatarSize);
            LinearLayout main=Ui.column(MainActivity.this);main.setPadding(dp(12),0,dp(4),0);line.addView(main,new LinearLayout.LayoutParams(0,-2,1));
            LinearLayout top=new LinearLayout(MainActivity.this);top.setGravity(Gravity.CENTER_VERTICAL);main.addView(top);
            meta=Ui.text(MainActivity.this,"",11,Ui.TEXT);meta.setTypeface(null,Typeface.BOLD);meta.setPadding(dp(6),dp(1),dp(6),dp(1));meta.setBackground(Ui.outline(MainActivity.this,Color.BLACK,0xff9c9ea2,5));top.addView(meta);
            top.addView(new View(MainActivity.this),new LinearLayout.LayoutParams(0,1,1));time=Ui.text(MainActivity.this,"",13,0xffc2c3c7);top.addView(time);
            title=Ui.text(MainActivity.this,"",19,Ui.TEXT);title.setTypeface(null,Typeface.BOLD);title.setPadding(0,dp(4),0,0);main.addView(title);
            body=Ui.text(MainActivity.this,"",16,0xffdedee0);body.setMaxLines(10);body.setEllipsize(android.text.TextUtils.TruncateAt.END);main.addView(body);
            picture=new ImageView(MainActivity.this);picture.setAdjustViewBounds(true);picture.setScaleType(ImageView.ScaleType.FIT_START);picture.setMaxHeight(dp(180));picture.setVisibility(View.GONE);
            LinearLayout.LayoutParams picSize=new LinearLayout.LayoutParams(-1,-2);picSize.setMargins(dp(6),dp(6),dp(6),0);main.addView(picture,picSize);
            note=Ui.text(MainActivity.this,"（完整內容請另進全文預覽或原對話）",12,Ui.MUTED);note.setPadding(0,dp(4),0,0);note.setVisibility(View.GONE);main.addView(note);
            TextView arrow=Ui.text(MainActivity.this,"›",21,0xffaaacaf);line.addView(arrow);
            View divider=new View(MainActivity.this);divider.setBackgroundColor(0xff303033);front.addView(divider,new LinearLayout.LayoutParams(-1,dp(1)));
        }
    }
    final class Feed extends BaseAdapter {
        public int getCount(){return entries.size();}public Object getItem(int p){return entries.get(p);}public long getItemId(int p){Object item=getItem(p);return item instanceof Message?((Message)item).id:Long.MIN_VALUE+p;}
        public int getViewTypeCount(){return 2;}public int getItemViewType(int p){return getItem(p) instanceof Message?1:0;}public boolean areAllItemsEnabled(){return false;}public boolean isEnabled(int p){return getItem(p) instanceof Message;}
        public View getView(int pos,View convert,ViewGroup parent){
            Object entry=getItem(pos);if(entry instanceof String){TextView label=convert instanceof TextView?(TextView)convert:Ui.text(MainActivity.this,"",18,Ui.TEXT);label.setText((String)entry);label.setTypeface(null,Typeface.BOLD);label.setPadding(0,dp(18),0,dp(6));return label;}
            Holder h=convert!=null && convert.getTag() instanceof Holder?(Holder)convert.getTag():new Holder();Message m=(Message)entry;
            h.front.animate().cancel();h.front.setTranslationX(0);h.root.setBackgroundColor(Color.BLACK);h.title.setText(m.title.isEmpty()?m.source:m.title);
            final String bound=m.displayBody();h.body.setText(bound);h.note.setVisibility(View.GONE);
            // 列數要等版面配置完成才可知；回收的 holder 可能在期間換了內容，以綁定時的文字比對為準。
            h.body.post(()->{if(!bound.contentEquals(h.body.getText()))return;android.text.Layout l=h.body.getLayout();h.note.setVisibility(l!=null && l.getLineCount()>0 && l.getEllipsisCount(l.getLineCount()-1)>0?View.VISIBLE:View.GONE);});
            String kind=m.kind.replace("（推測）","");if(kind.startsWith("群組"))kind="群組";
            h.meta.setText(m.source+(kind.isEmpty()?"":" · "+kind));h.time.setText(clock.format(new Date(m.time)));h.stripe.setBackground(Ui.surface(MainActivity.this,m.source.equals("LINE")?Ui.LINE:Ui.WORKS,3));
            h.check.setVisibility(selecting?View.VISIBLE:View.GONE);h.check.setChecked(selected.contains(m.id));h.avatar.setImageDrawable(null);h.avatar.setVisibility(View.GONE);
            if(!m.avatar.isEmpty())try{byte[] bytes=Base64.decode(m.avatar,Base64.DEFAULT);Bitmap bitmap=BitmapFactory.decodeByteArray(bytes,0,bytes.length);if(bitmap!=null){h.avatar.setImageBitmap(bitmap);h.avatar.setVisibility(View.VISIBLE);}}catch(Exception ignored){}
            h.picture.setImageDrawable(null);h.picture.setVisibility(View.GONE);
            if(!m.image.isEmpty())try{byte[] ib=Base64.decode(m.image,Base64.DEFAULT);Bitmap ibitmap=BitmapFactory.decodeByteArray(ib,0,ib.length);if(ibitmap!=null){h.picture.setImageBitmap(ibitmap);h.picture.setVisibility(View.VISIBLE);}}catch(Exception ignored){}
            return h.root;
        }
    }
    final class SwipeList extends ListView {
        float x,y;boolean swiping,pending,eligible,settling;Holder holder;long id;
        final int slop=ViewConfiguration.get(MainActivity.this).getScaledTouchSlop();SwipeList(){super(MainActivity.this);}
        @Override public boolean dispatchTouchEvent(MotionEvent e){
            if(settling)return true;int action=e.getActionMasked();float dx=x-e.getX(),dy=Math.abs(e.getY()-y);
            if(action==MotionEvent.ACTION_DOWN){
                x=e.getX();y=e.getY();swiping=false;eligible=false;int pos=pointToPosition((int)x,(int)y);View child=getChildAt(pos-getFirstVisiblePosition());
                if(!selecting && pos>=0 && pos<feed.getCount() && feed.getItem(pos) instanceof Message && child!=null && child.getTag() instanceof Holder){holder=(Holder)child.getTag();id=((Message)feed.getItem(pos)).id;eligible=true;holder.front.animate().cancel();holder.front.setTranslationX(0);}
            }else if(action==MotionEvent.ACTION_POINTER_DOWN)eligible=false;
            if(action==MotionEvent.ACTION_MOVE && eligible && !swiping){
                if(dy>slop && dy>=dx || dx < -slop)eligible=false;
                else if(dx>slop && dx>dy*1.5f){MotionEvent cancel=MotionEvent.obtain(e);cancel.setAction(MotionEvent.ACTION_CANCEL);super.dispatchTouchEvent(cancel);cancel.recycle();swiping=true;}
            }
            if(swiping){
                float distance=Math.max(0,Math.min(dx,holder.root.getWidth()));holder.front.setTranslationX(-distance);float progress=distance/Math.max(1,holder.root.getWidth());holder.root.setBackgroundColor(Color.rgb(150+(int)(105*progress),65-(int)(30*progress),65-(int)(30*progress)));
                if(action==MotionEvent.ACTION_UP || action==MotionEvent.ACTION_CANCEL){
                    boolean dismiss=eligible && action==MotionEvent.ACTION_UP && distance>holder.root.getWidth()/2f && dx>dy*1.5f;swiping=false;eligible=false;settling=true;
                    Holder target=holder;long targetId=id;target.front.animate().translationX(dismiss?-target.root.getWidth():0).setDuration(180).withEndAction(()->{
                        settling=false;target.front.setTranslationX(0);target.root.setBackgroundColor(Color.BLACK);if(dismiss)remove(Collections.singleton(targetId),false);else if(pending)reload();pending=false;
                    }).start();
                }return true;
            }return super.dispatchTouchEvent(e);
        }
    }
}

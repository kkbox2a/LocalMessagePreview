package tw.localpreview;

import android.app.*;
import android.app.job.*;
import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.os.*;
import org.json.*;
import java.io.*;
import java.net.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;

/** Network code is isolated here. Requests never include message or device identifiers. */
final class Updater {
    static final String REPO="kkbox2a/LocalMessagePreview";
    static final String ASSET="LocalMessagePreview-";
    static final long HOUR=3600000L;
    static final ExecutorService NETWORK=Executors.newSingleThreadExecutor();
    static final java.util.concurrent.atomic.AtomicBoolean installing=new java.util.concurrent.atomic.AtomicBoolean();
    static String installedVersion(Context c){
        try{return c.getPackageManager().getPackageInfo(c.getPackageName(),0).versionName;}
        catch(PackageManager.NameNotFoundException e){return "";}
    }
    static synchronized void reconcileInstalledVersion(Context c){
        try{
            PackageInfo self=c.getPackageManager().getPackageInfo(c.getPackageName(),0);
            android.content.SharedPreferences prefs=AppState.prefs(c);
            if(prefs.getLong("updateInstalledCode",-1)!=self.getLongVersionCode()){
                new File(c.getCacheDir(),"verified-update.apk").delete();
                prefs.edit().putLong("updateInstalledCode",self.getLongVersionCode()).putLong("updateChecked",0)
                    .remove("updateTag").remove("updateNotified").remove("snooze").remove("updateNotes").remove("updateNotesTag").apply();
                c.getSystemService(NotificationManager.class).cancel("update",1);
            }
        }catch(PackageManager.NameNotFoundException ignored){}
    }
    static synchronized String availableTag(Context c){
        String tag=AppState.prefs(c).getString("updateTag","");if(tag.isEmpty())return "";
        String local=installedVersion(c);
        if(local.isEmpty() || !newer(tag,local)){
            AppState.prefs(c).edit().remove("updateTag").remove("updateNotified").remove("updateNotes").remove("updateNotesTag").apply();
            c.getSystemService(NotificationManager.class).cancel("update",1);return "";
        }
        return tag;
    }
    static void schedule(Context c){
        // Background OTA is optional. Device policy or scheduler restrictions must not crash message previews.
        try {
            JobScheduler scheduler=c.getSystemService(JobScheduler.class);
            if(scheduler==null){AppState.prefs(c).edit().putBoolean("updateScheduleError",true).apply();return;}
            if(!AppState.prefs(c).getBoolean("autoUpdate",true)){scheduler.cancel(50);AppState.prefs(c).edit().putBoolean("updateScheduleError",false).apply();return;}
            int result=JobScheduler.RESULT_SUCCESS;
            if(scheduler.getPendingJob(50)==null)result=scheduler.schedule(new JobInfo.Builder(50,new ComponentName(c,UpdateJob.class)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPeriodic(12*HOUR).build());
            AppState.prefs(c).edit().putBoolean("updateScheduleError",result!=JobScheduler.RESULT_SUCCESS).apply();
        } catch(SecurityException | IllegalArgumentException | IllegalStateException e) {
            AppState.prefs(c).edit().putBoolean("updateScheduleError",true).apply();
        }
    }
    static boolean snoozed(Context c){return AppState.prefs(c).getLong("snooze",0)>System.currentTimeMillis();}
    static void snooze(Context c){AppState.prefs(c).edit().putLong("snooze",System.currentTimeMillis()+48*HOUR).apply();c.getSystemService(NotificationManager.class).cancel("update",1);}
    static boolean allowed(URL u){
        if(!"https".equals(u.getProtocol()) || u.getUserInfo()!=null || (u.getPort()!=-1 && u.getPort()!=443))return false;
        String host=u.getHost().toLowerCase(Locale.ROOT);
        return host.equals("api.github.com") || host.equals("github.com") || host.equals("release-assets.githubusercontent.com") || host.equals("objects.githubusercontent.com");
    }
    // GitHub serves releases/latest through edge caches that lag seconds-to-minutes behind a new publish;
    // no-cache forces revalidation so the first manual check after a release already sees the new version.
    static void harden(HttpURLConnection c){c.setRequestProperty("User-Agent","LocalMessagePreview/1.0");c.setRequestProperty("Cache-Control","no-cache");}
    static HttpURLConnection connect(String address) throws Exception {
        URL url=new URL(address);
        for(int i=0;i<6;i++){
            if(!allowed(url))throw new IOException("Unapproved update host");
            HttpURLConnection c=(HttpURLConnection)url.openConnection();c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(15000);c.setReadTimeout(30000);harden(c);
            int code=c.getResponseCode();
            if(code==301 || code==302 || code==303 || code==307 || code==308){String location=c.getHeaderField("Location");c.disconnect();if(location==null)throw new IOException();url=new URL(url,location);continue;}
            if(code!=200){c.disconnect();throw new IOException("Update HTTP "+code);}return c;
        }throw new IOException("Redirect limit");
    }
    static byte[] read(String address,int max) throws Exception {
        HttpURLConnection c=connect(address);
        try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] b=new byte[16384];int n;while((n=in.read(b))!=-1){if(out.size()+n>max)throw new IOException("Size limit");out.write(b,0,n);}return out.toByteArray();
        }finally{c.disconnect();}
    }
    static boolean newer(String tag,String local){
        if(!tag.matches("v[0-9]{1,6}\\.[0-9]{1,6}\\.[0-9]{1,6}"))return false;
        String[] a=tag.substring(1).split("\\."),b=local.split("\\.");if(b.length!=3)return false;
        for(int i=0;i<3;i++){int cmp=Integer.compare(Integer.parseInt(a[i]),Integer.parseInt(b[i]));if(cmp!=0)return cmp>0;}return false;
    }
    static JSONObject release() throws Exception {
        JSONObject j=new JSONObject(new String(read("https://api.github.com/repos/"+REPO+"/releases/latest",1048576),java.nio.charset.StandardCharsets.UTF_8));
        if(j.optBoolean("draft") || j.optBoolean("prerelease"))throw new IOException("Not stable");return j;
    }
    static JSONObject asset(JSONObject j,String name) throws Exception {
        JSONArray files=j.getJSONArray("assets");for(int i=0;i<files.length();i++){JSONObject a=files.getJSONObject(i);if(name.equals(a.optString("name")))return a;}throw new IOException("Missing asset");
    }
    static String plain(String body){
        StringBuilder out=new StringBuilder();
        for(String line:body.split("\\r?\\n")){
            String t=line.trim();
            if(t.startsWith("#"))continue;
            t=t.replace("`","").replace("*","");
            if(t.startsWith("- "))t="• "+t.substring(2);
            if(!t.isEmpty())out.append(t).append('\n');
        }
        String s=out.toString().trim();
        return s.length()>4000?s.substring(0,4000)+"…":s;
    }
    /** Release notes only while they belong to the currently offered tag. */
    static String notes(Context c){
        String tag=availableTag(c);if(tag.isEmpty())return "";
        android.content.SharedPreferences prefs=AppState.prefs(c);
        return tag.equals(prefs.getString("updateNotesTag",""))?prefs.getString("updateNotes",""):"";
    }
    static AlertDialog showNotes(MainActivity a,String tag){
        if(availableTag(a).isEmpty()){install(a,tag);return null;}
        String notes=notes(a);
        return Ui.showDialog(a,new AlertDialog.Builder(a).setTitle("本機訊息預覽 "+tag)
            .setMessage(notes.isEmpty()?"這個版本沒有附上更新說明。你可以直接下載安裝，或稍後再更新。":notes)
            .setNeutralButton("稍後再說",(d,w)->{snooze(a);a.showUpdate();})
            .setPositiveButton("下載更新",(d,w)->install(a,tag)));
    }
    static void check(MainActivity activity,boolean manual){
        Context c=activity.getApplicationContext();
        NETWORK.execute(()->{try{boolean found=checkNow(c,manual);AppState.MAIN.post(()->{if(!activity.visible || activity.isFinishing())return;activity.showUpdate();String tag=availableTag(c);if(manual){if(found && !tag.isEmpty())showNotes(activity,tag);else toast(c,"目前已是最新版本");}});}catch(Exception e){if(manual)AppState.MAIN.post(()->toast(c,"無法查詢更新，請稍後再試。"));}});
    }
    static boolean checkNow(Context c,boolean manual) throws Exception {
        reconcileInstalledVersion(c);
        String cached=availableTag(c);
        if(!manual && (!AppState.prefs(c).getBoolean("autoUpdate",true) || snoozed(c)))return false;
        long last=AppState.prefs(c).getLong("updateChecked",0);
        if(!manual && System.currentTimeMillis()-last<HOUR)return !cached.isEmpty();
        JSONObject j=release();String tag=j.getString("tag_name");
        PackageInfo self=c.getPackageManager().getPackageInfo(c.getPackageName(),0);
        boolean found=newer(tag,self.versionName);
        if(found){asset(j,ASSET+tag.substring(1)+".apk");asset(j,"SHA256SUMS");}
        android.content.SharedPreferences.Editor editor=AppState.prefs(c).edit().putLong("updateChecked",System.currentTimeMillis()).putString("updateTag",found?tag:"");
        if(found)editor.putString("updateNotes",plain(j.optString("body",""))).putString("updateNotesTag",tag);else editor.remove("updateNotes").remove("updateNotesTag");
        if(found)Diagnostics.log(c,"發現新版本 "+tag);
        if(manual)editor.remove("snooze");synchronized(Updater.class){editor.apply();}AppState.changed();return found;
    }
    static void notifyUpdate(Context c){
        String tag=availableTag(c);if(snoozed(c))return;
        if(tag.isEmpty() || tag.equals(AppState.prefs(c).getString("updateNotified","")))return;
        NotificationManager m=c.getSystemService(NotificationManager.class);m.createNotificationChannel(new NotificationChannel("updates","版本更新",NotificationManager.IMPORTANCE_DEFAULT));
        PendingIntent pi=PendingIntent.getActivity(c,70,new Intent(c,MainActivity.class),PendingIntent.FLAG_IMMUTABLE);
        try{if(m.areNotificationsEnabled() && m.getNotificationChannel("updates").getImportance()>0){m.notify("update",1,new Notification.Builder(c,"updates").setSmallIcon(R.drawable.ic_notification).setContentTitle("本機訊息預覽 "+tag).setContentText("開啟 App 下載更新").setContentIntent(pi).setAutoCancel(true).build());AppState.prefs(c).edit().putString("updateNotified",tag).apply();}}catch(SecurityException ignored){}
    }
    static void install(MainActivity a,String tag){
        if(!tag.matches("v[0-9]{1,6}\\.[0-9]{1,6}\\.[0-9]{1,6}")){toast(a,"版本格式不正確");return;}
        if(!newer(tag,installedVersion(a))){availableTag(a);a.showUpdate();toast(a,"已安裝此版本或更新的版本");return;}
        if(!a.getPackageManager().canRequestPackageInstalls()){toast(a,"請允許本 App 安裝更新，返回後再按更新。");Ui.launch(a,new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+a.getPackageName())));return;}
        if(!installing.compareAndSet(false,true)){toast(a,"更新下載中，請稍候");return;}
        toast(a,"正在下載並驗證更新…");NETWORK.execute(()->download(a,tag));
    }
    static boolean sameSigners(Signature[] a,Signature[] b){
        if(a==null||b==null||a.length==0||a.length!=b.length)return false;
        return new HashSet<>(Arrays.asList(a)).equals(new HashSet<>(Arrays.asList(b)));
    }
    static void download(MainActivity a,String tag){
        File part=null;
        try{
            JSONObject j=release();if(!tag.equals(j.getString("tag_name")))throw new IOException("Release changed");
            String name=ASSET+tag.substring(1)+".apk";asset(j,name);asset(j,"SHA256SUMS");
            String base="https://github.com/"+REPO+"/releases/download/"+tag+"/";
            String sums=new String(read(base+"SHA256SUMS",16384),java.nio.charset.StandardCharsets.UTF_8);String expected=null;
            for(String line:sums.split("\\r?\\n")){String[] fields=line.trim().split("\\s+",2);if(fields.length==2 && name.equals(fields[1]) && fields[0].matches("[0-9a-fA-F]{64}"))expected=fields[0];}
            if(expected==null)throw new IOException("Missing digest");
            part=File.createTempFile("update-",".part",a.getCacheDir());MessageDigest digest=MessageDigest.getInstance("SHA-256");
            HttpURLConnection c=connect(base+name);
            try(InputStream in=c.getInputStream();OutputStream out=new FileOutputStream(part)){
                byte[] b=new byte[32768];int n,total=0;while((n=in.read(b))!=-1){total+=n;if(total>32*1024*1024)throw new IOException("APK size limit");digest.update(b,0,n);out.write(b,0,n);}
            }finally{c.disconnect();}
            StringBuilder actual=new StringBuilder();for(byte b:digest.digest())actual.append(String.format(Locale.ROOT,"%02x",b&255));
            if(!actual.toString().equalsIgnoreCase(expected))throw new IOException("Digest mismatch");
            PackageManager pm=a.getPackageManager();PackageInfo apk=pm.getPackageArchiveInfo(part.getPath(),PackageManager.GET_SIGNING_CERTIFICATES),self=pm.getPackageInfo(a.getPackageName(),PackageManager.GET_SIGNING_CERTIFICATES);
            if(apk==null || !self.packageName.equals(apk.packageName) || !tag.equals("v"+apk.versionName) || apk.getLongVersionCode()<=self.getLongVersionCode() || apk.signingInfo==null || self.signingInfo==null || !sameSigners(apk.signingInfo.getApkContentsSigners(),self.signingInfo.getApkContentsSigners()))throw new IOException("APK identity mismatch");
            File target=new File(a.getCacheDir(),"verified-update.apk");if(target.exists()&&!target.delete())throw new IOException();if(!part.renameTo(target))throw new IOException();
            Uri uri=Uri.parse("content://"+a.getPackageName()+".apk/verified-update.apk");
            Diagnostics.log(a,"更新套件 "+tag+" 驗證完成，等待安裝確認");
            AppState.MAIN.post(()->{if(!a.isFinishing()&&!a.isDestroyed())Ui.launch(a,new Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));});
        }catch(Exception e){Diagnostics.log(a,"更新下載或驗證失敗，未啟動安裝");AppState.MAIN.post(()->toast(a,"更新下載或驗證失敗，未啟動安裝。"));}
        finally{if(part!=null)part.delete();installing.set(false);}
    }
    static void toast(Context c,String s){android.widget.Toast.makeText(c,s,android.widget.Toast.LENGTH_LONG).show();}
}

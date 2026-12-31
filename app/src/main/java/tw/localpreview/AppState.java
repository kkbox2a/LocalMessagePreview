package tw.localpreview;

import android.content.*;
import android.os.*;
import java.util.concurrent.*;
import java.util.concurrent.CopyOnWriteArraySet;

final class AppState {
    static final ExecutorService IO = Executors.newSingleThreadExecutor();
    static final Handler MAIN = new Handler(Looper.getMainLooper());
    static final CopyOnWriteArraySet<Runnable> observers = new CopyOnWriteArraySet<>();
    // True once THIS process received onListenerConnected. A fresh process starts false, so a flag left
    // behind by a killed process is still distrusted; but a service bound before MainActivity opens is
    // a live fact and must not be erased (v1.2.1 fix for the permanent false warning after an OTA).
    static volatile boolean bound;
    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("settings", 0); }
    static void changed() { for (Runnable r : observers) MAIN.post(r); }
    static String source(String pkg) {
        if ("jp.naver.line.android".equals(pkg)) return "LINE";
        if ("com.gworks.oneapp.works".equals(pkg)) return "LINE WORKS";
        return null;
    }
    static String packageFor(String source) { return "LINE WORKS".equals(source) ? "com.gworks.oneapp.works" : "jp.naver.line.android"; }
    static void failure(Context c) { prefs(c).edit().putBoolean("captureError", true).apply(); changed(); }
}

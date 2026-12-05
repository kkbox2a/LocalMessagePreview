package tw.localpreview;

import android.content.*;
import android.os.*;
import java.util.concurrent.*;
import java.util.concurrent.CopyOnWriteArraySet;

final class AppState {
    static final ExecutorService IO = Executors.newSingleThreadExecutor();
    static final Handler MAIN = new Handler(Looper.getMainLooper());
    static final CopyOnWriteArraySet<Runnable> observers = new CopyOnWriteArraySet<>();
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

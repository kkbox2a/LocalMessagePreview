package tw.localpreview;
import android.app.*;
import android.content.*;
import android.os.*;
/**
 * Reproduces the stale-binding state seen on HyperOS after an OTA plus reboot: the notification-access
 * role entry stays granted, but the service is not bound and the app silently receives nothing.
 * Verifies the home status warning, the tap-to-rebind action, and that the warning clears on reconnect.
 * Safe on the dedicated disposable emulator only; restores the original role at the end.
 */
public final class ListenerRebindTests extends Instrumentation {
    int checks;
    void expect(boolean ok,String name){if(!ok)throw new AssertionError(name);checks++;Bundle b=new Bundle();b.putString("check",name);sendStatus(0,b);}
    void shell(String cmd)throws Exception{
        try(android.os.ParcelFileDescriptor ignored=getUiAutomation().executeShellCommand(cmd)){Thread.sleep(300);}
    }
    boolean bound(){return AppState.prefs(getTargetContext()).getBoolean("connected",false);}
    boolean awaitBound(long millis)throws Exception{long until=System.currentTimeMillis()+millis;while(System.currentTimeMillis()<until){if(bound())return true;Thread.sleep(200);}return bound();}
    @Override public void onCreate(Bundle b){super.onCreate(b);start();}
    @Override public void onStart(){Bundle results=new Bundle();boolean allowed=false;try{
        Context c=getTargetContext();expect("ranchu".equals(Build.HARDWARE),"dedicated disposable emulator");
        AppState.prefs(c).edit().putBoolean("paused",false).putBoolean("captureError",false).commit();
        MainActivity main=(MainActivity)startActivitySync(new Intent(c,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));Thread.sleep(600);waitForIdleSync();
        runOnMainSync(()->{if(main.pageName.equals("guide")){main.showGuide(2);main.finishGuide();}else if(main.page!=null)main.home();});Thread.sleep(300);waitForIdleSync();
        expect(main.page==null,"home page reachable before rebind checks");
        shell("cmd notification allow_listener tw.localpreview/tw.localpreview.CaptureService");allowed=true;
        expect(awaitBound(20000),"listener binds after role grant");
        // Regression (v1.2.1): reopening MainActivity while the service is already bound must not erase
        // the live binding and strand the home page on "通知服務未連線" (seen right after an OTA update).
        runOnMainSync(()->main.finish());Thread.sleep(300);
        final MainActivity again=(MainActivity)startActivitySync(new Intent(c,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        Thread.sleep(600);waitForIdleSync();
        final String[] reopen=new String[1];runOnMainSync(()->reopen[0]=again.status.getText().toString());
        expect(reopen[0].isEmpty(),"reopening the home page while bound keeps the warning hidden");
        // Simulate the OEM stale state: role granted, but the last recorded binding is disconnected.
        AppState.prefs(c).edit().putBoolean("connected",false).commit();
        runOnMainSync(()->again.reload());waitForIdleSync();
        final String[] shown=new String[1];runOnMainSync(()->shown[0]=again.status.getText().toString());
        expect(shown[0].contains("通知服務未連線"),"home status warns when access is granted but the service is not bound");
        expect(again.hasAccess(),"access role stays granted during the stale state");
        runOnMainSync(()->again.status.performClick());
        Thread.sleep(600);waitForIdleSync();
        expect(again.page!=null,"tapping the warning requests a rebind and opens the settings page for the fix");
        runOnMainSync(()->again.home());Thread.sleep(800);waitForIdleSync();
        // The warning must mirror the real binding flag: cleared only when the system actually reconnected the service.
        final boolean nowBound=bound();final String[] cleared=new String[1];runOnMainSync(()->cleared[0]=again.status.getText().toString());
        expect(nowBound == cleared[0].isEmpty(),"status warning mirrors the real binding state after tapping");
        results.putString("result","PASS "+checks+" listener-rebind checks on Android "+Build.VERSION.RELEASE+" API "+Build.VERSION.SDK_INT);finish(Activity.RESULT_OK,results);
    }catch(Throwable e){results.putString("failure",e.toString());finish(Activity.RESULT_CANCELED,results);}
    finally{
        try{ // Drop the test role on the disposable emulator so later suites see a clean state.
            if(allowed)shell("cmd notification disallow_listener tw.localpreview/tw.localpreview.CaptureService");
        }catch(Exception ignored){}
    }
}
}

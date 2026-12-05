package tw.localpreview;
import android.app.job.*;
public final class UpdateJob extends JobService {
    @Override public boolean onStartJob(JobParameters p){Updater.NETWORK.execute(()->{try{if(Updater.checkNow(this,false))Updater.notifyUpdate(this);}catch(Exception ignored){}jobFinished(p,false);});return true;}
    @Override public boolean onStopJob(JobParameters p){return true;}
}

package tw.localpreview;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
/** Render vector artwork directly on Android into conventional density-sized icon assets. */
public final class RenderLegacyIcons extends Instrumentation {
    @Override public void onCreate(Bundle b){super.onCreate(b);start();}
    @Override public void onStart(){Bundle result=new Bundle();try{
        if(!Build.HARDWARE.equals("ranchu"))throw new AssertionError("Disposable emulator only");Context c=getTargetContext();
        Drawable icon=c.getPackageManager().getActivityInfo(new ComponentName(c,MainActivity.class),0).loadIcon(c.getPackageManager());
        for(int size:new int[]{48,72,96,144,192,512}){
            Bitmap image=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888);icon.setBounds(0,0,size,size);icon.draw(new Canvas(image));
            try(java.io.FileOutputStream out=new java.io.FileOutputStream(new java.io.File(c.getExternalFilesDir(null),"launcher-legacy-"+size+".png"))){image.compress(Bitmap.CompressFormat.PNG,100,out);}
        }
        result.putString("result","Rendered six raster sizes from installed adaptive vector artwork");finish(Activity.RESULT_OK,result);
    }catch(Throwable e){result.putString("failure",e.toString());finish(Activity.RESULT_CANCELED,result);}}
}

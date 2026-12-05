package tw.localpreview;
import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import java.io.*;
public final class UpdateProvider extends ContentProvider {
    @Override public boolean onCreate(){return true;}
    private File file(Uri u){if(!"/verified-update.apk".equals(u.getPath()) || u.getQuery()!=null)throw new IllegalArgumentException("Invalid update URI");return new File(getContext().getCacheDir(),"verified-update.apk");}
    @Override public ParcelFileDescriptor openFile(Uri u,String mode)throws FileNotFoundException{if(!"r".equals(mode))throw new SecurityException("Read only");return ParcelFileDescriptor.open(file(u),ParcelFileDescriptor.MODE_READ_ONLY);}
    @Override public String getType(Uri u){file(u);return "application/vnd.android.package-archive";}
    @Override public Cursor query(Uri u,String[] projection,String selection,String[] args,String sort){File f=file(u);String[] columns=projection==null?new String[]{"_display_name","_size"}:projection;MatrixCursor c=new MatrixCursor(columns);MatrixCursor.RowBuilder row=c.newRow();for(String col:columns)row.add("_display_name".equals(col)?f.getName():"_size".equals(col)?f.length():null);return c;}
    @Override public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    @Override public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
    @Override public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
}

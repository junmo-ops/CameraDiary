package local.cameradiary;
import android.content.*; import android.database.*; import android.net.Uri; import android.os.ParcelFileDescriptor; import android.provider.OpenableColumns; import java.io.*;
public class CaptureProvider extends ContentProvider {
 public boolean onCreate(){return true;}
 private boolean shared(Uri u){return !u.getPathSegments().isEmpty()&&"share".equals(u.getPathSegments().get(0));}
 private File file(Uri u){if(shared(u)){String leaf=u.getLastPathSegment();if(u.getPathSegments().size()!=2||leaf==null||!leaf.matches("[a-f0-9-]{36}\\.(jpg|mp4|m4a)"))throw new IllegalArgumentException();return new File(new File(getContext().getFilesDir(),"album"),leaf);}if(u.getPathSegments().size()!=1)throw new IllegalArgumentException();String n=u.getLastPathSegment();if(n==null||!n.matches("[a-f0-9-]{36}\\.(jpg|mp4)"))throw new IllegalArgumentException();return new File(getContext().getCacheDir(),n);}
 public ParcelFileDescriptor openFile(Uri u,String mode)throws FileNotFoundException{if(shared(u)&&!"r".equals(mode))throw new SecurityException("read only");return ParcelFileDescriptor.open(file(u),ParcelFileDescriptor.parseMode(mode));}
 public String getType(Uri u){return file(u).getName().endsWith(".jpg")?"image/jpeg":file(u).getName().endsWith(".m4a")?"audio/mp4":"video/mp4";}
 public Cursor query(Uri u,String[] p,String s,String[] a,String o){File f=file(u);if(p==null)p=new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE};MatrixCursor c=new MatrixCursor(p);MatrixCursor.RowBuilder r=c.newRow();for(String k:p)r.add(k.equals(OpenableColumns.SIZE)?f.length():k.equals(OpenableColumns.DISPLAY_NAME)?f.getName():null);return c;}
 public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();} public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
}

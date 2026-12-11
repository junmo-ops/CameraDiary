package local.cameradiary;
import android.graphics.*;
import android.media.ExifInterface;
import java.io.*;
import java.nio.file.*;

final class Watermark {
 static void apply(File f,String text,int corner)throws IOException{
 BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;BitmapFactory.decodeFile(f.getPath(),o);
 if(o.outWidth<=0)throw new IOException();
 o.inSampleSize=1;while(Math.max(o.outWidth,o.outHeight)/o.inSampleSize>3000)o.inSampleSize*=2;
 o.inJustDecodeBounds=false;o.inMutable=true;Bitmap src=BitmapFactory.decodeFile(f.getPath(),o);if(src==null)throw new IOException();
 ExifInterface ex=new ExifInterface(f.getPath());int orient=ex.getAttributeInt(ExifInterface.TAG_ORIENTATION,1);
 Matrix m=new Matrix();if(orient==3||orient==4)m.setRotate(180);if(orient==5||orient==6)m.setRotate(90);if(orient==7||orient==8)m.setRotate(270);if(orient==2||orient==4||orient==5||orient==7)m.postScale(-1,1);
 Bitmap rotated=Bitmap.createBitmap(src,0,0,src.getWidth(),src.getHeight(),m,true); Bitmap b=rotated.isMutable()?rotated:rotated.copy(Bitmap.Config.ARGB_8888,true);
 Paint p=new Paint(1);float w=b.getWidth(),h=b.getHeight();p.setColor(-1);p.setTextSize(Math.max(12,Math.min(w,h)/27));if(p.measureText(text)>w*.9f)p.setTextSize(p.getTextSize()*w*.9f/p.measureText(text));p.setShadowLayer(4,1,2,0xff000000);boolean right=(corner&1)!=0,bottom=(corner&2)!=0;p.setTextAlign(right?Paint.Align.RIGHT:Paint.Align.LEFT);float y=bottom?h*.96f-p.descent():h*.04f-p.ascent();new Canvas(b).drawText(text,right?w*.96f:w*.04f,y,p);
 File temp=File.createTempFile("mark",".jpg",f.getParentFile());try{try(FileOutputStream out=new FileOutputStream(temp)){if(!b.compress(Bitmap.CompressFormat.JPEG,92,out))throw new IOException();}Files.move(temp.toPath(),f.toPath(),StandardCopyOption.REPLACE_EXISTING);}finally{temp.delete();b.recycle();if(rotated!=b)rotated.recycle();if(src!=rotated)src.recycle();}
 }
}

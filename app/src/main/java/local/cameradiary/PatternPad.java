package local.cameradiary;
import android.content.Context;
import android.graphics.*;
import android.view.*;
import java.util.function.Consumer;

final class PatternPad extends View {
 private final Paint paint=new Paint(1);
 private final StringBuilder path=new StringBuilder();
 private final Consumer<String> done;
 PatternPad(Context context,Consumer<String> done){super(context);this.done=done;setContentDescription("九点手势输入区");}
 float unit(){return Math.min(getWidth(),getHeight())/3f;}
 float x(int n){return getWidth()/2f+(n%3-1)*unit();}
 float y(int n){return getHeight()/2f+(n/3-1)*unit();}
 protected void onDraw(Canvas c){for(int i=0;i<9;i++){paint.setColor(path.indexOf(""+i)>=0?0xff177f75:0xff727e82);c.drawCircle(x(i),y(i),unit()/9,paint);}paint.setStrokeWidth(6);for(int k=1;k<path.length();k++){int a=path.charAt(k-1)-48,b=path.charAt(k)-48;paint.setColor(0xff177f75);c.drawLine(x(a),y(a),x(b),y(b),paint);}}
 void hit(float x,float y){for(int i=0;i<9;i++)if(Math.hypot(x-x(i),y-y(i))<unit()*.33 && path.indexOf(""+i)<0)path.append(i);}
 public boolean onTouchEvent(MotionEvent e){int action=e.getActionMasked();if(action==MotionEvent.ACTION_DOWN){getParent().requestDisallowInterceptTouchEvent(true);path.setLength(0);}if(action==MotionEvent.ACTION_CANCEL){path.setLength(0);invalidate();return true;}for(int i=0;i<e.getHistorySize();i++)hit(e.getHistoricalX(i),e.getHistoricalY(i));hit(e.getX(),e.getY());if(action==MotionEvent.ACTION_UP){String s=path.toString();path.setLength(0);getParent().requestDisallowInterceptTouchEvent(false);done.accept(s);}invalidate();return true;}
}

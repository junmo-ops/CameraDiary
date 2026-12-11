package local.cameradiary;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.hardware.Camera;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.UUID;

@SuppressWarnings("deprecation")
public final class PhotoActivity extends Activity implements SurfaceHolder.Callback {
    static final int[] BURST_COUNTS={2,3,5,10};
    static final int[] BURST_INTERVALS={1,2,3,5,10,30};

    static int burstPreference(android.content.SharedPreferences preferences, String key, int fallback, int[] allowed) {
        int value=preferences.getInt(key,fallback);
        for(int option:allowed) if(value==option)return value;
        return fallback;
    }

    private int burstCount;
    private int burstInterval;
    private Camera camera;
    private SurfaceHolder preview;
    private TextView status;
    private Button shutter;
    private Button cancel;
    private Button burst;
    private Button quickBurst;
    private boolean rapidSequence;
    private Button switchCamera;
    private Button review;
    private String latestPhoto;
    private String locationStamp;
    private int frontId = -1;
    private int rearId = -1;
    private int selectedId = -1;
    private int remainingShots;
    private CountDownTimer timer;
    private boolean resumed;
    private boolean requestingPermission;
    private boolean visibleSurface;
    private boolean shooting;
    private boolean saved;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        String address=getIntent().getStringExtra("address");
        String coordinate=getIntent().getStringExtra("coordinate");
        locationStamp=((address==null?"":address)+" "+(coordinate==null?"":coordinate)).trim();
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        status = new TextView(this);
        status.setText("正在准备相机预览");
        layout.addView(status);
        SurfaceView surface = new SurfaceView(this);
        layout.addView(surface,new LinearLayout.LayoutParams(-1,0,1));
        preview = surface.getHolder();
        preview.addCallback(this);
        shutter = new Button(this);
        shutter.setText("拍照");
        shutter.setEnabled(false);
        shutter.setOnClickListener(view -> begin(1,false));
        layout.addView(shutter);
        android.content.SharedPreferences settings=getSharedPreferences("settings",MODE_PRIVATE);
        burstCount=burstPreference(settings,"burstCount",3,BURST_COUNTS);
        burstInterval=burstPreference(settings,"burstInterval",2,BURST_INTERVALS);
        burst = new Button(this);
        burst.setText("定时连拍 "+burstCount+" 张");
        burst.setEnabled(false);
        burst.setOnClickListener(view -> begin(burstCount,false));
        layout.addView(burst);
        quickBurst = new Button(this);
        quickBurst.setText("一键连拍 "+burstCount+" 张");
        quickBurst.setEnabled(false);
        quickBurst.setOnClickListener(view -> begin(burstCount,true));
        layout.addView(quickBurst);
        switchCamera = new Button(this);
        switchCamera.setText("切换前后摄像头");
        switchCamera.setEnabled(false);
        switchCamera.setOnClickListener(view -> switchLens());
        layout.addView(switchCamera);
        if (state != null) selectedId = state.getInt("cameraId", -1);
        cancel = new Button(this);
        cancel.setText("停止剩余拍摄");
        cancel.setEnabled(false);
        cancel.setOnClickListener(view -> cancelTimer());
        layout.addView(cancel);
        review = new Button(this);
        review.setText("查看最新照片");
        review.setEnabled(false);
        review.setOnClickListener(view -> {
            if (latestPhoto == null || shooting || remainingShots > 0) return;
            setResult(RESULT_OK,new android.content.Intent().putExtra("reviewPhoto",latestPhoto));
            finish();
        });
        layout.addView(review);
        if (state != null) {
            latestPhoto = state.getString("latestPhoto");
            if (latestPhoto != null) {
                saved = true;
                setResult(RESULT_OK);
                updateReview();
            }
        }
        Button exit = new Button(this);
        exit.setText("返回");
        exit.setOnClickListener(view -> finish());
        layout.addView(exit);
        setContentView(layout);
        if (checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED) {
            requestingPermission=true;
            requestPermissions(new String[]{Manifest.permission.CAMERA},1);
        }
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putInt("cameraId", selectedId);
        state.putString("latestPhoto", latestPhoto);
    }

    private void switchLens() {
        if (!resumed || !hasWindowFocus() || shooting || timer!=null || remainingShots!=0) return;
        if (frontId<0 || rearId<0) return;
        int previous=selectedId;
        selectedId=selectedId==rearId?frontId:rearId;
        release();
        open();
        if (camera==null && previous>=0) {
            selectedId=previous;
            open();
            if (camera!=null) status.setText("切换失败，已恢复原镜头");
        }
    }

    private void updateSwitch() {
        switchCamera.setEnabled(camera!=null && !shooting && timer==null && remainingShots==0 &&
            frontId>=0 && rearId>=0);
    }

    @Override protected void onResume() {
        super.onResume();
        resumed = true;
        open();
    }

    @Override protected void onPause() {
        resumed = false;
        release();
        // A backgrounded preview must be opened again through Home's normal entry.
        if (!requestingPermission && !isChangingConfigurations()) finish();
        super.onPause();
    }

    @Override public void surfaceCreated(SurfaceHolder holder) {
        visibleSurface = true;
        open();
    }

    @Override public void surfaceChanged(SurfaceHolder holder,int format,int width,int height) {}

    @Override public void surfaceDestroyed(SurfaceHolder holder) {
        visibleSurface = false;
        release();
    }

    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] grants) {
        super.onRequestPermissionsResult(request,permissions,grants);
        if (request!=1) return;
        requestingPermission=false;
        if (grants.length>0 && grants[0]==PackageManager.PERMISSION_GRANTED) open();
        else status.setText("未授予相机权限");
    }

    private void open() {
        if (!resumed || !visibleSurface || camera!=null ||
            checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED) return;
        try {
            Camera.CameraInfo info = new Camera.CameraInfo();
            rearId = -1;
            frontId = -1;
            for (int i=0;i<Camera.getNumberOfCameras();i++) {
                Camera.getCameraInfo(i,info);
                if (info.facing==Camera.CameraInfo.CAMERA_FACING_BACK && rearId<0) rearId=i;
                if (info.facing==Camera.CameraInfo.CAMERA_FACING_FRONT && frontId<0) frontId=i;
            }
            if (selectedId<0 || (selectedId!=rearId && selectedId!=frontId)) {
                selectedId=rearId>=0?rearId:frontId;
            }
            if (selectedId<0) throw new IOException("No supported camera");
            Camera.getCameraInfo(selectedId,info);
            camera=Camera.open(selectedId);
            int rotation=getWindowManager().getDefaultDisplay().getRotation();
            int degrees=rotation==Surface.ROTATION_90?90:rotation==Surface.ROTATION_180?180:
                rotation==Surface.ROTATION_270?270:0;
            boolean front=info.facing==Camera.CameraInfo.CAMERA_FACING_FRONT;
            int previewOrientation=front?(360-(info.orientation+degrees)%360)%360:
                (info.orientation-degrees+360)%360;
            camera.setDisplayOrientation(previewOrientation);
            Camera.Parameters settings=camera.getParameters();
            settings.setRotation((info.orientation+(front?-degrees:degrees)+360)%360);
            java.util.List<String> modes=settings.getSupportedFocusModes();
            if(modes!=null&&modes.contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE))
                settings.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE);
            camera.setParameters(settings);
            camera.setPreviewDisplay(preview);
            camera.startPreview();
            switchCamera.setText(front?"切换到后置摄像头":"切换到前置摄像头");
            if (frontId<0 || rearId<0) switchCamera.setText(front?"当前为前置摄像头":"当前为后置摄像头");
            cancelTimer();
        } catch(IOException|RuntimeException error) {
            release();
            status.setText("无法启动相机，可返回使用系统相机");
        }
    }

    private void begin(int count, boolean rapid) {
        if (!resumed || !hasWindowFocus() || camera==null || shooting || timer!=null) return;
        remainingShots = count;
        rapidSequence = rapid;
        review.setEnabled(false);
        int delay=getSharedPreferences("settings",MODE_PRIVATE).getInt("photoDelay",0);
        scheduleShot(rapid ? 0 : delay);
    }

    private void scheduleShot(int delay) {
        if (delay<=0) {capture();return;}
        scheduleAfter(delay*1000L);
    }

    private void scheduleAfter(long milliseconds) {
        shutter.setEnabled(false);
        burst.setEnabled(false);
        quickBurst.setEnabled(false);
        switchCamera.setEnabled(false);
        cancel.setEnabled(true);
        timer=new CountDownTimer(milliseconds,200) {
            @Override public void onTick(long left) {
                status.setText(((left+999)/1000)+" 秒后拍照 · 剩余 "+remainingShots+" 张");
            }
            @Override public void onFinish() {
                timer=null;
                if (hasWindowFocus()) capture();
                else cancelTimer();
            }
        }.start();
    }

    private void capture() {
        if (!resumed || camera==null || !visibleSurface || !hasWindowFocus()) return;
        if (remainingShots<=0) return;
        remainingShots--;
        shooting=true;
        shutter.setEnabled(false);
        burst.setEnabled(false);
        quickBurst.setEnabled(false);
        switchCamera.setEnabled(false);
        cancel.setEnabled(remainingShots>0);
        status.setText("正在保存照片");
        try {
            camera.takePicture(null,null,(jpeg,source)->{
                if(camera!=source || !resumed) return;
                boolean stored=save(jpeg);
                shooting=false;
                try {
                    source.startPreview();
                    if(stored && remainingShots>0 && hasWindowFocus()) {
                        if(rapidSequence) scheduleAfter(750);
                        else scheduleShot(burstInterval);
                    }
                    else {
                        remainingShots=0;
                        shutter.setEnabled(true);
                        burst.setEnabled(true);
                        quickBurst.setEnabled(true);
                        cancel.setEnabled(false);
                        updateSwitch();
                        updateReview();
                    }
                } catch(RuntimeException error){
                    release();
                    status.setText("预览已停止，请重新打开相机");
                }
            });
        } catch(RuntimeException error) {
            release();
            status.setText("拍照失败，请重新打开相机");
        }
    }

    private boolean save(byte[] jpeg) {
        File temporary=null;
        try {
            if(jpeg==null||jpeg.length==0)throw new IOException("No image");
            File album=new File(getFilesDir(),"album");
            if(!album.isDirectory()&&!album.mkdirs())throw new IOException("No album");
            String name=UUID.randomUUID()+".jpg";
            temporary=new File(getCacheDir(),name);
            try(FileOutputStream output=new FileOutputStream(temporary)){output.write(jpeg);}
            android.content.SharedPreferences preferences=getSharedPreferences("settings",MODE_PRIVATE);
            String stamp=preferences.getBoolean("stamp",false)?
                android.text.format.DateFormat.format("yyyy-MM-dd HH:mm",System.currentTimeMillis()).toString():"";
            stamp=String.join(" ",java.util.Arrays.asList(stamp,locationStamp,preferences.getString("note",""))
                .stream().filter(part->!part.isEmpty()).collect(java.util.stream.Collectors.toList()));
            boolean marked=true;
            if(!stamp.isEmpty()) {
                try {Watermark.apply(temporary,stamp,preferences.getInt("corner",0));}
                catch(IOException|RuntimeException failure){marked=false;}
            }
            if(!temporary.renameTo(new File(album,name)))throw new IOException("Cannot store photo");
            latestPhoto=name;
            saved=true;
            setResult(RESULT_OK);
            status.setText(marked?"照片已保存":"已保存原图，水印添加失败");
            return true;
        } catch(IOException|RuntimeException error) {
            status.setText("照片保存失败");
            return false;
        } finally {
            if(temporary!=null)temporary.delete();
        }
    }

    private void cancelTimer() {
        remainingShots=0;
        if(timer!=null)timer.cancel();
        timer=null;
        cancel.setEnabled(false);
        shutter.setEnabled(camera!=null && !shooting);
        burst.setEnabled(camera!=null && !shooting);
        quickBurst.setEnabled(camera!=null && !shooting);
        updateSwitch();
        updateReview();
        if(camera!=null&&!shooting)status.setText(saved?"照片已保存，可以继续拍照":"取景完成，点按拍照");
    }

    private void updateReview() {
        review.setEnabled(latestPhoto!=null && !shooting && timer==null && remainingShots==0);
        if (latestPhoto==null || latestPhoto.equals(review.getTag())) return;
        File photo=new File(new File(getFilesDir(),"album"),latestPhoto);
        android.graphics.BitmapFactory.Options options=new android.graphics.BitmapFactory.Options();
        options.inJustDecodeBounds=true;
        android.graphics.BitmapFactory.decodeFile(photo.getPath(),options);
        options.inSampleSize=1;
        while(Math.max(options.outWidth,options.outHeight)/options.inSampleSize>160)
            options.inSampleSize*=2;
        options.inJustDecodeBounds=false;
        android.graphics.Bitmap thumbnail=android.graphics.BitmapFactory.decodeFile(photo.getPath(),options);
        if(thumbnail==null)return;
        int size=Math.round(36*getResources().getDisplayMetrics().density);
        android.graphics.drawable.Drawable drawable=new android.graphics.drawable.BitmapDrawable(getResources(),thumbnail);
        drawable.setBounds(0,0,size,size);
        review.setCompoundDrawablesRelative(drawable,null,null,null);
        review.setCompoundDrawablePadding(size/4);
        review.setTag(latestPhoto);
    }

    private void release() {
        Camera active=camera;
        camera=null;
        shooting=false;
        cancelTimer();
        if (active!=null) active.release();
    }
}

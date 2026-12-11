package local.cameradiary;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.hardware.Camera;
import android.media.CamcorderProfile;
import android.media.MediaRecorder;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.Chronometer;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.io.IOException;
import java.util.UUID;

@SuppressWarnings("deprecation")
public final class VideoCaptureActivity extends Activity implements SurfaceHolder.Callback {
    private Camera camera;
    private MediaRecorder recorder;
    private SurfaceHolder preview;
    private TextView status;
    private Chronometer clock;
    private Button record;
    private Button review;
    private String lastSavedVideo;
    private Button switchCamera;
    private Button torchButton;
    private int torchCameraId=-1;
    private File output;
    private boolean resumed;
    private boolean surfaceReady;
    private boolean requestingPermission;
    private boolean recording;
    private int savedClips;
    private long sessionStartedAt;
    private long segmentMillis;
    private final android.os.Handler handler=new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable rotateFile=this::rotateFile;
    private boolean cameraUnlocked;
    private int cameraId=-1;
    private int rearId=-1;
    private String recordDirection;
    private boolean recordMirror;
    private int frontId=-1;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        int minutes=getSharedPreferences("settings",MODE_PRIVATE).getInt("videoMinutes",0);
        segmentMillis=(minutes==5||minutes==10||minutes==20)?minutes*60_000L:0;
        recordMirror=getSharedPreferences("settings",MODE_PRIVATE).getBoolean("recordMirror",false);
        recordDirection=getSharedPreferences("settings",MODE_PRIVATE).getString("recordDirection","portrait");
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE |
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        status = new TextView(this);
        status.setText("正在准备录像预览");
        root.addView(status);
        clock = new Chronometer(this);
        root.addView(clock);
        SurfaceView surface = new SurfaceView(this);
        root.addView(surface,new LinearLayout.LayoutParams(-1,0,1));
        record = new Button(this);
        record.setText("开始录像");
        record.setEnabled(false);
        record.setOnClickListener(view -> {
            if(recording){stopRecording();finish();}
            else beginRecording();
        });
        root.addView(record);
        review=new Button(this);
        review.setText("停止并查看");
        review.setVisibility(android.view.View.GONE);
        review.setOnClickListener(view -> {
            if(!recording)return;
            stopRecording();
            if(lastSavedVideo!=null)
                setResult(RESULT_OK,new Intent().putExtra("savedVideoCount",savedClips)
                    .putExtra("reviewVideo",lastSavedVideo));
            finish();
        });
        root.addView(review);
        switchCamera=new Button(this);
        switchCamera.setText("切换摄像头");
        switchCamera.setEnabled(false);
        switchCamera.setOnClickListener(view -> switchLens());
        root.addView(switchCamera);
        torchButton=new Button(this);
        torchButton.setText("闪光灯关");
        torchButton.setEnabled(false);
        torchButton.setOnClickListener(view -> toggleTorch());
        root.addView(torchButton);
        if(state!=null)cameraId=state.getInt("cameraId",-1);
        Button back = new Button(this);
        back.setText("返回");
        back.setOnClickListener(view -> {stopRecording();finish();});
        root.addView(back);
        preview = surface.getHolder();
        preview.addCallback(this);
        setContentView(root);
        if (checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED ||
            checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED) {
            requestingPermission = true;
            requestPermissions(new String[]{Manifest.permission.CAMERA,Manifest.permission.RECORD_AUDIO},1);
        }
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putInt("cameraId",cameraId);
    }

    private void switchLens() {
        if (!resumed || !hasWindowFocus() || camera==null || frontId<0 || rearId<0) return;
        int previous=cameraId;
        int next=cameraId==frontId?rearId:frontId;
        boolean restartRecording=recording;
        if (restartRecording) {
            int before=savedClips;
            stopRecording();
            if (savedClips==before) {
                finish();
                return;
            }
        }
        closeCamera();
        torchCameraId=-1;
        cameraId=next;
        openPreview();
        if (camera==null) {
            cameraId=previous;
            openPreview();
            if (camera!=null) {
                android.widget.Toast.makeText(this,"镜头切换失败，已恢复原镜头",0).show();
            }
        }
        if (restartRecording) {
            if (camera!=null) beginRecording();
            if (!recording) finish();
        }
    }

    private void toggleTorch() {
        if (!resumed || !hasWindowFocus() || camera==null || recording || recorder!=null) return;
        try {
            Camera.Parameters parameters=camera.getParameters();
            java.util.List<String> modes=parameters.getSupportedFlashModes();
            if (modes==null || !modes.contains(Camera.Parameters.FLASH_MODE_TORCH) ||
                !modes.contains(Camera.Parameters.FLASH_MODE_OFF)) return;
            boolean enable=!Camera.Parameters.FLASH_MODE_TORCH.equals(parameters.getFlashMode());
            parameters.setFlashMode(enable?Camera.Parameters.FLASH_MODE_TORCH:Camera.Parameters.FLASH_MODE_OFF);
            camera.setParameters(parameters);
            updateTorch();
            if ((torchCameraId==cameraId)!=enable)
                android.widget.Toast.makeText(this,"闪光灯未切换",0).show();
        } catch (RuntimeException error) {
            updateTorch();
            android.widget.Toast.makeText(this,"无法切换闪光灯",0).show();
        }
    }

    private void updateTorch() {
        try {
            Camera.Parameters parameters=camera.getParameters();
            java.util.List<String> modes=parameters.getSupportedFlashModes();
            boolean supported=modes!=null && modes.contains(Camera.Parameters.FLASH_MODE_TORCH) &&
                modes.contains(Camera.Parameters.FLASH_MODE_OFF);
            boolean enabled=Camera.Parameters.FLASH_MODE_TORCH.equals(parameters.getFlashMode());
            if (enabled) torchCameraId=cameraId;
            else if (torchCameraId==cameraId) torchCameraId=-1;
            torchButton.setText(!supported?"当前镜头不支持常亮":enabled?"闪光灯开":"闪光灯关");
            torchButton.setEnabled(supported);
        } catch (RuntimeException error) {
            torchButton.setText("闪光灯不可用");
            torchButton.setEnabled(false);
        }
    }

    private void restoreTorch() {
        if (torchCameraId!=cameraId) return;
        try {
            Camera.Parameters parameters=camera.getParameters();
            java.util.List<String> modes=parameters.getSupportedFlashModes();
            if (modes!=null && modes.contains(Camera.Parameters.FLASH_MODE_TORCH)) {
                parameters.setFlashMode(Camera.Parameters.FLASH_MODE_TORCH);
                camera.setParameters(parameters);
            }
        } catch (RuntimeException ignored) {
            // A reopened lens may report different capabilities.
        }
    }

    @Override protected void onResume() {
        super.onResume();
        resumed=true;
        openPreview();
    }

    @Override protected void onPause() {
        resumed=false;
        boolean wasRecording=recording;
        stopRecording();
        closeCamera();
        if(wasRecording || (!requestingPermission && !isChangingConfigurations())) finish();
        super.onPause();
    }

    @Override public void surfaceCreated(SurfaceHolder holder) {surfaceReady=true;openPreview();}
    @Override public void surfaceChanged(SurfaceHolder holder,int format,int width,int height) {}
    @Override public void surfaceDestroyed(SurfaceHolder holder) {
        surfaceReady=false;
        stopRecording();
        closeCamera();
    }

    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] grants) {
        super.onRequestPermissionsResult(request,permissions,grants);
        if(request!=1)return;
        requestingPermission=false;
        if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED)
            status.setText("未授予相机权限");
        else openPreview();
    }

    private void openPreview() {
        if(!resumed || !surfaceReady || camera!=null || isFinishing() ||
            checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED) return;
        try {
            Camera.CameraInfo info=new Camera.CameraInfo();
            frontId=-1;
            rearId=-1;
            for(int i=0;i<Camera.getNumberOfCameras();i++){
                Camera.getCameraInfo(i,info);
                if(info.facing==Camera.CameraInfo.CAMERA_FACING_BACK && rearId<0)rearId=i;
                if(info.facing==Camera.CameraInfo.CAMERA_FACING_FRONT && frontId<0)frontId=i;
            }
            if(cameraId<0 || (cameraId!=rearId && cameraId!=frontId))
                cameraId=rearId>=0?rearId:frontId;
            if(cameraId<0)throw new IOException("No supported camera");
            Camera.getCameraInfo(cameraId,info);
            boolean front=info.facing==Camera.CameraInfo.CAMERA_FACING_FRONT;
            int rotation=getWindowManager().getDefaultDisplay().getRotation();
            int degrees=displayDegrees(rotation);
            int previewAngle=front?(360-(info.orientation+degrees)%360)%360:
                (info.orientation-degrees+360)%360;
            camera=Camera.open(cameraId);
            camera.setDisplayOrientation(previewAngle);
            camera.setPreviewDisplay(preview);
            camera.startPreview();
            restoreTorch();
            updateTorch();
            status.setText(front?"前置录像预览已就绪":"后置录像预览已就绪");
            switchCamera.setText(front?"切换到后置摄像头":"切换到前置摄像头");
            switchCamera.setEnabled(frontId>=0 && rearId>=0);
            record.setEnabled(true);
        } catch(IOException|RuntimeException failure) {
            closeCamera();
            status.setText("无法启动相机");
        }
    }

    private static int displayDegrees(int rotation) {
        switch(rotation){
            case android.view.Surface.ROTATION_90: return 90;
            case android.view.Surface.ROTATION_180: return 180;
            case android.view.Surface.ROTATION_270: return 270;
            default: return 0;
        }
    }

    private void beginRecording() {
        if(!resumed || !surfaceReady || !hasWindowFocus() || camera==null || recording)return;
        boolean withAudio=checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED;
        try {
            android.content.SharedPreferences settings=getSharedPreferences("settings",MODE_PRIVATE);
            boolean high=settings.getBoolean("hd",true);
            String resolution=settings.getString("recordResolution","auto");
            int requested;
            switch(resolution){
                case "480": requested=CamcorderProfile.QUALITY_480P;break;
                case "720": requested=CamcorderProfile.QUALITY_720P;break;
                case "1080": requested=CamcorderProfile.QUALITY_1080P;break;
                default: requested=-1;
            }
            boolean useRequested=requested>=0 && CamcorderProfile.hasProfile(cameraId,requested);
            CamcorderProfile profile=CamcorderProfile.get(cameraId,useRequested?requested:
                high?CamcorderProfile.QUALITY_HIGH:CamcorderProfile.QUALITY_LOW);
            if(profile==null)throw new IOException("No recording profile");
            boolean highFrameRate=settings.getBoolean("recordHighFrameRate",false);
            if(highFrameRate && profile.videoFrameRate<60) profile=preferSixtyFps(profile);
            int compression=settings.getInt("recordCompression",0);
            int targetBitRate=videoBitRate(profile.videoBitRate,compression);
            boolean stabilize=settings.getBoolean("recordStabilization",false);
            boolean stabilizationActive=false;
            if(stabilize){
                try{
                    Camera.Parameters parameters=camera.getParameters();
                    if(parameters.isVideoStabilizationSupported()){
                        parameters.setVideoStabilization(true);
                        camera.setParameters(parameters);
                        stabilizationActive=camera.getParameters().getVideoStabilization();
                    }
                }catch(RuntimeException ignored){
                    // Vendor camera drivers may reject stabilization on some lenses.
                }
            }
            output=new File(getCacheDir(),UUID.randomUUID()+".mp4");
            recorder=new MediaRecorder();
            camera.unlock();
            cameraUnlocked=true;
            recorder.setCamera(camera);
            if(withAudio) recorder.setAudioSource(MediaRecorder.AudioSource.CAMCORDER);
            recorder.setVideoSource(MediaRecorder.VideoSource.CAMERA);
            if(withAudio) recorder.setProfile(profile);
            else {
                recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
                recorder.setVideoEncoder(profile.videoCodec);
                recorder.setVideoSize(profile.videoFrameWidth,profile.videoFrameHeight);
                recorder.setVideoFrameRate(profile.videoFrameRate);
            }
            recorder.setVideoEncodingBitRate(targetBitRate);
            Camera.CameraInfo info=new Camera.CameraInfo();
            Camera.getCameraInfo(cameraId,info);
            boolean nativeLandscape=profile.videoFrameWidth>=profile.videoFrameHeight;
            int orientation;
            switch(recordDirection){
                case "landscape": orientation=nativeLandscape?0:270;break;
                case "reverseLandscape": orientation=nativeLandscape?180:90;break;
                default: orientation=nativeLandscape?info.orientation:0;
            }
            recorder.setOrientationHint(orientation);
            recorder.setPreviewDisplay(preview.getSurface());
            recorder.setOutputFile(output.getPath());
            recorder.setOnErrorListener((source,what,extra)->{
                if(source!=recorder)return;
                stopRecording();
                finish();
            });
            recorder.prepare();
            recorder.start();
            recording=true;
            torchButton.setEnabled(false);
            switchCamera.setEnabled(frontId>=0 && rearId>=0);
            String mode=(withAudio?"正在录像":"正在录像 · 无声")+" · "+
                profile.videoFrameWidth+"×"+profile.videoFrameHeight+" · "+profile.videoFrameRate+" 帧/秒";
            if(targetBitRate<profile.videoBitRate)mode+=String.format(java.util.Locale.getDefault(),
                " · 目标 %.1f Mbps",targetBitRate/1_000_000.0);
            if(highFrameRate && profile.videoFrameRate<60)mode+=" · 60 帧/秒不可用";
            if(requested>=0&&!useRequested)mode+=" · 所选分辨率不可用";
            if(stabilize)mode+=stabilizationActive?" · 防抖已启用":" · 防抖不可用";
            status.setText(segmentMillis>0||savedClips>0?mode+" · 第 "+(savedClips+1)+" 段":mode);
            if(segmentMillis>0)handler.postDelayed(rotateFile,segmentMillis);
            if (sessionStartedAt==0) sessionStartedAt=SystemClock.elapsedRealtime();
            clock.setBase(sessionStartedAt);
            clock.start();
            record.setText("停止并保存");
            review.setVisibility(android.view.View.VISIBLE);
        }catch(IOException|RuntimeException failure){
            stopRecording();
            closeCamera();
            status.setText("无法开始录像，请返回后重试");
        }
    }

    private static int videoBitRate(int recommended,int compression) {
        if(compression!=1 && compression!=2)return recommended;
        int percent=compression==1?75:50;
        return (int)Math.min(recommended,Math.max(128_000,recommended*(long)percent/100));
    }

    private CamcorderProfile preferSixtyFps(CamcorderProfile fallback) {
        // Standard profiles preserve the normal timeline and audio.
        // High-speed profiles can require a separate capture session and encode slow motion.
        int[] normalProfiles={CamcorderProfile.QUALITY_LOW,CamcorderProfile.QUALITY_HIGH,
            CamcorderProfile.QUALITY_480P,CamcorderProfile.QUALITY_720P,CamcorderProfile.QUALITY_1080P,
            CamcorderProfile.QUALITY_2160P};
        CamcorderProfile best=fallback;
        for(int quality:normalProfiles){
            if(!CamcorderProfile.hasProfile(cameraId,quality)) continue;
            CamcorderProfile candidate=CamcorderProfile.get(cameraId,quality);
            if(candidate==null || candidate.videoFrameWidth!=fallback.videoFrameWidth ||
                candidate.videoFrameHeight!=fallback.videoFrameHeight || candidate.videoFrameRate<60) continue;
            if(best==fallback || candidate.videoFrameRate<best.videoFrameRate) best=candidate;
        }
        return best;
    }

    private void rotateFile() {
        if (!recording || !resumed || !surfaceReady || !hasWindowFocus()) {
            stopRecording();
            finish();
            return;
        }
        int before=savedClips;
        stopRecording();
        closeCamera();
        if (before==savedClips) {
            finish();
            return;
        }
        openPreview();
        if (camera!=null) beginRecording();
        if (!recording) finish();
    }

    private void stopRecording() {
        handler.removeCallbacks(rotateFile);
        boolean finalized=false;
        MediaRecorder active=recorder;
        recorder=null;
        if(active!=null){
            try{
                if(recording){
                    active.stop();
                    finalized=output!=null && output.length()>0;
                }
            }catch(RuntimeException ignored){
                // MediaRecorder rejects clips interrupted before it can finalize.
            }finally{
                active.release();
                recording=false;
            }
        }
        clock.stop();
        review.setVisibility(android.view.View.GONE);
        if(output==null)return;
        if(finalized) {
            if(recordMirror){
                try {VideoMirror.apply(output);}
                catch(IOException error){
                    android.widget.Toast.makeText(this,"未能添加镜像，已保留录像",1).show();
                }
            }
            File album=new File(getFilesDir(),"album");
            File target=new File(album,output.getName());
            if ((album.isDirectory() || album.mkdirs()) && !target.exists() && output.renameTo(target)) {
                savedClips++;
                lastSavedVideo=target.getName();
                setResult(RESULT_OK,new Intent().putExtra("savedVideoCount",savedClips));
            } else {
                android.widget.Toast.makeText(this,"录像保存失败，文件暂留在应用缓存",1).show();
            }
        }else{
            output.delete();
            if(active!=null) android.widget.Toast.makeText(this,"未保存有效录像",0).show();
        }
        output=null;
    }

    private void closeCamera() {
        if(camera!=null){
            if(cameraUnlocked){
                try{camera.lock();}catch(RuntimeException ignored){}
            }
            camera.release();
            camera=null;
        }
        cameraUnlocked=false;
        record.setEnabled(false);
        switchCamera.setEnabled(false);
        torchButton.setEnabled(false);
    }
}

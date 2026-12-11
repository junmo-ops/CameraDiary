package local.cameradiary;
import android.Manifest; import android.app.*; import android.content.*; import android.content.pm.PackageManager; import android.graphics.*; import android.media.MediaRecorder; import android.net.Uri; import android.os.Bundle; import android.provider.MediaStore; import android.view.*; import android.widget.*; import java.io.*; import java.util.*;
public class Home extends Activity {
 LinearLayout box; File album,trash,pending,audio; MediaRecorder recorder; VideoPlayerView player; AudioPlayerView audioPlayer; int page;
 public void onCreate(Bundle b){super.onCreate(b); getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE); album=dir("album");trash=dir("trash");if(b!=null && b.getString("capture")!=null)pending=new File(getCacheDir(),b.getString("capture"));if(b!=null){captureCoordinate=b.getString("captureCoordinate","");captureAddress=b.getString("captureAddress","");}if(b!=null && b.getString("export")!=null){String n=b.getString("export");if(n.matches("[a-f0-9-]{36}\\.(jpg|mp4|m4a)"))exportSource=new File(album,n);}unlocked=!prefs().getBoolean("protectStart",true);
     if(b!=null) backupSelection=b.getStringArrayList("backupSelection");
     shortcutMode=b==null?shortcutFrom(getIntent()):b.getString("shortcutMode");
     home();
     if(b!=null && page==0) inAppPhoto=b.getBoolean("inAppPhoto");
 }
 boolean unlocked,mediaOpen;
 boolean needsMedia(){return prefs().contains("pattern")&&prefs().getBoolean("protectMedia",false)&&!mediaOpen;}
 void mediaGate(Runnable next){challenge("媒体文件保护",()->{mediaOpen=true;next.run();});}
 void protection(){if(!prefs().contains("pattern")){enroll();return;}challenge("验证手势以管理保护设置",this::protectionOptions);}
 void protectionOptions(){layout("手势密码",15);
 String[] names={"媒体文件保护","应用启动保护","全局保护"};String[] keys={"protectMedia","protectStart","protectGlobal"};
 for(int i=0;i<keys.length;i++){String key=keys[i];CheckBox c=new CheckBox(this);c.setText(names[i]);c.setChecked(prefs().getBoolean(key,i!=0));box.addView(c);c.setOnCheckedChangeListener((v,on)->prefs().edit().putBoolean(key,on).apply());}
 btn("更改手势密码",this::enroll);btn("关闭手势密码保护",()->new AlertDialog.Builder(this).setMessage("关闭手势密码保护？").setNegativeButton("取消",null).setPositiveButton("关闭",(d,w)->{prefs().edit().remove("pattern").remove("salt").remove("retry").remove("fail").apply();home();}).show());btn("返回",this::settings);}

 String mediaFilter="";
 File exportSource;
 void mediaEntry(){if(locked()){gate();return;}if(needsMedia()){mediaGate(this::mediaEntry);return;}layout("证据文件浏览",9);String[] labels={"图片","视频","音频"};String[] types={".jpg",".mp4",".m4a"};for(int i=0;i<3;i++){final String type=types[i];File[] files=album.listFiles((d,n)->n.endsWith(type));btn(labels[i]+"  ("+(files==null?0:files.length)+")",()->{mediaFilter=type;list(false);});}btn("回收站",()->list(true));TextView hint=new TextView(this);hint.setText("文件存储路径\n"+album.getAbsolutePath()+"\n文件保存在本机。打开单个文件后可另存备份。");box.addView(hint);btn("返回首页",this::home);}
 void exportFile(File f){String n=f.getName();Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(n.endsWith(".jpg")?"image/jpeg":n.endsWith(".mp4")?"video/mp4":"audio/mp4").putExtra(Intent.EXTRA_TITLE,n);exportSource=f;try{startActivityForResult(i,12);}catch(ActivityNotFoundException e){exportSource=null;msg("没有可用的文件选择器");}}

 android.content.SharedPreferences prefs(){return getSharedPreferences("settings",MODE_PRIVATE);}
 boolean locked(){return prefs().contains("pattern")&&!unlocked;}
 String hash(String s,String salt){try{javax.crypto.spec.PBEKeySpec spec=new javax.crypto.spec.PBEKeySpec(s.toCharArray(),salt.getBytes("UTF-8"),90000,256);return android.util.Base64.encodeToString(javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded(),2);}catch(Exception e){throw new IllegalStateException(e);}}
 void pad(String title,int page,java.util.function.Consumer<String> fn){layout(title,page);box.addView(new PatternPad(this,fn),-1,(int)(280*getResources().getDisplayMetrics().density));}
 void gate(){challenge("请绘制解锁手势",this::home);}
 void challenge(String title,Runnable next){pad(title,8,s->{long wait=prefs().getLong("retry",0)-System.currentTimeMillis();if(wait>0){msg("请稍后再试");return;}if(hash(s,prefs().getString("salt","")).equals(prefs().getString("pattern",""))){unlocked=true;prefs().edit().remove("fail").remove("retry").apply();next.run();}else{int n=prefs().getInt("fail",0)+1;prefs().edit().putInt("fail",n).putLong("retry",System.currentTimeMillis()+(n>=5?30000:0)).apply();msg("手势不匹配");}});}
 void enroll(){pad("连接至少四个点",7,s->{if(s.length()<4){msg("至少需要四个点");return;}pad("再次绘制相同手势",7,t->{if(!s.equals(t)){msg("两次手势不同");enroll();return;}String salt=UUID.randomUUID().toString();prefs().edit().putString("salt",salt).putString("pattern",hash(t,salt)).apply();unlocked=true;protectionOptions();});});}
 String captureCoordinate="",captureAddress="";
 boolean inAppPhoto;
 android.os.CancellationSignal locationRequest;
 String stampText(){String time=prefs().getBoolean("stamp",false)?android.text.format.DateFormat.format("yyyy-MM-dd HH:mm",System.currentTimeMillis()).toString():"";return String.join(" ",Arrays.asList(time,captureAddress,captureCoordinate,prefs().getString("note","")).stream().filter(part->!part.isEmpty()).collect(java.util.stream.Collectors.toList()));}
 void markSettings(){layout("照片水印设置",10);
 TextView pos=new TextView(this);pos.setText("水印位置");box.addView(pos);Spinner corners=new Spinner(this);corners.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"左上角","右上角","左下角","右下角"}));corners.setSelection(prefs().getInt("corner",0));box.addView(corners);
 TextView content=new TextView(this);content.setText("水印内容");box.addView(content);CheckBox clock=new CheckBox(this);clock.setText("时间");clock.setChecked(prefs().getBoolean("stamp",false));box.addView(clock);
 CheckBox coordinate=new CheckBox(this);
 coordinate.setText("坐标（照片上可见，分享时会随照片发送）");
 coordinate.setChecked(prefs().getBoolean("coordinate",false));
 box.addView(coordinate);
 CheckBox address=new CheckBox(this);
 address.setText("地址（系统查询可能联网，地址会显示在照片上）");
 address.setChecked(prefs().getBoolean("address",false));
 box.addView(address);
 EditText custom=new EditText(this);custom.setHint("自定义");custom.setSingleLine();custom.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(40)});custom.setText(prefs().getString("note",""));box.addView(custom);
 btn("保存",()->{prefs().edit().putString("note",custom.getText().toString().trim()).putBoolean("stamp",clock.isChecked()).putBoolean("coordinate",coordinate.isChecked()).putBoolean("address",address.isChecked()).putInt("corner",corners.getSelectedItemPosition()).apply();settings();});btn("取消",this::settings);}
 void otherSettings(){layout("其他设置",16);String[] keys={"fold","autoVideo","autoAudio"};String[] titles={"媒体文件列表折叠","视频自动播放","音频自动播放"};String[] hints={"证据文件列表按日期折叠","预览视频时自动播放","预览音频时自动播放"};
 for(int i=0;i<keys.length;i++){String key=keys[i];CheckBox c=new CheckBox(this);c.setText(titles[i]);c.setChecked(prefs().getBoolean(key,false));box.addView(c);TextView hint=new TextView(this);hint.setText(hints[i]);box.addView(hint);c.setOnCheckedChangeListener((v,on)->prefs().edit().putBoolean(key,on).apply());}btn("返回",this::settings);}
 private final java.util.concurrent.ExecutorService mediaLoader =
     java.util.concurrent.Executors.newFixedThreadPool(2);

 void mediaRow(LinearLayout parent, File file, boolean inTrash) {
     String name = file.getName();
     boolean photo = name.endsWith(".jpg");
     boolean audioFile = name.endsWith(".m4a");

     LinearLayout row = new LinearLayout(this);
     row.setGravity(Gravity.CENTER_VERTICAL);
     row.setPadding(dp(12), dp(8), dp(12), dp(8));
     android.util.TypedValue background = new android.util.TypedValue();
     getTheme().resolveAttribute(android.R.attr.selectableItemBackground, background, true);
     if (background.resourceId != 0) row.setBackgroundResource(background.resourceId);
     parent.addView(row, -1, -2);

     ImageView thumbnail = new ImageView(this);
     thumbnail.setScaleType(ImageView.ScaleType.CENTER_CROP);
     thumbnail.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
     thumbnail.setImageResource(photo ? android.R.drawable.ic_menu_gallery :
         audioFile ? android.R.drawable.ic_btn_speak_now : android.R.drawable.ic_media_play);
     row.addView(thumbnail, dp(56), dp(56));

     LinearLayout details = new LinearLayout(this);
     details.setOrientation(LinearLayout.VERTICAL);
     details.setPadding(dp(12), 0, 0, 0);
     row.addView(details, new LinearLayout.LayoutParams(0, -2, 1));
     TextView title = new TextView(this);
     title.setText(label(file));
     details.addView(title);
     TextView summary = new TextView(this);
     String size = android.text.format.Formatter.formatShortFileSize(this, file.length());
     summary.setText(size);
     details.addView(summary);

     row.setOnClickListener(v -> view(file, inTrash));
     row.setFocusable(true);
     if (!inTrash) row.setOnLongClickListener(v -> {share(file); return true;});

     mediaLoader.execute(() -> {
         if (!file.isFile()) return;
         Bitmap preview = null;
         long seconds = -1;
         try {
             if (photo) {
                 BitmapFactory.Options options = new BitmapFactory.Options();
                 options.inJustDecodeBounds = true;
                 BitmapFactory.decodeFile(file.getPath(), options);
                 options.inSampleSize = 1;
                 while (Math.max(options.outWidth, options.outHeight) / options.inSampleSize > 192)
                     options.inSampleSize *= 2;
                 options.inJustDecodeBounds = false;
                 preview = BitmapFactory.decodeFile(file.getPath(), options);
             } else {
                 android.media.MediaMetadataRetriever metadata = new android.media.MediaMetadataRetriever();
                 try {
                     metadata.setDataSource(file.getPath());
                     String duration = metadata.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION);
                     if (duration != null) seconds = Long.parseLong(duration) / 1000;
                     if (!audioFile && android.os.Build.VERSION.SDK_INT >= 27) {
                         preview = metadata.getScaledFrameAtTime(-1,
                             android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 144, 144);
                     }
                 } finally {
                     metadata.release();
                 }
             }
         } catch (Exception ignored) {
             // Keep the format icon when the file has no readable preview.
         }
         Bitmap result = preview;
         long duration = seconds;
         runOnUiThread(() -> {
             if (!row.isAttachedToWindow() || isFinishing() || isDestroyed()) return;
             if (result != null) thumbnail.setImageBitmap(result);
             if (duration >= 0) summary.setText(size + "  ·  " +
                 android.text.format.DateUtils.formatElapsedTime(duration));
         });
     });
 }

 @Override protected void onDestroy() {
     cancelPhotoLocation();
     addressLookup.shutdownNow();
     mediaLoader.shutdownNow();
     super.onDestroy();
 }
 void mediaRows(File[] fs,boolean bin){if(!prefs().getBoolean("fold",false)){for(File f:fs)mediaRow(box,f,bin);return;}Map<String,List<File>> days=mediaByDay(fs);for(Map.Entry<String,List<File>> d:days.entrySet()){Button toggle=new Button(this);box.addView(toggle);LinearLayout group=new LinearLayout(this);group.setOrientation(1);group.setVisibility(View.GONE);box.addView(group);String caption=d.getKey()+"  ("+d.getValue().size()+")";toggle.setText("▸ "+caption);toggle.setOnClickListener(v->{boolean open=group.getVisibility()!=View.VISIBLE;if(open&&group.getChildCount()==0)for(File f:d.getValue())mediaRow(group,f,bin);group.setVisibility(open?View.VISIBLE:View.GONE);toggle.setText((open?"▾ ":"▸ ")+caption);});}}
 void settings(){
     layout("拍摄与隐私设置",6);
     btn("拍照设置",this::photoSettings);
     btn("录像设置",this::videoSettings);
     btn("桌面快捷方式",this::shortcutSettings);
     btn("水印设置",this::markSettings);
     btn("其他设置",this::otherSettings);
     btn("手势密码",this::protection);
     btn("返回",this::home);
 }

 private static final int[] PHOTO_DELAY_SECONDS = {0,3,5,10};

 void photoSettings() {
     layout("拍照设置",22);
     TextView label = new TextView(this);
     label.setText("拍照倒计时");
     box.addView(label);
     Spinner delay = new Spinner(this);
     delay.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,
         new String[]{"无倒计时","3 秒","5 秒","10 秒"}));
     for (int i=0;i<PHOTO_DELAY_SECONDS.length;i++)
         if (PHOTO_DELAY_SECONDS[i]==prefs().getInt("photoDelay",0)) delay.setSelection(i);
     box.addView(delay);
     Spinner burstCount=photoNumberSetting("连拍张数","burstCount",3,
         PhotoActivity.BURST_COUNTS," 张");
     Spinner burstInterval=photoNumberSetting("连拍间隔","burstInterval",2,
         PhotoActivity.BURST_INTERVALS," 秒");
     btn("水印设置",this::markSettings);
     btn("保存拍照设置",()->{
         prefs().edit().putInt("photoDelay",PHOTO_DELAY_SECONDS[delay.getSelectedItemPosition()]).putInt("burstCount",PhotoActivity.BURST_COUNTS[burstCount.getSelectedItemPosition()])
             .putInt("burstInterval",PhotoActivity.BURST_INTERVALS[burstInterval.getSelectedItemPosition()])
             .apply();
         settings();
     });
     btn("取消",this::settings);
 }

 private Spinner photoNumberSetting(String label, String key, int fallback, int[] values, String unit) {
     TextView title=new TextView(this);
     title.setText(label);
     box.addView(title);
     Spinner spinner=new Spinner(this);
     spinner.setContentDescription(label);
     String[] labels=new String[values.length];
     for(int i=0;i<values.length;i++) labels[i]=values[i]+unit;
     spinner.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,labels));
     int selected=PhotoActivity.burstPreference(prefs(),key,fallback,values);
     for(int i=0;i<values.length;i++) if(values[i]==selected) spinner.setSelection(i);
     box.addView(spinner);
     return spinner;
 }

 private void startPhoto() {
     if(locked())return;
     layout("拍照取证",23);
     btn("应用内相机",()->{
         home();
         if(page==0 && !locked()) {
             inAppPhoto=true;
             capture(false);
         }
     });
     btn("系统相机",this::openSystemPhoto);
     btn("返回首页",this::home);
 }

 private void startVideo() {
     if(locked())return;
     layout("录像取证",28);
     btn("应用内录像",()->startActivityForResult(new Intent(this,VideoCaptureActivity.class),29));
     btn("系统相机",()->{home();if(page==0)capture(true);});
     btn("返回首页",this::home);
 }

 private void acceptInAppVideo(Intent data) {
     int saved=data==null?0:data.getIntExtra("savedVideoCount",0);
     if(saved<=0){home();return;}
     msg("已保存 "+saved+" 段录像");
     mediaFilter=".mp4";
     openCaptureReview(data.getStringExtra("reviewVideo"),".mp4");
 }

 private void openSystemPhoto() {
     inAppPhoto=false;
     home();
     if(page==0)capture(false);
 }

 private static final int[] VIDEO_MINUTES={0,5,10,20};

 void videoSettings(){
     layout("录像设置",19);
     CheckBox quality=new CheckBox(this);
     quality.setText("优先高画质录像");
     quality.setChecked(prefs().getBoolean("hd",true));
     box.addView(quality);
     TextView resolutionLabel=new TextView(this);
     resolutionLabel.setText("视频分辨率（应用内录像）");
     box.addView(resolutionLabel);
     Spinner resolution=new Spinner(this);
     resolution.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,
         new String[]{"自动","480p","720p","1080p"}));
     String[] resolutionValues={"auto","480","720","1080"};
     int selected=Arrays.asList(resolutionValues).indexOf(prefs().getString("recordResolution","auto"));
     resolution.setSelection(Math.max(0,selected));
     box.addView(resolution);
     TextView compressionLabel=new TextView(this);
     compressionLabel.setText("视频质量（应用内录像）");
     box.addView(compressionLabel);
     Spinner compression=new Spinner(this);
     compression.setContentDescription("视频质量");
     compression.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,
         new String[]{"标准（设备推荐）","节省空间","最小文件"}));
     compression.setSelection(Math.max(0,Math.min(2,prefs().getInt("recordCompression",0))));
     box.addView(compression);
     TextView directionLabel=new TextView(this);
     directionLabel.setText("成片方向（应用内录像）");
     box.addView(directionLabel);
     Spinner direction=new Spinner(this);
     String[] directions={"portrait","landscape","reverseLandscape"};
     direction.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,
         new String[]{"竖屏","横屏","反向横屏"}));
     direction.setSelection(Math.max(0,Arrays.asList(directions)
         .indexOf(prefs().getString("recordDirection","portrait"))));
     box.addView(direction);
     CheckBox mirror=new CheckBox(this);
     mirror.setText("水平镜像成片（应用内录像）");
     mirror.setChecked(prefs().getBoolean("recordMirror",false));
     box.addView(mirror);
     CheckBox stabilization=new CheckBox(this);
     stabilization.setText("视频防抖（镜头支持时启用）");
     stabilization.setChecked(prefs().getBoolean("recordStabilization",false));
     box.addView(stabilization);
     CheckBox highFrameRate=new CheckBox(this);
     highFrameRate.setText("优先 60 帧/秒（应用内录像）");
     highFrameRate.setChecked(prefs().getBoolean("recordHighFrameRate",false));
     box.addView(highFrameRate);
     TextView title=new TextView(this);
     title.setText("视频时间分段");
     box.addView(title);
     Spinner duration=new Spinner(this);
     duration.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,
         new String[]{"不分段","5 分钟","10 分钟","20 分钟"}));
     for(int i=0;i<VIDEO_MINUTES.length;i++)
         if(VIDEO_MINUTES[i]==prefs().getInt("videoMinutes",0)) duration.setSelection(i);
     box.addView(duration);
     TextView description=new TextView(this);
     description.setText("应用内录像在录制期间分段，换段时短暂停录。系统相机在录制完成后按关键帧切分。");
     box.addView(description);
     btn("保存",()->{
         prefs().edit().putBoolean("hd",quality.isChecked())
             .putInt("videoMinutes",VIDEO_MINUTES[duration.getSelectedItemPosition()])
             .putString("recordResolution",resolutionValues[resolution.getSelectedItemPosition()])
             .putString("recordDirection",directions[direction.getSelectedItemPosition()])
             .putBoolean("recordMirror",mirror.isChecked())
             .putBoolean("recordStabilization",stabilization.isChecked())
             .putBoolean("recordHighFrameRate",highFrameRate.isChecked())
             .putInt("recordCompression",compression.getSelectedItemPosition()).apply();
         settings();
     });
     btn("取消",this::settings);
 }

 void saveVideo(File source, int minutes){
     msg("正在整理录像");
     new Thread(()->{
         int count=1;
         boolean retainedOriginal=false;
         try{
             count=VideoSegments.save(source,album,minutes);
         }catch(IOException|RuntimeException error){
             retainedOriginal=true;
         }
         boolean saved=count>1 || source.renameTo(new File(album,source.getName()));
         String result=!saved?"保存失败，录像暂留在应用缓存":
             retainedOriginal?"无法分段，已保留完整录像":
             count>1?"录像已保存为 "+count+" 段":"录像已保存";
         runOnUiThread(()->{
             if(isDestroyed()||isFinishing())return;
             msg(result);
             if(saved && page==0 && !locked()){
                 mediaFilter=".mp4";
                 list(false);
             }
         });
     },"video-save").start();
 }
 File dir(String n){File f=new File(getFilesDir(),n);f.mkdirs();return f;}
 protected void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);b.putBoolean("inAppPhoto",inAppPhoto);if(backupSelection!=null)b.putStringArrayList("backupSelection",backupSelection);if(shortcutMode!=null)b.putString("shortcutMode",shortcutMode);if(exportSource!=null)b.putString("export",exportSource.getName());if(pending!=null){b.putString("capture",pending.getName());b.putString("captureCoordinate",captureCoordinate);b.putString("captureAddress",captureAddress);}}
 void layout(String title,int id){if(audioPlayer!=null){audioPlayer.close();audioPlayer=null;}if(player!=null){player.close();player=null;}page=id; ScrollView scroll=new ScrollView(this);box=new LinearLayout(this);box.setOrientation(1);int pad=(int)(20*getResources().getDisplayMetrics().density);box.setPadding(pad,pad,pad,pad);scroll.addView(box);setContentView(scroll);TextView t=new TextView(this);t.setText(title);t.setTextSize(26);box.addView(t);}
 void btn(String title,Runnable fn){Button b=new Button(this);b.setText(title);box.addView(b);b.setOnClickListener(v->fn.run());}
 void msg(String m){Toast.makeText(this,m,Toast.LENGTH_LONG).show();}
 int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
 LinearLayout tileRow(){LinearLayout row=new LinearLayout(this);box.addView(row,-1,-2);return row;}
 void tile(LinearLayout row,String title,String caption,int icon,Runnable action){Button tile=new Button(this);tile.setAllCaps(false);tile.setText(title+"\n"+caption);tile.setCompoundDrawablesWithIntrinsicBounds(0,icon,0,0);tile.setGravity(Gravity.CENTER);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.setMargins(dp(3),dp(3),dp(3),dp(3));tile.setMinHeight(dp(88));row.addView(tile,lp);tile.setOnClickListener(v->action.run());}
 void introduction(){
 layout("私密影册",17);
 Dialog dialog=new Dialog(this);dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);dialog.setCancelable(false);
 LinearLayout panel=new LinearLayout(this);panel.setOrientation(1);panel.setBackgroundColor(0xffffffff);
 TextView title=new TextView(this);title.setGravity(Gravity.CENTER);title.setTextColor(0xff222222);title.setTextSize(18);title.setText("用户协议与隐私保护");panel.addView(title,-1,dp(54));
 ScrollView scroll=new ScrollView(this);TextView body=new TextView(this);body.setPadding(dp(15),0,dp(15),0);body.setTextColor(0xff333333);body.setTextSize(16);body.setText("感谢您选择私密影册！\n\n拍照和录像通过系统相机完成。录音需要麦克风权限，离开录音界面会结束录音。\n\n媒体保存在本机。您可以选择分享或另存文件。卸载应用会清除应用内文件，请提前备份。");scroll.addView(body);panel.addView(scroll,-1,Math.min(dp(208),Math.max(dp(72),getResources().getDisplayMetrics().heightPixels/2-dp(52))));
 View line=new View(this);line.setBackgroundColor(0xffdddddd);panel.addView(line,-1,dp(1));LinearLayout actions=new LinearLayout(this);panel.addView(actions,-1,dp(45));
 for(boolean accept:new boolean[]{false,true}){if(accept){View divider=new View(this);divider.setBackgroundColor(0xffdddddd);actions.addView(divider,dp(1),-1);}Button button=new Button(this,null,android.R.attr.borderlessButtonStyle);button.setPadding(0,0,0,0);button.setText(accept?"同意并继续":"不同意");actions.addView(button,new LinearLayout.LayoutParams(0,-1,1));button.setOnClickListener(v->{dialog.dismiss();if(accept){prefs().edit().putBoolean("introRead",true).apply();home();}else finish();});}
 dialog.setContentView(panel);dialog.show();Window w=dialog.getWindow();w.setBackgroundDrawableResource(android.R.color.transparent);w.setLayout(Math.min(getResources().getDisplayMetrics().widthPixels,dp(420)),WindowManager.LayoutParams.WRAP_CONTENT);
 }
 private static final String SHORTCUT_ACTION = "local.cameradiary.OPEN_CAPTURE";
 private String shortcutMode;

 private String shortcutFrom(Intent intent) {
     if (intent == null || !SHORTCUT_ACTION.equals(intent.getAction())) return null;
     String mode = intent.getStringExtra("mode");
     if ("photo".equals(mode) || "video".equals(mode) || "audio".equals(mode)) return mode;
     return null;
 }

 void shortcutSettings() {
     layout("桌面快捷方式",20);
     android.content.pm.ShortcutManager manager = getSystemService(android.content.pm.ShortcutManager.class);
     if (manager == null || !manager.isRequestPinShortcutSupported()) {
         TextView hint = new TextView(this);
         hint.setText("当前桌面不支持添加快捷方式。");
         box.addView(hint);
     } else {
         btn("添加拍照快捷方式", () -> pinCapture(manager,"photo","拍照",android.R.drawable.ic_menu_camera));
         btn("添加录像快捷方式", () -> pinCapture(manager,"video","录像",android.R.drawable.ic_menu_slideshow));
         btn("添加录音快捷方式", () -> pinCapture(manager,"audio","录音",android.R.drawable.ic_btn_speak_now));
     }
     btn("返回",this::settings);
 }

 private void pinCapture(android.content.pm.ShortcutManager manager, String mode, String title, int icon) {
     Intent launch = new Intent(this,Home.class).setAction(SHORTCUT_ACTION).putExtra("mode",mode);
     android.content.pm.ShortcutInfo shortcut = new android.content.pm.ShortcutInfo.Builder(this,"capture-"+mode)
         .setShortLabel(title)
         .setIcon(android.graphics.drawable.Icon.createWithResource(this,icon))
         .setIntent(launch)
         .build();
     try {
         if (!manager.requestPinShortcut(shortcut,null)) msg("桌面未能接收添加请求");
     } catch (IllegalStateException | SecurityException exception) {
         msg("无法添加快捷方式");
     }
 }

 private void openShortcut(String mode) {
     boolean audioMode = "audio".equals(mode);
     boolean videoMode = "video".equals(mode);
     layout(audioMode ? "录音快捷入口" : videoMode ? "录像快捷入口" : "拍照快捷入口",21);
     btn(audioMode ? "打开录音界面" : videoMode ? "打开录像相机" : "打开拍照相机",() -> {
         home();
         if (locked() || page != 0) return;
         if (audioMode) requestAudio();
         else if (videoMode) startVideo();
         else startPhoto();
     });
     btn("返回首页",this::home);
 }

 private void requestAudio() {
     if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
         requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},9);
     } else {
         audioReady();
     }
 }

 void home(){inAppPhoto=false;cancelPhotoLocation();if(!prefs().getBoolean("introRead",false)){if(page!=17)introduction();return;}mediaOpen=false;if(locked()){gate();return;}if(shortcutMode!=null){String mode=shortcutMode;shortcutMode=null;openShortcut(mode);return;}layout("私密影册",0);
 LinearLayout r=tileRow();tile(r,"拍照取证","PHOTOGRAPH",android.R.drawable.ic_menu_camera,this::startPhoto);tile(r,"录像取证","VIDEOTAPE",android.R.drawable.ic_menu_slideshow,this::startVideo);
 r=tileRow();tile(r,"录音取证","SOUND RECORD",android.R.drawable.ic_btn_speak_now,this::requestAudio);tile(r,"设置","SETTINGS",android.R.drawable.ic_menu_preferences,this::settings);
 r=tileRow();tile(r,"分享文件","SHARE",android.R.drawable.ic_menu_share,()->{mediaFilter="";list(false);});tile(r,"使用帮助","HELP",android.R.drawable.ic_menu_help,this::help);
 btn("证据文件",this::mediaEntry);btn("回收站",()->list(true));}
 void help(){layout("使用帮助",13);TextView info=new TextView(this);info.setText("拍照与录像\n在系统相机确认后保存到本地相册。\n\n录音\n离开界面后结束录音并保存。\n\n分享与备份\n长按文件选择分享目标，也可以在详情中另存副本。\n\n隐私设置\n可设置九点手势锁。忘记手势无法恢复，卸载应用会删除本地媒体。");box.addView(info);btn("关于应用",()->{layout("关于应用",14);try{TextView version=new TextView(this);version.setText("私密影册  "+getPackageManager().getPackageInfo(getPackageName(),0).versionName);box.addView(version);}catch(PackageManager.NameNotFoundException ignored){}btn("返回帮助",this::help);});btn("返回首页",this::home);}
 private static final int REQUEST_PHOTO_LOCATION = 19;

 @Override public void onRequestPermissionsResult(int request, String[] permissions, int[] grants) {
     super.onRequestPermissionsResult(request, permissions, grants);
     boolean allowed = grants.length > 0 && grants[0] == PackageManager.PERMISSION_GRANTED;
     if (request == 25 || request == 26) {
         if (allowed && page==0 && !locked()) capture(request==26);
         else if(!allowed) {inAppPhoto=false;msg("未获得相机权限");}
     } else if (request == REQUEST_PHOTO_LOCATION) {
         if (locked() || isFinishing() || page != 0) return;
         if (allowed) capture(false);
         else {
             msg("未授权定位，本次照片不加位置水印");
             openCamera(false);
         }
     } else if (request == 9) {
         if (allowed) audioReady();
         else msg("未获得录音权限");
     }
 }

 void capture(boolean video) {
     if (pending != null || locationRequest != null || locked()) return;
     if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED) {
         requestPermissions(new String[]{Manifest.permission.CAMERA},video?26:25);
         return;
     }
     captureCoordinate = "";
     captureAddress = "";
     if (video || (!prefs().getBoolean("coordinate",false) && !prefs().getBoolean("address",false))) {
         openCamera(video);
         return;
     }
     // This feature deliberately uses approximate location only.
     if (checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
         requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION}, REQUEST_PHOTO_LOCATION);
         return;
     }
     android.location.LocationManager manager = getSystemService(android.location.LocationManager.class);
     if (manager == null) {
         coordinateUnavailable();
         return;
     }
     try {
         String provider = android.location.LocationManager.NETWORK_PROVIDER;
         if (!manager.getProviders(true).contains(provider)) {
             coordinateUnavailable();
             return;
         }
         android.location.Location previous = manager.getLastKnownLocation(provider);
         if (recentLocation(previous)) {
             openCoordinatePhoto(previous);
             return;
         }
         if (android.os.Build.VERSION.SDK_INT >= 30) {
             android.os.CancellationSignal request = new android.os.CancellationSignal();
             locationRequest = request;
             msg("正在获取大致位置…");
             manager.getCurrentLocation(provider, request, getMainExecutor(), location -> {
                 if (locationRequest != request) return;
                 locationRequest = null;
                 if (!locked() && page == 0 && !isFinishing() && !isDestroyed()) {
                     if (recentLocation(location)) openCoordinatePhoto(location);
                     else coordinateUnavailable();
                 }
             });
             new android.os.Handler(getMainLooper()).postDelayed(() -> {
                 if (locationRequest != request) return;
                 cancelPhotoLocation();
                 if (!locked() && page == 0 && !isFinishing() && !isDestroyed()) coordinateUnavailable();
             }, 3000);
             return;
         }
     } catch (RuntimeException ignored) {
         cancelPhotoLocation();
     }
     coordinateUnavailable();
 }

 boolean recentLocation(android.location.Location location) {
     if (location == null) return false;
     long age = android.os.SystemClock.elapsedRealtimeNanos() - location.getElapsedRealtimeNanos();
     return age >= 0 && age <= 60_000_000_000L;
 }

 void openCoordinatePhoto(android.location.Location location) {
     double latitude = location.getLatitude();
     double longitude = location.getLongitude();
     if (prefs().getBoolean("coordinate",false)) {
         captureCoordinate = String.format(Locale.ROOT, "%.3f, %.3f", latitude, longitude);
     }
     if (!prefs().getBoolean("address",false)) {
         openCamera(false);
         return;
     }
     if (!android.location.Geocoder.isPresent()) {
         msg("设备没有地址查询服务，本次照片不加地址");
         openCamera(false);
         return;
     }
     android.os.CancellationSignal request = new android.os.CancellationSignal();
     locationRequest = request;
     android.location.Geocoder geocoder = new android.location.Geocoder(this,Locale.getDefault());
     new android.os.Handler(getMainLooper()).postDelayed(() -> finishAddressLookup(request,null),2500);
     if (android.os.Build.VERSION.SDK_INT >= 33) {
         try {
             geocoder.getFromLocation(latitude,longitude,1,new android.location.Geocoder.GeocodeListener() {
                 @Override public void onGeocode(List<android.location.Address> addresses) {
                     runOnUiThread(() -> finishAddressLookup(request,addresses));
                 }
                 @Override public void onError(String errorMessage) {
                     runOnUiThread(() -> finishAddressLookup(request,null));
                 }
             });
         } catch (RuntimeException exception) {
             finishAddressLookup(request,null);
         }
     } else {
         addressLookup.execute(() -> {
             if (request.isCanceled()) return;
             List<android.location.Address> addresses;
             try {
                 addresses = geocoder.getFromLocation(latitude,longitude,1);
             } catch (IOException | RuntimeException exception) {
                 addresses = null;
             }
             List<android.location.Address> result = addresses;
             runOnUiThread(() -> finishAddressLookup(request,result));
         });
     }
 }

 private final java.util.concurrent.ExecutorService addressLookup =
     java.util.concurrent.Executors.newSingleThreadExecutor();

 void finishAddressLookup(android.os.CancellationSignal request, List<android.location.Address> addresses) {
     if (locationRequest != request) return;
     cancelPhotoLocation();
     if (locked() || page != 0 || isFinishing() || isDestroyed()) return;
     if (addresses != null && !addresses.isEmpty()) {
         android.location.Address address = addresses.get(0);
         List<String> area = new ArrayList<>();
         for (String part : Arrays.asList(address.getAdminArea(),address.getLocality(),address.getSubLocality())) {
             if (part != null && !part.trim().isEmpty() && !area.contains(part.trim())) area.add(part.trim());
         }
         captureAddress = String.join(" ", area);
     }
     if (captureAddress.isEmpty()) msg("暂未查到地址，本次照片不加地址");
     openCamera(false);
 }

 void coordinateUnavailable() {
     msg("暂未获取大致位置，本次照片不加位置水印");
     openCamera(false);
 }

 void cancelPhotoLocation() {
     android.os.CancellationSignal active = locationRequest;
     locationRequest = null;
     if (active != null) active.cancel();
 }

 void openCamera(boolean video){
     boolean internal = !video && inAppPhoto;
     inAppPhoto=false;
     if(internal){
         Intent intent=new Intent(this,PhotoActivity.class)
             .putExtra("coordinate",captureCoordinate)
             .putExtra("address",captureAddress);
         captureCoordinate="";
         captureAddress="";
         startActivityForResult(intent,24);
         return;
     }
     pending=new File(getCacheDir(),UUID.randomUUID()+(video?".mp4":".jpg"));Uri u=Uri.parse("content://local.cameradiary.capture/"+pending.getName());Intent i=new Intent(video?MediaStore.ACTION_VIDEO_CAPTURE:MediaStore.ACTION_IMAGE_CAPTURE);if(video)i.putExtra(MediaStore.EXTRA_VIDEO_QUALITY,prefs().getBoolean("hd",true)?1:0);i.putExtra(MediaStore.EXTRA_OUTPUT,u);i.setClipData(ClipData.newRawUri("output",u));i.addFlags(3);try{startActivityForResult(i,1);}catch(RuntimeException e){pending=null;msg("无法打开系统相机");}}
 protected void onActivityResult(int r,int ok,Intent data){super.onActivityResult(r,ok,data);if(r==29){if(ok==RESULT_OK)acceptInAppVideo(data);else home();return;}if(r==24){if(ok==RESULT_OK){mediaFilter=".jpg";openPhotoResult(data);}else home();return;}if(r==22){completeBackup(ok,data);return;}if(r==12){File f=exportSource;exportSource=null;if(ok==RESULT_OK&&data!=null&&data.getData()!=null&&f!=null){Uri dest=data.getData();new Thread(()->{try(InputStream in=new FileInputStream(f);OutputStream out=getContentResolver().openOutputStream(dest)){if(out==null)throw new IOException();byte[] buf=new byte[65536];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);out.flush();runOnUiThread(()->msg("已保存副本"));}catch(Exception ex){runOnUiThread(()->msg("导出失败"));}}).start();}return;}if(r!=1||pending==null)return;File f=pending;String captureStamp=stampText();captureCoordinate="";captureAddress="";pending=null;revokeUriPermission(Uri.parse("content://local.cameradiary.capture/"+f.getName()),3);if(ok!=RESULT_OK){f.delete();return;}try{if(f.length()==0 && data!=null && data.getData()!=null){try(InputStream in=getContentResolver().openInputStream(data.getData());OutputStream out=new FileOutputStream(f)){byte[] buf=new byte[65536];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);}}if(f.getName().endsWith(".jpg") && !captureStamp.isEmpty()){try{Watermark.apply(f,captureStamp,prefs().getInt("corner",0));}catch(Exception e){msg("水印失败，保留原图");}}if(f.length()>0&&f.getName().endsWith(".mp4")&&prefs().getInt("videoMinutes",0)>0){saveVideo(f,prefs().getInt("videoMinutes",0));return;}if(f.length()==0||!f.renameTo(new File(album,f.getName())))throw new IOException();mediaFilter=f.getName().endsWith(".jpg")?".jpg":".mp4";list(false);}catch(Exception e){msg("未收到完整的拍摄文件");}}
 void audioReady(){
     layout("录音取证",18);
     TextView guidance=new TextView(this);
     guidance.setText("点按开始录音。切换应用时会结束并保存本次录音。");
     box.addView(guidance);
     btn("开始录音",this::record);
     btn("返回首页",this::home);
 }

 void record(){
     if(recorder!=null)return;
     try{
         audio=new File(getCacheDir(),UUID.randomUUID()+".m4a");
         recorder=new MediaRecorder();
         recorder.setAudioSource(MediaRecorder.AudioSource.MIC);
         recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
         recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
         recorder.setOutputFile(audio.getPath());
         recorder.prepare();
         recorder.start();
     }catch(IOException|RuntimeException e){
         finishRecording(false);
         msg("录音启动失败");
         audioReady();
         return;
     }
     layout("正在录音",3);
     Chronometer clock=new Chronometer(this);
     clock.setTextSize(32);
     box.addView(clock);
     clock.start();
     btn("结束并保存",()->{
         if(finishRecording(true)){
             mediaFilter=".m4a";
             list(false);
         }else audioReady();
     });
     btn("取消录音",()->new AlertDialog.Builder(this)
         .setMessage("丢弃本次录音？")
         .setNegativeButton("继续录音",null)
         .setPositiveButton("丢弃",(dialog,which)->{
             finishRecording(false);
             audioReady();
         }).show());
 }

 void stop(){finishRecording(true);}

 boolean finishRecording(boolean save){
     if(recorder==null)return false;
     boolean valid=false;
     try{
         if(save){
             recorder.stop();
             valid=audio!=null&&audio.length()>0;
         }
     }catch(RuntimeException ignored){
         valid=false;
     }finally{
         recorder.release();
         recorder=null;
     }

     File recording=audio;
     audio=null;
     if(recording==null)return false;
     if(!valid){
         recording.delete();
         if(save)msg("未保存有效录音");
         return false;
     }
     if(recording.renameTo(new File(album,recording.getName())))return true;
     msg("保存失败，临时录音保留在应用缓存");
     return false;
 }
 protected void onStop(){super.onStop();cancelPhotoLocation();if(page==23)home();if(recorder!=null){stop();home();}if(player!=null)player.pause();if(audioPlayer!=null)audioPlayer.pause();mediaOpen=false;if(prefs().getBoolean("protectGlobal",true)){unlocked=false;if(locked())gate();}else if(prefs().contains("pattern")&&(page==7||page==8||page==15||((page==1||page==2||page==4||page==5||page==9||page==11||page==12)&&needsMedia())))home();}
 String label(File f){return (f.getName().endsWith("jpg")?"照片":f.getName().endsWith("mp4")?"视频":"录音")+"  "+android.text.format.DateFormat.format("yyyy-MM-dd HH:mm:ss",f.lastModified());}
 void list(boolean bin){if(locked()){gate();return;}if(needsMedia()){mediaGate(()->list(bin));return;}layout(bin?"回收站":mediaFilter.equals(".jpg")?"图片":mediaFilter.equals(".mp4")?"视频":mediaFilter.equals(".m4a")?"音频":"我的媒体",bin?2:1);btn("返回文件浏览",this::mediaEntry);File[] fs=(bin?trash:album).listFiles((d,n)->bin||n.endsWith(mediaFilter));if(fs==null||fs.length==0){TextView v=new TextView(this);v.setText("暂无媒体");box.addView(v);return;}Arrays.sort(fs,Comparator.comparingLong(File::lastModified).reversed().thenComparing(File::getName));btn("编辑",()->editMedia(bin,fs));if(!bin){TextView hint=new TextView(this);hint.setText("长按文件可以分享");box.addView(hint);}mediaRows(fs,bin);}
 void share(File f){if(locked()||!f.isFile())return;Uri u=new Uri.Builder().scheme("content").authority("local.cameradiary.capture").appendPath("share").appendPath(f.getName()).build();Intent i=new Intent(Intent.ACTION_SEND).setType(getContentResolver().getType(u)).putExtra(Intent.EXTRA_STREAM,u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);i.setClipData(ClipData.newRawUri("媒体",u));try{startActivity(Intent.createChooser(i,"分享文件"));}catch(ActivityNotFoundException e){msg("没有可用的分享应用");}}
 Map<String,List<File>> mediaByDay(File[] files) {
     Map<String,List<File>> days = new LinkedHashMap<>();
     for (File file : files) {
         String date = android.text.format.DateFormat.format("yyyy-MM-dd", file.lastModified()).toString();
         days.computeIfAbsent(date, key -> new ArrayList<>()).add(file);
     }
     return days;
 }

 void editMedia(boolean inTrash, File[] files) {
     layout(inTrash ? "编辑回收站" : "编辑文件", inTrash ? 12 : 11);
     Set<File> selected = new LinkedHashSet<>();
     btn("取消", () -> list(inTrash));
     TextView count = new TextView(this);
     count.setText("已选 0 项");
     box.addView(count);

     if (inTrash) {
         btn("恢复", () -> confirmMediaAction("恢复", selected, true, false));
         btn("永久删除", () -> confirmMediaAction("永久删除", selected, true, true));
     } else {
         btn("备份所选文件", () -> chooseBackup(selected));
         btn("移入回收站", () -> confirmMediaAction("移入回收站", selected, false, false));
     }

     for (Map.Entry<String,List<File>> day : mediaByDay(files).entrySet()) {
         List<CheckBox> checkboxes = new ArrayList<>();
         LinearLayout header = new LinearLayout(this);
         header.setGravity(Gravity.CENTER_VERTICAL);
         box.addView(header);
         TextView date = new TextView(this);
         date.setText(day.getKey());
         header.addView(date, new LinearLayout.LayoutParams(0, -2, 1));
         Button selectDay = new Button(this);
         selectDay.setText("全选当天");
         selectDay.setContentDescription(day.getKey() + " 全选当天");
         header.addView(selectDay);

         selectDay.setOnClickListener(v -> {
             boolean select = !selected.containsAll(day.getValue());
             for (CheckBox checkbox : checkboxes) checkbox.setChecked(select);
         });

         for (File file : day.getValue()) {
             CheckBox checkbox = new CheckBox(this);
             checkbox.setText(label(file));
             checkboxes.add(checkbox);
             box.addView(checkbox);
             checkbox.setOnCheckedChangeListener((v, checked) -> {
                 if (checked) selected.add(file);
                 else selected.remove(file);
                 count.setText("已选 " + selected.size() + " 项");
                 String action = selected.containsAll(day.getValue()) ? "取消当天全选" : "全选当天";
                 selectDay.setText(action);
                 selectDay.setContentDescription(day.getKey() + " " + action);
             });
         }
     }
 }

 private ArrayList<String> backupSelection;

 private void chooseBackup(Set<File> selected) {
     if (selected.isEmpty()) {
         msg("请先选择文件");
         return;
     }
     backupSelection = new ArrayList<>();
     for (File file : selected) backupSelection.add(file.getName());
     Intent chooseFile = new Intent(Intent.ACTION_CREATE_DOCUMENT)
         .addCategory(Intent.CATEGORY_OPENABLE)
         .setType("application/zip")
         .putExtra(Intent.EXTRA_TITLE, "CameraDiary-" +
             android.text.format.DateFormat.format("yyyyMMdd-HHmmss", new Date()) + ".zip");
     try {
         startActivityForResult(chooseFile,22);
     } catch (ActivityNotFoundException e) {
         backupSelection = null;
         msg("没有可用的文件选择器");
     }
 }

 private void completeBackup(int resultCode, Intent result) {
     ArrayList<String> names = backupSelection;
     backupSelection = null;
     if (resultCode != RESULT_OK || names == null || names.isEmpty() || result == null ||
         result.getData() == null) return;
     Uri destination = result.getData();
     msg("正在备份 " + names.size() + " 项");
     new Thread(() -> {
         File archive = null;
         boolean saved = false;
         try {
             archive = File.createTempFile("media-backup-", ".zip",getCacheDir());
             byte[] buffer = new byte[65536];
             try (java.util.zip.ZipOutputStream zip = new java.util.zip.ZipOutputStream(new FileOutputStream(archive))) {
                 zip.setLevel(java.util.zip.Deflater.NO_COMPRESSION);
                 for (String name : names) {
                     if (!name.matches("[a-fA-F0-9-]{36}\\.(jpg|mp4|m4a)"))
                         throw new IOException("Invalid media name");
                     File file = new File(album,name);
                     java.util.zip.ZipEntry entry = new java.util.zip.ZipEntry(name);
                     entry.setTime(file.lastModified());
                     try (InputStream input = new FileInputStream(file)) {
                         zip.putNextEntry(entry);
                         for (int count; (count=input.read(buffer))!=-1;) zip.write(buffer,0,count);
                         zip.closeEntry();
                     }
                 }
             }
             try (InputStream input = new FileInputStream(archive);
                  OutputStream output = getContentResolver().openOutputStream(destination,"wt")) {
                 if (output == null) throw new IOException("Cannot write destination");
                 for (int count; (count=input.read(buffer))!=-1;) output.write(buffer,0,count);
             }
             saved = true;
         } catch (IOException | RuntimeException ignored) {
             // The originals are untouched, even when the destination fails.
         } finally {
             if (archive != null) archive.delete();
         }
         String status = saved ? "已备份 " + names.size() + " 项" : "备份失败，原件仍在应用内";
         runOnUiThread(() -> { if (!isDestroyed() && !isFinishing()) msg(status); });
     },"media-backup").start();
 }

 void confirmMediaAction(String action, Set<File> selected, boolean inTrash, boolean delete) {
     if (selected.isEmpty()) {
         msg("请先选择文件");
         return;
     }
     List<File> confirmedFiles = new ArrayList<>(selected);
     new AlertDialog.Builder(this)
         .setMessage(action + "所选 " + confirmedFiles.size() + " 项？")
         .setNegativeButton("取消", null)
         .setPositiveButton("确定", (dialog, which) -> {
             if (locked() || needsMedia()) return;
             int completed = 0;
             for (File file : confirmedFiles) {
                 File destination = new File(inTrash ? album : trash, file.getName());
                 boolean changed = delete ? file.delete() : !destination.exists() && file.renameTo(destination);
                 if (changed) completed++;
             }
             msg("已处理 " + completed + " / " + confirmedFiles.size() + " 项");
             list(inTrash);
         }).show();
 }
 void photoPage(File current,boolean bin){
 File[] photos=current.getParentFile().listFiles((dir,name)->name.endsWith(".jpg"));
 if(photos==null)return;
 Arrays.sort(photos,Comparator.comparingLong(File::lastModified).reversed().thenComparing(File::getName));
 int index=Arrays.asList(photos).indexOf(current);
 if(index<0){msg("照片已移走");list(bin);return;}
 TextView position=new TextView(this);position.setGravity(Gravity.CENTER);position.setText((index+1)+" / "+photos.length);box.addView(position);
 ImageView image=new ImageView(this);image.setContentDescription("照片预览");image.setScaleType(ImageView.ScaleType.FIT_CENTER);
 box.addView(image,-1,Math.max(180,getResources().getDisplayMetrics().heightPixels/2));
 BitmapFactory.Options options=new BitmapFactory.Options();options.inJustDecodeBounds=true;BitmapFactory.decodeFile(current.getPath(),options);
 options.inSampleSize=1;while(Math.max(options.outWidth,options.outHeight)/options.inSampleSize>2048)options.inSampleSize*=2;
 options.inJustDecodeBounds=false;Bitmap bitmap=BitmapFactory.decodeFile(current.getPath(),options);
 if(bitmap!=null){Matrix m=new Matrix();try{int orientation=new android.media.ExifInterface(current.getPath()).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION,1);
 if(orientation==3||orientation==4)m.setRotate(180);if(orientation==5||orientation==6)m.setRotate(90);if(orientation==7||orientation==8)m.setRotate(270);
 if(orientation==2||orientation==4||orientation==5||orientation==7)m.postScale(-1,1);}catch(IOException ignored){}
 image.setImageBitmap(m.isIdentity()?bitmap:Bitmap.createBitmap(bitmap,0,0,bitmap.getWidth(),bitmap.getHeight(),m,true));}else msg("无法读取这张照片");
 java.util.function.IntConsumer advance=delta->{int next=index+delta;if(next>=0&&next<photos.length)view(photos[next],bin);};
 image.setOnTouchListener(new View.OnTouchListener(){float x,y;public boolean onTouch(View v,MotionEvent e){switch(e.getActionMasked()){
 case MotionEvent.ACTION_DOWN:x=e.getX();y=e.getY();v.getParent().requestDisallowInterceptTouchEvent(true);return true;
 case MotionEvent.ACTION_UP:float dx=e.getX()-x,dy=e.getY()-y;v.getParent().requestDisallowInterceptTouchEvent(false);if(Math.abs(dx)>48*getResources().getDisplayMetrics().density&&Math.abs(dx)>Math.abs(dy))advance.accept(dx<0?1:-1);else v.performClick();return true;
 case MotionEvent.ACTION_CANCEL:v.getParent().requestDisallowInterceptTouchEvent(false);return true;default:return true;}}});
 LinearLayout nav=new LinearLayout(this);box.addView(nav);for(int delta:new int[]{-1,1}){Button b=new Button(this);b.setText(delta<0?"上一张":"下一张");b.setEnabled(index+delta>=0&&index+delta<photos.length);b.setOnClickListener(v->advance.accept(delta));nav.addView(b,new LinearLayout.LayoutParams(0,-2,1));}
 }
 void openPhotoResult(Intent result) {
     openCaptureReview(result==null?null:result.getStringExtra("reviewPhoto"),".jpg");
 }
 void openCaptureReview(String name,String extension) {
     if(name==null || !name.matches("[a-f0-9-]{36}"+java.util.regex.Pattern.quote(extension))) {
         list(false);
         return;
     }
     File media=new File(album,name);
     if(!media.isFile()){list(false);return;}
     if(locked()){challenge("请绘制解锁手势",()->openCaptureReview(name,extension));return;}
     if(needsMedia())mediaGate(()->openCaptureReview(name,extension));
     else view(media,false);
 }
 void confirmGalleryCopy(File file) {
     boolean hasLocationNotice=prefs().getBoolean("coordinate",false)||prefs().getBoolean("address",false);
     String notice="系统图库会保存独立副本。可访问图库的应用也能看到它。";
     if(hasLocationNotice) notice+="照片上的地址和坐标水印也会保留。";
     new AlertDialog.Builder(this).setTitle("复制到系统图库")
         .setMessage(notice).setNegativeButton("取消",null)
         .setPositiveButton("复制",(dialog,which)->{
             if(locked()||needsMedia())return;
             new Thread(()->{
                 String outcome;
                 try{
                     GalleryCopy.publish(getContentResolver(),file);
                     outcome="已复制到系统图库";
                 }catch(IOException|RuntimeException error){
                     outcome="复制到系统图库失败";
                 }
                 String result=outcome;
                 runOnUiThread(()->{if(!isFinishing()&&!isDestroyed())msg(result);});
             },"gallery-copy").start();
         }).show();
 }
 void view(File f,boolean bin){layout(label(f),bin?5:4);btn("返回列表",()->list(bin));if(f.getName().endsWith("jpg")){photoPage(f,bin);}else if(f.getName().endsWith(".m4a")){audioPlayer=new AudioPlayerView(this,f,prefs().getBoolean("autoAudio",false));box.addView(audioPlayer,-1,-2);}else{player=new VideoPlayerView(this,f,dp(220),prefs().getBoolean("autoVideo",false));box.addView(player,-1,-2);}if(!bin){btn("分享",()->share(f));btn("另存副本",()->exportFile(f));if(android.os.Build.VERSION.SDK_INT>=29&&!f.getName().endsWith(".m4a"))btn("复制到系统图库",()->confirmGalleryCopy(f));}btn(bin?"恢复":"移入回收站",()->{if(!f.renameTo(new File(bin?album:trash,f.getName())))msg("移动失败");list(bin);});if(bin)btn("永久删除",()->new AlertDialog.Builder(this).setMessage("永久删除这个文件？").setNegativeButton("取消",null).setPositiveButton("删除",(d,w)->{if(!f.delete())msg("删除失败");list(true);}).show());}
 public void onBackPressed(){if(page==0||locked())super.onBackPressed();else if(page==11||page==12)list(page==12);else if(page==15||page==16||page==19||page==20||page==22)settings();else if(page==14)help();else if(page==10)settings();else if(page==1||page==2)mediaEntry();else if(page==4||page==5)list(page==5);else{stop();home();}}
}

package com.riksdo.phoneprojector;

import android.Manifest;
import android.app.Activity;
import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.hardware.Sensor;
import android.hardware.SensorManager;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.Surface;
import android.graphics.SurfaceTexture;
import android.util.Size;
import android.view.TextureView;
import android.widget.FrameLayout;
import android.os.Handler;
import android.os.HandlerThread;
import android.view.ViewGroup;
import android.view.View;
import android.view.WindowManager;
import android.content.pm.ActivityInfo;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.AspectRatioFrameLayout;
import androidx.media3.ui.PlayerView;

public class MainActivity extends Activity {
 private static final int PICK_VIDEO=10, PICK_SUBTITLE=11, CAMERA_PERMISSION=12;
 private ExoPlayer player;
 private PlayerView playerView;
 private TextView status, hardwareStatus;
 private float brightness=0.65f;
 private int aspectMode=0;
 private Uri currentVideo;
 private CameraManager cameraManager;
 private String flashCameraId;
 private boolean torchOn=false;
 private CameraDevice diagnosticCamera;
 private CameraCaptureSession diagnosticSession;
 private HandlerThread cameraThread;
 private Handler cameraHandler;
 private Dialog cameraTestDialog;
 private float wallBaselineContrast=-1f;

 @Override public void onCreate(Bundle state) {
  super.onCreate(state);
  getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
  cameraManager=(CameraManager)getSystemService(CAMERA_SERVICE);
  buildUi();
  player=new ExoPlayer.Builder(this).build();
  playerView.setPlayer(player);
  player.addListener(new Player.Listener() {
   @Override public void onPlaybackStateChanged(int playbackState) {
    if(playbackState==Player.STATE_READY) status.setText("Video ready • offline playback");
   }
  });
  updateHardwareStatus();
 }

 private void buildUi() {
  LinearLayout root=new LinearLayout(this);
  root.setOrientation(LinearLayout.VERTICAL);
  root.setBackgroundColor(0xFF080B12);

  TextView header=new TextView(this);
  header.setText("RIKSDO • PHONE CINEMA");
  header.setTextColor(0xFFFFFFFF);
  header.setTextSize(19);
  header.setGravity(Gravity.CENTER);
  header.setPadding(8,14,8,10);
  root.addView(header,new LinearLayout.LayoutParams(-1,-2));

  playerView=new PlayerView(this);
  playerView.setUseController(true);
  playerView.setResizeMode(AspectRatioFrameLayout.RESIZE_MODE_FIT);
  root.addView(playerView,new LinearLayout.LayoutParams(-1,0,1));

  status=new TextView(this);
  status.setText("Choose a video stored on your phone. Playback works offline.");
  status.setTextColor(0xFFE0E7F0);
  status.setPadding(12,8,12,4);
  root.addView(status);

  hardwareStatus=new TextView(this);
  hardwareStatus.setTextColor(0xFF91A4BD);
  hardwareStatus.setTextSize(11);
  hardwareStatus.setPadding(12,2,12,6);
  root.addView(hardwareStatus);

  addRow(root,new String[]{"Open video","Subtitles","Aspect ratio"},new Runnable[]{this::pickVideo,this::pickSubtitle,this::cycleAspect});
  addRow(root,new String[]{"Brightness −","Brightness +","Volume +"},new Runnable[]{()->setBrightness(-0.1f),()->setBrightness(0.1f),this::volumeUp});
  addRow(root,new String[]{"Cinema mode","Play / pause","Stop"},new Runnable[]{this::cinemaMode,this::togglePlayback,this::stopPlayback});
  addRow(root,new String[]{"Phone torch","Exit cinema","Hardware info"},new Runnable[]{this::toggleTorch,this::showNormalUi,this::updateHardwareStatus});
  addRow(root,new String[]{"Wall light test","Pattern test"},new Runnable[]{this::showWallLightTest,this::showPatternTest});
  addRow(root,new String[]{"Camera wall test"},new Runnable[]{this::showCameraWallTest});

  TextView note=new TextView(this);
  note.setText("Uses your phone screen, speaker, flashlight LED and motion sensors. The flashlight is a torch only; this phone has no lens to project movies onto a wall.");
  note.setTextColor(0xFF71839B);
  note.setTextSize(10);
  note.setPadding(12,6,12,10);
  root.addView(note);
  setContentView(root);
 }

 private void addRow(LinearLayout root,String[] labels,Runnable[] actions) {
  LinearLayout row=new LinearLayout(this);
  row.setGravity(Gravity.CENTER);
  for(int i=0;i<labels.length;i++) {
   Button button=new Button(this);
   button.setText(labels[i]);
   button.setTextSize(10);
   Runnable action=actions[i];
   button.setOnClickListener(v->action.run());
   row.addView(button,new LinearLayout.LayoutParams(0,-2,1));
  }
  root.addView(row);
 }

 private void showWallLightTest() {
  new android.app.AlertDialog.Builder(this)
   .setTitle("RIKSDO • Wall light experiment")
   .setMessage("This experiment checks the phone's built-in light sources only. The display can show test patterns on the phone, and the LED flash can illuminate a diffuse spot on the wall. The LED cannot carry the movie image, and the display has no projection lens. This test will not project a movie onto the wall.\n\nFor a safe test, point the phone torch at a nearby wall from a short distance. Never look directly into the LED.")
   .setPositiveButton("Turn on torch test", (dialog, which) -> {
    if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED) {
     requestPermissions(new String[]{Manifest.permission.CAMERA},CAMERA_PERMISSION);
    } else {
     setTorch(true);
    }
   })
   .setNegativeButton("Close", (dialog, which) -> { })
   .show();
 }

 private void showPatternTest() {
  final Dialog dialog=new Dialog(this);
  LinearLayout panel=new LinearLayout(this);
  panel.setOrientation(LinearLayout.VERTICAL);
  panel.setBackgroundColor(Color.BLACK);

  TextView instructions=new TextView(this);
  instructions.setText("PATTERN TEST • Screen only\\nTurn the torch OFF. Point the screen toward a nearby wall in a dark room. Move it close to the wall and look for any faint pattern. This is a visibility experiment, not movie projection.");
  instructions.setTextColor(Color.WHITE);
  instructions.setTextSize(14);
  instructions.setPadding(16,12,16,12);
  panel.addView(instructions,new LinearLayout.LayoutParams(-1,-2));

  PatternView pattern=new PatternView(this);
  panel.addView(pattern,new LinearLayout.LayoutParams(-1,0,1));

  LinearLayout controls=new LinearLayout(this);
  controls.setGravity(Gravity.CENTER);
  Button next=new Button(this);
  next.setText("Next pattern");
  next.setOnClickListener(v->pattern.nextPattern());
  Button baseline=new Button(this);
  baseline.setText("Black baseline");
  baseline.setOnClickListener(v->{
   pattern.setMode(3);
   new Handler(getMainLooper()).postDelayed(()->{
    float value=readCameraContrast(preview);
    if(value<0) { hint.setText("Camera frame unavailable. Keep the preview running and try again."); return; }
    wallBaselineContrast=value;
    hint.setText("Baseline recorded. Now tap Next pattern until CHECKERBOARD appears, wait a moment, then tap Measure wall.");
   },700);
  });
  Button measure=new Button(this);
  measure.setText("Measure wall");
  measure.setOnClickListener(v->{
   if(wallBaselineContrast<0) { hint.setText("First tap Black baseline with the phone aimed at a plain, nearby wall."); return; }
   new Handler(getMainLooper()).postDelayed(()->{
    float value=readCameraContrast(preview);
    if(value<0) { hint.setText("Camera frame unavailable. Try again."); return; }
    float change=value-wallBaselineContrast;
    hint.setText("Wall contrast baseline: "+String.format(java.util.Locale.US,"%.1f",wallBaselineContrast)
     +" • pattern: "+String.format(java.util.Locale.US,"%.1f",value)
     +" • change: "+String.format(java.util.Locale.US,"%+.1f",change)
     +(change>5?" — measurable variation detected; repeat to confirm.":" — no clear pattern contrast detected."));
   },700);
  });
  Button close=new Button(this);
  close.setText("Close");
  close.setOnClickListener(v->dialog.dismiss());
  controls.addView(next,new LinearLayout.LayoutParams(0,-2,1));
  controls.addView(baseline,new LinearLayout.LayoutParams(0,-2,1));
  controls.addView(measure,new LinearLayout.LayoutParams(0,-2,1));
  controls.addView(close,new LinearLayout.LayoutParams(0,-2,1));
  panel.addView(controls,new LinearLayout.LayoutParams(-1,-2));

  dialog.setContentView(panel);
  if(dialog.getWindow()!=null) dialog.getWindow().setLayout(-1,-1);
  dialog.setOnDismissListener(d->{
   WindowManager.LayoutParams p=getWindow().getAttributes();
   p.screenBrightness=brightness;
   getWindow().setAttributes(p);
  });
  WindowManager.LayoutParams screen=getWindow().getAttributes();
  screen.screenBrightness=1f;
  getWindow().setAttributes(screen);
  dialog.show();
  if(dialog.getWindow()!=null) dialog.getWindow().setLayout(-1,-1);
 }

 private static class PatternView extends View {
  private final Paint paint=new Paint();
  private int mode=0;
  PatternView(Activity activity) { super(activity); setLayerType(View.LAYER_TYPE_SOFTWARE,null); }
  void nextPattern() { mode=(mode+1)%3; invalidate(); }
  void setMode(int next) { mode=next; invalidate(); }
  @Override protected void onDraw(Canvas canvas) {
   super.onDraw(canvas);
   int w=getWidth(), h=getHeight();
   canvas.drawColor(Color.BLACK);
   if(mode==0) {
    int cells=8, cw=Math.max(1,w/cells), ch=Math.max(1,h/cells);
    for(int y=0;y<cells;y++) for(int x=0;x<cells;x++) {
     paint.setColor(((x+y)%2==0)?Color.WHITE:Color.BLACK);
     canvas.drawRect(x*cw,y*ch,(x+1)*cw,(y+1)*ch,paint);
    }
   } else if(mode==1) {
    int bars=12, bw=Math.max(1,w/bars);
    for(int x=0;x<bars;x++) {
     paint.setColor(x%2==0?Color.WHITE:Color.BLACK);
     canvas.drawRect(x*bw,0,(x+1)*bw,h,paint);
    }
   } else if(mode==2) {
    int bands=8, bh=Math.max(1,h/bands);
    for(int y=0;y<bands;y++) {
     int shade=255-(y*255/(bands-1));
     paint.setColor(Color.rgb(shade,shade,shade));
     canvas.drawRect(0,y*bh,w,(y+1)*bh,paint);
    }
   }
   if(mode!=3) {
    paint.setColor(Color.RED);
    paint.setTextSize(24);
    canvas.drawText(new String[]{"CHECKERBOARD","VERTICAL BARS","GREYSCALE"}[mode],16,32,paint);
   }
  }
 }


 private void showCameraWallTest() {
  if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED) {
   requestPermissions(new String[]{Manifest.permission.CAMERA},13);
   return;
  }
  final Dialog dialog=new Dialog(this);
  cameraTestDialog=dialog;
  FrameLayout frame=new FrameLayout(this);
  frame.setBackgroundColor(Color.BLACK);
  PatternView pattern=new PatternView(this);
  frame.addView(pattern,new FrameLayout.LayoutParams(-1,-1));
  TextureView preview=new TextureView(this);
  FrameLayout.LayoutParams previewParams=new FrameLayout.LayoutParams(240,320,Gravity.TOP|Gravity.END);
  previewParams.setMargins(12,12,12,12);
  frame.addView(preview,previewParams);

  LinearLayout controls=new LinearLayout(this);
  controls.setGravity(Gravity.CENTER);
  controls.setBackgroundColor(0xDD111827);
  Button next=new Button(this);
  next.setText("Next pattern");
  next.setOnClickListener(v->pattern.nextPattern());
  Button close=new Button(this);
  close.setText("Close");
  close.setOnClickListener(v->dialog.dismiss());
  controls.addView(next,new LinearLayout.LayoutParams(0,-2,1));
  controls.addView(close,new LinearLayout.LayoutParams(0,-2,1));
  FrameLayout.LayoutParams controlsParams=new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM);
  frame.addView(controls,controlsParams);

  TextView hint=new TextView(this);
  hint.setText("FRONT CAMERA PREVIEW • Aim screen side toward a nearby wall. Torch OFF. Look at the small preview for any reflected pattern.");
  hint.setTextColor(Color.WHITE);
  hint.setTextSize(12);
  hint.setPadding(12,8,12,8);
  hint.setBackgroundColor(0xCC111827);
  FrameLayout.LayoutParams hintParams=new FrameLayout.LayoutParams(-1,-2,Gravity.TOP);
  frame.addView(hint,hintParams);

  preview.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
   @Override public void onSurfaceTextureAvailable(SurfaceTexture surface,int width,int height) {
    openDiagnosticFrontCamera(preview);
   }
   @Override public void onSurfaceTextureSizeChanged(SurfaceTexture surface,int width,int height) { }
   @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture surface) { closeDiagnosticCamera(); return true; }
   @Override public void onSurfaceTextureUpdated(SurfaceTexture surface) { }
  });
  dialog.setContentView(frame);
  dialog.setOnDismissListener(d->{closeDiagnosticCamera();cameraTestDialog=null;});
  dialog.show();
  if(dialog.getWindow()!=null) dialog.getWindow().setLayout(-1,-1);
 }

 private float readCameraContrast(TextureView preview) {
  try {
   Bitmap bitmap=preview.getBitmap(320,240);
   if(bitmap==null) return -1f;
   int w=bitmap.getWidth(), h=bitmap.getHeight();
   double sum=0, sumSq=0;
   int count=0;
   for(int y=h/8;y<h*7/8;y+=4) for(int x=w/8;x<w*7/8;x+=4) {
    int pixel=bitmap.getPixel(x,y);
    double luma=0.2126*Color.red(pixel)+0.7152*Color.green(pixel)+0.0722*Color.blue(pixel);
    sum+=luma; sumSq+=luma*luma; count++;
   }
   bitmap.recycle();
   if(count==0) return -1f;
   double mean=sum/count;
   return (float)Math.sqrt(Math.max(0,sumSq/count-mean*mean));
  } catch(Exception e) { return -1f; }
 }

 private void openDiagnosticFrontCamera(TextureView preview) {
  try {
   String selected=null;
   for(String id:cameraManager.getCameraIdList()) {
    CameraCharacteristics c=cameraManager.getCameraCharacteristics(id);
    Integer facing=c.get(CameraCharacteristics.LENS_FACING);
    if(facing!=null&&facing==CameraCharacteristics.LENS_FACING_FRONT) { selected=id; break; }
   }
   if(selected==null) { toast("Front camera not found"); return; }
   cameraThread=new HandlerThread("RIKSDOCameraTest");
   cameraThread.start();
   cameraHandler=new Handler(cameraThread.getLooper());
   final String cameraId=selected;
   cameraManager.openCamera(cameraId,new CameraDevice.StateCallback() {
    @Override public void onOpened(CameraDevice camera) {
     diagnosticCamera=camera;
     try {
      SurfaceTexture texture=preview.getSurfaceTexture();
      if(texture==null) return;
      texture.setDefaultBufferSize(640,480);
      Surface surface=new Surface(texture);
      CaptureRequest.Builder request=camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
      request.addTarget(surface);
      request.set(CaptureRequest.CONTROL_MODE,CaptureRequest.CONTROL_MODE_AUTO);
      camera.createCaptureSession(java.util.Collections.singletonList(surface),new CameraCaptureSession.StateCallback() {
       @Override public void onConfigured(CameraCaptureSession session) {
        diagnosticSession=session;
        try { session.setRepeatingRequest(request.build(),null,cameraHandler); }
        catch(CameraAccessException e) { toast("Camera preview failed: "+e.getMessage()); }
       }
       @Override public void onConfigureFailed(CameraCaptureSession session) { toast("Camera preview configuration failed"); }
      },cameraHandler);
     } catch(CameraAccessException e) { toast("Could not start camera preview: "+e.getMessage()); }
    }
    @Override public void onDisconnected(CameraDevice camera) { camera.close(); diagnosticCamera=null; }
    @Override public void onError(CameraDevice camera,int error) { camera.close(); diagnosticCamera=null; toast("Camera error: "+error); }
   },cameraHandler);
  } catch(CameraAccessException|SecurityException e) {
   toast("Camera test unavailable: "+e.getMessage());
  }
 }

 private void closeDiagnosticCamera() {
  try { if(diagnosticSession!=null) { diagnosticSession.close(); diagnosticSession=null; } } catch(Exception ignored) { }
  try { if(diagnosticCamera!=null) { diagnosticCamera.close(); diagnosticCamera=null; } } catch(Exception ignored) { }
  if(cameraThread!=null) { cameraThread.quitSafely(); cameraThread=null; cameraHandler=null; }
 }

 private void pickVideo() {
  Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);
  intent.setType("video/*");
  intent.addCategory(Intent.CATEGORY_OPENABLE);
  startActivityForResult(intent,PICK_VIDEO);
 }

 private void pickSubtitle() {
  if(currentVideo==null){toast("Open a video first");return;}
  Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);
  intent.setType("text/*");
  intent.addCategory(Intent.CATEGORY_OPENABLE);
  startActivityForResult(intent,PICK_SUBTITLE);
 }

 @Override protected void onActivityResult(int requestCode,int resultCode,Intent data) {
  super.onActivityResult(requestCode,resultCode,data);
  if(resultCode!=RESULT_OK||data==null||data.getData()==null)return;
  Uri uri=data.getData();
  try { getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch(Exception ignored) {}
  if(requestCode==PICK_VIDEO) {
   currentVideo=uri;
   player.setMediaItem(MediaItem.fromUri(uri));
   player.prepare();
   player.play();
   status.setText("Playing selected local video");
  } else if(requestCode==PICK_SUBTITLE&&currentVideo!=null) {
   String name=uri.getLastPathSegment()==null?"":uri.getLastPathSegment().toLowerCase();
   if(!name.endsWith(".vtt")) { toast("Please choose a WebVTT (.vtt) subtitle file"); return; }
   MediaItem.SubtitleConfiguration subtitle=new MediaItem.SubtitleConfiguration.Builder(uri)
    .setMimeType(MimeTypes.TEXT_VTT).setLanguage("en")
    .setSelectionFlags(C.SELECTION_FLAG_DEFAULT).build();
   MediaItem item=new MediaItem.Builder().setUri(currentVideo)
    .setSubtitleConfigurations(java.util.Collections.singletonList(subtitle)).build();
   player.setMediaItem(item);
   player.prepare();
   player.play();
   status.setText("Video loaded with WebVTT subtitles");
  }
 }

 private void setBrightness(float delta) {
  brightness=Math.max(0.05f,Math.min(1f,brightness+delta));
  WindowManager.LayoutParams params=getWindow().getAttributes();
  params.screenBrightness=brightness;
  getWindow().setAttributes(params);
  toast("Screen brightness "+Math.round(brightness*100)+"%");
 }

 private void volumeUp() {
  AudioManager audio=(AudioManager)getSystemService(AUDIO_SERVICE);
  audio.adjustStreamVolume(AudioManager.STREAM_MUSIC,AudioManager.ADJUST_RAISE,AudioManager.FLAG_SHOW_UI);
 }

 private void cycleAspect() {
  aspectMode=(aspectMode+1)%3;
  int[] modes={AspectRatioFrameLayout.RESIZE_MODE_FIT,AspectRatioFrameLayout.RESIZE_MODE_ZOOM,AspectRatioFrameLayout.RESIZE_MODE_FILL};
  playerView.setResizeMode(modes[aspectMode]);
  toast(new String[]{"Fit","Zoom","Stretch"}[aspectMode]);
 }

 private void cinemaMode() {
  setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
  getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
 }

 private void showNormalUi() {
  setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
  getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_VISIBLE);
 }

 private void togglePlayback() {
  if(player!=null) { if(player.isPlaying())player.pause(); else player.play(); }
 }

 private void stopPlayback() {
  if(player!=null)player.stop();
  status.setText("Playback stopped");
 }

 private void toggleTorch() {
  if(torchOn) { setTorch(false); return; }
  if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED) {
   requestPermissions(new String[]{Manifest.permission.CAMERA},CAMERA_PERMISSION);
   return;
  }
  setTorch(true);
 }

 private void setTorch(boolean enabled) {
  try {
   if(flashCameraId==null) {
    for(String id:cameraManager.getCameraIdList()) {
     CameraCharacteristics c=cameraManager.getCameraCharacteristics(id);
     Boolean available=c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
     if(Boolean.TRUE.equals(available)) { flashCameraId=id; break; }
    }
   }
   if(flashCameraId==null) { toast("No flashlight LED detected"); return; }
   cameraManager.setTorchMode(flashCameraId,enabled);
   torchOn=enabled;
   toast(enabled?"Phone torch ON":"Phone torch OFF");
  } catch(CameraAccessException|SecurityException e) {
   torchOn=false;
   toast("Could not control flashlight: "+e.getMessage());
  }
 }

 @Override public void onRequestPermissionsResult(int requestCode,String[] permissions,int[] grantResults) {
  super.onRequestPermissionsResult(requestCode,permissions,grantResults);
  if(requestCode==13&&grantResults.length>0&&grantResults[0]==PackageManager.PERMISSION_GRANTED) showCameraWallTest();
  else if(requestCode==13) toast("Camera permission is needed for the wall diagnostic");
  else if(requestCode==CAMERA_PERMISSION&&grantResults.length>0&&grantResults[0]==PackageManager.PERMISSION_GRANTED) setTorch(true);
  else if(requestCode==CAMERA_PERMISSION) toast("Camera permission is needed to control the flashlight");
 }

 private void updateHardwareStatus() {
  SensorManager sensors=(SensorManager)getSystemService(SENSOR_SERVICE);
  boolean gyro=sensors.getDefaultSensor(Sensor.TYPE_GYROSCOPE)!=null;
  boolean accel=sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)!=null;
  hardwareStatus.setText("Phone hardware • Speaker: ready  |  Gyroscope: "+(gyro?"available":"not detected")+"  |  Accelerometer: "+(accel?"available":"not detected")+"  |  Flash: "+(getPackageManager().hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH)?"available":"not detected"));
  toast("Phone hardware status refreshed");
 }

 private void toast(String message) { Toast.makeText(this,message,Toast.LENGTH_SHORT).show(); }

 @Override protected void onPause() {
  if(torchOn)setTorch(false);
  if(cameraTestDialog!=null) cameraTestDialog.dismiss();
  closeDiagnosticCamera();
  super.onPause();
 }

 @Override protected void onDestroy() {
  if(player!=null){player.release();player=null;}
  super.onDestroy();
 }
}

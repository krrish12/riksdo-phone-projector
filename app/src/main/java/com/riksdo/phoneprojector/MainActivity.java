package com.riksdo.phoneprojector;
import android.app.Activity;
import android.content.Intent;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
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
 private static final int PICK_VIDEO=10, PICK_SUBTITLE=11;
 private ExoPlayer player;
 private PlayerView playerView;
 private TextView status;
 private float brightness=0.65f;
 private int aspectMode=0;
 private Uri currentVideo;
 @Override public void onCreate(Bundle state) {
  super.onCreate(state);
  getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
  buildUi();
  player=new ExoPlayer.Builder(this).build();
  playerView.setPlayer(player);
  player.addListener(new Player.Listener() {
   @Override public void onPlaybackStateChanged(int state) {
    if(state==Player.STATE_READY) status.setText("Video ready • offline playback");
   }
  });
 }
 private void buildUi() {
  LinearLayout root=new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(0xFF080B12);
  TextView header=new TextView(this); header.setText("RIKSDO • PHONE PROJECTOR"); header.setTextColor(0xFFFFFFFF); header.setTextSize(18); header.setGravity(Gravity.CENTER); header.setPadding(8,16,8,12);
  root.addView(header,new LinearLayout.LayoutParams(-1,-2));
  playerView=new PlayerView(this); playerView.setUseController(true); playerView.setResizeMode(AspectRatioFrameLayout.RESIZE_MODE_FIT);
  root.addView(playerView,new LinearLayout.LayoutParams(-1,0,1));
  status=new TextView(this); status.setText("Choose a video stored on your phone. Playback works offline."); status.setTextColor(0xFFB9C4D5); status.setPadding(12,8,12,8); root.addView(status);
  addRow(root,new String[]{"Open video","Subtitles","Aspect ratio"},new Runnable[]{this::pickVideo,this::pickSubtitle,this::cycleAspect});
  addRow(root,new String[]{"Brightness −","Brightness +","Volume +"},new Runnable[]{()->setBrightness(-0.1f),()->setBrightness(0.1f),this::volumeUp});
  addRow(root,new String[]{"Cinema mode","Play / pause","Stop"},new Runnable[]{this::cinemaMode,this::togglePlayback,this::stopPlayback});
  TextView note=new TextView(this); note.setText("Wall projection requires compatible projector hardware or casting to an external display. A normal phone screen cannot project onto a wall by software alone."); note.setTextColor(0xFF8794A8); note.setTextSize(11); note.setPadding(12,8,12,12); root.addView(note);
  setContentView(root);
 }
 private void addRow(LinearLayout root,String[] labels,Runnable[] actions) {
  LinearLayout row=new LinearLayout(this); row.setGravity(Gravity.CENTER);
  for(int i=0;i<labels.length;i++){ Button b=new Button(this); b.setText(labels[i]); b.setTextSize(10); Runnable action=actions[i]; b.setOnClickListener(v->action.run()); row.addView(b,new LinearLayout.LayoutParams(0,-2,1)); }
  root.addView(row);
 }
 private void pickVideo(){ Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT); i.setType("video/*"); i.addCategory(Intent.CATEGORY_OPENABLE); startActivityForResult(i,PICK_VIDEO); }
 private void pickSubtitle(){ if(currentVideo==null){toast("Open a video first");return;} Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT); i.setType("*/*"); i.addCategory(Intent.CATEGORY_OPENABLE); startActivityForResult(i,PICK_SUBTITLE); }
 @Override protected void onActivityResult(int requestCode,int resultCode,Intent data){
  super.onActivityResult(requestCode,resultCode,data); if(resultCode!=RESULT_OK||data==null||data.getData()==null)return;
  Uri uri=data.getData(); try{getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception ignored){}
  if(requestCode==PICK_VIDEO){currentVideo=uri;player.setMediaItem(MediaItem.fromUri(uri));player.prepare();player.play();status.setText("Playing selected local video");}
  else if(requestCode==PICK_SUBTITLE&&currentVideo!=null){
   MediaItem.SubtitleConfiguration sub=new MediaItem.SubtitleConfiguration.Builder(uri).setMimeType(MimeTypes.TEXT_VTT).setLanguage("en").setSelectionFlags(C.SELECTION_FLAG_DEFAULT).build();
   MediaItem item=new MediaItem.Builder().setUri(currentVideo).setSubtitleConfigurations(java.util.Collections.singletonList(sub)).build();
   player.setMediaItem(item);player.prepare();player.play();status.setText("Loaded video with WebVTT subtitle track");
  }
 }
 private void setBrightness(float delta){brightness=Math.max(0.05f,Math.min(1f,brightness+delta));WindowManager.LayoutParams p=getWindow().getAttributes();p.screenBrightness=brightness;getWindow().setAttributes(p);toast("Brightness "+Math.round(brightness*100)+"%");}
 private void volumeUp(){AudioManager a=(AudioManager)getSystemService(AUDIO_SERVICE);a.adjustStreamVolume(AudioManager.STREAM_MUSIC,AudioManager.ADJUST_RAISE,AudioManager.FLAG_SHOW_UI);}
 private void cycleAspect(){aspectMode=(aspectMode+1)%3;int[] modes={AspectRatioFrameLayout.RESIZE_MODE_FIT,AspectRatioFrameLayout.RESIZE_MODE_ZOOM,AspectRatioFrameLayout.RESIZE_MODE_FILL};playerView.setResizeMode(modes[aspectMode]);toast(new String[]{"Fit","Zoom","Stretch"}[aspectMode]);}
 private void cinemaMode(){getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);}
 private void togglePlayback(){if(player!=null){if(player.isPlaying())player.pause();else player.play();}}
 private void stopPlayback(){if(player!=null)player.stop();status.setText("Playback stopped");}
 private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
 @Override protected void onDestroy(){if(player!=null){player.release();player=null;}super.onDestroy();}
}

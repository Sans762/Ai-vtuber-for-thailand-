package com.namo.airsync;

import android.Manifest;
import android.app.AlertDialog;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.database.Cursor;
import java.security.MessageDigest;
import org.json.JSONObject;
import android.view.*;
import android.widget.*;
import androidx.activity.ComponentActivity;
import androidx.camera.core.*;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import com.google.android.gms.nearby.Nearby;
import com.google.android.gms.nearby.connection.*;
import com.google.android.gms.wearable.*;
import com.google.mediapipe.framework.image.*;
import com.google.mediapipe.tasks.core.BaseOptions;
import com.google.mediapipe.tasks.vision.core.RunningMode;
import com.google.mediapipe.tasks.vision.gesturerecognizer.GestureRecognizer;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;

public class PhoneActivity extends ComponentActivity implements MessageClient.OnMessageReceivedListener {
 private static final String SERVICE="com.namo.airsync.lab.v2";
 private static final long LIMIT=100L*1024*1024;
 private final ExecutorService cameraExecutor=Executors.newSingleThreadExecutor(), files=Executors.newSingleThreadExecutor();
 private final GestureGate gate=new GestureGate();
 private TextView status; private ImageView photo; private PreviewView preview;
 private TextView fileLabel; private File staged; private String offerId, receiveId, expectedName, expectedMime, expectedHash; private long expectedSize; private boolean preparing, awaitingAck, saving; private int epoch; private final Handler timer=new Handler(Looper.getMainLooper());
 private ConnectionsClient nearby; private Uri selected, held; private String peer, pending; private boolean sender, offered, incomingOffer, receiving;
 private final Map<Long,Payload> incoming=new HashMap<>(); private long outgoing=-1;
 private GestureRecognizer recognizer; private ProcessCameraProvider provider; private long lastFrame;
 private boolean started, cameraStarting;
 @Override public void onCreate(Bundle b){super.onCreate(b);
  nearby=Nearby.getConnectionsClient(this);
  LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setPadding(24,24,24,24);
  ScrollView scroll=new ScrollView(this);scroll.addView(root);setContentView(scroll);
  TextView title=new TextView(this);title.setText("AirSync Lab");title.setTextSize(26);root.addView(title);
  status=new TextView(this);status.setText("เปิด Bluetooth และ Wi-Fi ทั้งสองเครื่อง ไม่ต้องต่อเราเตอร์");root.addView(status);
  photo=new ImageView(this);photo.setAdjustViewBounds(true);photo.setScaleType(ImageView.ScaleType.FIT_CENTER);root.addView(photo,new LinearLayout.LayoutParams(-1,420));
  fileLabel=new TextView(this);fileLabel.setText("ยังไม่ได้เลือกไฟล์");root.addView(fileLabel);
  button(root,"เลือกรูปหรือไฟล์",()->{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,2);});
  button(root,"เครื่องส่ง / Find receiver",()->begin(true));button(root,"เครื่องรับ / Ready to receive",()->begin(false));
  button(root,"เปิดกล้องตรวจจับมือ (ไม่บังคับ)",()->{if(checkSelfPermission(Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED)startCamera();else requestPermissions(new String[]{Manifest.permission.CAMERA},3);});
  preview=new PreviewView(this);root.addView(preview,new LinearLayout.LayoutParams(-1,350));
  button(root,"ส่งไฟล์ / หยิบ",()->gesture(GestureGate.Event.GRAB));button(root,"รับไฟล์ / ปล่อย",()->gesture(GestureGate.Event.RELEASE));
  button(root,"ยกเลิกการเชื่อมต่อ",()->reset("ยกเลิกแล้ว"));
  acceptShare(getIntent());
 }
 private void button(LinearLayout root,String s,Runnable r){Button b=new Button(this);b.setText(s);b.setOnClickListener(v->r.run());root.addView(b);}
 private void say(String s){runOnUiThread(()->status.setText(s));}
 private String[] required(){ArrayList<String> p=new ArrayList<>();if(Build.VERSION.SDK_INT>=31){p.add(Manifest.permission.BLUETOOTH_SCAN);p.add(Manifest.permission.BLUETOOTH_CONNECT);p.add(Manifest.permission.BLUETOOTH_ADVERTISE);}if(Build.VERSION.SDK_INT>=33)p.add(Manifest.permission.NEARBY_WIFI_DEVICES);else p.add(Manifest.permission.ACCESS_FINE_LOCATION);return p.toArray(new String[0]);}
 private boolean permitted(){for(String p:required())if(checkSelfPermission(p)!=PackageManager.PERMISSION_GRANTED)return false;return true;}
 @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);if(r==3&&checkSelfPermission(Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED)startCamera();}
 private void acceptShare(Intent i){if(Intent.ACTION_SEND.equals(i.getAction())){Uri u=i.getParcelableExtra(Intent.EXTRA_STREAM);if(u!=null&&"content".equals(u.getScheme()))choose(u);}}
 @Override protected void onActivityResult(int r,int c,Intent d){super.onActivityResult(r,c,d);if(r==2&&c==RESULT_OK&&d!=null&&d.getData()!=null)choose(d.getData());}
 private void choose(Uri u){try{if(!"content".equals(u.getScheme()))throw new IOException();selected=u;String type=getContentResolver().getType(u);photo.setImageDrawable(null);if(type!=null&&type.startsWith("image/")){try{photo.setImageURI(u);}catch(Exception ignored){}}fileLabel.setText(displayName(u));say("เลือกไฟล์แล้ว");}catch(Exception e){selected=null;say("เปิดไฟล์ไม่สำเร็จ");}}
 private String displayName(Uri u){try(Cursor c=getContentResolver().query(u,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){if(c!=null&&c.moveToFirst())return FileCheck.safeName(c.getString(0));}catch(Exception ignored){}return "file";}
 private void deleteStaged(){if(staged!=null){staged.delete();staged=null;}}
 private JSONObject msg(String kind,String id){JSONObject j=new JSONObject();try{j.put("kind",kind);j.put("id",id);}catch(Exception e){throw new IllegalStateException(e);}return j;}
 private void control(JSONObject value){String id=peer;if(id!=null)nearby.sendPayload(id,Payload.fromBytes(value.toString().getBytes(StandardCharsets.UTF_8))).addOnFailureListener(e->{if(id.equals(peer))reset("ส่งคำสั่งไม่สำเร็จ");});}
 private void timeout(String id){timer.postDelayed(()->{if(id.equals(offerId)||id.equals(receiveId))reset("หมดเวลารอไฟล์ กรุณาเชื่อมต่อใหม่");},180000);}
 private void progress(PayloadTransferUpdate u){long total=u.getTotalBytes();if(total>0)say("กำลังส่ง/รับ "+Math.min(100,100*u.getBytesTransferred()/total)+"%");}
 
 private void begin(boolean send){if(!permitted()){requestPermissions(required(),1);say("อนุญาตสิทธิ์ แล้วกดเลือกโหมดอีกครั้ง");return;}reset("");sender=send;started=true;
  if(send)nearby.startDiscovery(SERVICE,discovery,new DiscoveryOptions.Builder().setStrategy(Strategy.P2P_POINT_TO_POINT).build()).addOnSuccessListener(v->say("ค้นหาเครื่องรับ…")).addOnFailureListener(e->say("ค้นหาไม่ได้: "+e.getMessage()));
  else nearby.startAdvertising("AirSync receiver",SERVICE,life,new AdvertisingOptions.Builder().setStrategy(Strategy.P2P_POINT_TO_POINT).build()).addOnSuccessListener(v->say("รอเครื่องส่ง…")).addOnFailureListener(e->say("เปิดรับไม่ได้: "+e.getMessage()));
 }
 private final EndpointDiscoveryCallback discovery=new EndpointDiscoveryCallback(){public void onEndpointFound(String id,DiscoveredEndpointInfo info){if(!started||pending!=null||peer!=null)return;pending=id;nearby.stopDiscovery();nearby.requestConnection("AirSync sender",id,life).addOnFailureListener(e->reset("จับคู่ไม่สำเร็จ ลองใหม่"));}public void onEndpointLost(String id){}};
 private final ConnectionLifecycleCallback life=new ConnectionLifecycleCallback(){
  public void onConnectionInitiated(String id,ConnectionInfo info){if(!started||(pending!=null&&!pending.equals(id))||peer!=null){nearby.rejectConnection(id);return;}pending=id;new AlertDialog.Builder(PhoneActivity.this).setTitle("ยืนยันการจับคู่").setMessage("ตรวจว่ารหัสตรงกันทั้งสองเครื่อง: "+info.getAuthenticationDigits()).setPositiveButton("รหัสตรงกัน",(d,w)->nearby.acceptConnection(id,payloads)).setNegativeButton("ปฏิเสธ",(d,w)->{nearby.rejectConnection(id);reset("ปฏิเสธแล้ว");}).setOnCancelListener(d->{nearby.rejectConnection(id);reset("ยกเลิกแล้ว");}).show();}
  public void onConnectionResult(String id,ConnectionResolution result){if(!started||!id.equals(pending)){nearby.disconnectFromEndpoint(id);return;}if(result.getStatus().isSuccess()){peer=id;pending=null;nearby.stopAdvertising();nearby.stopDiscovery();say(sender?"จับคู่แล้ว กำมือหลังเลือกรูป":"จับคู่แล้ว รอเครื่องส่งหยิบรูป");}else reset("จับคู่ไม่สำเร็จ");}
  public void onDisconnected(String id){if(id.equals(peer)||id.equals(pending))reset("การเชื่อมต่อสิ้นสุด");}
 };
 private void reset(String s){epoch++;started=false;peer=null;pending=null;held=null;offered=false;incomingOffer=false;receiving=false;preparing=false;awaitingAck=false;saving=false;offerId=null;receiveId=null;outgoing=-1;for(Payload p:incoming.values()){try{p.asFile().close();}catch(Exception ignored){}}incoming.clear();nearby.stopAdvertising();nearby.stopDiscovery();nearby.stopAllEndpoints();deleteStaged();if(!s.isEmpty())say(s);}
 private void gesture(GestureGate.Event e){
  if(peer==null){say("จับคู่เครื่องก่อน");return;}
  if(e==GestureGate.Event.GRAB&&sender){
   if(selected==null){say("กรุณาเลือกไฟล์");return;}
   if(preparing||offered||awaitingAck||outgoing!=-1)return;
   preparing=true;Uri uri=selected;String id=UUID.randomUUID().toString();int session=epoch;String name=displayName(uri);String type=getContentResolver().getType(uri);String mime=type==null?"application/octet-stream":type;
   say("กำลังเตรียมไฟล์…");
   files.execute(()->{File f=null;try{
    f=File.createTempFile("send_",".tmp",getCacheDir());
    FileCheck.Digest digest;try(InputStream in=getContentResolver().openInputStream(uri);OutputStream out=new FileOutputStream(f)){if(in==null)throw new IOException("unreadable");digest=FileCheck.copy(in,out,LIMIT);}
    JSONObject m=msg("OFFER",id);m.put("name",name);m.put("mime",mime);m.put("size",digest.size);m.put("sha256",digest.sha256);
    File ready=f;runOnUiThread(()->{if(session!=epoch||peer==null){ready.delete();return;}preparing=false;staged=ready;offerId=id;offered=true;control(m);timeout(id);say("รอเครื่องรับยืนยัน: "+name);});
   }catch(Exception ex){if(f!=null)f.delete();runOnUiThread(()->{if(session==epoch){preparing=false;say("เตรียมไฟล์ไม่ได้ (จำกัด 100 MB)");}});}});
  }
  if(e==GestureGate.Event.RELEASE&&!sender&&incomingOffer&&!receiving&&!saving){receiving=true;incomingOffer=false;control(msg("REQUEST",receiveId));say("กำลังรับไฟล์…");}
 }
 private void sendHeld(){
  if(!sender||!offered||staged==null||peer==null)return;offered=false;
  try{Payload p=Payload.fromFile(staged);outgoing=p.getId();awaitingAck=true;String id=offerId;
   nearby.sendPayload(peer,p).addOnFailureListener(e->{if(id.equals(offerId)){control(msg("ERROR",id));reset("ส่งไฟล์ไม่ได้");}});say("กำลังส่งไฟล์…");
  }catch(Exception e){control(msg("ERROR",offerId));reset("อ่านไฟล์ไม่ได้");}
 }
 private final PayloadCallback payloads=new PayloadCallback(){
  public void onPayloadReceived(String id,Payload p){if(!id.equals(peer))return;
   if(p.getType()==Payload.Type.BYTES){try{
    JSONObject m=new JSONObject(new String(p.asBytes(),StandardCharsets.UTF_8));String kind=m.getString("kind"),token=m.getString("id");UUID.fromString(token);
    if("OFFER".equals(kind)&&!sender&&!receiving&&!saving&&!incomingOffer){
     long size=m.getLong("size");String hash=m.getString("sha256");if(size<0||size>LIMIT||!hash.matches("[0-9a-f]{64}")){control(msg("ERROR",token));return;}
     receiveId=token;expectedName=FileCheck.safeName(m.getString("name"));expectedMime=m.optString("mime","application/octet-stream");if(!expectedMime.matches("[A-Za-z0-9!#$&^_.+\\-]+/[A-Za-z0-9!#$&^_.+\\-]+"))expectedMime="application/octet-stream";
     expectedSize=size;expectedHash=hash;incomingOffer=true;fileLabel.setText(expectedName+" • "+size+" bytes");timeout(token);say("มีไฟล์พร้อมรับ: กดรับไฟล์ หรือกำมือแล้วแบมือ");
    }else if("REQUEST".equals(kind)&&token.equals(offerId))sendHeld();
    else if("ACK".equals(kind)&&sender&&awaitingAck&&token.equals(offerId)){awaitingAck=false;outgoing=-1;offerId=null;deleteStaged();say("ส่งสำเร็จ: เครื่องรับตรวจสอบและบันทึกไฟล์แล้ว");}
    else if("ERROR".equals(kind)&&(token.equals(offerId)||token.equals(receiveId)))reset("อีกเครื่องรายงานข้อผิดพลาด");
   }catch(Exception ex){say("ข้อมูลการส่งไม่ถูกต้อง");}}
   else if(p.getType()==Payload.Type.FILE){if(!sender&&receiving&&!saving&&incoming.isEmpty())incoming.put(p.getId(),p);else{nearby.cancelPayload(p.getId());try{p.asFile().close();}catch(Exception ignored){}}}
  }
  public void onPayloadTransferUpdate(String id,PayloadTransferUpdate u){if(!id.equals(peer))return;long key=u.getPayloadId();
   if(key==outgoing){if(u.getStatus()==PayloadTransferUpdate.Status.SUCCESS){outgoing=-1;say("ส่งข้อมูลแล้ว รอเครื่องรับตรวจสอบ…");}else if(u.getStatus()==PayloadTransferUpdate.Status.IN_PROGRESS)progress(u);else reset("ส่งไม่สำเร็จ");return;}
   if(!incoming.containsKey(key))return;
   if(u.getBytesTransferred()>LIMIT||u.getTotalBytes()>LIMIT){nearby.cancelPayload(key);reset("ไฟล์เกิน 100 MB");return;}
   if(u.getStatus()==PayloadTransferUpdate.Status.SUCCESS){Payload p=incoming.remove(key);receiving=false;saving=true;int session=epoch;String token=receiveId,name=expectedName,mime=expectedMime,hash=expectedHash;long size=expectedSize;files.execute(()->save(p,session,token,name,mime,hash,size));}
   else if(u.getStatus()==PayloadTransferUpdate.Status.IN_PROGRESS)progress(u);
   else reset("รับไม่สำเร็จ");
  }
 };
 private void save(Payload p,int session,String token,String name,String mime,String hash,long size){Uri output=null;Uri source=null;
  try{
   source=p.asFile().asUri();
   if(source==null)throw new IOException("missing payload URI");
   boolean image=mime.startsWith("image/");
   ContentValues v=new ContentValues();v.put(MediaStore.MediaColumns.DISPLAY_NAME,name);v.put(MediaStore.MediaColumns.MIME_TYPE,mime);v.put(MediaStore.MediaColumns.RELATIVE_PATH,image?"Pictures/AirSync":"Download/AirSync");v.put(MediaStore.MediaColumns.IS_PENDING,1);
   output=getContentResolver().insert(image?MediaStore.Images.Media.EXTERNAL_CONTENT_URI:MediaStore.Downloads.EXTERNAL_CONTENT_URI,v);if(output==null)throw new IOException("no output");
   FileCheck.Digest actual;try(InputStream in=getContentResolver().openInputStream(source);OutputStream out=getContentResolver().openOutputStream(output)){if(in==null||out==null)throw new IOException();actual=FileCheck.copy(in,out,LIMIT);}
   if(actual.size!=size||!actual.sha256.equals(hash))throw new IOException("integrity mismatch");
   v.clear();v.put(MediaStore.MediaColumns.IS_PENDING,0);if(getContentResolver().update(output,v,null,null)!=1)throw new IOException("publish failed");
   Uri saved=output;runOnUiThread(()->{if(epoch!=session)return;saving=false;receiveId=null;if(image){try{photo.setImageURI(saved);}catch(Exception ignored){}}fileLabel.setText(name);control(msg("ACK",token));say("รับและตรวจสอบไฟล์สำเร็จ: "+(image?"Pictures/AirSync":"Download/AirSync"));});
  }catch(Exception e){if(output!=null)try{getContentResolver().delete(output,null,null);}catch(Exception ignored){}runOnUiThread(()->{if(epoch==session){saving=false;receiveId=null;control(msg("ERROR",token));say("บันทึกหรือยืนยันความสมบูรณ์ไฟล์ไม่สำเร็จ");}});}
  finally{try{p.asFile().close();}catch(Exception ignored){}if(source!=null)try{getContentResolver().delete(source,null,null);}catch(Exception ignored){}}
 }
 private void startCamera(){if(cameraStarting||provider!=null)return;cameraStarting=true;
  try{recognizer=GestureRecognizer.createFromOptions(this,GestureRecognizer.GestureRecognizerOptions.builder().setBaseOptions(BaseOptions.builder().setModelAssetPath("gesture_recognizer.task").build()).setRunningMode(RunningMode.IMAGE).setNumHands(1).build());
   var future=ProcessCameraProvider.getInstance(this);future.addListener(()->{try{provider=future.get();Preview p=new Preview.Builder().build();p.setSurfaceProvider(preview.getSurfaceProvider());ImageAnalysis a=new ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888).build();a.setAnalyzer(cameraExecutor,this::analyze);provider.bindToLifecycle(this,CameraSelector.DEFAULT_FRONT_CAMERA,p,a);say("กล้องพร้อม: แบมือแล้วกำเพื่อหยิบ");}catch(Exception e){provider=null;say("เปิดกล้องไม่ได้: "+e.getMessage());}finally{cameraStarting=false;}},getMainExecutor());
  }catch(Exception e){cameraStarting=false;say("โหลดโมเดลไม่ได้: "+e.getMessage());}}
 private void analyze(ImageProxy f){Bitmap b=null,rotated=null;MPImage image=null;try{long now=SystemClock.elapsedRealtime();if(now-lastFrame<90)return;lastFrame=now;b=f.toBitmap();Matrix m=new Matrix();m.postRotate(f.getImageInfo().getRotationDegrees());rotated=Bitmap.createBitmap(b,0,0,b.getWidth(),b.getHeight(),m,true);image=new BitmapImageBuilder(rotated).build();var r=recognizer.recognize(image);String pose="None";if(!r.gestures().isEmpty()&&!r.gestures().get(0).isEmpty()){var c=r.gestures().get(0).get(0);if(c.score()>=0.75f)pose=c.categoryName();}var event=gate.update(pose,now);if(event!=GestureGate.Event.NONE)runOnUiThread(()->gesture(event));}catch(Exception e){android.util.Log.w("AirSync","Gesture analysis failed",e);}finally{if(image!=null)image.close();if(rotated!=null&&rotated!=b)rotated.recycle();if(b!=null)b.recycle();f.close();}}
 @Override protected void onStart(){super.onStart();Wearable.getMessageClient(this).addListener(this);}
 @Override protected void onStop(){Wearable.getMessageClient(this).removeListener(this);super.onStop();}
 @Override public void onMessageReceived(MessageEvent e){if("/airsync/grab".equals(e.getPath()))runOnUiThread(()->gesture(GestureGate.Event.GRAB));else if("/airsync/release".equals(e.getPath()))runOnUiThread(()->gesture(GestureGate.Event.RELEASE));}
 @Override protected void onDestroy(){reset("");if(provider!=null)provider.unbindAll();cameraExecutor.execute(()->{if(recognizer!=null)recognizer.close();});cameraExecutor.shutdown();files.shutdown();super.onDestroy();}
}

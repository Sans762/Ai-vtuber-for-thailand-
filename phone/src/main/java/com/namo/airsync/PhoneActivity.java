package com.namo.airsync;

import android.Manifest;
import android.app.AlertDialog;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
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
 private static final String SERVICE="com.namo.airsync.lab.v1";
 private static final long LIMIT=50L*1024*1024;
 private final ExecutorService cameraExecutor=Executors.newSingleThreadExecutor(), files=Executors.newSingleThreadExecutor();
 private final GestureGate gate=new GestureGate();
 private TextView status; private ImageView photo; private PreviewView preview;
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
  button(root,"เลือกรูป / Choose image",()->{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,2);});
  button(root,"เครื่องส่ง / Find receiver",()->begin(true));button(root,"เครื่องรับ / Ready to receive",()->begin(false));
  button(root,"เปิดกล้องตรวจจับมือ",()->{if(permitted())startCamera();else requestPermissions(required(),1);});
  preview=new PreviewView(this);root.addView(preview,new LinearLayout.LayoutParams(-1,350));
  button(root,"หยิบ (ทดสอบ)",()->gesture(GestureGate.Event.GRAB));button(root,"ปล่อย (ทดสอบ)",()->gesture(GestureGate.Event.RELEASE));
  button(root,"ยกเลิกการเชื่อมต่อ",()->reset("ยกเลิกแล้ว"));
  acceptShare(getIntent());
 }
 private void button(LinearLayout root,String s,Runnable r){Button b=new Button(this);b.setText(s);b.setOnClickListener(v->r.run());root.addView(b);}
 private void say(String s){runOnUiThread(()->status.setText(s));}
 private String[] required(){ArrayList<String> p=new ArrayList<>();p.add(Manifest.permission.CAMERA);if(Build.VERSION.SDK_INT>=31){p.add(Manifest.permission.BLUETOOTH_SCAN);p.add(Manifest.permission.BLUETOOTH_CONNECT);p.add(Manifest.permission.BLUETOOTH_ADVERTISE);}if(Build.VERSION.SDK_INT>=33)p.add(Manifest.permission.NEARBY_WIFI_DEVICES);else p.add(Manifest.permission.ACCESS_FINE_LOCATION);return p.toArray(new String[0]);}
 private boolean permitted(){for(String p:required())if(checkSelfPermission(p)!=PackageManager.PERMISSION_GRANTED)return false;return true;}
 private void acceptShare(Intent i){if(Intent.ACTION_SEND.equals(i.getAction())){Uri u=i.getParcelableExtra(Intent.EXTRA_STREAM);if(u!=null&&"content".equals(u.getScheme()))choose(u);}}
 @Override protected void onActivityResult(int r,int c,Intent d){super.onActivityResult(r,c,d);if(r==2&&c==RESULT_OK&&d!=null&&d.getData()!=null)choose(d.getData());}
 private void choose(Uri u){try{String type=getContentResolver().getType(u);if(type==null||!type.startsWith("image/")){say("รองรับเฉพาะรูปภาพ");return;}selected=u;photo.setImageURI(u);say("เลือกรูปแล้ว");}catch(Exception e){say("เปิดรูปไม่สำเร็จ");}}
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
 private void reset(String s){started=false;peer=null;pending=null;held=null;offered=false;incomingOffer=false;receiving=false;outgoing=-1;incoming.clear();nearby.stopAdvertising();nearby.stopDiscovery();nearby.stopAllEndpoints();if(!s.isEmpty())say(s);}
 private void control(String value){if(peer!=null)nearby.sendPayload(peer,Payload.fromBytes(value.getBytes(StandardCharsets.UTF_8))).addOnFailureListener(e->reset("ส่งคำสั่งไม่สำเร็จ"));}
 private void gesture(GestureGate.Event e){if(peer==null){say("จับคู่เครื่องก่อน");return;}
  if(e==GestureGate.Event.GRAB&&sender){if(selected==null||offered||outgoing!=-1)return;held=selected;offered=true;control("OFFER");say("หยิบรูปแล้ว รอเครื่องรับแบมือ");}
  if(e==GestureGate.Event.RELEASE&&!sender&&incomingOffer&&!receiving){receiving=true;incomingOffer=false;control("REQUEST");say("กำลังรับรูป…");}
 }
 private void sendHeld(){if(!sender||!offered||held==null||peer==null)return;offered=false;Uri uri=held;held=null;
  try{ParcelFileDescriptor fd=getContentResolver().openFileDescriptor(uri,"r");if(fd==null)throw new IOException();long size=fd.getStatSize();if(size<0||size>LIMIT){fd.close();control("ERROR");say("ไฟล์ต้องมีขนาดไม่เกิน 50 MB และทราบขนาด");return;}
   Payload p=Payload.fromFile(fd);outgoing=p.getId();nearby.sendPayload(peer,p).addOnFailureListener(e->{outgoing=-1;control("ERROR");say("ส่งไฟล์ไม่ได้");});say("กำลังส่งรูปต้นฉบับ…");
  }catch(Exception e){control("ERROR");say("อ่านไฟล์ไม่ได้");}}
 private final PayloadCallback payloads=new PayloadCallback(){
  public void onPayloadReceived(String id,Payload p){if(!id.equals(peer))return;if(p.getType()==Payload.Type.BYTES){String text=new String(p.asBytes(),StandardCharsets.UTF_8);if("OFFER".equals(text)&&!sender&&!receiving){incomingOffer=true;say("มีรูปพร้อมรับ: กำมือแล้วแบมือ");}else if("REQUEST".equals(text))sendHeld();else if("ERROR".equals(text)){receiving=false;incomingOffer=false;say("เครื่องส่งอ่านไฟล์ไม่ได้");}}
   else if(p.getType()==Payload.Type.FILE){if(!sender&&receiving&&incoming.isEmpty())incoming.put(p.getId(),p);else nearby.cancelPayload(p.getId());}}
  public void onPayloadTransferUpdate(String id,PayloadTransferUpdate u){if(!id.equals(peer))return;long key=u.getPayloadId();if(key==outgoing){if(u.getStatus()==PayloadTransferUpdate.Status.SUCCESS){outgoing=-1;say("ส่งสำเร็จ");}else if(u.getStatus()!=PayloadTransferUpdate.Status.IN_PROGRESS){outgoing=-1;say("ส่งไม่สำเร็จ");}return;}
   if(!incoming.containsKey(key))return;if(u.getBytesTransferred()>LIMIT||u.getTotalBytes()>LIMIT){nearby.cancelPayload(key);incoming.remove(key);receiving=false;say("ไฟล์เกินขนาด");return;}
   if(u.getStatus()==PayloadTransferUpdate.Status.SUCCESS){Payload p=incoming.remove(key);receiving=false;files.execute(()->save(p));}else if(u.getStatus()!=PayloadTransferUpdate.Status.IN_PROGRESS){incoming.remove(key);receiving=false;say("รับไม่สำเร็จ");}}
 };
 private void save(Payload p){File temp=null;Uri output=null;try{
  temp=File.createTempFile("air", ".tmp",getCacheDir());Uri source=p.asFile().asUri();InputStream stream=source!=null?getContentResolver().openInputStream(source):new ParcelFileDescriptor.AutoCloseInputStream(p.asFile().asParcelFileDescriptor());
  try(InputStream in=stream;OutputStream out=new FileOutputStream(temp)){if(in==null)throw new IOException();byte[] buf=new byte[32768];long size=0;for(int n;(n=in.read(buf))!=-1;){size+=n;if(size>LIMIT)throw new IOException();out.write(buf,0,n);}}
  BitmapFactory.Options opt=new BitmapFactory.Options();opt.inJustDecodeBounds=true;BitmapFactory.decodeFile(temp.getPath(),opt);if(opt.outWidth<1||opt.outHeight<1||opt.outMimeType==null)throw new IOException("not image");String mime=opt.outMimeType;String ext=android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(mime);if(ext==null)ext="img";
  ContentValues v=new ContentValues();v.put(MediaStore.Images.Media.DISPLAY_NAME,"AirSync_"+System.currentTimeMillis()+"."+ext);v.put(MediaStore.Images.Media.MIME_TYPE,mime);v.put(MediaStore.Images.Media.RELATIVE_PATH,"Pictures/AirSync");v.put(MediaStore.Images.Media.IS_PENDING,1);output=getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,v);if(output==null)throw new IOException();
  try(InputStream in=new FileInputStream(temp);OutputStream out=getContentResolver().openOutputStream(output)){if(out==null)throw new IOException();byte[] buf=new byte[32768];for(int n;(n=in.read(buf))!=-1;)out.write(buf,0,n);}
  v.clear();v.put(MediaStore.Images.Media.IS_PENDING,0);getContentResolver().update(output,v,null,null);Uri saved=output;runOnUiThread(()->{photo.setImageURI(saved);say("รับรูปแล้ว: Pictures/AirSync");});
 }catch(Exception e){if(output!=null)getContentResolver().delete(output,null,null);say("บันทึกรูปไม่สำเร็จ");}finally{if(temp!=null)temp.delete();}}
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

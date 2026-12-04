package com.namo.airsync;
import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import androidx.lifecycle.LifecycleService;
import androidx.camera.core.*;
import androidx.camera.lifecycle.ProcessCameraProvider;
import com.google.android.gms.nearby.Nearby;
import com.google.android.gms.nearby.connection.*;
import com.google.mediapipe.framework.image.*;
import com.google.mediapipe.tasks.core.BaseOptions;
import com.google.mediapipe.tasks.vision.core.RunningMode;
import com.google.mediapipe.tasks.vision.gesturerecognizer.GestureRecognizer;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import org.json.JSONObject;

public class SystemTransfer extends LifecycleService {
 static SystemTransfer instance;
 private static final String ID="com.namo.airsync.system.v1", CH="airsync_session";
 private static final long MAX=25L*1024*1024;
 private final Handler main=new Handler(Looper.getMainLooper());
 private final ExecutorService worker=Executors.newSingleThreadExecutor(), camera=Executors.newSingleThreadExecutor();
 private final GestureGate gate=new GestureGate();
 private ConnectionsClient link;private String peer,pending,pairCode,offer,request,hash;
 private long length,sendPayload=-1;private File staged;private Payload incoming;private boolean receiving,writing,busy,alive,cameraBound,providerLoading;
 private volatile int generation;private ProcessCameraProvider provider;private GestureRecognizer model;private long frameAt;private String status="กำลังเริ่ม";private boolean setup;
 private WindowAccess.Target last;
 String code(){return pairCode;}String state(){return status;}
 private final Runnable poll=new Runnable(){public void run(){if(alive){windowChanged();main.postDelayed(this,500);}}};
 @Override public void onCreate(){super.onCreate();instance=this;link=Nearby.getConnectionsClient(this);getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel(CH,"AirSync session",NotificationManager.IMPORTANCE_LOW));}
 @Override public int onStartCommand(Intent i,int flags,int start){super.onStartCommand(i,flags,start);if(i==null||"stop".equals(i.getAction())){stopSelf();return START_NOT_STICKY;}
  try{startForeground(41,notice(),ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA|ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE);}catch(Exception e){stopSelf();return START_NOT_STICKY;}
  if(alive)return START_NOT_STICKY;alive=true;setup=true;boolean search=i.getBooleanExtra("search",false);
  if(search)link.startDiscovery(ID,discover,new DiscoveryOptions.Builder().setStrategy(Strategy.P2P_POINT_TO_POINT).build()).addOnFailureListener(e->fail("ค้นหาไม่สำเร็จ"));else link.startAdvertising("AirSync",ID,life,new AdvertisingOptions.Builder().setStrategy(Strategy.P2P_POINT_TO_POINT).build()).addOnFailureListener(e->fail("เปิดรับไม่สำเร็จ"));
  update(search?"กำลังค้นหาเครื่อง A":"รอเครื่อง B จับคู่");main.post(poll);return START_NOT_STICKY;
 }
 private Notification notice(){PendingIntent open=PendingIntent.getActivity(this,1,new Intent(this,SystemSetupActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);PendingIntent stop=PendingIntent.getService(this,2,new Intent(this,SystemTransfer.class).setAction("stop"),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);return new Notification.Builder(this,CH).setSmallIcon(android.R.drawable.ic_menu_share).setContentTitle("AirSync • เปิดบริการส่งภาพ").setContentText("แตะเพื่อจัดการ หรือหยุดบริการ").setContentIntent(open).setOngoing(true).setVisibility(Notification.VISIBILITY_PRIVATE).addAction(new Notification.Action.Builder(null,"หยุด",stop).build()).build();}
 private void update(String s){status=s;}
 private void feedback(){if(!permitted())return;try{android.os.Vibrator v=getSystemService(android.os.Vibrator.class);if(v!=null&&v.hasVibrator())v.vibrate(android.os.VibrationEffect.createOneShot(65,android.os.VibrationEffect.DEFAULT_AMPLITUDE));}catch(Exception ignored){}}
 private void fail(String s){update(s);cancelTransfer();}
 private WindowAccess.Target target(){return WindowAccess.instance==null?null:WindowAccess.instance.current();}
 private boolean permitted(){return alive&&peer!=null&&target()!=null;}
 void windowChanged(){
  if(!alive)return;WindowAccess.Target now=target();
  if(now==null||peer==null){if(cameraBound&&provider!=null){provider.unbindAll();cameraBound=false;}if(last!=null){cancelTransfer();update("พักบริการในแอปที่ไม่อนุญาต");}last=null;return;}
  if(last!=null&&(last.id!=now.id||!last.pkg.equals(now.pkg)))cancelTransfer();
  last=now;if(!cameraBound)bindCamera();
 }
 private void bindCamera(){
  if(provider==null){if(providerLoading)return;providerLoading=true;var f=ProcessCameraProvider.getInstance(this);f.addListener(()->{try{if(!alive)return;provider=f.get();if(permitted())bindCamera();}catch(Exception e){update("เปิดกล้องไม่ได้");}finally{providerLoading=false;}},getMainExecutor());return;}
  if(cameraBound||!permitted())return;
  try{if(model==null)model=GestureRecognizer.createFromOptions(this,GestureRecognizer.GestureRecognizerOptions.builder().setBaseOptions(BaseOptions.builder().setModelAssetPath("gesture_recognizer.task").build()).setRunningMode(RunningMode.IMAGE).setNumHands(1).build());
   camera.execute(gate::reset);ImageAnalysis a=new ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888).build();a.setAnalyzer(camera,this::analyze);provider.bindToLifecycle(this,CameraSelector.DEFAULT_FRONT_CAMERA,a);cameraBound=true;update("พร้อมกำมือ / แบมือ");
  }catch(Exception e){update("กล้องไม่พร้อม");}
 }
 private void analyze(ImageProxy f){Bitmap b=null,rot=null;MPImage im=null;try{long t=SystemClock.elapsedRealtime();if(t-frameAt<120)return;frameAt=t;int session=generation;b=f.toBitmap();Matrix m=new Matrix();m.postRotate(f.getImageInfo().getRotationDegrees());rot=Bitmap.createBitmap(b,0,0,b.getWidth(),b.getHeight(),m,true);im=new BitmapImageBuilder(rot).build();var r=model.recognize(im);String pose="None";if(!r.gestures().isEmpty()&&!r.gestures().get(0).isEmpty()){var c=r.gestures().get(0).get(0);if(c.score()>=.8f)pose=c.categoryName();}var ev=gate.update(pose,t);if(ev!=GestureGate.Event.NONE)main.post(()->{if(session==generation&&permitted())gesture(ev);});}catch(Exception e){android.util.Log.w("AirSync","gesture",e);}finally{if(im!=null)im.close();if(rot!=null&&rot!=b)rot.recycle();if(b!=null)b.recycle();f.close();}}
 private final EndpointDiscoveryCallback discover=new EndpointDiscoveryCallback(){public void onEndpointFound(String id,DiscoveredEndpointInfo info){if(!alive||pending!=null||peer!=null)return;pending=id;link.stopDiscovery();link.requestConnection("AirSync",id,life).addOnFailureListener(e->fail("เชื่อมต่อไม่สำเร็จ"));}public void onEndpointLost(String id){}};
 private final ConnectionLifecycleCallback life=new ConnectionLifecycleCallback(){
  public void onConnectionInitiated(String id,ConnectionInfo info){if(!alive||!setup||peer!=null||(pending!=null&&!pending.equals(id))){link.rejectConnection(id);return;}pending=id;pairCode=info.getAuthenticationDigits();update("ตรวจรหัสบนทั้งสองเครื่อง: "+pairCode);}
  public void onConnectionResult(String id,ConnectionResolution r){if(!alive||!id.equals(pending)){link.disconnectFromEndpoint(id);return;}pending=null;pairCode=null;setup=false;if(r.getStatus().isSuccess()){peer=id;link.stopAdvertising();link.stopDiscovery();update("เชื่อมต่อแล้ว — เปิดแอปที่อนุญาต");}else update("จับคู่ไม่สำเร็จ กรุณาหยุดแล้วเริ่มใหม่");}
  public void onDisconnected(String id){if(id.equals(peer)||id.equals(pending)){peer=null;pending=null;pairCode=null;cancelTransfer();windowChanged();update("หลุดการเชื่อมต่อ กรุณาเริ่มใหม่");}}
 };
 void confirm(){if(pairCode!=null&&pending!=null){String id=pending;pairCode=null;link.acceptConnection(id,payload).addOnFailureListener(e->fail("ยืนยันไม่ได้"));update("รออีกเครื่องยืนยัน");}}
 private JSONObject message(String type,String id){JSONObject j=new JSONObject();try{j.put("type",type);j.put("id",id);}catch(Exception e){throw new IllegalStateException(e);}return j;}
 private void control(JSONObject m){String p=peer;if(p!=null&&permitted())link.sendPayload(p,Payload.fromBytes(m.toString().getBytes(StandardCharsets.UTF_8))).addOnFailureListener(e->fail("ส่งคำสั่งไม่ได้"));}
 private void cancelTransfer(){generation++;if(sendPayload!=-1)link.cancelPayload(sendPayload);if(incoming!=null){link.cancelPayload(incoming.getId());try{incoming.asFile().close();}catch(Exception ignored){}}incoming=null;sendPayload=-1;offer=null;request=null;receiving=false;writing=false;busy=false;if(staged!=null){staged.delete();staged=null;}if(alive)camera.execute(gate::reset);}
 private void expire(String id){main.postDelayed(()->{if(id.equals(offer)||id.equals(request)){cancelTransfer();update("หมดเวลาส่งภาพ");}},120000);}
 private void gesture(GestureGate.Event ev){
  if(!permitted())return;
  if(ev==GestureGate.Event.RELEASE&&request!=null&&!receiving&&!writing){receiving=true;control(message("GET",request));update("กำลังรับภาพ");return;}
  if(ev!=GestureGate.Event.GRAB||busy||offer!=null||request!=null)return;
  WindowAccess.Target t=target();if(t==null)return;busy=true;int session=generation;WindowAccess.instance.capture(t,b->{
   if(b==null||session!=generation||!permitted()){if(b!=null)b.recycle();if(session==generation)busy=false;return;}
   worker.execute(()->{File f=null;try{f=File.createTempFile("grab_",".png",getCacheDir());try(OutputStream out=new FileOutputStream(f)){if(!b.compress(Bitmap.CompressFormat.PNG,100,out))throw new IOException();}FileCheck.Digest d;try(InputStream in=new FileInputStream(f)){d=FileCheck.copy(in,new OutputStream(){public void write(int b){}public void write(byte[] b,int off,int len){}},MAX);}File file=f;String id=UUID.randomUUID().toString();JSONObject m=message("OFFER",id);m.put("size",d.size);m.put("hash",d.sha256);
    main.post(()->{if(session!=generation||!permitted()){file.delete();return;}busy=false;staged=file;offer=id;control(m);expire(id);update("หยิบภาพแล้ว — รอรับ");feedback();});
   }catch(Exception e){if(f!=null)f.delete();main.post(()->{if(session==generation){busy=false;update("จับภาพไม่สำเร็จ");}});}finally{b.recycle();}});
  });
 }
 private final PayloadCallback payload=new PayloadCallback(){
  public void onPayloadReceived(String endpoint,Payload p){if(!endpoint.equals(peer)||!permitted()){if(p.getType()==Payload.Type.FILE){link.cancelPayload(p.getId());try{p.asFile().close();}catch(Exception ignored){}}return;}
   if(p.getType()==Payload.Type.BYTES){try{JSONObject m=new JSONObject(new String(p.asBytes(),StandardCharsets.UTF_8));String type=m.getString("type"),id=m.getString("id");UUID.fromString(id);
    if("OFFER".equals(type)&&!busy&&offer==null&&request==null){long n=m.getLong("size");String h=m.getString("hash");if(n<1||n>MAX||!h.matches("[0-9a-f]{64}"))return;request=id;length=n;hash=h;camera.execute(gate::reset);expire(id);update("มีภาพรอรับ — แบมือ");feedback();}
    else if("GET".equals(type)&&id.equals(offer)&&staged!=null&&sendPayload==-1){Payload file=Payload.fromFile(staged);sendPayload=file.getId();link.sendPayload(peer,file).addOnFailureListener(e->fail("ส่งภาพไม่ได้"));}
    else if("ACK".equals(type)&&id.equals(offer)){cancelTransfer();update("ส่งภาพสำเร็จ");feedback();}
   }catch(Exception e){fail("ข้อมูลส่งภาพผิดพลาด");}}
   else if(p.getType()==Payload.Type.FILE){if(receiving&&!writing&&incoming==null)incoming=p;else link.cancelPayload(p.getId());}
  }
  public void onPayloadTransferUpdate(String endpoint,PayloadTransferUpdate u){if(!endpoint.equals(peer))return;if(!permitted()){cancelTransfer();return;}
   if(u.getPayloadId()==sendPayload){if(u.getStatus()==PayloadTransferUpdate.Status.FAILURE||u.getStatus()==PayloadTransferUpdate.Status.CANCELED)fail("ส่งไม่สำเร็จ");return;}
   if(incoming==null||incoming.getId()!=u.getPayloadId())return;
   if(u.getBytesTransferred()>MAX||u.getTotalBytes()>MAX){cancelTransfer();return;}
   if(u.getStatus()==PayloadTransferUpdate.Status.SUCCESS){Payload file=incoming;incoming=null;writing=true;receiving=false;int session=generation;String id=request,h=hash;long size=length;worker.execute(()->save(file,session,id,h,size));}else if(u.getStatus()!=PayloadTransferUpdate.Status.IN_PROGRESS)fail("รับไม่สำเร็จ");
  }
 };
 private void save(Payload file,int session,String id,String h,long size){Uri src=null,dest=null;try{
  src=file.asFile().asUri();if(src==null)throw new IOException();
  ContentValues v=new ContentValues();v.put(MediaStore.MediaColumns.DISPLAY_NAME,"AirSync_"+System.currentTimeMillis()+".png");v.put(MediaStore.MediaColumns.MIME_TYPE,"image/png");v.put(MediaStore.MediaColumns.RELATIVE_PATH,"Pictures/AirSync");v.put(MediaStore.MediaColumns.IS_PENDING,1);
  dest=getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,v);if(dest==null)throw new IOException();FileCheck.Digest d;try(InputStream in=getContentResolver().openInputStream(src);OutputStream out=getContentResolver().openOutputStream(dest)){if(in==null||out==null)throw new IOException();d=FileCheck.copy(in,out,MAX);}
  if(d.size!=size||!h.equals(d.sha256))throw new IOException();Uri finalDest=dest;
  main.post(()->{try{if(session!=generation||!permitted()){getContentResolver().delete(finalDest,null,null);return;}ContentValues done=new ContentValues();done.put(MediaStore.MediaColumns.IS_PENDING,0);if(getContentResolver().update(finalDest,done,null,null)!=1)throw new IOException();control(message("ACK",id));cancelTransfer();update("รับภาพแล้วใน Pictures/AirSync");feedback();}catch(Exception e){getContentResolver().delete(finalDest,null,null);fail("บันทึกไม่สำเร็จ");}});
 }catch(Exception e){if(dest!=null)getContentResolver().delete(dest,null,null);main.post(()->{if(session==generation)fail("ตรวจสอบภาพไม่ผ่าน");});}finally{try{file.asFile().close();}catch(Exception ignored){}if(src!=null)try{getContentResolver().delete(src,null,null);}catch(Exception ignored){}}
 }
 @Override public void onDestroy(){alive=false;instance=null;main.removeCallbacksAndMessages(null);cancelTransfer();link.stopAllEndpoints();link.stopAdvertising();link.stopDiscovery();if(provider!=null)provider.unbindAll();camera.execute(()->{if(model!=null)model.close();});camera.shutdown();worker.shutdown();super.onDestroy();}
}

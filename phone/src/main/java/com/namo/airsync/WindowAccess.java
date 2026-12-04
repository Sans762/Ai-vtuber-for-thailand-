package com.namo.airsync;
import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.*;
import android.app.KeyguardManager;
import android.os.PowerManager;
import android.graphics.Bitmap;
import android.hardware.HardwareBuffer;
import java.util.*;
public class WindowAccess extends AccessibilityService {
 static WindowAccess instance;
 @Override protected void onServiceConnected(){instance=this;}
 @Override public void onAccessibilityEvent(AccessibilityEvent e){SystemTransfer s=SystemTransfer.instance;if(s!=null)s.windowChanged();}
 @Override public void onInterrupt(){}
 @Override public boolean onUnbind(android.content.Intent i){instance=null;SystemTransfer s=SystemTransfer.instance;if(s!=null)s.stopSelf();return super.onUnbind(i);}
 @Override public void onDestroy(){instance=null;SystemTransfer s=SystemTransfer.instance;if(s!=null)s.stopSelf();super.onDestroy();}
 static final class Target {final int id;final String pkg;Target(int i,String p){id=i;pkg=p;}}
 Target current(){
  try{
   if(android.os.Build.VERSION.SDK_INT<34||!getSystemService(PowerManager.class).isInteractive()||getSystemService(KeyguardManager.class).isKeyguardLocked())return null;
   AccessibilityNodeInfo root=getRootInActiveWindow();if(root==null)return null;
   String pkg=String.valueOf(root.getPackageName());int id=root.getWindowId();
   Set<String> selected=getSharedPreferences("system",0).getStringSet("allow",Collections.emptySet());
   if(!CapturePolicy.allowed(pkg,selected,true,false))return null;
   boolean found=false;for(AccessibilityWindowInfo w:getWindows()){if(w.getId()==id&&w.getType()==AccessibilityWindowInfo.TYPE_APPLICATION&&w.isActive()&&w.isFocused())found=true;else if(w.getType()==AccessibilityWindowInfo.TYPE_INPUT_METHOD&&w.isActive())return null;}
   if(!found)return null;
   ArrayDeque<AccessibilityNodeInfo> q=new ArrayDeque<>();q.add(root);int count=0;
   while(!q.isEmpty()){AccessibilityNodeInfo n=q.remove();if(++count>1500||n.isPassword()||(n.isFocused()&&n.isEditable()))return null;for(int i=0;i<n.getChildCount();i++){AccessibilityNodeInfo child=n.getChild(i);if(child!=null)q.add(child);}}
   return new Target(id,pkg);
  }catch(Exception e){return null;}
 }
 interface Result {void done(Bitmap b);}
 void capture(Target target,Result cb){
  if(android.os.Build.VERSION.SDK_INT<34){cb.done(null);return;}
  try{takeScreenshotOfWindow(target.id,getMainExecutor(),new TakeScreenshotCallback(){
   public void onSuccess(ScreenshotResult r){HardwareBuffer buffer=r.getHardwareBuffer();Bitmap copy=null;try{Target now=current();if(now!=null&&now.id==target.id&&now.pkg.equals(target.pkg)){Bitmap hw=Bitmap.wrapHardwareBuffer(buffer,r.getColorSpace());if(hw!=null){copy=hw.copy(Bitmap.Config.ARGB_8888,false);hw.recycle();}}}catch(Exception ignored){}finally{buffer.close();}cb.done(copy);}
   public void onFailure(int error){cb.done(null);}
  });}catch(Exception e){cb.done(null);}
 }
}

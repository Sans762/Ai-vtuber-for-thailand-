package com.namo.airsync;
import java.util.Set;
public final class CapturePolicy {
 private CapturePolicy(){}
 public static final String[] PACKAGES={"com.miui.gallery","com.google.android.apps.photos","com.android.gallery3d","com.transsion.gallery","com.transsion.gallery2","com.sec.android.gallery3d","com.android.chrome","org.mozilla.firefox","com.facebook.katana","jp.naver.line.android","com.android.documentsui","com.google.android.documentsui"};
 public static final String[] LABELS={"Xiaomi Gallery","Google Photos","Android Gallery","Transsion Gallery","Transsion Gallery 2","Samsung Gallery","Chrome","Firefox","Facebook","LINE","Android Files","Google Documents"};
 public static boolean allowed(String pkg,Set<String> selected,boolean unlocked,boolean password){
  if(!unlocked||password||pkg==null||!selected.contains(pkg))return false;
  for(String p:PACKAGES)if(p.equals(pkg))return true;
  return false;
 }
}

package com.namo.airsync;
import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.util.*;
public class SystemSetupActivity extends Activity {
 private TextView status;private Button confirm;private final Handler timer=new Handler(Looper.getMainLooper());
 private final Runnable poll=new Runnable(){public void run(){SystemTransfer s=SystemTransfer.instance;status.setText(s==null?"ยังไม่เปิดบริการ":s.state());confirm.setVisibility(s!=null&&s.code()!=null?View.VISIBLE:View.GONE);timer.postDelayed(this,400);}};
 @Override public void onCreate(Bundle b){super.onCreate(b);
  ScrollView sc=new ScrollView(this);LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setPadding(24,48,24,32);sc.addView(root);setContentView(sc);
  TextView h=new TextView(this);h.setText("AirSync • ส่งภาพจากแอปอื่น");h.setTextSize(24);root.addView(h);
  TextView desc=new TextView(this);desc.setText("Android 14 ขึ้นไป • เปิดสิทธิ์ด้วยตนเอง • กล้องทำงานเฉพาะแอปที่เลือก • กำมือจับภาพหน้าต่างและแบมือรับ • ไม่บันทึกภาพกล้อง • ไม่รองรับแอปธนาคาร");root.addView(desc);
  status=new TextView(this);root.addView(status);
  button(root,"1. เปิดสิทธิ์ Accessibility",()->startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
  button(root,"2. เลือกแอปที่อนุญาต",this::chooseApps);
  button(root,"3. เครื่อง A — เปิดรอจับคู่",()->start(false));
  button(root,"เครื่อง B — ค้นหาเครื่อง A",()->start(true));
  confirm=button(root,"รหัสตรงกัน — ยืนยัน",()->{SystemTransfer s=SystemTransfer.instance;if(s!=null)s.confirm();});confirm.setVisibility(View.GONE);
  button(root,"ปฏิเสธ / หยุดบริการ",()->stopService(new Intent(this,SystemTransfer.class)));
  TextView note=new TextView(this);note.setText("เมื่อทั้งสองเครื่องเชื่อมต่อแล้ว ออกจากหน้านี้ เปิดแกลเลอรีหรือแอปที่อนุญาตทั้งสองเครื่อง กำมือที่เครื่องส่งและแบมือที่เครื่องรับ ภาพจะบันทึกใน Pictures/AirSync");root.addView(note);
 }
 private Button button(LinearLayout r,String label,Runnable a){Button b=new Button(this);b.setText(label);b.setAllCaps(false);b.setOnClickListener(v->a.run());r.addView(b);return b;}
 private void chooseApps(){Set<String> old=getSharedPreferences("system",0).getStringSet("allow",Collections.emptySet());boolean[] checked=new boolean[CapturePolicy.PACKAGES.length];for(int i=0;i<checked.length;i++)checked[i]=old.contains(CapturePolicy.PACKAGES[i]);new AlertDialog.Builder(this).setTitle("อนุญาตเฉพาะแอปเหล่านี้").setMultiChoiceItems(CapturePolicy.LABELS,checked,(d,i,on)->checked[i]=on).setPositiveButton("บันทึก",(d,w)->{Set<String> values=new HashSet<>();for(int i=0;i<checked.length;i++)if(checked[i])values.add(CapturePolicy.PACKAGES[i]);getSharedPreferences("system",0).edit().putStringSet("allow",values).apply();}).setNegativeButton("ยกเลิก",null).show();}
 private void start(boolean search){
  if(Build.VERSION.SDK_INT<34){status.setText("ต้องใช้ Android 14 ขึ้นไป");return;}if(WindowAccess.instance==null){status.setText("เปิด Accessibility ก่อน");return;}
  if(getSharedPreferences("system",0).getStringSet("allow",Collections.emptySet()).isEmpty()){chooseApps();return;}
  String[] perms={Manifest.permission.CAMERA,Manifest.permission.BLUETOOTH_CONNECT,Manifest.permission.BLUETOOTH_SCAN,Manifest.permission.BLUETOOTH_ADVERTISE,Manifest.permission.NEARBY_WIFI_DEVICES,Manifest.permission.POST_NOTIFICATIONS};
  ArrayList<String> missing=new ArrayList<>();for(String p:perms)if(checkSelfPermission(p)!=PackageManager.PERMISSION_GRANTED)missing.add(p);
  if(!missing.isEmpty()){requestPermissions(missing.toArray(new String[0]),8);status.setText("อนุญาตสิทธิ์แล้วกดเริ่มอีกครั้ง");return;}
  try{startForegroundService(new Intent(this,SystemTransfer.class).putExtra("search",search));}catch(Exception e){status.setText("เปิดบริการไม่ได้: "+e.getMessage());}
 }
 @Override protected void onResume(){super.onResume();timer.post(poll);}
 @Override protected void onPause(){timer.removeCallbacks(poll);super.onPause();}
}

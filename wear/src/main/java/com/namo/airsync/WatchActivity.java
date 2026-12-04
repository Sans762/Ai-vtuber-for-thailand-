package com.namo.airsync;
import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.*;
import com.google.android.gms.wearable.Wearable;
public class WatchActivity extends Activity {
 private TextView status;
 @Override public void onCreate(Bundle b){super.onCreate(b);LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setGravity(Gravity.CENTER);root.setPadding(20,15,20,15);setContentView(root);TextView title=new TextView(this);title.setText("AirSync Watch");root.addView(title);status=new TextView(this);status.setText("เปิด AirSync บนมือถือ");status.setGravity(Gravity.CENTER);root.addView(status);button(root,"หยิบ / Grab","/airsync/grab");button(root,"ปล่อย / Release","/airsync/release");}
 private void button(LinearLayout root,String label,String path){Button b=new Button(this);b.setText(label);b.setOnClickListener(v->send(path));root.addView(b);}
 private void send(String path){status.setText("ค้นหามือถือ…");Wearable.getNodeClient(this).getConnectedNodes().addOnSuccessListener(nodes->{if(nodes.isEmpty()){status.setText("ไม่พบมือถือ");return;}if(nodes.size()!=1){status.setText("พบหลายเครื่อง กรุณาเชื่อมเพียงเครื่องเดียว");return;}Wearable.getMessageClient(this).sendMessage(nodes.get(0).getId(),path,new byte[0]).addOnSuccessListener(i->status.setText("ส่งคำสั่งแล้ว")).addOnFailureListener(e->status.setText("ส่งไม่สำเร็จ"));}).addOnFailureListener(e->status.setText("เชื่อมต่อไม่ได้"));}
}

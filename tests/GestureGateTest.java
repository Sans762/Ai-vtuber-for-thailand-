import com.namo.airsync.GestureGate;
public class GestureGateTest {
 static void eq(Object a,Object b){if(!a.equals(b))throw new AssertionError(a+" != "+b);}
 public static void main(String[] args){
  var g=new GestureGate();var n=GestureGate.Event.NONE;
  eq(g.update("Open_Palm",0),n);eq(g.update("Open_Palm",240),n);
  eq(g.update("Closed_Fist",250),n);eq(g.update("Closed_Fist",400),n);eq(g.update("Closed_Fist",480),GestureGate.Event.GRAB);
  eq(g.update("Closed_Fist",900),n);eq(g.update("Open_Palm",950),n);eq(g.update("Open_Palm",1190),GestureGate.Event.RELEASE);
  g.reset();eq(g.update("Closed_Fist",1200),n);eq(g.update("Closed_Fist",1440),n);
  eq(g.update("Open_Palm",1500),n);eq(g.update("Open_Palm",1740),GestureGate.Event.RELEASE);
  g.reset();eq(g.update("Open_Palm",2000),n);eq(g.update("Open_Palm",2240),n);eq(g.update("None",2250),n);eq(g.update("None",2490),n);eq(g.update("Closed_Fist",2500),n);eq(g.update("Closed_Fist",2740),n);
  System.out.println("GestureGate: all checks passed");
 }
}

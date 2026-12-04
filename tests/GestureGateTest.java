import com.namo.airsync.GestureGate;
public class GestureGateTest {
 static void eq(Object a,Object b){if(!a.equals(b))throw new AssertionError(a+" != "+b);}
 public static void main(String[] args){
  var g=new GestureGate();var n=GestureGate.Event.NONE;
  eq(g.update("Closed_Fist",0),n);eq(g.update("Closed_Fist",200),n);eq(g.update("Closed_Fist",270),GestureGate.Event.GRAB);eq(g.update("Closed_Fist",900),n);
  eq(g.update("Open_Palm",1000),n);eq(g.update("Open_Palm",1270),GestureGate.Event.RELEASE);
  g.reset();eq(g.update("Open_Palm",1400),n);eq(g.update("Open_Palm",1670),GestureGate.Event.RELEASE);
  g.reset();eq(g.update("Closed_Fist",1800),n);eq(g.update("None",1900),n);eq(g.update("None",2200),n);eq(g.update("Closed_Fist",2300),n);eq(g.update("Closed_Fist",2570),GestureGate.Event.GRAB);
  System.out.println("GestureGate: all checks passed");
 }
}

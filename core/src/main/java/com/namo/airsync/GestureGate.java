package com.namo.airsync;
public final class GestureGate {
 public enum Event { NONE, GRAB, RELEASE }
 private String candidate="", stable=""; private long since;
 public Event update(String pose,long now){
  if(!pose.equals(candidate)){candidate=pose;since=now;return Event.NONE;}
  if(now-since<260||stable.equals(candidate))return Event.NONE;
  stable=candidate;
  if("Closed_Fist".equals(stable))return Event.GRAB;
  if("Open_Palm".equals(stable))return Event.RELEASE;
  return Event.NONE;
 }
 public void reset(){candidate="";stable="";since=0;}
}

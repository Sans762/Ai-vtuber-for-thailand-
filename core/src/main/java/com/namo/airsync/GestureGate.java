package com.namo.airsync;
/** Stable pose transitions; no repeated firing while a pose is held. */
public final class GestureGate {
 public enum Event { NONE, GRAB, RELEASE }
 private String candidate="", stable=""; private long since=0; private boolean opened=false, closed=false;
 public Event update(String pose, long now) {
  if (!pose.equals(candidate)) {candidate=pose; since=now; return Event.NONE;}
  if (now-since<220 || stable.equals(candidate)) return Event.NONE;
  stable=candidate;
  if (stable.equals("Open_Palm")) {boolean release=closed; opened=true; closed=false; return release?Event.RELEASE:Event.NONE;}
  if (stable.equals("Closed_Fist")) {boolean grab=opened; closed=true; opened=false; return grab?Event.GRAB:Event.NONE;}
  opened=false; closed=false; return Event.NONE;
 }
 public void reset(){candidate="";stable="";since=0;opened=false;closed=false;}
}

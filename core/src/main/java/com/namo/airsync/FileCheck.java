package com.namo.airsync;
import java.io.*;
import java.security.*;
public final class FileCheck {
 private FileCheck(){}
 public static String safeName(String value){if(value==null)return "file";StringBuilder b=new StringBuilder();for(int i=0;i<value.length()&&b.length()<100;i++){char c=value.charAt(i);if(c<32||c==127||c=='/'||c==92||c==':'||c=='*'||c=='?'||c=='"'||c=='<'||c=='>'||c=='|')b.append('_');else b.append(c);}String n=b.toString().trim();return n.isEmpty()||n.equals(".")||n.equals("..")?"file":n;}
 public static final class Digest {public final long size;public final String sha256;Digest(long n,String h){size=n;sha256=h;}}
 public static Digest copy(InputStream in,OutputStream out,long limit)throws IOException {try{MessageDigest md=MessageDigest.getInstance("SHA-256");byte[] buf=new byte[32768];long size=0;int n;while((n=in.read(buf))!=-1){size+=n;if(size>limit)throw new IOException("limit");md.update(buf,0,n);out.write(buf,0,n);}StringBuilder hex=new StringBuilder();for(byte b:md.digest())hex.append(String.format(java.util.Locale.ROOT,"%02x",b&255));return new Digest(size,hex.toString());}catch(NoSuchAlgorithmException e){throw new IOException(e);}}
}

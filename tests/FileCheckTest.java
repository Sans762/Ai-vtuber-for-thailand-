import com.namo.airsync.FileCheck;
import java.io.*;
import java.nio.charset.StandardCharsets;
public class FileCheckTest {
 public static void main(String[] args)throws Exception{
  byte[] src="abc".getBytes(StandardCharsets.UTF_8);
  ByteArrayOutputStream out=new ByteArrayOutputStream();
  FileCheck.Digest d=FileCheck.copy(new ByteArrayInputStream(src),out,3);
  if(d.size!=3||!d.sha256.equals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad")||!java.util.Arrays.equals(src,out.toByteArray()))throw new AssertionError("digest or copy");
  try{FileCheck.copy(new ByteArrayInputStream(src),new ByteArrayOutputStream(),2);throw new AssertionError("limit");}catch(IOException expected){}
  if(!FileCheck.safeName("a/b:c.txt").equals("a_b_c.txt")||!FileCheck.safeName("..").equals("file"))throw new AssertionError("name");
  System.out.println("FileCheck: all checks passed");
 }
}

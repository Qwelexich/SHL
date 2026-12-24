package ru.doska;
import java.io.*;
import java.util.*;
import static org.junit.Assert.*;
import org.junit.Test;
public class BetaTest {
    @Test public void releases(){
        assertTrue(UpdatePolicy.newer("v0.10","0.9-beta"));
        assertTrue(UpdatePolicy.newer("v0.7.1-beta","0.7-beta"));
        assertTrue(UpdatePolicy.newer("v0.7","0.7-beta"));
        assertFalse(UpdatePolicy.newer("v0.7-beta","0.7"));
        assertFalse(UpdatePolicy.newer("v0.7-beta","0.7-beta"));
        assertFalse(UpdatePolicy.newer("v0.6","0.7-beta"));
        assertFalse(UpdatePolicy.newer("test", "0.7-beta"));
        assertFalse(UpdatePolicy.newer("v999999999999.0","0.7"));
    }
    @Test public void assetIdentity(){
        assertTrue(UpdatePolicy.matches("v0.7.1-beta","SHL-0.7.1-beta.apk"));
        assertTrue(UpdatePolicy.matches("v0.8","SHL-0.8.apk"));
        assertFalse(UpdatePolicy.matches("v0.8","SHL-source-0.8.apk"));
        assertFalse(UpdatePolicy.matches("v0.8","SHL-0.7.apk"));
        assertFalse(UpdatePolicy.matches("v0.8-beta","SHL-0.8.apk"));
        assertFalse(UpdatePolicy.matches("../0.8","SHL-../0.8.apk"));
    }
    @Test public void restrictedDownloads(){
        assertTrue(UpdatePolicy.allowed("https://github.com/Qwelexich/SHL/releases/download/v0.8/SHL-0.8.apk"));
        assertTrue(UpdatePolicy.allowed("https://release-assets.githubusercontent.com/file"));
        for(String bad:new String[]{"http://github.com/file","https://github.com.evil.org","https://github.com@evil.org","file:///tmp/1","https://github.com:9090/bad"})
            assertFalse(UpdatePolicy.allowed(bad));
    }
    @Test public void stagedFile()throws Exception{
        File dst=File.createTempFile("update",".apk");
        try{
            String digest="sha256:ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
            UpdatePolicy.copy(new ByteArrayInputStream("abc".getBytes()),dst,3,digest);
            assertEquals(3,dst.length());
            assertThrows(IOException.class,()->UpdatePolicy.copy(new ByteArrayInputStream("abcd".getBytes()),dst,3,digest));
            assertFalse(dst.exists());
            assertThrows(IOException.class,()->UpdatePolicy.copy(new ByteArrayInputStream("abc".getBytes()),dst,3,"sha256:0000"));
            assertFalse(dst.exists());
        }finally{dst.delete();}
    }
    @Test public void embeddedSchedule()throws Exception{
        File file=new File("src/main/assets/schedule.onnx");
        assertEquals(2497089,file.length());
    }
}

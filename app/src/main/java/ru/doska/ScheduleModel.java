package ru.doska;

import java.io.*;
import java.net.*;
import java.security.*;
import java.util.*;
import java.util.function.IntConsumer;
import javax.net.ssl.HttpsURLConnection;

/** Only the model is transferred. No screenshot or schedule enters this class. */
final class ScheduleModel {
    static final String URL="https://huggingface.co/metrika-labs/PP-OCRv6_tiny_rec_cyrillic_onnx/resolve/4c81739cc05ca5e0c03e5718d97030b2c450759e/inference.onnx";
    static final int SIZE=2497089;
    static final String SHA="d771f6c56dcab919552b7e2e86aa502a8aec465d186cb72a47022afd8a829559";
    static File file(File dir){return new File(dir,"schedule-"+SHA.substring(0,12)+".onnx");}

    static void download(File dst,IntConsumer progress)throws IOException {
        URL next=new URL(URL);
        for(int i=0;i<6;i++){
            String host=next.getHost().toLowerCase(Locale.ROOT);
            if(!next.getProtocol().equals("https")||!(host.equals("huggingface.co")||
                    host.endsWith(".huggingface.co")||host.endsWith(".hf.co")))throw new IOException("Host");
            HttpsURLConnection c=(HttpsURLConnection)next.openConnection();
            c.setInstanceFollowRedirects(false);c.setConnectTimeout(14000);c.setReadTimeout(25000);
            c.setUseCaches(false);c.setRequestProperty("Accept-Encoding","identity");
            try{
                int code=c.getResponseCode();
                if(code>=300&&code<400){
                    String location=c.getHeaderField("Location");
                    if(location==null)throw new IOException("Redirect");
                    next=new URL(next,location);continue;
                }
                if(code!=200)throw new IOException("HTTP "+code);
                try(InputStream in=c.getInputStream()){install(in,dst,progress);}
                return;
            }finally{c.disconnect();}
        }
        throw new IOException("Too many redirects");
    }
    static void install(InputStream in,File dst,IntConsumer progress)throws IOException{
        if(in==null)throw new IOException("Missing file");
        File tmp=File.createTempFile("schedule",".part",dst.getAbsoluteFile().getParentFile());
        try{
            MessageDigest md;
            try{md=MessageDigest.getInstance("SHA-256");}catch(NoSuchAlgorithmException e){throw new AssertionError(e);}
            int total=0,last=-1;
            try(FileOutputStream out=new FileOutputStream(tmp)){
                byte[] buf=new byte[32768];int n;
                while((n=in.read(buf))!=-1){
                    total+=n;
                    if(total>SIZE)throw new IOException("Size");
                    out.write(buf,0,n);md.update(buf,0,n);
                    int pct=100*total/SIZE;
                    if(pct!=last){progress.accept(pct);last=pct;}
                }
            }
            StringBuilder hex=new StringBuilder();
            for(byte b:md.digest())hex.append(String.format(Locale.ROOT,"%02x",b&255));
            if(total!=SIZE||!SHA.equals(hex.toString()))throw new IOException("Checksum");
            if(!tmp.renameTo(dst))throw new IOException("Install");
        }finally{tmp.delete();}
    }
}

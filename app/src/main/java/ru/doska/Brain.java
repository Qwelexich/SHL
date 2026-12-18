package ru.doska;

import android.content.*;
import android.net.Uri;
import java.io.*;
import java.security.*;
import java.util.*;

final class Brain {
    static final String HASH="6a1a2eb6d15622bf3c96857206351ba97e1af16c30d7a74ee38970e434e9407e";
    static final long SIZE=1117320736L;
    static final String URL="https://huggingface.co/Qwen/Qwen2.5-1.5B-Instruct-GGUF/resolve/main/qwen2.5-1.5b-instruct-q4_k_m.gguf";
    static File model(Context c){return new File(c.getFilesDir(),"qwen.gguf");}
    static boolean ready(Context c){return model(c).length()==SIZE;}
    static void install(Context c,Uri uri,java.util.function.IntConsumer progress)throws Exception{
        File part=new File(c.getFilesDir(),"qwen.part");
        try{
            MessageDigest md=MessageDigest.getInstance("SHA-256");
            try(InputStream in=c.getContentResolver().openInputStream(uri);
                FileOutputStream out=new FileOutputStream(part)){
                byte[] buf=new byte[262144];
                int n,last=-1;long total=0;
                while((n=in.read(buf))!=-1){
                    total+=n;
                    if(total>SIZE)throw new IOException();
                    md.update(buf,0,n);out.write(buf,0,n);
                    int pct=(int)(100*total/SIZE);
                    if(pct!=last){progress.accept(pct);last=pct;}
                }
            }
            StringBuilder hex=new StringBuilder();
            for(byte b:md.digest())hex.append(String.format(Locale.ROOT,"%02x",b&255));
            if(!HASH.equals(hex.toString())||!part.renameTo(model(c)))throw new IOException();
        }finally{part.delete();}
    }
    private static native int predict(String file,String prompt,String options);
    static String subject(Context c,String body){
        String options="mathematics\nalgebra\ngeometry\nRussian\nliterature\nEnglish\nphysics\nchemistry\nbiology\nhistory\ngeography\nsociology\ncomputer science\nnature\nmusic\nart\ntechnology\nphysical education\nGerman\nother";
        String p="<|im_start|>user\nWhich school subject is this homework for? Answer in English.\n"+
                body.substring(0,Math.min(230,body.length())).replace('<',' ')+
                "<|im_end|>\n<|im_start|>assistant\nThe school subject is";
        try {
            System.loadLibrary("doska");
            int i=predict(model(c).getPath(),p,options);
            return i<0?null:Parser.SUBJECTS[i];
        }catch(LinkageError e){return null;}
    }
}

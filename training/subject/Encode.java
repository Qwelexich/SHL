package ru.doska;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
public class Encode {
 public static void main(String[] args)throws Exception{
    List<String> kinds=Arrays.asList("title","topic","question","excerpt","seed","short","noise","independent","control");
    List<String> parts=Arrays.asList("train","val","test","board","eval");
    try(BufferedReader br=new BufferedReader(new InputStreamReader(new FileInputStream(args[0]),StandardCharsets.UTF_8));
        DataOutputStream out=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(args[1]),1<<20))){
        String line;int n=0;long sum=0;
        while((line=br.readLine())!=null){
            String[] fields=line.split("\t",5);
            if(fields.length!=5)throw new IOException("invalid rows at "+n);
            int kind=kinds.indexOf(fields[2]),split=parts.indexOf(fields[0]),y=Integer.parseInt(fields[3]);
            if(kind<0||split<0||y<0||y>19)throw new IOException("invalid class");
            long[] keys=SchoolFeatures.encode(fields[4]);
            out.writeInt(Integer.reverseBytes((kind<<16)|(split<<8)|y));out.writeInt(Integer.reverseBytes(keys.length));
            for(long x:keys)out.writeLong(Long.reverseBytes(x));
            n++;sum+=keys.length;
        }
        System.out.println("documents "+n+" unique document features "+sum);
    }
 }
}

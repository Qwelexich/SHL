package ru.doska;
import java.io.*;
import java.net.URI;
import java.security.*;
import java.util.*;
import java.util.regex.*;

final class UpdatePolicy {
    static final long MAX=180L*1024*1024;
    private static final Pattern VERSION=Pattern.compile("v?([0-9]{1,5})[.]([0-9]{1,5})(?:[.]([0-9]{1,5}))?(-beta)?");
    private static long number(String name){
        Matcher m=VERSION.matcher(name);
        if(!m.matches())return -1;
        return ((Long.parseLong(m.group(1))*100000+Long.parseLong(m.group(2)))*100000+
                (m.group(3)==null?0:Long.parseLong(m.group(3))))*2+(m.group(4)==null?1:0);
    }
    static boolean newer(String candidate,String current){
        return number(current)>=0&&number(candidate)>number(current);
    }
    static boolean matches(String tag,String filename){
        return number(tag)>=0&&filename.equals("Doska-"+tag.replaceFirst("^v","")+".apk");
    }
    static boolean allowed(String url){
        try{
            URI u=URI.create(url);
            return "https".equals(u.getScheme())&&u.getUserInfo()==null&&u.getPort()==-1&&
                    Arrays.asList("api.github.com","github.com","release-assets.githubusercontent.com",
                    "objects.githubusercontent.com").contains(u.getHost());
        }catch(IllegalArgumentException ex){return false;}
    }
    static void copy(InputStream in,File dst,long size,String digest)throws IOException{
        boolean valid=false;
        try{
            if(in==null||size>MAX)throw new IOException("size");
            MessageDigest md;
            try{md=MessageDigest.getInstance("SHA-256");}catch(NoSuchAlgorithmException e){throw new AssertionError(e);}
            long total=0;
            try(FileOutputStream out=new FileOutputStream(dst)){
                byte[] buf=new byte[65536];int n;
                while((n=in.read(buf))!=-1){
                    total+=n;
                    if(total>MAX||size>0&&total>size)throw new IOException("too large");
                    out.write(buf,0,n);md.update(buf,0,n);
                }
            }
            if(total==0||size>0&&total!=size)throw new IOException("truncated");
            if(digest!=null){
                StringBuilder hex=new StringBuilder("sha256:");
                for(byte b:md.digest())hex.append(String.format(Locale.ROOT,"%02x",b&255));
                if(!digest.equals(hex.toString()))throw new IOException("digest");
            }
            valid=true;
        }finally{if(!valid)dst.delete();}
    }
}

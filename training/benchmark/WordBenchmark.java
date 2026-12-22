package ru.doska;
import java.io.*;
import java.nio.*;
import java.nio.file.*;
public class WordBenchmark{
 public static void main(String[] args)throws Exception{
    String abc=Files.readString(Path.of(args[0]+"/ink.txt")).trim();
    LetterModel model=new LetterModel(new FileInputStream(args[0]+"/letters.txt"));
    double[] weights={0,.5};int[] correct=new int[weights.length],edits=correct.clone();
    int total=0,chars=0;
    try(DataInputStream d=new DataInputStream(new BufferedInputStream(new FileInputStream(args[1])))){
     while(d.available()>0){
        int n=d.readUnsignedShort(),size=d.readInt();
        if(n==0||size<=0||size>1000000||size%abc.length()!=0) throw new IOException("Invalid record");
        String ref=new String(d.readNBytes(n),"UTF-8");
        FloatBuffer f=ByteBuffer.wrap(d.readNBytes(4*size)).asFloatBuffer();total++;chars+=ref.length();
        for(int i=0;i<weights.length;i++){
            String pred=model.read(f.duplicate(),abc,weights[i]);
            if(pred.equals(ref))correct[i]++;
            edits[i]+=BoardBenchmark.distance(ref,pred);
        }
     }
    }
    for(int i=0;i<weights.length;i++)System.out.println(weights[i]+" "+correct[i]+"/"+total+" CER="+(edits[i]*1./chars));
 }
}

package ru.doska;

import ai.onnxruntime.*;
import java.util.*;
import java.util.regex.*;
import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;

/** Two-line lesson cards. Locate strokes relative to their row background, then read locally. */
final class ScheduleReader {
    static final class Result {
        int day;
        final List<Timetable.Lesson> rows=new ArrayList<>();
    }
    private static final Pattern TIMES=Pattern.compile("(?<![0-9])([01]?[0-9]|2[0-3])[:.](\\d{2})[-–—−~]+([01]?[0-9]|2[0-3])[:.](\\d{2})(?![0-9])");
    static int[] times(String text){
        Matcher m=TIMES.matcher(text.replaceAll("\\s",""));
        if(!m.find())return null;
        int a=Integer.parseInt(m.group(2)),b=Integer.parseInt(m.group(4));
        int start=Integer.parseInt(m.group(1))*60+a,end=Integer.parseInt(m.group(3))*60+b;
        return a<60&&b<60&&end>start?new int[]{start,end}:null;
    }
    static String subject(String text){
        String name=text.replaceAll("^[^а-яА-ЯёЁa-zA-Z0-9]+|[^а-яА-ЯёЁa-zA-Z0-9)]+$","").trim();
        name=name.replaceFirst("^[PР][rг][оo](?=[А-Я])","Pro");
        String key=Parser.norm(name).replace(" ","");
        if(key.startsWith("основыинформатик")||key.startsWith("информатик"))return "Информатика";
        if(key.startsWith("изобразительно"))return "ИЗО";
        if(key.startsWith("физическаякультур"))return "Физкультура";
        for(String s:Parser.SUBJECTS)if(Parser.norm(s).replace(" ","").equals(key))return s;
        return name;
    }
    private final int w,h;
    private final int[] pixels;
    private final byte[] contrast;
    private final List<String> vocab=new ArrayList<>();
    private final OrtEnvironment env=OrtEnvironment.getEnvironment();
    private OrtSession session;
    ScheduleReader(int[] pixels,int w,int h,InputStream alphabet)throws IOException{
        this.w=w;this.h=h;this.pixels=pixels;
        try(BufferedReader br=new BufferedReader(new InputStreamReader(alphabet,StandardCharsets.UTF_8))){
            vocab.add("");String s;while((s=br.readLine())!=null)vocab.add(s);
        }
        if(w<160||h<100||pixels.length!=w*h)throw new IOException("Image size");
        contrast=new byte[w*h];
        for(int y=0;y<h;y++){
            int[] hist=new int[256];int bg=0;
            for(int x=w/10;x<w*9/10;x++){
                int a=gray(pixels[y*w+x]);if(++hist[a]>hist[bg])bg=a;
            }
            for(int x=0;x<w;x++){
                int a=gray(pixels[y*w+x]);
                contrast[y*w+x]=(byte)Math.max(0,bg<128?a-bg:bg-a);
            }
        }
    }
    static int gray(int c){return ((c>>16&255)*77+(c>>8&255)*150+(c&255)*29)>>8;}
    int ink(int x,int y){return contrast[y*w+x]&255;}
    static class Box {
        int x,y,r,b;
        Box(int x,int y,int r,int b){this.x=x;this.y=y;this.r=r;this.b=b;}
        int height(){return b-y;}
    }
    private List<Box> bands(){
        List<Box> out=new ArrayList<>();
        int first=-1,last=-1;
        for(int y=0;y<=h;y++){
            int count=0;
            if(y<h)for(int x=w/16;x<w*36/100;x++)if(ink(x,y)>32)count++;
            if(count>=Math.max(3,w/120)){
                if(first<0)first=y;
                last=y;
            }else if(first>=0&&(y==h||y-last>Math.max(1,w/350))){
                int height=last+1-first;
                if(height>=Math.max(5,w/80)&&height<w/8)out.add(new Box(0,first,w,last+1));
                first=-1;
            }
        }
        return out;
    }
    private Box trim(Box row,int left,int right){
        int a=-1,b=-1;
        for(int x=left;x<right;x++){
            boolean mark=false;
            for(int y=row.y;y<row.b;y++)if(ink(x,y)>32){mark=true;break;}
            if(!mark)continue;
            if(b>0&&x-b>row.height()*1.25)break;
            if(a<0)a=x;
            b=x+1;
        }
        return b-a<3?null:new Box(a,row.y,b,row.b);
    }
    private String read(Box box,float scale)throws OrtException,IOException{
        if(box==null)return "";
        int height=box.height(),pad=Math.max(2,Math.round(height*.26f));
        int x0=box.x-pad,y0=box.y-pad,bw=box.r-box.x+pad*2,bh=height+pad*2;
        int tw=Math.min(1280,Math.max(16,Math.round(48f*bw/bh*scale))),stride=Math.max(320,tw);
        int size=stride*48;
        float[] data=new float[3*size];
        int peak=1;
        for(int y=box.y;y<box.b;y++)for(int x=box.x;x<box.r;x++)peak=Math.max(peak,ink(x,y));
        for(int y=0;y<48;y++)for(int x=0;x<tw;x++){
            int xx=x0+(int)((x+.5)*bw/tw),yy=y0+(int)((y+.5)*bh/48);
            int v=xx<0||yy<0||xx>=w||yy>=h?0:ink(xx,yy);
            float a=1-2*Math.max(0,Math.min(1,(v-10f)/Math.max(24,peak-18)));
            int i=y*stride+x;data[i]=data[i+size]=data[i+size*2]=a;
        }
        try(OnnxTensor t=OnnxTensor.createTensor(env,FloatBuffer.wrap(data),new long[]{1,3,48,stride});
            OrtSession.Result result=session.run(Collections.singletonMap("x",t))){
            FloatBuffer f=((OnnxTensor)result.get(0)).getFloatBuffer();
            if(f.remaining()%vocab.size()!=0)throw new IOException("Alphabet mismatch");
            StringBuilder sb=new StringBuilder();int prev=0;
            while(f.hasRemaining()){
                int k=0;float best=f.get();
                for(int i=1;i<vocab.size();i++){float a=f.get();if(a>best){best=a;k=i;}}
                if(k!=0&&k!=prev)sb.append(vocab.get(k));prev=k;
            }
            return sb.toString().trim();
        }
    }
    private boolean color(int x,int y){
        int c=pixels[y*w+x],a=c>>16&255,b=c>>8&255,d=c&255;
        return Math.max(a,Math.max(b,d))-Math.min(a,Math.min(b,d))>85;
    }
    private int selectedDay()throws IOException,OrtException{
        // Locate a highlighted day near the top of a single-day timetable.
        int max=0,center=0,cy=0;
        for(int y=h/16;y<Math.min(h/3,w);y++){
            for(int x=0;x<w;){
                if(!color(x,y)){x++;continue;}
                int first=x++;
                while(x<w&&color(x,y))x++;
                int len=x-first;
                if(len>max&&len>w/16&&len<w/5){max=len;center=(first+x)/2;cy=y;}
            }
        }
        if(max==0)return 0;
        // A calendar icon can precede a six-day week. Read the label instead of
        // using the horizontal position, and leave the day unconfirmed if unclear.
        int top=cy,bottom=cy;
        while(top>0&&color(center-max/3,top-1))top--;
        while(bottom<h-1&&color(center-max/3,bottom+1))bottom++;
        if(bottom-top<max*.45||bottom-top>max*1.35)return 0;
        int middle=(top+bottom)/2;
        int left=center-max/4,right=center+max/4;
        if(left<0||right>=w||middle+max/3>=h)return 0;
        int bg=gray(pixels[(middle+max/6)*w+left]);
        for(int y=middle;y<=middle+max/3;y++)for(int x=left;x<right;x++)
            contrast[y*w+x]=(byte)Math.max(0,Math.abs(gray(pixels[y*w+x])-bg)-22);
        String[] days={"пн","вт","ср","чт","пт","сб","вс"};
        for(int shift:new int[]{11,9,13,7}){
            int y=middle+max*shift/100;
            Box label=new Box(center-max*15/100,y,center+max*15/100,y+Math.max(6,max*18/100));
            String day=Parser.norm(read(label,1)).replace(" ","");
            for(int i=0;i<7;i++)if(days[i].equals(day))return i+1;
        }
        return 0;
    }
    Result scan(File model,int fallback)throws IOException,OrtException{
        Result result=new Result();
        List<Box> rows=bands();
        try(OrtSession.SessionOptions options=new OrtSession.SessionOptions()){
            options.setIntraOpNumThreads(1);options.setInterOpNumThreads(1);
            try(OrtSession net=env.createSession(model.getAbsolutePath(),options)){
                session=net;result.day=selectedDay();
                for(int i=1;i<rows.size()&&i<110&&result.rows.size()<20;i++){
                    Box row=rows.get(i),title=rows.get(i-1);
                    if(row.y-title.b>Math.max(row.height(),title.height())*1.65)continue;
                    Box time=trim(row,w/16,w*58/100);
                    if(time==null||time.r-time.x<row.height()*3)continue;
                    String raw=read(time,1);
                    if(raw.isEmpty())continue;
                    int[] pair=times(raw);
                    if(pair==null&&raw.matches(".*[0-9].*[0-9].*"))pair=times(read(time,1.3f));
                    if(pair==null)continue;
                    String name=subject(read(trim(title,w/16,w*84/100),1));
                    String room=read(trim(row,w*76/100,w*95/100),1).replaceFirst("(?iu)^каб[. ]*","").trim();
                    if(!room.matches("[а-яА-ЯёЁa-zA-Z0-9 ./-]{1,14}"))room="";
                    if(!Timetable.validName(name))continue;
                    result.rows.add(new Timetable.Lesson(result.day==0?fallback:result.day,pair[0],pair[1],name,room));
                    i++;
                }
            }
        }
        return result;
    }
}

package ru.doska;

import ai.onnxruntime.*;
import java.util.*;
import java.io.*;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;
import java.util.function.IntConsumer;

/** Pure Java pipeline shared between desktop regression checks and Android. */
final class Board {
    static final class Line {
        int x,y,r,b,score;
        String raw="",text="",alternative="";
        boolean selected,check;
        int height(){return b-y;}
        int width(){return r-x;}
        public String toString(){return x+","+y+" "+score+(selected?" + ":" - ")+raw+" -> "+text+" | "+alternative;}
    }
    interface Assets { InputStream open(String path)throws IOException; }
    final int[] pixels;
    final int w,h;
    final Assets assets;
    final List<String> vocab=new ArrayList<>();
    final OrtEnvironment env=OrtEnvironment.getEnvironment();
    Board(int[] p,int w,int h,Assets a){pixels=p;this.w=w;this.h=h;assets=a;}
    OrtSession model(String name,OrtSession.SessionOptions options)throws IOException,OrtException{
        try(InputStream in=assets.open(name)){
            byte[] data=new byte[in.available()];
            new DataInputStream(in).readFully(data);
            return env.createSession(data,options);
        }
    }
    static int limit(int a,int hi){return Math.max(0,Math.min(hi,a));}
    static int channel(int a,int shift){return a>>shift&255;}
    // Bilinear sampling in BGR order. No full-size resized bitmap required.
    float[] input(int x,int y,int r,int b,int cols,int rows,int stride,boolean detect,boolean inverse,double contrast){
        int size=rows*stride;
        float[] dst=new float[size*3];
        double[] mean={.485,.456,.406},std={.229,.224,.225};
        for(int j=0;j<rows;j++){
            double sy=Math.max(0,(j+.5)*(b-y)/rows-.5+y);
            int top=(int)sy, bottom=Math.min(h-1,top+1);
            double dy=sy-top;
            for(int i=0;i<cols;i++){
                double sx=Math.max(0,(i+.5)*(r-x)/cols-.5+x);
                int left=(int)sx,right=Math.min(w-1,left+1);
                double dx=sx-left;
                int a=pixels[top*w+left],c=pixels[top*w+right],d=pixels[bottom*w+left],e=pixels[bottom*w+right];
                for(int k=0;k<3;k++){
                    int shift=k*8;
                    double v=Math.round((channel(a,shift)*(1-dx)+channel(c,shift)*dx)*(1-dy)
                            +(channel(d,shift)*(1-dx)+channel(e,shift)*dx)*dy);
                    if(inverse)v=255-v;
                    if(contrast!=1)v=Math.max(0,255-(255-v)*contrast);
                    dst[k*size+j*stride+i]=(float)(detect?(v/255-mean[k])/std[k]:v/127.5-1);
                }
            }
        }
        return dst;
    }
    FloatBuffer run(OrtSession session,float[] data,int width,int height)throws OrtException{
        try(OnnxTensor t=OnnxTensor.createTensor(env,FloatBuffer.wrap(data),new long[]{1,3,height,width});
            OrtSession.Result out=session.run(Collections.singletonMap(session.getInputNames().iterator().next(),t))){
            return ((OnnxTensor)out.get(0)).getFloatBuffer();
        }
    }
    List<Line> detect(OrtSession s)throws OrtException{
        double f=Math.min(2.,960./Math.max(w,h));
        int dw=32*Math.max(1,(int)Math.round(w*f/32)),dh=32*Math.max(1,(int)Math.round(h*f/32));
        FloatBuffer pred=run(s,input(0,0,w,h,dw,dh,dw,true,false,1),dw,dh);
        boolean[] mask=new boolean[dw*dh];
        int[] queue=new int[mask.length];
        for(int i=0;i<mask.length;i++)mask[i]=pred.get(i)>.3;
        List<Line> lines=new ArrayList<>();
        for(int start=0;start<mask.length;start++){
            if(!mask[start])continue;
            int n=1,x=dw,y=dh,r=0,b=0;
            queue[0]=start;mask[start]=false;
            for(int j=0;j<n;j++){
                int pos=queue[j],cx=pos%dw,cy=pos/dw;
                x=Math.min(x,cx);y=Math.min(y,cy);r=Math.max(r,cx+1);b=Math.max(b,cy+1);
                for(int ny=Math.max(0,cy-1);ny<=Math.min(dh-1,cy+1);ny++)
                    for(int nx=Math.max(0,cx-1);nx<=Math.min(dw-1,cx+1);nx++){
                        int q=ny*dw+nx;if(mask[q]){mask[q]=false;queue[n++]=q;}
                    }
            }
            if(n<20||r-x<.45*(b-y)||b-y<3)continue;
            int pad=(int)Math.round((b-y)*.68);
            Line l=new Line();
            l.x=limit(Math.round((x-pad)*w/(float)dw),w);
            l.y=limit(Math.round((y-pad)*h/(float)dh),h);
            l.r=limit(Math.round((r+pad)*w/(float)dw),w);
            l.b=limit(Math.round((b+pad)*h/(float)dh),h);
            if(l.width()>=10&&l.height()>=7)lines.add(l);
        }
        lines.sort(Comparator.comparingInt(l->l.y+l.b));
        if(lines.size()>36)lines=new ArrayList<>(lines.subList(0,36));
        return lines;
    }
    Line recognize(OrtSession s,Line box,double stretch,double contrast,double trim)throws OrtException{
        int k=Math.min(box.width()/5,(int)Math.round(trim*box.height()));
        int width=Math.max(16,Math.min(1024,(int)Math.round(48*stretch*(box.width()-2*k)/(box.height()-2*k))));
        int stride=Math.max(320,width);
        int dark=0,total=0;
        for(int y=box.y;y<box.b;y+=3)for(int x=box.x;x<box.r;x+=3){
            if(channel(pixels[y*w+x],8)<135)dark++;
            total++;
        }
        boolean inv=dark*2>total;
        float[] a=input(box.x+k,box.y+k,box.r-k,box.b-k,width,48,stride,false,inv,inv?1:contrast);
        FloatBuffer prob=run(s,a,stride,48);
        int count=0,last=0;
        double confidence=0;
        StringBuilder text=new StringBuilder();
        int n=vocab.size();
        if(prob.remaining()%n!=0)throw new IllegalStateException("Dictionary mismatch");
        float[] row=new float[n];
        while(prob.hasRemaining()){
            prob.get(row);
            int best=0;
            for(int i=1;i<n;i++)if(row[i]>row[best])best=i;
            if(best!=0&&last!=best){
                text.append(vocab.get(best));confidence+=row[best];count++;
            }
            last=best;
        }
        Line result=new Line();
        result.raw=text.toString().trim();result.score=(int)Math.round(100*confidence/Math.max(1,count));
        result.text=Homework.clean(result.raw);
        return result;
    }
    List<Line> read(IntConsumer progress)throws IOException,OrtException{
        try(BufferedReader br=new BufferedReader(new InputStreamReader(assets.open("small.txt"),StandardCharsets.UTF_8))){
            vocab.add("");String t;while((t=br.readLine())!=null)vocab.add(t);
        }
        try(OrtSession.SessionOptions options=new OrtSession.SessionOptions()){
            options.setIntraOpNumThreads(2);options.setInterOpNumThreads(1);
            options.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.BASIC_OPT);
            List<Line> lines;
            try(OrtSession det=model("PP-OCRv5.onnx",options)){lines=detect(det);}
            if(lines.isEmpty()&&w>2*h){Line l=new Line();l.r=w;l.b=h;lines.add(l);}
            if(lines.isEmpty())return lines;
            try(OrtSession rec=model("small.onnx",options)){
                int i=0;
                for(Line l:lines){
                    progress.accept(++i);
                    Line a=recognize(rec,l,1.35,1,.115);
                    Line best=a,alt=null;
                    if(a.score<87||a.raw.matches(".*[0-9].*")){
                        Line other=recognize(rec,l,1,1,0);
                        if(Homework.rank(other)>Homework.rank(best)){alt=best;best=other;}else alt=other;
                        if(best.score<82||best.raw.contains("/")||best.raw.matches(".*\\d{5,}.*")){
                            Line high=recognize(rec,l,1.2,4,.115);
                            if(Homework.rank(high)>Homework.rank(best)){alt=best;best=high;}
                            else if(Homework.rank(high)>Homework.rank(alt))alt=high;
                        }
                    }
                    if(best.raw.matches(".*[0-9]{5,}.*")){
                        Line high=recognize(rec,l,1.4,10,.08);
                        if(high.raw.matches(".*[0-9]{6,}.*")&&high.score>=best.score){alt=best;best=high;}
                    }
                    l.raw=best.raw;l.score=best.score;l.text=best.text;
                    if(alt!=null&&!alt.text.equals(l.text))l.alternative=alt.text;
                    l.check=l.score<85||!l.text.equals(l.raw)||(!l.alternative.isEmpty()&&!Homework.digits(l.text).equals(Homework.digits(l.alternative)));
                }
            }
            vocab.clear();
            try(BufferedReader br=new BufferedReader(new InputStreamReader(assets.open("rutiny.txt"),StandardCharsets.UTF_8))){
                vocab.add("");String t;while((t=br.readLine())!=null)vocab.add(t);
            }
            try(OrtSession ru=model("rutiny.onnx",options)){
                for(Line l:lines){
                    if(l.raw.isEmpty()||l.check||l.raw.matches(".*[0-9].*")||l.score<94)
                        Homework.reconcile(l,recognize(ru,l,1.35,1,.115));
                }
            }
            Homework.select(lines);
            return lines;
        }
    }
}

package ru.doska;
import ai.onnxruntime.*;
import java.util.*;
import java.io.*;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;
import java.util.function.IntConsumer;

/** Classical line detection followed by our own supervised CTC recognizer. */
final class Board {
    static final class Line {
        int x,y,r,b,score;
        String raw="",text="",alternative="",reference="",symbols="";
        boolean selected,check;
        int height(){return b-y;}
        int width(){return r-x;}
        public String toString(){return x+","+y+" "+score+(selected?" + ":" - ")+raw+" -> "+text+" | "+alternative;}
    }
    interface Assets { InputStream open(String path)throws IOException; }
    final LineFinder finder;
    final Assets assets;
    final OrtEnvironment env=OrtEnvironment.getEnvironment();
    String alphabet,numberAlphabet,glyphAlphabet;
    Board(int[] p,int w,int h,Assets a){finder=new LineFinder(p,w,h);assets=a;}

    private OrtSession model(String name,OrtSession.SessionOptions options)throws IOException,OrtException {
        try(InputStream in=assets.open(name+".onnx");ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buf=new byte[32768];int length;
            while((length=in.read(buf))!=-1)out.write(buf,0,length);
            return env.createSession(out.toByteArray(),options);
        }
    }

    private float[] scaled(LineFinder.Box box,int cols,int stride,int target,float gain) {
        float[] dst=new float[32*stride];
        int vertical=(32-target)/2;
        float sx=box.width()/(float)cols,sy=box.height()/(float)target;
        // A small peak term preserves thin marker strokes when downsampling a full photo.
        int tapsX=Math.max(1,Math.min(5,(int)Math.ceil(sx)));
        int tapsY=Math.max(1,Math.min(5,(int)Math.ceil(sy)));
        for(int y=0;y<target;y++){
            for(int x=0;x<cols;x++){
                int sum=0,peak=0;
                for(int j=0;j<tapsY;j++){
                    int iy=Math.min(box.b-1,box.y+(int)((y+(j+.5)/tapsY)*sy));
                    for(int i=0;i<tapsX;i++){
                        int ix=Math.min(box.r-1,box.x+(int)((x+(i+.5)/tapsX)*sx));
                        int v=finder.ink[iy*finder.w+ix]&255;
                        sum+=v;peak=Math.max(peak,v);
                    }
                }
                float brightness=sum/(float)(tapsX*tapsY);
                dst[(y+vertical)*stride+8+x]=Math.min(1f,(.73f*brightness+.27f*peak)*gain/255f);
            }
        }
        return dst;
    }
    private Line decode(FloatBuffer logits,String alphabet)throws IOException {
        int size=alphabet.length();
        if(size<12||logits.remaining()%size!=0)throw new IOException("OCR alphabet mismatch");
        float[] row=new float[size];
        int previous=0;
        StringBuilder text=new StringBuilder();
        double total=0;int chars=0;
        while(logits.hasRemaining()){
            logits.get(row);int k=0;
            for(int i=1;i<size;i++)if(row[i]>row[k])k=i;
            if(k!=0&&k!=previous){
                double sum=0;
                for(float a:row)sum+=Math.exp(a-row[k]);
                total+=1/sum;chars++;
                text.append(alphabet.charAt(k));
            }
            previous=k;
        }
        Line out=new Line();
        out.raw=text.toString().trim();
        out.text=Homework.clean(out.raw);
        out.score=(int)Math.round(100*total/Math.max(1,chars));
        return out;
    }
    private Line recognize(OrtSession session,String alphabet,LineFinder.Box box,int height,float stretch,float gain)throws IOException,OrtException {
        int width=Math.max(6,Math.min(736,Math.round(height*stretch*box.width()/box.height())));
        int stride=Math.max(56,((width+23)/8)*8);
        float[] pixels=scaled(box,width,stride,height,gain);
        try(OnnxTensor input=OnnxTensor.createTensor(env,FloatBuffer.wrap(pixels),new long[]{1,1,32,stride});
            OrtSession.Result result=session.run(Collections.singletonMap("ink",input))){
            return decode(((OnnxTensor)result.get(0)).getFloatBuffer(),alphabet);
        }
    }
    private static int rank(Line l,List<Line> votes) {
        if(l.text.isEmpty())return -1000;
        int score=l.score;
        String numbers=Homework.digits(l.text);
        for(Line v:votes){
            if(l==v)continue;
            if(l.text.equals(v.text))score+=8;
            else if(!numbers.isEmpty()&&numbers.equals(Homework.digits(v.text)))score+=6;
        }
        if(Homework.anchor(l.text))score+=6;
        if(l.text.matches(".*[0-9]{5,}.*"))score-=10;
        if(l.text.matches(".*(.)\\1{3,}.*"))score-=10;
        return score;
    }
    private Line choose(LineFinder.Box box,List<Line> votes){
        Line best=null,alternative=null;
        int max=-10000,second=-10000;
        for(Line v:votes){
            int score=rank(v,votes);
            if(score>max){best=v;max=score;}
        }
        for(Line v:votes){
            if(v.text.equals(best.text)||v.text.isEmpty())continue;
            int score=rank(v,votes);
            if(score>second){alternative=v;second=score;}
        }
        int pad=Math.max(2,Math.round(.1f*box.height()));
        best.x=Math.max(0,box.x-pad);best.y=Math.max(0,box.y-pad);
        best.r=Math.min(finder.w,box.r+pad);best.b=Math.min(finder.h,box.b+pad);
        if(alternative!=null)best.alternative=alternative.text;
        best.check=best.score<85||!best.alternative.isEmpty()||!Homework.digits(best.text).isEmpty();
        return best;
    }
    List<Line> read(IntConsumer progress)throws IOException,OrtException{
        try(BufferedReader br=new BufferedReader(new InputStreamReader(assets.open("ink.txt"),StandardCharsets.UTF_8))){
            alphabet=br.readLine();
        }
        try(BufferedReader br=new BufferedReader(new InputStreamReader(assets.open("refs.txt"),StandardCharsets.UTF_8))){
            numberAlphabet=br.readLine();
        }catch(FileNotFoundException missing){numberAlphabet=null;}
        try(BufferedReader br=new BufferedReader(new InputStreamReader(assets.open("glyphs.txt"),StandardCharsets.UTF_8))){
            glyphAlphabet=br.readLine();
        }catch(FileNotFoundException missing){glyphAlphabet=null;}
        List<Line> lines=new ArrayList<>();
        List<LineFinder.Box> regions=finder.lines();
        if(regions.isEmpty())return lines;
        try(OrtSession.SessionOptions options=new OrtSession.SessionOptions()){
            options.setIntraOpNumThreads(1);options.setInterOpNumThreads(1);
            options.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.BASIC_OPT);
            try(OrtSession net=model("ink",options);
                OrtSession refs=numberAlphabet==null?null:model("refs",options);
                OrtSession glyphs=glyphAlphabet==null?null:model("glyphs",options)){
                GlyphReader reader=glyphs==null?null:new GlyphReader(finder,env,glyphs,glyphAlphabet);
                int i=0;
                for(LineFinder.Box region:regions){
                    progress.accept(++i);
                    LineFinder.Box box=finder.writing(region);
                    ArrayList<Line> votes=new ArrayList<>();
                    votes.add(recognize(net,alphabet,box,24,1.05f,1.25f));
                    votes.add(recognize(net,alphabet,box,25,1.34f,1.8f));
                    if(!votes.get(0).text.equals(votes.get(1).text)||votes.get(0).score<82)
                        votes.add(recognize(net,alphabet,box,21,1.03f,1.05f));
                    Line picked=choose(region,votes);
                    if(refs!=null){
                        ArrayList<Line> digits=new ArrayList<>();
                        digits.add(recognize(refs,numberAlphabet,box,24,1.05f,1.25f));
                        digits.add(recognize(refs,numberAlphabet,box,25,1.33f,1.8f));
                        if(!digits.get(0).raw.equals(digits.get(1).raw))
                            digits.add(recognize(refs,numberAlphabet,box,22,1.10f,1.0f));
                        References.combine(picked,digits);
                        if(reader!=null){
                            boolean page=picked.text.contains("стр.");
                            for(Line v:digits)if(v.raw.contains("p"))page=true;
                            if(page)NumberGroups.combine(picked,digits,reader.read(box));
                        }
                    }
                    if(!picked.text.isEmpty())lines.add(picked);
                }
            }
        }
        Homework.select(lines);
        return lines;
    }
}

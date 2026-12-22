package ru.doska;
import ai.onnxruntime.*;
import java.util.*;
import java.nio.FloatBuffer;
import java.io.IOException;

/**
 * An independent reading of isolated symbols. For each region we infer all candidates
 * in one batch. Retain the original geometry so small punctuation differs from a digit.
 */
final class GlyphReader {
    private static final int SIZE=32, AREA=SIZE*SIZE;
    private static final int MAX_PARTS=48;
    private final LineFinder page;
    private final OrtEnvironment env;
    private final OrtSession net;
    private final String labels;
    static final class Sign {
        final LineFinder.Box box;
        char best='?',other='?';
        int score,second;
        final float[] digit=new float[10];
        Sign(LineFinder.Box b){box=b;}
        public String toString(){return box.x+":"+best+score+(second>=8?"/"+other+second:"");}
    }
    GlyphReader(LineFinder page,OrtEnvironment env,OrtSession net,String labels){
        this.page=page;this.env=env;this.net=net;this.labels=labels;
    }

    private List<LineFinder.Box> regions(LineFinder.Box line) {
        ArrayList<LineFinder.Box> out=new ArrayList<>();
        int w=line.width(),h=line.height(),n=w*h;
        if(w<6||h<8||n>650000)return out;
        // A low threshold recovers broken ink on pale boards. Reject broad background texture.
        int[] q=new int[Math.min(n,16384)];
        byte[] flag=new byte[n];
        int cut=page.dark?34:18;
        int marked=0;
        for(int y=0;y<h;y++)for(int x=0;x<w;x++){
            int v=page.ink[(line.y+y)*page.w+line.x+x]&255;
            if(v>=cut){flag[y*w+x]=1;marked++;}
        }
        if(marked>n*.54||marked<7)return out;
        for(int s=0;s<n;s++){
            if(flag[s]==0)continue;
            int k=1,left=w,top=h,right=0,bottom=0;
            q[0]=s;flag[s]=0;
            for(int i=0;i<k;i++){
                int pos=q[i],x=pos%w,y=pos/w;
                left=Math.min(x,left);top=Math.min(y,top);
                right=Math.max(x+1,right);bottom=Math.max(y+1,bottom);
                for(int yy=Math.max(0,y-1);yy<=Math.min(y+1,h-1);yy++)
                    for(int xx=Math.max(0,x-1);xx<=Math.min(x+1,w-1);xx++){
                        int j=yy*w+xx;
                        if(flag[j]==0)continue;
                        if(k==q.length)q=Arrays.copyOf(q,Math.min(n,k*2));
                        flag[j]=0;q[k++]=j;
                    }
            }
            if(k<Math.max(2,h/18)||bottom-top<2&&right-left<2)continue;
            if(out.size()>=2*MAX_PARTS){out.clear();return out;}
            out.add(new LineFinder.Box(line.x+left,line.y+top,line.x+right,line.y+bottom,k));
        }
        out.sort(Comparator.comparingInt(b->b.x));
        // Reunite upper/lower ink fragments with a shared x range. Never join column neighbours.
        for(int i=0;i<out.size();i++){
            LineFinder.Box a=out.get(i);
            for(int j=i+1;j<out.size();j++){
                LineFinder.Box b=out.get(j);
                if(a.r<=b.x)break;
                int small=Math.min(a.width(),b.width());
                int dy=Math.max(a.y,b.y)-Math.min(a.b,b.b);
                if(a.gap(b)>-.47*small||dy<-.10*h||dy>.20*h)continue;
                if(Math.max(a.width(),b.width())>1.3*h)continue;
                a.extend(b);out.remove(j--);
            }
        }
        out.removeIf(b->b.height()<Math.max(2,h*.075)&&b.width()<Math.max(2,h*.08));
        if(out.size()>MAX_PARTS)out.clear();
        return out;
    }
    private int pixel(LineFinder.Box b,int x,int y){
        if(x<b.x||x>=b.r||y<b.y||y>=b.b)return 0;
        return page.ink[y*page.w+x]&255;
    }
    private float sample(LineFinder.Box b,float x,float y) {
        int x0=(int)Math.floor(x),y0=(int)Math.floor(y);
        float dx=x-x0,dy=y-y0;
        return (pixel(b,x0,y0)*(1-dx)+pixel(b,x0+1,y0)*dx)*(1-dy)+
                (pixel(b,x0,y0+1)*(1-dx)+pixel(b,x0+1,y0+1)*dx)*dy;
    }
    private void write(LineFinder.Box b,float[] a,int start,boolean augment){
        float cx=(b.x+b.r-1)*.5f,cy=(b.y+b.b-1)*.5f;
        float h=augment?25:24;
        float w=augment?Math.min(23,Math.max(10,16*.55f+.45f*h*b.width()/b.height())):
                       Math.min(26,Math.max(2,h*b.width()/b.height()));
        float sx=b.width()/w,sy=b.height()/h;
        float contrast=augment?2.45f:1.28f;
        for(int y=0;y<SIZE;y++)for(int x=0;x<SIZE;x++){
            float xx=cx+(x-15.5f)*sx,yy=cy+(y-15.5f)*sy;
            float v=sample(b,xx,yy);
            if(sx>1.6f||sy>1.6f){
                float p=sample(b,xx+sx*.26f,yy+sy*.29f);
                float q=sample(b,xx-sx*.26f,yy-sy*.29f);
                v=.27f*v+.23f*(p+q)+.27f*Math.max(v,Math.max(p,q));
            }
            a[start+y*SIZE+x]=Math.min(1f,contrast*v/255f);
        }
    }
    List<Sign> read(LineFinder.Box line) throws OrtException,IOException{
        List<Sign> out=new ArrayList<>();
        List<LineFinder.Box> parts=regions(line);
        if(parts.isEmpty())return out;
        int n=2*parts.size(),k=labels.length();
        float[] data=new float[n*AREA];
        for(int i=0;i<n;i++)write(parts.get(i/2),data,i*AREA,i%2==1);
        try(OnnxTensor input=OnnxTensor.createTensor(env,FloatBuffer.wrap(data),new long[]{n,1,SIZE,SIZE});
            OrtSession.Result result=net.run(Collections.singletonMap("ink",input))){
            FloatBuffer f=((OnnxTensor)result.get(0)).getFloatBuffer();
            if(f.remaining()!=n*k||k<12)throw new IOException("Glyph label count mismatch");
            float[] a=new float[k],b=new float[k];
            for(LineFinder.Box box:parts){
                f.get(a);f.get(b);
                int first=0,second=1;
                for(int j=0;j<k;j++){
                    a[j]=.57f*a[j]+.43f*b[j];
                    if(a[j]>a[first])first=j;
                }
                if(first!=0)second=0;
                double sum=0;
                for(int j=0;j<k;j++){
                    if(j!=first&&a[j]>a[second])second=j;
                    sum+=Math.exp(a[j]-a[first]);
                }
                Sign item=new Sign(box);
                item.best=labels.charAt(first);item.other=labels.charAt(second);
                item.score=(int)Math.round(100/sum);
                item.second=(int)Math.round(100*Math.exp(a[second]-a[first])/sum);
                for(int j=0;j<k;j++)if(Character.isDigit(labels.charAt(j)))
                    item.digit[labels.charAt(j)-'0']=(float)(Math.exp(a[j]-a[first])/sum);
                out.add(item);
            }
        }
        return out;
    }
}

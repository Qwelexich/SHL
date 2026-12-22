package ru.doska;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/** Extract positive ink and group connected components into horizontal writing regions. */
final class LineFinder {
    static final class Box {
        int x,y,r,b,area,parts;
        boolean bar;
        Box(int x,int y,int r,int b,int area) {
            this.x=x;this.y=y;this.r=r;this.b=b;this.area=area;parts=1;
            bar=width()>height()*2.75&&area<width()*height()*.10;
        }
        int width(){return r-x;}
        int height(){return b-y;}
        int middle(){return (y+b)/2;}
        int gap(Box a){return Math.max(x,a.x)-Math.min(r,a.r);}
        void extend(Box a){
            x=Math.min(x,a.x);y=Math.min(y,a.y);r=Math.max(r,a.r);b=Math.max(b,a.b);
            area+=a.area;parts+=a.parts;bar|=a.bar;
        }
        public String toString(){return x+","+y+".."+r+","+b+" ("+parts+" components)";}
    }
    final int w,h;
    final byte[] ink;
    final boolean dark;
    private final int[] column;
    LineFinder(int[] pixels,int w,int h) {
        this.w=w;this.h=h;
        int n=w*h;
        if(n!=pixels.length||n>5000000||w<1||h<1)throw new IllegalArgumentException("Invalid image size");
        byte[] gray=new byte[n];
        int light=0;
        for(int i=0;i<n;++i){
            int p=pixels[i],v=(77*(p>>16&255)+150*(p>>8&255)+29*(p&255))>>8;
            gray[i]=(byte)v;
            if(v>137)light++;
        }
        dark=light<n/2;
        column=columns(gray);
        ink=normalize(gray);
    }
    // Narrow, continuous dividers separate independent writing surfaces.
    // A broad bright poster or a single tall character must not split a line.
    private int[] columns(byte[] gray){
        int[] id=new int[w];
        if(w<360||h<220)return id;
        int[] count=new int[w];
        int reach=Math.max(3,Math.min(16,w/68));
        for(int y=0;y<h;y++){
            int bright=0;
            for(int x=0;x<w;x++){
                int v=gray[y*w+x]&255;
                if(dark?v>=170:v<=80)bright++;
                if(x>2*reach){
                    int old=gray[y*w+x-2*reach-1]&255;
                    if(dark?old>=170:old<=80)bright--;
                }
                if(x>=reach&&bright>=Math.max(2,reach/4))count[x-reach]++;
            }
        }
        int group=0;
        for(int x=0;x<w;){
            if(count[x]<h*.69){id[x++]=group;continue;}
            int start=x,peak=count[x];
            while(x<w&&count[x]>=h*.69){peak=Math.max(peak,count[x]);x++;}
            int mid=(start+x)/2;
            Arrays.fill(id,start,mid,group);
            if(peak>=h*.85&&x-start<=w*.066&&mid>w*.06&&mid<w*.94)group++;
            Arrays.fill(id,mid,x,group);
        }
        return id;
    }

    private boolean separate(Box a,Box b){
        return column[(a.x+a.r-1)/2]!=column[(b.x+b.r-1)/2];
    }

    // Clip only the recognizer input. The original source bounds remain visible in review.
    Box writing(Box region){
        int width=region.width(),height=region.height();
        if(width<height*2.35||height<20||width<55)return region;
        int bottom=region.b;
        int band=Math.min(9,Math.max(3,Math.round(height*.115f)));
        int best=0;
        for(int y=region.b-band;y>=region.b-height*.22;y--){
            int hit=0;
            for(int x=region.x;x<region.r;x++){
                for(int yy=y;yy<y+band;yy++)if((ink[yy*w+x]&255)>42){hit++;break;}
            }
            if(hit>best){best=hit;bottom=y;}
        }
        if(best<width*.58)return region;
        int gap=0;
        for(int y=bottom-1;y>=Math.max(region.y,bottom-band);y--){
            int filled=0;
            for(int x=region.x;x<region.r;x++)if((ink[y*w+x]&255)>42)filled++;
            if(filled<width*.19)gap++;
        }
        if(gap==0)return region;
        int x0=region.r,x1=region.x,y0=bottom,y1=region.y,n=0;
        for(int y=region.y;y<bottom;y++)for(int x=region.x;x<region.r;x++){
            if((ink[y*w+x]&255)<38)continue;
            x0=Math.min(x0,x);x1=Math.max(x1,x+1);
            y0=Math.min(y0,y);y1=Math.max(y1,y+1);n++;
        }
        if(y1-y0<height*.46||x1-x0<width*.40)return region;
        return new Box(x0,y0,x1,y1,n);
    }
    private byte[] normalize(byte[] gray) {
        // Summed-area table gives a local background estimate in constant time.
        int step=w+1;
        int[] sum=new int[step*(h+1)];
        for(int y=0;y<h;y++){
            int base=(y+1)*step,run=0;
            for(int x=0;x<w;x++){
                int v=gray[y*w+x]&255;
                run+=v;
                sum[base+x+1]=sum[base-step+x+1]+run;
            }
        }
        int radius=Math.max(12,Math.min(60,Math.min(w,h)/17));
        byte[] dst=new byte[w*h];
        for(int y=0;y<h;y++){
            int lo=Math.max(0,y-radius),hi=Math.min(h,y+radius+1);
            for(int x=0;x<w;x++){
                int l=Math.max(0,x-radius),r=Math.min(w,x+radius+1);
                int bg=(sum[hi*step+r]-sum[hi*step+l]-sum[lo*step+r]+sum[lo*step+l])/((hi-lo)*(r-l));
                int v=gray[y*w+x]&255;
                int delta=dark?v-bg:bg-v;
                // Light paper, maps and posters on a blackboard are not chalk strokes.
                // On an intentionally cropped light sheet the polarity is re-estimated.
                if(dark&&bg>139&&Math.min(w,h)>=230)continue;
                if(delta>9)dst[y*w+x]=(byte)Math.min(255,(delta-9)*3/2);
            }
        }
        return dst;
    }
    private List<Box> components(){
        int n=w*h;
        boolean[] seen=new boolean[n];
        int[] q=new int[Math.min(n,65536)];
        int minimum=Math.max(2,Math.min(w,h)/340);
        ArrayList<Box> boxes=new ArrayList<>();
        int threshold=dark?37:30;
        for(int seed=0;seed<n;seed++){
            if(seen[seed]||(ink[seed]&255)<threshold)continue;
            int k=1,left=w,top=h,right=0,bottom=0;
            q[0]=seed;seen[seed]=true;
            for(int i=0;i<k;i++){
                int pos=q[i],x=pos%w,y=pos/w;
                left=Math.min(x,left);top=Math.min(y,top);
                right=Math.max(x+1,right);bottom=Math.max(y+1,bottom);
                for(int v=Math.max(0,y-1);v<=Math.min(y+1,h-1);v++)
                    for(int u=Math.max(0,x-1);u<=Math.min(x+1,w-1);u++){
                        int j=v*w+u;
                        if(!seen[j]&&(ink[j]&255)>=threshold){
                            if(k>=q.length)q=Arrays.copyOf(q,Math.min(n,k*2));
                            q[k++]=j;seen[j]=true;
                        }
                    }
            }
            int width=right-left,height=bottom-top;
            if(k<minimum||height<2&&width<2)continue;
            if(width>Math.max(16,12*height)||height>Math.max(64,width*15))continue;
            if(width>.90*w&&height>.62*h||height>.91*h&&width<.06*w)continue;
            if(k>.80*width*height&&k>Math.max(80,n/700))continue;
            // Maps, frame edges and drawings are often many times taller than the text.
            if(Math.min(w,h)>340&&height>Math.max(125,.23*h)&&
                    (width<.38*height||width>.11*w&&k<.19*width*height))continue;
            if(w*h>190000&&h>w*.45&&height>h*.31&&width>w*.25&&k<.068*width*height)continue;
            // In a two-digit crop one connected character can fill >10% of the image.
            if(k>n*(w>=h&&w<4*h?.32:.10)||boxes.size()>=6500)continue;
            boxes.add(new Box(left,top,right,bottom,k));
        }
        return boxes;
    }
    private double cost(Box a,Box b,boolean punctuation) {
        if(separate(a,b))return Double.POSITIVE_INFINITY;
        int gap=a.gap(b);
        int height=Math.max(a.height(),b.height());
        int overlap=Math.min(a.b,b.b)-Math.max(a.y,b.y);
        float offset=Math.abs(a.middle()-b.middle())/(float)height;
        int small=Math.min(a.height(),b.height());
        // A long thin connected shape is often an underline touching one digit.
        // Do not absorb it into a preceding word on a different baseline.
        if(!punctuation&&b.bar&&(gap>.45*height||a.parts>1&&offset>.25&&gap>-height*.3))
            return Double.POSITIVE_INFINITY;
        if(overlap<(punctuation?-height*.1:small*.34)||offset>(punctuation?.60:.48))return Double.POSITIVE_INFINITY;
        if(!punctuation&&small<height*(height>=128?.48:.30))return Double.POSITIVE_INFINITY;
        if(gap>height*(punctuation?.60:1.55))return Double.POSITIVE_INFINITY;
        return Math.max(0,gap)/(double)height+offset*1.6;
    }
    private Box singleLine(){
        int[] cols=new int[w],rows=new int[h];
        int total=0;
        for(int y=0;y<h;y++)for(int x=0;x<w;x++){
            int v=ink[y*w+x]&255;
            if(v<32)continue;
            cols[x]++;rows[y]++;total++;
        }
        if(total<Math.max(14,w*h/650)||total>w*h*.39)return null;
        int concentrated=0;
        for(int count:rows)if(count>.80*w)concentrated+=count;
        if(concentrated>total*.44)return null;
        int left=0,top=0,right=w,bottom=h;
        int cutX=Math.max(1,total/450),cutY=Math.max(1,total/160);
        for(int count=0;left<w-1&&count+cols[left]<=cutX;left++)count+=cols[left];
        for(int count=0;right>0&&count+cols[right-1]<=cutX;right--)count+=cols[right-1];
        for(int count=0;top<h-1&&count+rows[top]<=cutY;top++)count+=rows[top];
        for(int count=0;bottom>0&&count+rows[bottom-1]<=cutY;bottom--)count+=rows[bottom-1];
        if(right-left<6||bottom-top<6||(right-left)>33*(bottom-top))return null;
        int zeros=0;
        for(int y=top;y<bottom;y++){
            zeros=rows[y]<Math.max(1,(right-left)/140)?zeros+1:0;
            if(zeros>Math.max(2,(bottom-top)/8))return null;
        }
        return new Box(left,top,right,bottom,total);
    }
    List<Box> lines() {
        List<Box> parts=components();
        parts.sort(Comparator.comparingInt(a->a.x));
        int minH=Math.max(5,Math.min(w,h)/90);
        List<Box> rows=new ArrayList<>(),dots=new ArrayList<>();
        for(Box p:parts){
            if(p.height()<minH||p.area<minH){dots.add(p);continue;}
            if(p.height()>h*.6&&p.height()>w*.13&&p.width()<p.height()*.12)continue;
            double best=Double.POSITIVE_INFINITY;Box found=null;
            for(int i=rows.size()-1;i>=0&&i>=rows.size()-128;i--){
                Box row=rows.get(i);
                double s=cost(row,p,false);
                if(s<best){best=s;found=row;}
            }
            if(found==null)rows.add(p);else found.extend(p);
        }
        rows.sort(Comparator.comparingInt((Box a)->a.area).reversed());
        if(rows.size()>200)rows=new ArrayList<>(rows.subList(0,200));
        // Smaller letters can start independent rows before a full word has formed.
        // Merge only after measuring the whole line, never across adjacent baselines.
        for(int i=0;i<rows.size();i++){
            Box a=rows.get(i);
            for(int j=rows.size()-1;j>i;j--){
                Box p=rows.get(j);
                if(separate(a,p))continue;
                int tall=Math.max(a.height(),p.height()),low=Math.min(a.height(),p.height());
                if((a.bar||p.bar)&&Math.abs(a.middle()-p.middle())>tall*.25)continue;
                if(low<tall*.38||a.gap(p)>tall*.82)continue;
                int overlap=Math.min(a.b,p.b)-Math.max(a.y,p.y);
                boolean endFragment=a.width()>tall*3&&p.width()<a.width()*.33&&p.width()<tall*1.35&&
                        a.gap(p)<0&&(p.x<a.x+.18*a.width()||p.r>a.r-.18*a.width())&&
                        overlap>=low*.24&&Math.abs(a.middle()-p.middle())<tall*.68;
                if(endFragment||overlap>=low*(a.gap(p)>0?.76:.61)&&Math.abs(a.middle()-p.middle())<tall*.37){
                    a.extend(p);rows.remove(j);
                }
            }
        }
        for(Box p:dots){
            Box found=null;double best=Double.POSITIVE_INFINITY;
            for(Box row:rows){
                double s=cost(row,p,true);
                if(s<best){best=s;found=row;}
            }
            if(found!=null)found.extend(p);
        }
        List<Box> good=new ArrayList<>();
        for(Box row:rows){
            if(row.width()<row.height()*.47||row.area<minH*2||row.height()<minH)continue;
            if(row.area>row.width()*row.height()*.61||row.width()>row.height()*40)continue;
            if(w*h>190000&&h>w*.45&&row.height()>.46*h&&row.width()>.26*w)continue;
            if(row.width()<minH*1.35&&row.height()<minH*1.8)continue;
            good.add(row);
        }
        // A tight crop may contain just one large line. Principal strokes are not a frame.
        if(w>=h*1.16&&w>=28&&h>=12&&column[w-1]==0){
            Box strip=singleLine();
            if(strip!=null){
                int substantial=0,first=h,last=0,wide=0;
                for(Box q:good){
                    if(q.height()>h*.19&&q.width()>strip.width()*.22)substantial++;
                    if(q.width()>strip.width()*.33&&q.height()>h*.20)wide++;
                    if(q.width()>w*.08&&q.width()>q.height()*.80){
                        first=Math.min(first,q.middle());
                        last=Math.max(last,q.middle());
                    }
                }
                boolean multiple=last-first>h*.31||good.size()>9;
                // Long, very thin frame strokes can cross and look like one component.
                if(parts.isEmpty()&&strip.area<strip.width()*strip.height()*.035)multiple=true;
                boolean tight=w>=h*3.1&&wide==1&&good.size()<=7&&strip.width()>.65*w;
                if((tight||!multiple&&substantial<2)&&strip.height()>.40*h&&strip.width()>.45*w){
                    good.clear();good.add(strip);
                }
            }
        }
        good.sort(Comparator.comparingDouble((Box q)->q.area*Math.min(6,q.width()/(float)q.height())).reversed());
        if(good.size()>36)good=new ArrayList<>(good.subList(0,36));
        good.sort(Comparator.comparingInt((Box a)->a.middle()).thenComparingInt(a->a.x));
        return good;
    }
}

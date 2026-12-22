package ru.doska;

/** The rectangle always lives in source pixels, independent of the viewport. */
final class CropBox {
    static final int LEFT=1,RIGHT=2,TOP=4,BOTTOM=8,MOVE=16,DRAW=32;
    final int width,height;
    float l,t,r,b;
    private float oldL,oldT,oldR,oldB,downX,downY;
    int mode;
    CropBox(int w,int h){width=w;height=h;reset();}
    void reset(){l=t=0;r=width;b=height;mode=0;}
    boolean full(){return l==0&&t==0&&r==width&&b==height;}
    static float clamp(float x,float min,float max){return Math.max(min,Math.min(max,x));}
    boolean selectLine(float x,float y,float tolerance,java.util.List<LineFinder.Box> lines){
        if(mode!=0||x<0||x>=width||y<0||y>=height)return false;
        LineFinder.Box best=null;
        float score=Float.POSITIVE_INFINITY;
        for(LineFinder.Box q:lines){
            if(q.width()<6||q.height()<5)continue;
            float dx=Math.max(0,Math.max(q.x-x,x-q.r));
            float dy=Math.max(0,Math.max(q.y-y,y-q.b));
            if(dx>tolerance||dy>Math.min(tolerance,.50f*q.height()))continue;
            float distance=dx+dy*1.6f+Math.abs(y-q.middle())*.25f;
            if(distance<score){score=distance;best=q;}
        }
        if(best==null)return false;
        int pad=Math.max(3,Math.round(best.height()*.14f));
        l=Math.max(0,best.x-pad);r=Math.min(width,best.r+pad);
        t=Math.max(0,best.y-pad);b=Math.min(height,best.b+pad);
        return true;
    }
    void begin(float x,float y,float hit){
        oldL=l;oldT=t;oldR=r;oldB=b;downX=clamp(x,0,width);downY=clamp(y,0,height);
        mode=0;
        if(x>=l-hit&&x<=r+hit&&y>=t-hit&&y<=b+hit){
            float hx=Math.min(hit,(r-l)*.29f),hy=Math.min(hit,(b-t)*.29f);
            if(x<l+hx)mode|=LEFT;else if(x>r-hx)mode|=RIGHT;
            if(y<t+hy)mode|=TOP;else if(y>b-hy)mode|=BOTTOM;
            if(mode==0&&!full())mode=MOVE;
        }
        if(mode==0)mode=DRAW;
    }
    void drag(float x,float y,float min){
        float dx=x-downX,dy=y-downY;
        if(mode==DRAW){
            x=clamp(x,0,width);y=clamp(y,0,height);
            l=Math.min(x,downX);t=Math.min(y,downY);r=Math.max(x,downX);b=Math.max(y,downY);
        }else if(mode==MOVE){
            dx=clamp(dx,-oldL,width-oldR);dy=clamp(dy,-oldT,height-oldB);
            l=oldL+dx;r=oldR+dx;t=oldT+dy;b=oldB+dy;
        }else{
            float mw=Math.min(min,oldR-oldL),mh=Math.min(min,oldB-oldT);
            if((mode&LEFT)!=0)l=clamp(oldL+dx,0,r-mw);
            if((mode&RIGHT)!=0)r=clamp(oldR+dx,l+mw,width);
            if((mode&TOP)!=0)t=clamp(oldT+dy,0,b-mh);
            if((mode&BOTTOM)!=0)b=clamp(oldB+dy,t+mh,height);
        }
    }
    void finish(boolean cancel,float min){
        if(mode!=0&&(cancel||mode==DRAW&&(r-l<min||b-t<min))){
            l=oldL;t=oldT;r=oldR;b=oldB;
        }
        mode=0;
    }
}

package ru.doska;
import android.content.Context;
import android.graphics.*;
import android.view.*;
import java.util.function.Consumer;

final class Selection extends View {
    private final Bitmap source;
    private final Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final RectF frame=new RectF(),area=new RectF();
    private final CropBox rect;
    private final float d;
    private final boolean editable;
    private float zoom=1,fit=1,scale=1,dx,dy,lastX,lastY,span;
    private boolean multi;
    private final int slop;
    private boolean dragging;
    private java.util.List<LineFinder.Box> lines=java.util.Collections.emptyList();
    Consumer<String> changed;
    Selection(Context c,Bitmap b,boolean edit){
        super(c);source=b;editable=edit;rect=new CropBox(b.getWidth(),b.getHeight());
        d=getResources().getDisplayMetrics().density;slop=ViewConfiguration.get(c).getScaledTouchSlop();
        setContentDescription(edit?"Выделение области фото":"Снимок доски");
    }
    protected void onSizeChanged(int w,int h,int oldW,int oldH){
        float pad=editable?28*d:0;
        fit=Math.min(Math.max(1,w-pad)/source.getWidth(),Math.max(1,h-pad)/source.getHeight());
        zoom=1;dx=dy=0;update();
    }
    private void update(){
        scale=fit*zoom;
        float w=source.getWidth()*scale,h=source.getHeight()*scale;
        float mx=Math.max(0,(w-getWidth())/2+14*d),my=Math.max(0,(h-getHeight())/2+14*d);
        dx=CropBox.clamp(dx,-mx,mx);dy=CropBox.clamp(dy,-my,my);
        float x=(getWidth()-w)/2+dx,y=(getHeight()-h)/2+dy;
        frame.set(x,y,x+w,y+h);
        area.set(x+rect.l*scale,y+rect.t*scale,x+rect.r*scale,y+rect.b*scale);
        if(changed!=null)changed.accept((rect.full()?"Весь снимок":Math.round(rect.r-rect.l)+" × "+Math.round(rect.b-rect.t)+" пикс.")+"   ·   "+Math.round(zoom*100)+"%");
        invalidate();
    }
    void reset(){rect.reset();zoom=1;dx=dy=0;update();}
    void setLines(java.util.List<LineFinder.Box> value){lines=value;}
    boolean full(){return rect.full();}
    void magnify(float amount){
        boolean focus=editable&&zoom==1;
        zoomAt(amount,focus?area.centerX():getWidth()/2f,focus?area.centerY():getHeight()/2f,getWidth()/2f,getHeight()/2f);
    }
    private void zoomAt(float amount,float fromX,float fromY,float toX,float toY){
        float next=CropBox.clamp(zoom*amount,1,6),ratio=next/zoom;
        dx=toX-getWidth()/2f+(getWidth()/2f+dx-fromX)*ratio;
        dy=toY-getHeight()/2f+(getHeight()/2f+dy-fromY)*ratio;
        zoom=next;update();
    }
    private void stroke(int color,float width){
        brush.setStyle(Paint.Style.STROKE);brush.setStrokeWidth(width*d);brush.setColor(color);
        brush.setStrokeCap(Paint.Cap.ROUND);
    }
    protected void onDraw(Canvas c){
        brush.setStyle(Paint.Style.FILL);brush.setColor(Color.WHITE);
        c.drawBitmap(source,null,frame,brush);
        if(!editable)return;
        c.save();c.clipRect(frame);c.clipOutRect(area);c.drawColor(0xa9091817);c.restore();
        float left=area.left,top=area.top,right=area.right,bottom=area.bottom;
        if(dragging){
            stroke(0x84ffffff,1);
            for(int i=1;i<=2;i++){
                float x=left+area.width()*i/3,y=top+area.height()*i/3;
                c.drawLine(x,top,x,bottom,brush);c.drawLine(left,y,right,y,brush);
            }
        }
        for(int pass=0;pass<2;pass++){
            int ink=pass==0?0xc409322b:0xffc7ff77;
            stroke(ink,pass==0?3:1.6f);c.drawRect(area,brush);
            stroke(ink,pass==0?7:4);
            float len=Math.min(19*d,Math.min(area.width(),area.height())*.26f);
            for(int i=0;i<4;i++){
                float x=(i&1)==0?left:right,y=i<2?top:bottom;
                c.drawLine(x,y,x+((i&1)==0?len:-len),y,brush);
                c.drawLine(x,y,x,y+(i<2?len:-len),brush);
            }
            if(area.width()>90*d)for(float y:new float[]{top,bottom})c.drawLine(area.centerX()-9*d,y,area.centerX()+9*d,y,brush);
            if(area.height()>90*d)for(float x:new float[]{left,right})c.drawLine(x,area.centerY()-9*d,x,area.centerY()+9*d,brush);
        }
    }
    public boolean onTouchEvent(MotionEvent e){
        int action=e.getActionMasked();
        float x=e.getX(),y=e.getY();
        if(action==MotionEvent.ACTION_DOWN){
            multi=dragging=false;span=0;lastX=x;lastY=y;
            if(editable)rect.begin((x-frame.left)/scale,(y-frame.top)/scale,20*d/scale);
            return true;
        }
        if(e.getPointerCount()>=2){
            float mx=(x+e.getX(1))/2,my=(y+e.getY(1))/2;
            float dist=Math.max(1,(float)Math.hypot(x-e.getX(1),y-e.getY(1)));
            if(!multi){rect.finish(true,0);dragging=false;multi=true;update();}
            if(action==MotionEvent.ACTION_MOVE&&span>0)zoomAt(dist/span,lastX,lastY,mx,my);
            lastX=mx;lastY=my;span=dist;return true;
        }
        if(multi)return true;
        if(action==MotionEvent.ACTION_MOVE){
            if(!dragging&&Math.hypot(x-lastX,y-lastY)<slop)return true;
            dragging=true;
            if(editable)rect.drag((x-frame.left)/scale,(y-frame.top)/scale,Math.max(6,22*d/scale));
            else{dx+=x-lastX;dy+=y-lastY;lastX=x;lastY=y;}
            update();
        }else if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL){
            if(editable&&dragging&&action==MotionEvent.ACTION_UP)
                rect.drag((x-frame.left)/scale,(y-frame.top)/scale,Math.max(6,22*d/scale));
            rect.finish(action==MotionEvent.ACTION_CANCEL,Math.max(6,16*d/scale));
            if(editable&&!dragging&&action==MotionEvent.ACTION_UP&&
                    rect.selectLine((x-frame.left)/scale,(y-frame.top)/scale,12*d/scale,lines)){
                performClick();
                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            }
            dragging=false;update();
        }
        return true;
    }
    @Override public boolean performClick(){super.performClick();return true;}
    Bitmap crop(){
        int x=Math.max(0,(int)rect.l),y=Math.max(0,(int)rect.t);
        int right=Math.min(source.getWidth(),(int)Math.ceil(rect.r)),bottom=Math.min(source.getHeight(),(int)Math.ceil(rect.b));
        return Bitmap.createBitmap(source,x,y,right-x,bottom-y);
    }
}

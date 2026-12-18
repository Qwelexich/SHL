package ru.doska;
import android.content.Context;
import android.graphics.*;
import android.view.*;

final class Selection extends View {
    private final Bitmap source;
    private final Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final RectF frame=new RectF(),selected=new RectF();
    private float startX,startY;
    Selection(Context c,Bitmap b){super(c);source=b;}
    protected void onSizeChanged(int w,int h,int oldW,int oldH){
        float f=Math.min((float)w/source.getWidth(),(float)h/source.getHeight());
        float dx=(w-source.getWidth()*f)/2,dy=(h-source.getHeight()*f)/2;
        frame.set(dx,dy,w-dx,h-dy);selected.set(frame);
    }
    protected void onDraw(Canvas c){
        c.drawBitmap(source,null,frame,brush);
        c.save();c.clipOutRect(selected);c.drawColor(0x9a071b14);c.restore();
        brush.setColor(0xffdaffa1);brush.setStyle(Paint.Style.STROKE);brush.setStrokeWidth(5);
        c.drawRect(selected,brush);
    }
    public boolean onTouchEvent(MotionEvent e){
        float x=Math.min(frame.right,Math.max(frame.left,e.getX()));
        float y=Math.min(frame.bottom,Math.max(frame.top,e.getY()));
        if(e.getActionMasked()==MotionEvent.ACTION_DOWN){startX=x;startY=y;}
        selected.set(Math.min(x,startX),Math.min(y,startY),Math.max(x,startX),Math.max(y,startY));
        if(e.getActionMasked()==MotionEvent.ACTION_UP&&(selected.width()<24||selected.height()<20))selected.set(frame);
        invalidate();return true;
    }
    Bitmap crop(){
        float scale=source.getWidth()/frame.width();
        int x=Math.max(0,(int)((selected.left-frame.left)*scale)),y=Math.max(0,(int)((selected.top-frame.top)*scale));
        int w=Math.min(source.getWidth()-x,Math.round(selected.width()*scale));
        int h=Math.min(source.getHeight()-y,Math.round(selected.height()*scale));
        if(w<2||h<2)return source;
        return Bitmap.createBitmap(source,x,y,w,h);
    }
}

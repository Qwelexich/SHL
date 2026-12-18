package ru.doska;
import android.content.Context;
import android.view.View;
import android.graphics.*;

final class Sketch extends View {
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int type,tint;
    Sketch(Context c,int type,int tint){super(c);this.type=type;this.tint=tint;}
    void box(Canvas c,float x,float y,float w,float h,float r,int col){
        p.setColor(col);p.setStyle(Paint.Style.FILL);c.drawRoundRect(x,y,x+w,y+h,r,r,p);
    }
    void pen(int color,float width){
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(width);p.setColor(color);
        p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
    }
    protected void onDraw(Canvas c){
        if(type==4){
            float f=Math.min(getWidth()/200f,getHeight()/126f);
            c.translate((getWidth()-200*f)/2,0);c.scale(f,f);
            box(c,25,11,151,108,54,0xffe6ecdc);
            c.rotate(-8,100,65);
            box(c,52,22,93,89,10,0xff125342);
            box(c,56,17,89,88,9,0xffffffff);
            box(c,62,18,8,86,3,0xffb3db80);
            pen(0xff145643,3);
            for(int y=32;y<=92;y+=15)c.drawLine(50,y,60,y,p);
            for(int y=39;y<=81;y+=21){
                pen(0xffcbd9ce,3);c.drawLine(100,y,130,y,p);
                pen(0xff27815c,3);c.drawLine(80,y,84,y+4,p);c.drawLine(84,y+4,91,y-5,p);
            }
            c.rotate(41,143,70);
            box(c,137,32,14,65,4,0xffffbd56);box(c,137,32,14,13,4,0xffef8572);
            box(c,137,43,14,5,0,0xff175443);
            Path tip=new Path();tip.moveTo(137,96);tip.lineTo(151,96);tip.lineTo(144,110);tip.close();
            p.setColor(0xff184b3e);c.drawPath(tip,p);
            return;
        }
        float f=Math.min(getWidth(),getHeight())/26f;
        c.translate((getWidth()-26*f)/2,0);c.scale(f,f);pen(tint,1.9f);
        if(type==0){
            c.drawRoundRect(4,3,22,23,4,4,p);c.drawLine(9,3,9,23,p);c.drawLine(13,9,18,9,p);
        }else if(type==1){
            c.drawCircle(11,11,7.8f,p);c.drawLine(17,17,23,23,p);
        }else if(type==2){
            c.drawRoundRect(3,5,23,23,4,4,p);c.drawLine(3,11,23,11,p);
            c.drawLine(8,3,8,7,p);c.drawLine(18,3,18,7,p);c.drawLine(8,16,12,16,p);
        }else if(type==3){
            c.drawRoundRect(5,5,21,21,4,4,p);c.drawRoundRect(10,10,16,16,1,1,p);
            for(int i=9;i<=17;i+=8){c.drawLine(i,2,i,5,p);c.drawLine(i,21,i,24,p);c.drawLine(2,i,5,i,p);c.drawLine(21,i,24,i,p);}
        }else if(type==5){
            c.drawRoundRect(2,6,24,22,4,4,p);c.drawCircle(13,14,5,p);c.drawLine(10,3,16,3,p);
        }else if(type==8){
            c.drawRoundRect(3,3,23,23,4,4,p);
            c.drawCircle(9,9,2,p);c.drawLine(4,20,10,14,p);c.drawLine(10,14,14,18,p);
            c.drawLine(13,17,19,11,p);c.drawLine(19,11,23,15,p);
        }else if(type==9){
            Path q=new Path();q.moveTo(4,22);q.lineTo(5,16);q.lineTo(18,3);q.lineTo(23,8);q.lineTo(10,21);q.close();
            c.drawPath(q,p);c.drawLine(15,6,20,11,p);c.drawLine(15,22,23,22,p);
        }else if(type==6){
            box(c,2,2,22,22,11,tint);pen(0xffffffff,2);
            c.drawLine(8,13,12,17,p);c.drawLine(12,17,18,9,p);
        }else c.drawCircle(13,13,10,p);
    }
}

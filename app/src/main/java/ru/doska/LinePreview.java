package ru.doska;

import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Reuse the board bitmap across review cards. Only a zoomed-in row needs its own crop. */
final class LinePreview extends View {
    private final Bitmap source;
    private final Rect bounds;
    private final RectF target=new RectF();
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);

    LinePreview(Context context,Bitmap source,Board.Line row){
        super(context);
        this.source=source;
        bounds=new Rect(row.x,row.y,row.r,row.b);
        setContentDescription("Увеличить фрагмент доски");
    }

    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){
        float s=Math.min(w/(float)bounds.width(),h/(float)bounds.height());
        float dx=(w-bounds.width()*s)/2,dy=(h-bounds.height()*s)/2;
        target.set(dx,dy,w-dx,h-dy);
    }

    @Override protected void onDraw(Canvas canvas){
        canvas.drawBitmap(source,bounds,target,paint);
    }

    Bitmap fragment(){
        return Bitmap.createBitmap(source,bounds.left,bounds.top,bounds.width(),bounds.height());
    }
}

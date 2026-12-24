package ru.doska;
import android.content.*;
import android.graphics.*;
import android.net.Uri;
import java.time.LocalDateTime;
import android.media.ExifInterface;
import java.io.*;
import java.util.*;

final class Photo {
    static LocalDateTime captureTime(Context c,Uri uri,LocalDateTime fallback){
        try(InputStream in=c.getContentResolver().openInputStream(uri)){
            if(in!=null){
                ExifInterface exif=new ExifInterface(in);
                return Timetable.captured(exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL),fallback);
            }
        }catch(IOException|RuntimeException ignored){}
        return fallback;
    }
    static Bitmap read(Context c, Uri uri)throws IOException{
        ImageDecoder.Source source=ImageDecoder.createSource(c.getContentResolver(),uri);
        return ImageDecoder.decodeBitmap(source,(decoder,info,s)->{
            int w=info.getSize().getWidth(), h=info.getSize().getHeight();
            double ratio=Math.min(1,2200.0/Math.max(w,h));
            decoder.setTargetSize(Math.max(1,(int)(w*ratio)),Math.max(1,(int)(h*ratio)));
            decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
        });
    }
    static String save(Context c,Bitmap b)throws IOException{
        String name=UUID.randomUUID()+".jpg";
        try(OutputStream out=c.openFileOutput(name,Context.MODE_PRIVATE)){
            if(!b.compress(Bitmap.CompressFormat.JPEG,93,out))throw new IOException();
        }
        return name;
    }
    static Bitmap load(Context c,String name,int sample){
        BitmapFactory.Options opts=new BitmapFactory.Options();opts.inSampleSize=sample;
        return BitmapFactory.decodeFile(new File(c.getFilesDir(),name).getPath(),opts);
    }
    /** Detect tap targets off the main thread. The crop always uses the source resolution. */
    static List<LineFinder.Box> findLines(Bitmap source){
        int sw=source.getWidth(),sh=source.getHeight();
        double shrink=Math.min(1,1400.0/Math.max(sw,sh));
        int w=Math.max(1,(int)Math.round(sw*shrink)),h=Math.max(1,(int)Math.round(sh*shrink));
        Bitmap small=Bitmap.createScaledBitmap(source,w,h,true);
        int[] pixels=new int[w*h];
        small.getPixels(pixels,0,w,0,0,w,h);
        List<LineFinder.Box> result=new ArrayList<>();
        for(LineFinder.Box q:new LineFinder(pixels,w,h).lines()){
            result.add(new LineFinder.Box(q.x*sw/w,q.y*sh/h,(q.r*sw+w-1)/w,(q.b*sh+h-1)/h,q.area));
        }
        return result;
    }
    static class Result {
        String text="";
        boolean needsReview;
        List<Board.Line> rows=Collections.emptyList();
        LocalDateTime stamp;
    }
    static Result board(Context c,Bitmap b,java.util.function.IntConsumer progress){
        Result r=new Result();
        try{
            int w=b.getWidth(),h=b.getHeight();
            int[] p=new int[w*h];b.getPixels(p,0,w,0,0,w,h);
            List<Board.Line> rows=new Board(p,w,h,c.getAssets()::open).read(progress);
            StringJoiner joined=new StringJoiner("\n");

            for(Board.Line l:rows){
                if(l.selected){
                    joined.add(Homework.draft(l));
                    r.needsReview|=l.check;
                }
            }
            if(!rows.isEmpty()){
                r.rows=rows;r.text=joined.toString();
            }
        }catch(Exception|LinkageError ex){android.util.Log.w("SHL OCR","Board OCR failed",ex);}
        return r;
    }
}

package ru.doska;
import android.content.*;
import android.graphics.*;
import android.net.Uri;
import com.googlecode.tesseract.android.TessBaseAPI;
import java.io.*;
import java.util.*;

final class Photo {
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
    // Estimate background polarity independently of text colour.
    static Bitmap contrast(Bitmap b){
        int w=b.getWidth(),h=b.getHeight();
        long sum=0,count=0;
        for(int y=0;y<h;y+=12)for(int x=0;x<w;x+=12){
            int p=b.getPixel(x,y);
            sum+=(Color.red(p)*3+Color.green(p)*6+Color.blue(p))/10;count++;
        }
        float avg=(float)sum/count, gain=avg<135?-1.65f:1.55f;
        float offset=230-gain*avg;
        float r=.30f*gain,g=.59f*gain,bl=.11f*gain;
        ColorMatrix m=new ColorMatrix(new float[]{r,g,bl,0,offset,r,g,bl,0,offset,r,g,bl,0,offset,0,0,0,1,0});
        Paint paint=new Paint();paint.setColorFilter(new ColorMatrixColorFilter(m));
        Bitmap dst=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        new Canvas(dst).drawBitmap(b,0,0,paint);
        return dst;
    }
    static class Result {String text="";int confidence;}
    static Result ocr(Context c,Bitmap input)throws IOException{
        File dir=new File(c.getFilesDir(),"tessdata");dir.mkdirs();
        for(String file:new String[]{"rus.traineddata","eng.traineddata"}){
            File dest=new File(dir,file);
            if(dest.exists())continue;
            File part=new File(dir,file+".tmp");
            try(InputStream in=c.getAssets().open(file);OutputStream out=new FileOutputStream(part)){
                byte[] buf=new byte[65536];int n;
                while((n=in.read(buf))!=-1)out.write(buf,0,n);
            }
            if(!part.renameTo(dest))throw new IOException();
        }
        TessBaseAPI api=new TessBaseAPI();
        Bitmap enhanced=contrast(input);
        try{
            if(!api.init(c.getFilesDir().getPath()+"/","rus+eng"))throw new IOException();
            Result best=new Result();
            for(int i=0;i<2;i++){
                api.setPageSegMode(i==0?6:11);
                api.setImage(i==0?enhanced:input);
                String raw=api.getUTF8Text();
                int score=api.meanConfidence();
                if(raw!=null && (score>best.confidence||best.text.isEmpty())){
                    best.text=raw.trim();best.confidence=score;
                }
                if(best.confidence>=78 && best.text.length()>5)break;
            }
            return best;
        }finally{api.recycle();enhanced.recycle();}
    }
}

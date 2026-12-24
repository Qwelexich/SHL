package ru.doska;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import java.io.*;

public class Capture extends ContentProvider {
    static final Uri URI=Uri.parse("content://ru.doska.capture/board.jpg");
    public boolean onCreate(){return true;}
    public String getType(Uri uri){return Updates.URI.equals(uri)?Updates.MIME:"image/jpeg";}
    public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{
        if(Updates.URI.equals(uri)&&"r".equals(mode))return ParcelFileDescriptor.open(Updates.apk(getContext()),ParcelFileDescriptor.MODE_READ_ONLY);
        if(!URI.equals(uri))throw new FileNotFoundException();
        return ParcelFileDescriptor.open(new File(getContext().getCacheDir(),"board.jpg"),ParcelFileDescriptor.parseMode(mode));
    }
    public Cursor query(Uri u,String[] p,String s,String[] args,String sort){return null;}
    public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    public int delete(Uri u,String s,String[] a){return 0;}
    public int update(Uri u,ContentValues v,String s,String[] a){return 0;}
}

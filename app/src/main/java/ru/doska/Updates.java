package ru.doska;
import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;

public final class Updates extends BroadcastReceiver {
    static final ExecutorService queue=Executors.newSingleThreadExecutor();
    static final String REPO="Qwelexich/Doska";
    static final String API="https://api.github.com/repos/"+REPO+"/releases?per_page=30";
    static final String MIME="application/vnd.android.package-archive";
    static final Uri URI=Uri.parse("content://ru.doska.capture/update.apk");
    static final int SETTINGS=73, INSTALL=74, FILE=75;
    static final long INTERVAL=12L*3600000;
    static File apk(Context c){return new File(c.getCacheDir(),"update.apk");}
    static void clean(Context c){
        apk(c).delete();
        new File(c.getCacheDir(),"update.part").delete();
    }
    public void onReceive(Context c,Intent intent){
        if(Intent.ACTION_MY_PACKAGE_REPLACED.equals(intent.getAction())){
            clean(c);
            SharedPreferences prefs=c.getSharedPreferences("settings",0);
            SharedPreferences.Editor edit=prefs.edit().remove("installing").remove("pendingVersion").remove("updateStatus").remove("updateTime");
            if(prefs.getBoolean("installing",false)&&!apk(c).exists()){
                edit.putString("updateStatus","Обновление установлено. Временный APK удалён.")
                    .putLong("updateTime",System.currentTimeMillis());
            }
            edit.apply();
        }
    }
    static class Release {
        String tag,url,hash; long bytes;
    }
    static class Issue extends IOException {Issue(String msg){super(msg);}}
    private static HttpsURLConnection connect(String url)throws IOException{
        for(int i=0;i<5&&UpdatePolicy.allowed(url);i++){
            HttpsURLConnection c=(HttpsURLConnection)new URL(url).openConnection();
            c.setInstanceFollowRedirects(false);c.setConnectTimeout(12000);c.setReadTimeout(22000);
            c.setRequestProperty("User-Agent","Doska-Android");
            c.setRequestProperty("Accept-Encoding","identity");
            try{
                int code=c.getResponseCode();
                if(code==200)return c;
                if(code==404)throw new Issue("Выпуски GitHub пока недоступны. Можно выбрать APK вручную.");
                if(code<300||code>=400||c.getHeaderField("Location")==null)throw new IOException("HTTP "+code);
                url=new URL(c.getURL(),c.getHeaderField("Location")).toString();
            }catch(IOException e){c.disconnect();throw e;}
            c.disconnect();
        }
        throw new IOException("redirect");
    }
    static Release latest(String current)throws IOException,JSONException{
        HttpsURLConnection c=connect(API);
        JSONArray list;
        try(InputStream in=c.getInputStream();ByteArrayOutputStream data=new ByteArrayOutputStream()){
            byte[] buf=new byte[8192];int n;
            while((n=in.read(buf))!=-1){
                if(data.size()+n>3000000)throw new IOException("response");
                data.write(buf,0,n);
            }
            list=new JSONArray(data.toString("UTF-8"));
        }finally{c.disconnect();}
        Release result=null;
        for(int i=0;i<list.length();i++){
            JSONObject row=list.getJSONObject(i);
            // Old 1.x tags predate the switch to alpha/beta versioning. Ignore releases through v0.6.
            if(row.optBoolean("draft")||row.optLong("id")<=493248758L)continue;
            String tag=row.optString("tag_name");
            if(!UpdatePolicy.newer(tag,result==null?current:result.tag))continue;
            JSONArray assets=row.getJSONArray("assets");
            for(int j=0;j<assets.length();j++){
                JSONObject a=assets.getJSONObject(j);
                String name=a.optString("name"),url=a.optString("browser_download_url"),hash=a.optString("digest");
                if(!UpdatePolicy.matches(tag,name)||
                        !url.equals("https://github.com/"+REPO+"/releases/download/"+tag+"/"+name)||
                        !hash.matches("sha256:[0-9a-f]{64}")||a.optLong("size")<=0||a.optLong("size")>UpdatePolicy.MAX)continue;
                result=new Release();result.tag=tag;result.url=url;result.hash=hash;result.bytes=a.getLong("size");break;
            }
        }
        return result;
    }
    static String verify(Context c,File f)throws Exception{
        PackageManager pm=c.getPackageManager();
        PackageInfo installed=pm.getPackageInfo(c.getPackageName(),PackageManager.GET_SIGNING_CERTIFICATES);
        PackageInfo next=pm.getPackageArchiveInfo(f.getPath(),PackageManager.GET_SIGNING_CERTIFICATES);
        if(next==null||next.signingInfo==null||!installed.packageName.equals(next.packageName)||
                !Arrays.equals(installed.signingInfo.getApkContentsSigners(),next.signingInfo.getApkContentsSigners()))
            throw new Issue("Файл повреждён или подписан другим ключом.");
        if(next.getLongVersionCode()<=installed.getLongVersionCode())
            throw new Issue("Эта версия уже установлена или старше текущей.");
        return next.versionName;
    }
    static String stage(Context context,Release release,Uri manual)throws Exception{
        File part=new File(context.getCacheDir(),"update.part");
        HttpsURLConnection c=manual==null?connect(release.url):null;
        try{
            try(InputStream in=c==null?context.getContentResolver().openInputStream(manual):c.getInputStream()){
                UpdatePolicy.copy(in,part,c==null?-1:release.bytes,c==null?null:release.hash);
            }
            File candidate=apk(context);
            if(!part.renameTo(candidate))throw new IOException("cache");
            try{
                String version=verify(context,candidate);
                if(version==null||release!=null&&!release.tag.replaceFirst("^v","").equals(version))
                    throw new Issue("Версия файла не совпадает с выпуском.");
                return version;
            }
            catch(Exception e){candidate.delete();throw e;}
        }finally{part.delete();if(c!=null)c.disconnect();}
    }
}

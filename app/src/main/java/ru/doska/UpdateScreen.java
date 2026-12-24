package ru.doska;

import android.app.Activity;
import android.content.*;
import android.net.*;
import android.provider.Settings;
import android.widget.*;
import java.util.concurrent.atomic.AtomicBoolean;

final class UpdateScreen {
    private final MainActivity a;
    private static final AtomicBoolean running=new AtomicBoolean();
    private TextView status;
    private String current;
    UpdateScreen(MainActivity activity){
        a=activity;
        try{current=a.getPackageManager().getPackageInfo(a.getPackageName(),0).versionName;}
        catch(Exception impossible){throw new IllegalStateException(impossible);}
    }
    void controls(LinearLayout parent){
        LinearLayout panel=a.card(parent,16);
        LinearLayout top=a.add(panel,a.layout(true),0);
        a.put(top,a.text("Обновления",19,a.INK,true),0,-2,0,1);
        TextView tag=a.put(top,a.text(current,13,a.GREEN,true),-2,-2,0,0);
        tag.setBackground(a.bg(a.SOFT,12));a.pad(tag,10,6);
        CheckBox auto=a.add(panel,a.mark(),10);auto.setText("Автообновление");auto.setTextSize(16);
        auto.setChecked(enabled());
        auto.setOnCheckedChangeListener((v,on)->{
            a.prefs.edit().putBoolean("updates",on).apply();
            if(on)check(false);
        });
        a.label(panel,"Проверка при открытии раз в 12 часов. Автозагрузка только в безлимитной сети. Установку подтверждаете вы.",14,a.MUTE,3);
        status=a.label(panel,running.get()?"Проверяем обновления…":a.prefs.getString("updateStatus",""),14,a.GREEN,6);
        a.add(panel,a.button("Проверить обновления",a.GREEN,a.WHITE,()->check(true)),9);
        a.add(panel,a.button("Установить из APK",a.SOFT,a.GREEN,()->a.file(Updates.FILE,Updates.MIME)),8);
    }
    private boolean enabled(){return a.prefs.getBoolean("updates",true);}
    private boolean showing;
    void start(){
        if(running.get())return;
        long age=System.currentTimeMillis()-Updates.apk(a).lastModified();
        if(Updates.apk(a).isFile()&&age>=0&&age<Updates.INTERVAL){
            if(a.prefs.getBoolean("installing",false))return;
            if(a.prefs.contains("pendingVersion")){offer();return;}
        }
        if(a.prefs.contains("pendingVersion")||a.prefs.contains("installing"))cancel("Установка прервана");
        else Updates.clean(a);
        long elapsed=System.currentTimeMillis()-a.prefs.getLong("updateTime",0);
        if(enabled()&&(elapsed<0||elapsed>=Updates.INTERVAL))check(false);
    }
    void offer(){
        if(showing||running.get()||!active()||!a.hasWindowFocus()||a.busy||a.editing!=null||
                a.prefs.getBoolean("installing",false))return;
        String name=a.prefs.getString("pendingVersion",null);
        if(name==null)return;
        if(!Updates.apk(a).isFile()){cancel("Повторите загрузку пакета");return;}
        showing=true;
        DoskaActivity.Sheet dialog=a.new Sheet().heading("Установить "+name+"?")
                .message("Подпись проверена. Дневник и уроки сохранятся. Временный APK будет удалён автоматически.")
                .negative("Позже",(d,i)->cancel("Установка отложена"))
                .accept("Установить",(d,i)->install()).open();
        dialog.setOnCancelListener(d->cancel("Установка отложена"));
        dialog.setOnDismissListener(d->showing=false);
    }
    private void state(String value){
        if(status!=null)status.setText(value);
        a.prefs.edit().putString("updateStatus",value).apply();
    }
    private boolean active(){return !a.isFinishing()&&!a.isDestroyed();}
    private void check(boolean explicit){
        if(a.prefs.contains("pendingVersion")){offer();return;}
        if(!running.compareAndSet(false,true)){if(explicit)a.toast("Проверка уже идёт");return;}
        if(status!=null)status.setText("Проверяем обновления…");
        a.prefs.edit().putLong("updateTime",System.currentTimeMillis()).apply();
        Updates.queue.execute(()->{
            try{
                Updates.Release release=Updates.latest(current);
                a.runOnUiThread(()->{
                    running.set(false);
                    if(!active()||!explicit&&!enabled())return;
                    if(release==null){state("Установлена последняя версия");return;}
                    state("Доступна версия "+release.tag);
                    ConnectivityManager cm=a.getSystemService(ConnectivityManager.class);
                    if(!cm.isActiveNetworkMetered())download(release,null,explicit);
                    else if(a.hasWindowFocus()&&a.editing==null)a.confirm("Обновление "+release.tag,
                            "Сеть с лимитом трафика. Скачать "+(release.bytes/1000000+1)+" МБ?","Скачать",()->download(release,null,true));
                });
            }catch(Exception e){failure(e,explicit);}
        });
    }
    private void failure(Exception e,boolean explicit){
        a.runOnUiThread(()->{
            running.set(false);
            if(!active())return;
            String msg=e instanceof Updates.Issue?e.getMessage():"Не удалось проверить обновление. Попробуйте позже.";
            state(msg);
            if(explicit)a.toast(msg);
        });
    }
    private void download(Updates.Release release,Uri manual,boolean explicit){
        if(!running.compareAndSet(false,true)){a.toast("Обновление уже выполняется");return;}
        state(manual==null?"Загружаем обновление…":"Проверяем подпись APK…");
        Updates.queue.execute(()->{
            try{
                String name=Updates.stage(a,release,manual);
                a.runOnUiThread(()->{
                    running.set(false);
                    if(!explicit&&!enabled()){cancel("Автообновление отключено");return;}
                    a.prefs.edit().putString("pendingVersion",name).apply();
                    state("Готова версия "+name);
                    offer();
                });
            }catch(Exception e){failure(e,explicit);}
        });
    }
    private void install(){
        try{
            if(!Updates.apk(a).isFile()){state("Повторите загрузку пакета");return;}
            a.prefs.edit().putBoolean("installing",true).apply();
            if(!a.getPackageManager().canRequestPackageInstalls()){
                a.startActivityForResult(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:"+a.getPackageName())),Updates.SETTINGS);
                return;
            }
            Intent install=new Intent(Intent.ACTION_INSTALL_PACKAGE,Updates.URI);
            install.setClipData(ClipData.newRawUri("update",Updates.URI));
            install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            install.putExtra(Intent.EXTRA_RETURN_RESULT,true);
            a.startActivityForResult(install,Updates.INSTALL);
        }catch(RuntimeException e){cancel("Не удалось открыть установщик Android");}
    }
    private void cancel(String msg){
        Updates.clean(a);a.prefs.edit().remove("installing").remove("pendingVersion").apply();state(msg);
    }
    boolean result(int request,int result,Intent data){
        if(request==Updates.FILE){
            if(result==Activity.RESULT_OK&&data!=null&&data.getData()!=null)download(null,data.getData(),true);
        }else if(request==Updates.SETTINGS){
            if(a.getPackageManager().canRequestPackageInstalls())install();
            else cancel("Установка не разрешена");
        }else if(request==Updates.INSTALL){
            cancel(result==Activity.RESULT_OK?"Установка завершена":"Установка отменена");
        }else return false;
        return true;
    }
}

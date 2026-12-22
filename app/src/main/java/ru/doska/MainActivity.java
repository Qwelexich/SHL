package ru.doska;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.io.*;
import java.util.concurrent.*;
import ru.doska.Journal.Task;

public class MainActivity extends Activity {
    static final int PAPER=0xfff3f6f4,WHITE=0xffffffff,INK=0xff182f2a,MUTE=0xff576e65,
        GREEN=0xff103f38,LIME=0xffccfa8c,SOFT=0xffe0eee8,RED=0xffa43e2d;
    static final String[] SHORT={"Пн","Вт","Ср","Чт","Пт","Сб","Вс"};
    static final Locale RU=new Locale("ru");
    @Override protected void attachBaseContext(Context base){
        android.content.res.Configuration config=new android.content.res.Configuration();
        config.setLocale(RU);
        super.attachBaseContext(base.createConfigurationContext(config));
    }
    static final ExecutorService inference=Executors.newSingleThreadExecutor();
    static final ExecutorService worker=Executors.newSingleThreadExecutor();
    Journal db;
    SharedPreferences prefs;
    LocalDate day=LocalDate.now();
    int tab=0;
    LinearLayout root,content;
    ScrollView scroll;
    String filter="",query="";
    boolean openOnly,busy,showAll;
    AlertDialog loading;
    TextView status;
    final ArrayDeque<Task> drafts=new ArrayDeque<>();
    Task editing;
    EditText body;
    List<Task> tasks;
    int dp(int x){return Math.round(x*getResources().getDisplayMetrics().density);}
    void pad(View v,int h,int vert){v.setPadding(dp(h),dp(vert),dp(h),dp(vert));}
    GradientDrawable bg(int color,int r){
        GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(r));return g;
    }
    LinearLayout layout(boolean row){
        LinearLayout l=new LinearLayout(this);l.setOrientation(row?0:1);
        if(row)l.setGravity(Gravity.CENTER_VERTICAL);return l;
    }
    <T extends View>T put(LinearLayout l,T v,int width,int height,int top,float weight){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(width>0?dp(width):width,height>0?dp(height):height,weight);
        lp.topMargin=dp(top);l.addView(v,lp);return v;
    }
    <T extends View>T add(LinearLayout l,T v,int top){return put(l,v,-1,-2,top,0);}
    TextView text(String s,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(s);t.setTextColor(color);t.setTextSize(size);
        t.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",Typeface.NORMAL));
        if(size>=19)t.setLetterSpacing(-.024f);
        t.setIncludeFontPadding(false);t.setLineSpacing(dp(2),1);return t;
    }
    TextView label(LinearLayout parent,String s,int size,int color,int margin){
        return add(parent,text(s,size,color,size>=18),margin);
    }
    void click(View v,Runnable r){
        v.setFocusable(true);v.setOnClickListener(x->r.run());
        v.setForeground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x291e815f),null,bg(WHITE,14)));
    }
    TextView button(String s,int back,int ink,Runnable action){
        TextView b=text(s,15,ink,true);b.setGravity(Gravity.CENTER);pad(b,12,12);
        b.setMinHeight(dp(48));b.setBackground(bg(back,16));click(b,action);return b;
    }
    LinearLayout card(LinearLayout parent,int top){
        LinearLayout v=add(parent,layout(false),top);v.setBackground(bg(WHITE,20));pad(v,16,16);return v;
    }
    void toast(String msg){Toast.makeText(this,msg,Toast.LENGTH_LONG).show();}
    String fmt(LocalDate d,String format){return d.format(DateTimeFormatter.ofPattern(format,RU));}
    String cap(String s){return s.substring(0,1).toUpperCase(RU)+s.substring(1);}
    String dateName(LocalDate d){
        LocalDate now=LocalDate.now();
        String pre=d.equals(now)?"Сегодня":d.equals(now.plusDays(1))?"Завтра":cap(fmt(d,"EEEE"));
        return pre+", "+fmt(d,d.getYear()==now.getYear()?"d MMMM":"d MMMM yyyy");
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);db=new Journal(getApplicationContext());prefs=getSharedPreferences("settings",0);
        root=layout(false);root.setBackgroundColor(PAPER);
        if(Build.VERSION.SDK_INT>=35){
            root.setOnApplyWindowInsetsListener((v,insets)->{
                android.graphics.Insets b=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
                v.setPadding(b.left,b.top,b.right,b.bottom);return insets;
            });
        }
        setContentView(root);
        if(state!=null){
            day=LocalDate.parse(state.getString("day"));tab=state.getInt("tab");
            ArrayList<Bundle> pending=state.getParcelableArrayList("pending");
            if(pending!=null)for(Bundle item:pending){
                Task t=new Task();t.subject=item.getString("subject");t.body=item.getString("body");
                t.due=LocalDate.parse(item.getString("due"));t.photo=item.getString("photo");
                t.manualDate=item.getBoolean("manualDate");t.manualSubject=item.getBoolean("manualSubject");
                t.predict=item.getBoolean("predict");t.automaticDate=item.getBoolean("auto");t.id=item.getLong("id");t.done=item.getBoolean("done");t.reason=item.getString("reason");drafts.add(t);
            }
        }
        if(!drafts.isEmpty())editor(drafts.remove());else render();
    }
    @Override protected void onSaveInstanceState(Bundle out){
        super.onSaveInstanceState(out);out.putString("day",day.toString());out.putInt("tab",tab);
        ArrayDeque<Task> all=new ArrayDeque<>(drafts);
        if(editing!=null){editing.body=body.getText().toString();all.addFirst(editing);}
        ArrayList<Bundle> pending=new ArrayList<>();
        for(Task t:all){
            Bundle b=new Bundle();b.putString("subject",t.subject);b.putString("body",t.body);
            b.putString("due",t.due.toString());b.putString("photo",t.photo);b.putString("reason",t.reason);
            b.putBoolean("manualDate",t.manualDate);b.putBoolean("manualSubject",t.manualSubject);
            b.putBoolean("predict",t.predict);b.putBoolean("auto",t.automaticDate);b.putLong("id",t.id);b.putBoolean("done",t.done);pending.add(b);
        }
        out.putParcelableArrayList("pending",pending);
    }
    void page(){
        root.removeAllViews();scroll=put(root,new ScrollView(this),-1,0,0,1);
        content=layout(false);pad(content,16,14);scroll.addView(content);
    }
    void render(){
        editing=null;tasks=db.list();page();
        if(tab==0)diary();else if(tab==1)search();else if(tab==2)schedule();else settings();
        LinearLayout nav=add(root,layout(true),0);nav.setBackgroundColor(WHITE);pad(nav,6,6);
        String[] names={"Дневник","Поиск","Уроки","Модель"};
        for(int i=0;i<4;i++){
            int index=i,ink=tab==i?GREEN:MUTE;
            LinearLayout n=put(nav,layout(false),0,58,0,1);n.setGravity(Gravity.CENTER);
            if(tab==i)n.setBackground(bg(0xffe1f3ea,16));
            put(n,new Sketch(this,i,ink),24,24,0,0);
            put(n,text(names[i],12,ink,tab==i),-2,-2,3,0);
            click(n,()->{tab=index;render();});
        }
    }
    void pick(LocalDate current,java.util.function.Consumer<LocalDate> cb){
        DatePickerDialog picker=new DatePickerDialog(this,(p,y,m,d)->cb.accept(LocalDate.of(y,m+1,d)),
                current.getYear(),current.getMonthValue()-1,current.getDayOfMonth());
        picker.getDatePicker().setFirstDayOfWeek(Calendar.MONDAY);
        picker.setButton(DialogInterface.BUTTON_POSITIVE,"Выбрать",picker);
        picker.setButton(DialogInterface.BUTTON_NEGATIVE,"Отмена",picker);
        picker.show();
    }
    void diary(){
        int total=0,done=0,late=0;
        Set<LocalDate> active=new HashSet<>();
        for(Task t:tasks){
            if(t.due.equals(day)){total++;if(t.done)done++;}
            if(!t.done){active.add(t.due);if(t.due.isBefore(LocalDate.now()))late++;}
        }
        LinearLayout row=add(content,layout(true),0);
        put(row,text("Дневник",31,INK,true),0,-2,0,1);
        put(row,button("Сегодня",WHITE,GREEN,()->{day=LocalDate.now();render();}),-2,-2,0,0);
        LinearLayout week=add(content,layout(false),12);
        week.setBackground(bg(GREEN,24));pad(week,10,10);
        row=add(week,layout(true),0);
        TextView month=put(row,button(cap(fmt(day,"LLLL yyyy"))+"  ⌄",GREEN,WHITE,()->pick(day,d->{day=d;render();})),0,-2,0,1);
        month.setTextSize(17);month.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);pad(month,8,4);
        for(int shift:new int[]{-1,1}){
            TextView arrow=put(row,button(shift<0?"‹":"›",0xff23564e,WHITE,()->{day=day.plusWeeks(shift);render();}),44,42,0,0);
            arrow.setTextSize(25);pad(arrow,0,0);arrow.setContentDescription(shift<0?"Предыдущая неделя":"Следующая неделя");
            put(row,new View(this),5,1,0,0);
        }
        row=add(week,layout(true),7);
        LocalDate monday=day.minusDays(day.getDayOfWeek().getValue()-1);
        for(int i=0;i<7;i++){
            LocalDate d=monday.plusDays(i);boolean sel=d.equals(day);
            LinearLayout col=put(row,layout(false),0,72,0,1);col.setGravity(Gravity.CENTER);
            if(sel)col.setBackground(bg(LIME,16));
            else if(d.equals(LocalDate.now()))col.setBackground(bg(0xff295b50,16));
            put(col,text(SHORT[i],12,sel?GREEN:0xffc1dbd2,true),-2,-2,0,0);
            put(col,text(""+d.getDayOfMonth(),18,sel?INK:WHITE,true),-2,-2,4,0);
            put(col,new View(this),5,5,5,0).setBackground(bg(active.contains(d)?(sel?GREEN:LIME):0,3));
            col.setContentDescription(dateName(d)+(active.contains(d)?", есть задания":""));col.setSelected(sel);
            click(col,()->{day=d;render();});
        }
        row=add(content,layout(true),22);
        put(row,text(dateName(day),20,INK,true),0,-2,0,1);
        if(total>0){
            TextView counter=put(row,text(done==total?"Всё готово":done+" из "+total,13,GREEN,true),-2,-2,0,0);
            pad(counter,10,6);counter.setBackground(bg(done==total?LIME:SOFT,14));
            LinearLayout meter=put(content,layout(true),-1,5,10,0);
            meter.setBackground(bg(0xffdde6e1,4));meter.setContentDescription("Выполнено "+done+" из "+total);
            if(done>0)put(meter,new View(this),0,-1,0,done).setBackground(bg(0xff279574,4));
            if(total>done)put(meter,new View(this),0,-1,0,total-done);
        }
        if(late>0)add(content,button("Просрочено: "+late+"    ›",0xffffe7d9,RED,()->{
            tab=1;filter="";query="";openOnly=true;showAll=true;render();
        }),10);
        if(total==0){
            LinearLayout empty=card(content,14);
            add(empty,new Sketch(this,4,GREEN),0).getLayoutParams().height=dp(112);
            label(empty,"Заданий пока нет",19,INK,5).setGravity(Gravity.CENTER);
            label(empty,"Снимите доску или выберите фото.\nОбведите нужные строки на снимке.",15,MUTE,7).setGravity(Gravity.CENTER);
        }
        for(Task t:tasks)if(t.due.equals(day))taskCard(content,t);
        LinearLayout bar=add(root,layout(true),0);pad(bar,16,10);
        LinearLayout cam=put(bar,layout(true),0,54,0,1);cam.setGravity(Gravity.CENTER);
        cam.setBackground(bg(GREEN,18));put(cam,new Sketch(this,5,WHITE),25,25,0,0);
        put(cam,text("  Снять доску",16,WHITE,true),-2,-2,0,0);click(cam,this::camera);
        for(int type:new int[]{8,9}){
            put(bar,new View(this),9,1,0,0);
            LinearLayout item=put(bar,layout(true),54,54,0,0);item.setGravity(Gravity.CENTER);
            item.setBackground(bg(type==8?LIME:WHITE,18));item.setContentDescription(type==8?"Выбрать фото":"Ввести вручную");
            put(item,new Sketch(this,type,GREEN),25,25,0,0);
            click(item,()->{if(type==8)file(1,"image/*");else{Task t=new Task();t.due=day;editor(t);}});
        }
    }
    void taskCard(LinearLayout parent,Task t){
        LinearLayout box=card(parent,10);pad(box,14,14);
        LinearLayout line=add(box,layout(true),0);
        LinearLayout info=put(line,layout(false),0,-2,0,1);
        int[] tones={0xffe1f1cc,0xffdcecfb,0xffffe7d3,0xffebe4ff,0xffffedb8};
        TextView tag=put(info,text(t.subject,14,INK,true),-2,-2,0,0);
        tag.setBackground(bg(tones[Math.floorMod(t.subject.hashCode(),tones.length)],10));pad(tag,10,5);
        TextView desc=label(info,t.body,16,t.done?MUTE:INK,8);
        desc.setMaxLines(5);desc.setEllipsize(TextUtils.TruncateAt.END);
        if(t.done)desc.setPaintFlags(desc.getPaintFlags()|Paint.STRIKE_THRU_TEXT_FLAG);
        if(t.photo!=null){
            LinearLayout photoLine=add(info,layout(true),8);
            put(photoLine,new Sketch(this,8,MUTE),17,17,0,0);
            put(photoLine,text("  Фото доски",13,MUTE,true),-2,-2,0,0);
            click(photoLine,()->preview(t.photo));
        }
        FrameLayout hit=put(line,new FrameLayout(this),48,48,0,0);
        hit.addView(new Sketch(this,t.done?6:7,t.done?GREEN:0xff81988c),new FrameLayout.LayoutParams(dp(29),dp(29),Gravity.CENTER));
        hit.setContentDescription(t.done?"Вернуть в работу":"Отметить выполненным");
        click(hit,()->{int y=scroll.getScrollY();t.done=!t.done;db.save(t);render();scroll.post(()->scroll.scrollTo(0,y));});
        click(box,()->editor(t));
    }
    void search(){
        label(content,"Все задания",29,INK,2);
        EditText field=add(content,new EditText(this),16);
        field.setSingleLine(true);field.setBackground(bg(WHITE,15));pad(field,15,14);
        field.setHint("Найти по тексту или предмету");field.setText(query);field.setTextSize(16);
        field.setSelection(query.length());
        LinearLayout row=add(content,layout(true),10);
        put(row,button(filter.isEmpty()?"Все предметы  ⌄":filter+"  ⌄",SOFT,GREEN,()->{
            TreeSet<String> options=new TreeSet<>();for(Task t:tasks)options.add(t.subject);
            ArrayList<String> names=new ArrayList<>(options);names.add(0,"Все предметы");
            new AlertDialog.Builder(this).setItems(names.toArray(new String[0]),(d,i)->{filter=i==0?"":names.get(i);render();}).show();
        }),0,-2,0,1);
        CheckBox check=put(row,new CheckBox(this),-2,-2,0,0);check.setText("В работе");check.setChecked(openOnly);
        LinearLayout results=add(content,layout(false),0);
        check.setOnCheckedChangeListener((v,on)->{openOnly=on;results(results);});
        field.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){}
            public void afterTextChanged(Editable s){query=s.toString();showAll=false;results(results);}
        });
        results(results);
    }
    void results(LinearLayout list){
        list.removeAllViews();LocalDate prev=null;int n=0;
        for(Task t:tasks){
            if((t.done&&openOnly)||(!filter.isEmpty()&&!filter.equals(t.subject))||
                    !Parser.norm(t.subject+" "+t.body).contains(Parser.norm(query)))continue;
            if(++n>40&&!showAll){add(list,button("Показать остальные",SOFT,GREEN,()->{showAll=true;results(list);}),16);break;}
            if(!t.due.equals(prev)){
                label(list,dateName(t.due),18,t.due.isBefore(LocalDate.now())&&!t.done?RED:INK,20);
                prev=t.due;
            }
            taskCard(list,t);
        }
        if(prev==null)label(list,"Заданий не найдено",16,MUTE,24);
    }
    int mask(String subject){return prefs.getInt("week."+subject,0);}
    String weekLabel(int m){
        StringJoiner j=new StringJoiner(" · ");for(int i=0;i<7;i++)if((m&(1<<i))!=0)j.add(SHORT[i]);
        return m==0?"Выбрать дни":j.toString();
    }
    void schedule(){
        label(content,"Расписание",29,INK,2);
        label(content,"Если на доске нет даты, задание попадёт на ближайший следующий урок. Для предметов без расписания предложим завтра.",15,MUTE,10);
        for(String subject:Parser.SUBJECTS){
            LinearLayout row=card(content,9);row.setOrientation(0);row.setGravity(Gravity.CENTER_VERTICAL);
            int[] colors={0xff75b792,0xffe3af54,0xffb3a5db,0xff6faaca,0xffe38e6a};
            put(row,new View(this),5,27,0,0).setBackground(bg(colors[Math.floorMod(subject.hashCode(),5)],4));
            put(row,new View(this),10,1,0,0);
            put(row,text(subject,16,INK,true),0,-2,0,1);
            TextView desc=put(row,text(weekLabel(mask(subject)),14,GREEN,false),0,-2,0,1);
            desc.setGravity(Gravity.END);
            click(row,()->{
                boolean[] b=new boolean[7];for(int i=0;i<7;i++)b[i]=(mask(subject)&(1<<i))!=0;
                new AlertDialog.Builder(this).setTitle(subject).setMultiChoiceItems(new String[]{"Понедельник","Вторник","Среда","Четверг","Пятница","Суббота","Воскресенье"},b,(d,i,on)->b[i]=on)
                        .setNegativeButton("Отмена",null).setPositiveButton("Готово",(d,w)->{
                            int m=0;for(int i=0;i<7;i++)if(b[i])m|=1<<i;
                            prefs.edit().putInt("week."+subject,m).apply();desc.setText(weekLabel(m));
                        }).show();
            });
        }
    }
    void settings(){
        label(content,"Локальная модель",28,INK,2);
        LinearLayout pane=card(content,18);pane.setBackground(bg(GREEN,22));
        label(pane,"●  На устройстве",14,LIME,0);
        label(pane,"Доска • Предмет",25,WHITE,12);
        label(pane,"1,5 млрд параметров   /   782 МБ",14,WHITE,7);
        label(pane,"Сеть обучена с нуля на школьных текстах. Она определяет предмет, сохраняя исходную запись.",15,WHITE,14);
        add(pane,button("Проверить на примере",LIME,GREEN,this::testModel),16);
        label(content,"Как выбирается предмет",20,INK,22);
        label(content,"Явное название на доске важнее подсказки модели. Если есть только страницы и номера, выберите предмет вручную. Срок берётся из текста или вашего расписания.",16,MUTE,8);
        label(content,"Распознавание фото",20,INK,20);
        label(content,"Три небольшие сети читают строки, номера заданий и отдельные знаки. Все обучены с нуля. Чтобы выделить одну строку, коснитесь её на фото. Сверьте числа перед сохранением.",15,MUTE,8);
        File old=Brain.legacy(this);
        if(old.isFile()){
            label(content,"Модель из прошлой версии",19,INK,22);
            label(content,"Файл Qwen больше не используется. Его можно удалить, чтобы освободить место.",15,MUTE,7);
            add(content,button("Удалить старую модель",WHITE,RED,()->confirm("Удалить старый файл Qwen?","Задания, фотографии и встроенная модель останутся.","Удалить",()->{
                if(!old.delete())toast("Не удалось удалить файл");render();
            })),10);
        }
        label(content,"Конфиденциальность",19,INK,23);
        label(content,"Фото, задания и вычисления остаются на устройстве. У приложения нет доступа в интернет. При удалении приложения журнал будет стёрт.",15,MUTE,8);
        add(content,button("О компонентах",SOFT,GREEN,()->{
            try(InputStream in=getAssets().open("NOTICE.txt");ByteArrayOutputStream data=new ByteArrayOutputStream()){
                byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1)data.write(b,0,n);
                new AlertDialog.Builder(this).setTitle("О компонентах").setMessage(data.toString("UTF-8")).setPositiveButton("Закрыть",null).show();
            }catch(IOException e){toast("Нет файла лицензий");}
        }),12);
    }
    void camera(){
        new File(getCacheDir(),"board.jpg").delete();
        Intent it=new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
        it.putExtra(MediaStore.EXTRA_OUTPUT,Capture.URI);
        it.setClipData(ClipData.newRawUri("board",Capture.URI));
        it.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION|Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try{startActivityForResult(it,2);}catch(ActivityNotFoundException e){toast("Камера недоступна. Выберите фото из галереи.");}
    }
    void file(int code,String type){
        try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType(type).addCategory(Intent.CATEGORY_OPENABLE),code);}
        catch(ActivityNotFoundException e){toast("Нет приложения для выбора файлов");}
    }
    protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(result!=RESULT_OK||busy)return;
        Uri uri=request==2?Capture.URI:data==null?null:data.getData();
        if(uri==null)return;
        if(request==1||request==2)scan(uri);
    }
    void startBusy(String msg){
        busy=true;
        LinearLayout panel=layout(false);pad(panel,20,24);
        put(panel,new ProgressBar(this),-1,45,0,0);
        status=label(panel,msg,16,INK,18);status.setGravity(Gravity.CENTER);
        loading=new AlertDialog.Builder(this).setView(panel).setCancelable(false).show();
    }
    void progress(String s){runOnUiThread(()->{if(busy)status.setText(s);});}
    void finishBusy(Runnable r){
        runOnUiThread(()->{busy=false;if(!isDestroyed()){loading.dismiss();r.run();}});
    }
    protected void onDestroy(){if(loading!=null)loading.dismiss();super.onDestroy();}
    void testModel(){
        LinearLayout form=layout(false);pad(form,20,12);
        label(form,"Введите задание без названия предмета.",15,MUTE,4);
        EditText example=add(form,new EditText(this),12);
        example.setText("Определить силу тока в цепи по закону Ома");
        example.setMinLines(2);example.setMaxLines(5);
        example.setFilters(new InputFilter[]{new InputFilter.LengthFilter(1200)});
        example.setTextColor(INK);example.setTextSize(17);example.setBackground(bg(PAPER,14));pad(example,12,12);
        TextView result=label(form,"",16,GREEN,12);result.setVisibility(View.GONE);
        TextView action=add(form,button("Определить предмет",GREEN,WHITE,()->{}),12);
        AlertDialog test=new AlertDialog.Builder(this).setTitle("Проверка модели").setView(form)
                .setPositiveButton("Закрыть",null).create();
        click(action,()->{
            String input=example.getText().toString().trim();
            if(input.isEmpty()){example.setError("Введите текст задания");return;}
            action.setEnabled(false);example.setEnabled(false);
            result.setVisibility(View.VISIBLE);result.setText("Определяем предмет…");
            inference.execute(()->{
                long start=SystemClock.elapsedRealtime();
                SubjectNet.Result r=Brain.run(this,input);
                long elapsed=SystemClock.elapsedRealtime()-start;
                runOnUiThread(()->{
                    if(!test.isShowing()||isDestroyed())return;
                    action.setEnabled(true);example.setEnabled(true);
                    if(r==null){result.setText("Не удалось открыть встроенную модель");return;}
                    int accepted=Suggestion.accept(input,r);
                    result.setText((accepted==SubjectNet.OTHER?"Недостаточно данных. Уточните тему.":Parser.SUBJECTS[accepted])
                            +"\nНа устройстве · "+elapsed+" мс");
                });
            });
        });
        test.show();
    }
    void scan(Uri uri){
        startBusy("Открываем снимок…");
        worker.execute(()->{
            try{
                Bitmap bitmap=Photo.read(this,uri);
                finishBusy(()->photoTool(bitmap,null,false));
            }catch(Exception|OutOfMemoryError ex){
                finishBusy(()->toast("Не удалось открыть снимок. Попробуйте другое фото."));
            }finally{if(Capture.URI.equals(uri))new File(getCacheDir(),"board.jpg").delete();}
        });
    }
    void readSelection(Bitmap part,Bitmap attachment,Task existing){
        startBusy("Ищем строки на доске…");
        worker.execute(()->{
            try{
                Photo.Result r=Photo.board(this,part,n->progress("Читаем строку "+n+"…"));
                if(existing!=null){
                    finishBusy(()->{
                        if(editing!=existing)return;
                        if(!r.rows.isEmpty()){review(existing.photo,part,r,existing);return;}
                        if(r.text.isEmpty()){toast("Текст не найден. Попробуйте выделить область шире.");return;}
                        applyFragment(existing,r.text);
                    });
                    return;
                }
                String photo=Photo.save(this,attachment);
                finishBusy(()->{
                    if(r.rows.isEmpty())prepare(photo,r);
                    else review(photo,part,r,null);
                });
            }catch(Exception|LinkageError|OutOfMemoryError e){
                finishBusy(()->toast("Не удалось прочитать фрагмент. Проверьте свободное место и размер фото."));
            }
        });
    }
    void photoTool(Bitmap src,Task task,boolean viewer){
        Dialog dialog=new Dialog(this,android.R.style.Theme_Material_NoActionBar);
        int dark=0xff0a201e,rail=0xff1d3935;
        LinearLayout l=layout(false);l.setBackgroundColor(dark);
        if(Build.VERSION.SDK_INT>=35)l.setFitsSystemWindows(true);
        LinearLayout title=add(l,layout(true),0);pad(title,14,6);
        put(title,text(viewer?"Фото доски":"Область текста",21,WHITE,true),0,-2,0,1);
        put(title,button(viewer?"Закрыть":"Отмена",rail,WHITE,dialog::dismiss),-2,-2,0,0);
        LinearLayout desk=put(l,new LinearLayout(this){
            @Override protected void onMeasure(int ws,int hs){
                boolean side=MeasureSpec.getSize(ws)>MeasureSpec.getSize(hs)&&MeasureSpec.getSize(ws)>dp(520);
                setOrientation(side?HORIZONTAL:VERTICAL);
                LinearLayout.LayoutParams canvas=(LinearLayout.LayoutParams)getChildAt(0).getLayoutParams();
                LinearLayout.LayoutParams buttons=(LinearLayout.LayoutParams)getChildAt(1).getLayoutParams();
                canvas.width=side?0:-1;canvas.height=side?-1:0;
                buttons.width=side?dp(234):-1;buttons.height=side?-1:-2;
                super.onMeasure(ws,hs);
            }
        },-1,0,0,1);
        Selection selection=put(desk,new Selection(this,src,!viewer),-1,0,0,1);
        selection.setBackgroundColor(0xff061311);
        ScrollView tools=add(desk,new ScrollView(this),0);
        tools.setFillViewport(true);
        LinearLayout panel=layout(false);tools.addView(panel);pad(panel,14,8);
        panel.setGravity(Gravity.CENTER_VERTICAL);
        TextView hint=label(panel,viewer?"Перемещайте снимок пальцем":"Проведите по диагонали или потяните за края. Двумя пальцами можно двигать и приближать фото.",14,0xffd5e7df,2);
        hint.setGravity(Gravity.CENTER);
        LinearLayout controls=add(panel,layout(true),6);
        TextView minus=put(controls,button("−",rail,WHITE,()->selection.magnify(1/1.5f)),46,46,0,0);
        minus.setTextSize(20);minus.setContentDescription("Уменьшить");pad(minus,0,0);
        put(controls,new View(this),6,1,0,0);
        TextView plus=put(controls,button("+",rail,WHITE,()->selection.magnify(1.5f)),46,46,0,0);
        plus.setTextSize(20);plus.setContentDescription("Увеличить");pad(plus,0,0);
        put(controls,new View(this),0,1,0,1);
        TextView info=label(panel,"",13,0xffc7ded4,4);
        info.setGravity(Gravity.CENTER);info.setSingleLine(true);
        put(controls,button("Сброс",rail,WHITE,selection::reset),-2,-2,0,0);
        CheckBox original=new CheckBox(this);
        original.setText("Сохранить фото целиком");original.setTextSize(14);original.setTextColor(WHITE);
        original.setButtonTintList(android.content.res.ColorStateList.valueOf(LIME));
        original.setChecked(true);
        if(!viewer&&task==null)add(panel,original,2);
        TextView go=button("Распознать всё",LIME,INK,()->{
            if(viewer){dialog.dismiss();return;}
            try{
                Bitmap part=selection.crop();
                dialog.dismiss();
                readSelection(part,original.isChecked()?src:part,task);
            }catch(IllegalArgumentException|OutOfMemoryError e){toast("Выделите область ещё раз");}
        });
        if(!viewer)add(panel,go,5);
        // Reserve the same row while dragging, so the viewport never jumps under the finger.
        selection.changed=summary->{
            if(!info.getText().toString().equals(summary))info.setText(summary);
            original.setEnabled(!selection.full());original.setAlpha(selection.full()?.55f:1f);
            String next=selection.full()?"Распознать всё":"Распознать область";
            if(!go.getText().toString().equals(next))go.setText(next);
        };
        l.addOnLayoutChangeListener((v,x,y,r,b,ox,oy,or,ob)->{
            boolean compact=b-y<dp(480)||r-x>b-y;
            hint.setVisibility(compact?View.GONE:View.VISIBLE);
            pad(panel,14,compact?2:10);
            pad(title,14,compact?0:8);
        });
        dialog.setContentView(l);dialog.show();
        if(!viewer)worker.execute(()->{
            try{
                List<LineFinder.Box> lines=Photo.findLines(src);
                runOnUiThread(()->{
                    if(!dialog.isShowing()||lines.isEmpty())return;
                    selection.setLines(lines);
                    hint.setText("Коснитесь строки или обведите задание. Двумя пальцами можно приблизить фото.");
                });
            }catch(RuntimeException|OutOfMemoryError ignored){
                // Manual crop stays available even if automatic detection cannot fit in memory.
            }
        });
        Window window=dialog.getWindow();
        window.setStatusBarColor(dark);window.setNavigationBarColor(dark);
        window.getDecorView().setSystemUiVisibility(0);
        if(Build.VERSION.SDK_INT>=30&&window.getInsetsController()!=null)
            window.getInsetsController().setSystemBarsAppearance(0,WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS|WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
    }
    void applyFragment(Task target,String value){
        if(editing!=target)return;
        if(body.getText().toString().trim().isEmpty()){body.setText(value);return;}
        new AlertDialog.Builder(this).setTitle("Что сделать с текстом?").setMessage(value)
                .setNegativeButton("Отмена",null)
                .setNeutralButton("Добавить",(d,i)->{if(editing==target)body.append("\n"+value);})
                .setPositiveButton("Заменить",(d,i)->{if(editing==target)body.setText(value);}).show();
    }
    void review(String photo, Bitmap source, Photo.Result result,Task target){
        Dialog dialog=new Dialog(this,android.R.style.Theme_Material_Light_NoActionBar);
        LinearLayout outer=layout(false);outer.setBackgroundColor(PAPER);
        if(Build.VERSION.SDK_INT>=35)outer.setFitsSystemWindows(true);
        ScrollView sc=put(outer,new ScrollView(this),-1,0,0,1);
        LinearLayout list=layout(false);pad(list,14,18);sc.addView(list);
        label(list,target==null?"Проверка строк":"Текст выделенной области",25,INK,0);
        label(list,"Сверьте числа и пропуски (…) с фото. Коснитесь фрагмента, чтобы его увеличить.",14,MUTE,7);
        ArrayList<CheckBox> marks=new ArrayList<>();
        ArrayList<EditText> fields=new ArrayList<>();
        List<Board.Line> ordered=new ArrayList<>(result.rows);
        ordered.sort(Comparator.comparingInt(l->l.selected?0:1));
        int extra=0;
        for(Board.Line line:ordered)if(!line.selected)extra++;
        final int otherCount=extra;
        LinearLayout others=layout(false);
        others.setVisibility(extra==ordered.size()?View.VISIBLE:View.GONE);
        TextView otherButton=button("",SOFT,GREEN,()->{});
        Runnable syncOther=()->otherButton.setText((others.getVisibility()==View.VISIBLE?"Скрыть другие строки  ⌃":"Другие строки  ·  "+otherCount+"   ⌄"));
        syncOther.run();
        click(otherButton,()->{
            others.setVisibility(others.getVisibility()==View.VISIBLE?View.GONE:View.VISIBLE);
            syncOther.run();
        });
        TextView count=label(list,"",14,GREEN,14);
        count.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        Runnable tally=()->{
            int n=0;
            for(CheckBox cb:marks)if(cb.isChecked())n++;
            count.setText("Выбрано "+n+" из "+ordered.size());
        };
        LinearLayout controls=add(list,layout(true),12);
        put(controls,button("Выбрать всё",SOFT,GREEN,()->{
            others.setVisibility(View.VISIBLE);syncOther.run();
            for(CheckBox cb:marks)cb.setChecked(true);
        }),0,-2,0,1);
        put(controls,new View(this),8,1,0,0);
        put(controls,button("Снять все",WHITE,GREEN,()->{for(CheckBox cb:marks)cb.setChecked(false);}),0,-2,0,1);
        if(ordered.size()==1){count.setVisibility(View.GONE);controls.setVisibility(View.GONE);}
        for(Board.Line l:ordered){
            LinearLayout panel=card(l.selected?list:others,10);pad(panel,12,10);
            LinearLayout row=add(panel,layout(true),0);
            CheckBox cb=put(row,new CheckBox(this),0,-2,0,1);marks.add(cb);
            cb.setMinHeight(dp(44));cb.setButtonTintList(android.content.res.ColorStateList.valueOf(GREEN));
            cb.setOnCheckedChangeListener((v,on)->{panel.setAlpha(on?1f:.80f);tally.run();});
            panel.setAlpha(l.selected?1f:.80f);
            cb.setText("Строка "+(result.rows.indexOf(l)+1));
            if(l.check){TextView verify=put(row,text(Homework.digits(l.text).isEmpty()?"Проверить":"Сверить числа",12,0xff884000,true),-2,-2,0,0);pad(verify,10,5);verify.setBackground(bg(0xffffebce,10));}
            cb.setTextColor(GREEN);cb.setChecked(l.selected);
            LinePreview img=put(panel,new LinePreview(this,source,l),-1,76,2,0);
            img.setBackground(bg(PAPER,12));img.setClipToOutline(true);
            click(img,()->{
                try{photoTool(img.fragment(),target,true);}
                catch(OutOfMemoryError error){toast("Не хватает памяти, чтобы увеличить фрагмент");}
            });
            EditText field=add(panel,new EditText(this),4);fields.add(field);
            field.setBackground(bg(PAPER,12));pad(field,12,10);field.setTextSize(16);field.setTextColor(INK);field.setText(Homework.draft(l));field.setHint("Введите текст строки");
            field.addTextChangedListener(new TextWatcher(){
                public void beforeTextChanged(CharSequence t,int a,int b,int c){}
                public void onTextChanged(CharSequence t,int a,int b,int c){}
                public void afterTextChanged(Editable t){cb.setChecked(true);}
            });
            LinkedHashSet<String> variants=new LinkedHashSet<>();
            Collections.addAll(variants,Homework.draft(l),l.text,l.symbols,l.reference,l.raw,l.alternative);
            variants.remove("");String[] values=variants.toArray(new String[0]);
            if(values.length>1)add(panel,button("Другие варианты  ⌄",WHITE,GREEN,()->new AlertDialog.Builder(this)
                    .setTitle("Выберите вариант").setItems(values,(d,i)->{field.setText(values[i]);cb.setChecked(true);}).show()),4);
        }
        tally.run();
        if(extra>0){
            add(list,otherButton,14);
            add(list,others,0);
        }
        if(target==null)add(list,button("Только фотография",WHITE,GREEN,()->{dialog.dismiss();result.text="";prepare(photo,result);}),10);
        LinearLayout footer=add(outer,layout(true),0);pad(footer,14,10);
        put(footer,button("Отмена",WHITE,GREEN,dialog::cancel),-2,-2,0,0);
        put(footer,new View(this),8,1,0,0);
        put(footer,button(target==null?"К заданию   →":"Использовать",GREEN,WHITE,()->{
            StringJoiner joined=new StringJoiner("\n");
            result.needsReview=false;
            for(Board.Line row:result.rows){int i=ordered.indexOf(row);if(!marks.get(i).isChecked())continue;
                String val=fields.get(i).getText().toString().trim();
                if(val.isEmpty())continue;
                joined.add(val);
                if(row.check&&val.equals(Homework.draft(row))||val.contains("…"))result.needsReview=true;
            }
            result.text=joined.toString();
            if(result.text.isEmpty()){toast(target==null?"Отметьте строки или выберите «Только фотография»":"Отметьте строки с текстом");return;}
            dialog.dismiss();
            if(target==null)prepare(photo,result);else applyFragment(target,result.text);
        }),0,-2,0,1);
        if(target==null)dialog.setOnCancelListener(d->db.cleanup(photo));
        dialog.setContentView(outer);dialog.show();
        dialog.getWindow().setStatusBarColor(PAPER);
        dialog.getWindow().setNavigationBarColor(PAPER);
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
    }
    void prepare(String photo,Photo.Result r){
                List<Task> items=new ArrayList<>();
                LocalDate now=LocalDate.now();
                List<String> blocks=Parser.split(r.text);
                LocalDate common=Parser.due(r.text.split("\n",2)[0],now);
                if(Parser.explicit(r.text.split("\n",2)[0])!=null)common=null;
                for(String block:blocks){
                    Task t=new Task();t.photo=photo;t.body=block;
                    String sub=Parser.explicit(block);
                    String reason="Предмет с доски";
                    if(sub==null&&r.english&&!block.isEmpty()){
                        sub="Английский язык";reason="По английским фразам на доске";
                    }
                    if(sub==null){
                        t.predict=!block.isEmpty()&&Suggestion.hasEvidence(block);
                        sub="Другое";
                        reason=t.predict?"Определяем предмет…":"Уточните предмет";
                    }
                    t.subject=sub;
                    LocalDate due=Parser.due(block,now);
                    if(due==null)due=common;
                    if(due==null){
                        t.automaticDate=true;
                        int m=mask(sub);due=Parser.next(now,m);
                        reason+=m==0?" · Предлагаем завтра":" · По расписанию";
                    }else reason+=" · Дата с доски";
                    t.due=due;
                    t.reason=block.isEmpty()?"Можно сохранить фото без текста или добавить заметку.":reason+(r.needsReview?"\nСверьте выделенные строки с фото.":"");
                    items.add(t);
                }
                drafts.addAll(items);editor(drafts.remove());
    }
    void confirm(String title,String message,String action,Runnable yes){
        new AlertDialog.Builder(this).setTitle(title).setMessage(message).setNegativeButton("Отмена",null)
                .setPositiveButton(action,(d,i)->yes.run()).show();
    }
    void region(Task t){openPhoto(t.photo,t,false);}
    void preview(String photo){openPhoto(photo,null,true);}
    void openPhoto(String photo,Task t,boolean viewer){
        startBusy("Открываем фото…");
        worker.execute(()->{
            try{
                Bitmap src=Photo.load(this,photo,1);
                finishBusy(()->{if(src==null)toast("Снимок недоступен");else photoTool(src,t,viewer);});
            }catch(RuntimeException|OutOfMemoryError ex){finishBusy(()->toast("Не удалось открыть фото"));}
        });
    }
    // One instance per editor. Ignore stale inferences after a text edit, rotation or a manual choice.
    final class EditorPrediction implements TextWatcher {
        final Task task;
        final EditText input;
        final TextView subject,due,hint;
        final LinearLayout alternatives;
        final boolean[] fixed;
        boolean automatic;
        int revision;
        final Runnable debounce=()->request(false);
        EditorPrediction(Task task,TextView subject,TextView due,TextView hint,LinearLayout alternatives,boolean[] fixed){
            this.alternatives=alternatives;
            this.task=task;this.subject=subject;this.due=due;this.hint=hint;this.fixed=fixed;input=body;
            automatic=!task.manualSubject&&(task.predict||task.id==0&&task.photo==null);
            input.addTextChangedListener(this);
        }
        void cancel(){
            revision++;task.predict=false;task.manualSubject=true;automatic=false;input.removeCallbacks(debounce);
        }
        void choose(int id){
            cancel();alternatives.setVisibility(View.GONE);
            task.subject=Parser.SUBJECTS[id];subject.setText(task.subject+"  ⌄");
            task.reason="Предмет выбран вручную";hint.setVisibility(View.VISIBLE);
            LocalDate stated=task.photo==null?Parser.due(input.getText().toString(),LocalDate.now()):null;
            if(!fixed[0]&&stated!=null){
                task.due=stated;task.automaticDate=true;task.reason+=" · Дата из текста";
            }else if(!fixed[0]&&(task.automaticDate||mask(task.subject)!=0)){
                int days=mask(task.subject);
                task.due=Parser.next(LocalDate.now(),days);task.automaticDate=true;
                task.reason+=days==0?" · На завтра":" · По расписанию";
            }
            due.setText(dateName(task.due)+"  ⌄");hint.setText(task.reason);
        }
        public void beforeTextChanged(CharSequence s,int start,int count,int after){}
        public void onTextChanged(CharSequence s,int start,int before,int count){}
        public void afterTextChanged(Editable s){
            alternatives.setVisibility(View.GONE);
            revision++;task.predict=false;
            input.removeCallbacks(debounce);
            if(!automatic)return;
            if(!task.subject.equals("Другое")){
                task.subject="Другое";subject.setText("Другое  ⌄");
            }
            if(task.automaticDate&&!fixed[0]){
                task.due=task.photo==null?day:LocalDate.now().plusDays(1);due.setText(dateName(task.due)+"  ⌄");
                if(task.photo==null)task.automaticDate=false;
            }
            task.reason="";hint.setVisibility(View.GONE);
            if(s.toString().trim().length()>=3)input.postDelayed(debounce,650);
        }
        void request(boolean fromButton){
            if(isDestroyed()||editing!=task||body!=input)return;
            input.removeCallbacks(debounce);
            String text=input.getText().toString().trim();
            if(text.isEmpty()){
                if(fromButton){input.setError("Введите текст задания");input.requestFocus();}
                return;
            }
            final int version=++revision;
            task.predict=true;alternatives.setVisibility(View.GONE);
            String warning=task.reason.contains("Низкая уверенность")?"\nНизкая уверенность. Проверьте текст.":"";
            hint.setText("Определяем предмет…");hint.setVisibility(View.VISIBLE);
            inference.execute(()->{
                String explicit=Parser.explicit(text);
                boolean useModel=explicit==null&&Suggestion.hasEvidence(text);
                SubjectNet.Result prediction=useModel?Brain.run(getApplicationContext(),text):null;
                String guess=explicit!=null?explicit:useModel&&prediction==null?null:Parser.SUBJECTS[Suggestion.accept(text,prediction)];
                int[] options=Suggestion.alternatives(text,prediction);
                runOnUiThread(()->{
                    if(isDestroyed()||editing!=task||body!=input||version!=revision||!task.predict)return;
                    task.predict=false;
                    boolean valid=guess!=null&&!guess.equals("Другое");
                    if(valid){
                        task.subject=guess;subject.setText(guess+"  ⌄");
                        task.reason=(explicit!=null?"В тексте указан предмет":"Модель предложила предмет")+" · "+guess;
                        int days=mask(guess);
                        if(!fixed[0]&&(task.automaticDate||days!=0)){
                            task.automaticDate=true;
                            task.due=Parser.next(LocalDate.now(),days);
                            due.setText(dateName(task.due)+"  ⌄");
                            task.reason+=days==0?" · На завтра":" · По расписанию";
                        }
                    }else if(options.length>0){
                        task.reason="Уточните предмет или выберите другой из списка";
                        alternatives.removeAllViews();
                        for(int id:options){
                            if(alternatives.getChildCount()>0)put(alternatives,new View(MainActivity.this),8,1,0,0);
                            put(alternatives,button(Parser.SUBJECTS[id],SOFT,GREEN,()->choose(id)),0,-2,0,1);
                        }
                        alternatives.setVisibility(View.VISIBLE);
                    }else task.reason=guess==null?"Модель недоступна. Выберите предмет.":"Мало подсказок в тексте. Проверьте предмет.";
                    if(!fixed[0]&&task.photo==null){
                        LocalDate stated=Parser.due(text,LocalDate.now());
                        if(stated!=null){
                            task.automaticDate=true;task.due=stated;due.setText(dateName(stated)+"  ⌄");
                            task.reason=task.reason.replace(" · На завтра","").replace(" · По расписанию","")+" · Дата из текста";
                        }
                    }
                    task.reason+=warning;hint.setText(task.reason);
                });
            });
        }
    }
    void editor(Task t){
        editing=t;page();
        LinearLayout line=add(content,layout(true),0);
        put(line,text(t.id!=0?"Задание":t.photo==null?"Новое задание":"Проверка",26,INK,true),0,-2,0,1);
        put(line,button("Закрыть",WHITE,GREEN,this::closeEditor),-2,-2,0,0);
        if(t.photo!=null){
            ImageView image=put(content,new ImageView(this),-1,160,14,0);image.setBackground(bg(0xff20362d,15));
            image.setImageBitmap(Photo.load(this,t.photo,2));image.setScaleType(ImageView.ScaleType.FIT_CENTER);
            image.setClipToOutline(true);image.setContentDescription("Увеличить фото");click(image,()->preview(t.photo));
            LinearLayout editTools=add(content,layout(true),7);
            put(editTools,button("Увеличить",WHITE,GREEN,()->preview(t.photo)),0,-2,0,1);
            put(editTools,new View(this),8,1,0,0);
            put(editTools,button("Выделить область",SOFT,GREEN,()->region(t)),0,-2,0,1.45f);
        }
        label(content,"Что сделать",14,MUTE,12);
        body=add(content,new EditText(this),5);body.setGravity(Gravity.TOP|Gravity.START);
        body.setMinLines(t.photo==null?4:3);body.setTextSize(17);body.setTextColor(INK);body.setBackground(bg(WHITE,16));
        pad(body,14,14);body.setHint("Упражнение, страницы, заметки…");body.setText(t.body);
        body.setFilters(new InputFilter[]{new InputFilter.LengthFilter(12000)});
        TextView hint=label(content,t.reason,14,GREEN,10);
        hint.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        hint.setBackground(bg(SOFT,14));pad(hint,12,10);
        if(t.reason.isEmpty())hint.setVisibility(View.GONE);
        LinearLayout alternatives=add(content,layout(true),7);alternatives.setVisibility(View.GONE);
        LinearLayout subjectTitle=add(content,layout(true),6);
        put(subjectTitle,text("Предмет",14,MUTE,false),0,-2,0,1);
        TextView suggest=put(subjectTitle,button("По тексту",SOFT,GREEN,()->{}),-2,-2,0,0);
        suggest.setTextSize(14);suggest.setContentDescription("Определить предмет по тексту");
        pad(suggest,13,6);
        TextView subject=add(content,button(t.subject+"  ⌄",WHITE,INK,()->{}),5);
        label(content,"Срок сдачи",14,MUTE,12);
        TextView due=add(content,button(dateName(t.due)+"  ⌄",WHITE,INK,()->{}),5);
        boolean[] fixed={t.manualDate||t.id!=0||(t.photo!=null&&!t.automaticDate)};
        click(due,()->pick(t.due,d->{t.due=d;t.manualDate=true;t.automaticDate=false;fixed[0]=true;due.setText(dateName(d)+"  ⌄");}));
        EditorPrediction prediction=new EditorPrediction(t,subject,due,hint,alternatives,fixed);
        click(subject,()->new AlertDialog.Builder(this).setTitle("Предмет")
                .setItems(Parser.SUBJECTS,(dialog,i)->prediction.choose(i)).show());
        click(suggest,()->prediction.request(true));
        if(t.predict)prediction.request(false);
        if(t.id!=0){
            add(content,button("Удалить задание",WHITE,RED,()->confirm("Удалить задание?","Восстановить запись будет нельзя.","Удалить",()->{db.remove(t);render();})),16);
        }else if(!drafts.isEmpty())add(content,button("Пропустить этот фрагмент",WHITE,GREEN,()->editor(drafts.remove())),12);
        LinearLayout bar=add(root,layout(true),0);pad(bar,18,10);
        put(bar,button(drafts.isEmpty()?"Сохранить":"Сохранить   ·   ещё "+drafts.size(),GREEN,WHITE,()->{
            String value=body.getText().toString().trim();
            if(value.isEmpty()&&t.photo!=null)value="Задание на фото";
            if(value.isEmpty()){body.setError("Введите задание");body.requestFocus();return;}
            t.body=value;
            try{
                if(db.duplicate(t)){
                    new AlertDialog.Builder(this).setTitle("Такое задание уже есть")
                        .setMessage(t.subject+" · "+dateName(t.due)+"\n\nНа этот день уже записано то же задание. Сохранить ещё одну копию?")
                        .setNegativeButton("Назад",null)
                        .setNeutralButton("Пропустить",(d,i)->saveDraft(t,false))
                        .setPositiveButton("Сохранить копию",(d,i)->saveDraft(t,true)).show();
                }else saveDraft(t,true);
            }catch(android.database.SQLException e){toast("Не удалось проверить дневник. Проверьте свободное место.");}
        }),0,52,0,1);
    }
    private void saveDraft(Task t,boolean save){
        if(editing!=t)return;
        try{
            if(save)db.save(t);
            else if(drafts.isEmpty())db.cleanup(t.photo);
        }catch(android.database.SQLException e){toast("Не удалось сохранить задание. Проверьте свободное место.");return;}
        day=t.due;tab=0;
        if(drafts.isEmpty())render();else editor(drafts.remove());
    }
    void closeEditor(){
        if(editing.id!=0){
            if(editing.body.equals(body.getText().toString())&&unchanged()){render();return;}
        }else if(editing.photo==null&&body.getText().toString().trim().isEmpty()){render();return;}
        confirm("Закрыть без сохранения?",drafts.isEmpty()?"Изменения будут потеряны.":"Оставшиеся фрагменты не будут сохранены.","Закрыть",()->{
            drafts.clear();db.cleanup(editing.photo);render();
        });
    }
    boolean unchanged(){
        for(Task t:db.list())if(t.id==editing.id)return t.subject.equals(editing.subject)&&t.due.equals(editing.due);
        return false;
    }
    @Override public void onBackPressed(){
        if(editing!=null)closeEditor();
        else if(tab!=0){tab=0;render();}
        else super.onBackPressed();
    }
}

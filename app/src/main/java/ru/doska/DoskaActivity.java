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

abstract class DoskaActivity extends Activity {
    static final String[] SHORT={"Пн","Вт","Ср","Чт","Пт","Сб","Вс"};
    static final Locale RU=new Locale("ru");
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
    int PAPER,WHITE,INK,MUTE,GREEN,SOFT,RED,FOREST,WARN,WARN_INK;
    static final int LIGHT=0xffffffff,LIME=0xffccfa8c,DEEP=0xff103f38;
    boolean night;
    void palette(int mode){
        night=mode==2||mode==0&&(getResources().getConfiguration().uiMode&48)==32;
        PAPER=night?0xff0f1717:0xfff3f6f4;
        WHITE=night?0xff1a2727:LIGHT;
        INK=night?0xffecf4ef:0xff182f2a;
        MUTE=night?0xffadbfbb:0xff576e65;
        GREEN=night?0xff9be3bc:DEEP;
        SOFT=night?0xff283e39:0xffe0eee8;
        RED=night?0xffffad9f:0xffa43e2d;
        FOREST=night?0xff19473f:DEEP;
        WARN=night?0xff482e29:0xffffe7d9;
        WARN_INK=night?0xffffd4a0:0xff884000;
        if(Build.VERSION.SDK_INT>=29)getWindow().getDecorView().setForceDarkAllowed(false);
        bars(getWindow(),night);
    }
    void bars(Window w,boolean dark){
        w.setStatusBarColor(dark?PAPER:0xfff3f6f4);w.setNavigationBarColor(WHITE);
        w.getDecorView().setSystemUiVisibility(dark?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
    }
    EditText input(){
        EditText field=new EditText(this);
        field.setTextColor(INK);field.setHintTextColor(MUTE);field.setBackground(bg(SOFT,14));
        field.setHighlightColor(0x553ab285);field.setMinHeight(dp(48));pad(field,13,10);

        if(Build.VERSION.SDK_INT>=29){GradientDrawable cursor=bg(GREEN,2);cursor.setSize(dp(2),dp(26));field.setTextCursorDrawable(cursor);}
        return field;
    }
    CheckBox mark(){
        CheckBox cb=new CheckBox(this);
        cb.setButtonDrawable((android.graphics.drawable.Drawable)null);
        cb.setButtonTintList(null);
        cb.setTextColor(INK);
        cb.setMinHeight(dp(44));cb.setGravity(Gravity.CENTER_VERTICAL);
        cb.setBackground(null);
        android.graphics.drawable.StateListDrawable states=new android.graphics.drawable.StateListDrawable();
        GradientDrawable outline=bg(0,7);outline.setStroke(dp(2),MUTE);
        states.addState(new int[]{android.R.attr.state_checked},new android.graphics.drawable.Drawable(){
            final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
            public void draw(Canvas c){
                Rect b=getBounds();float s=b.width()/22f;
                c.save();c.translate(b.left,b.top);c.scale(s,s);
                p.setStyle(Paint.Style.FILL);p.setColor(GREEN);c.drawRoundRect(0,0,22,22,7,7,p);
                p.setStrokeWidth(2.4f);p.setStrokeCap(Paint.Cap.ROUND);p.setColor(WHITE);
                c.drawLine(5,11,9,15,p);c.drawLine(9,15,17,7,p);c.restore();
            }
            public void setAlpha(int a){p.setAlpha(a);}
            public void setColorFilter(ColorFilter f){p.setColorFilter(f);}
            public int getOpacity(){return PixelFormat.TRANSLUCENT;}
        });
        states.addState(new int[0],outline);states.setBounds(0,0,dp(22),dp(22));
        cb.setCompoundDrawables(states,null,null,null);cb.setCompoundDrawablePadding(dp(9));pad(cb,7,5);
        return cb;
    }

    /** The same rounded dialog surface for lists, forms, decisions and progress. */
    final class Sheet extends Dialog {
        final LinearLayout panel=layout(false),buttons=layout(true);
        final ScrollView scroller=new ScrollView(DoskaActivity.this);
        final LinearLayout rows=layout(false);
        TextView positive;
        Sheet(){
            super(DoskaActivity.this,night?android.R.style.Theme_Material_Dialog_NoActionBar:android.R.style.Theme_Material_Light_Dialog_NoActionBar);
            Window window=getWindow();
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setDimAmount(.52f);window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            panel.setBackground(bg(WHITE,28));panel.setClipToOutline(true);
            pad(panel,16,16);scroller.addView(rows);scroller.setVerticalScrollBarEnabled(false);
            setContentView(panel);
        }
        Sheet heading(String title){TextView v=label(panel,title,21,INK,0);pad(v,5,7);return this;}
        Sheet message(String value){TextView v=label(rows,value,16,MUTE,3);pad(v,6,6);return this;}
        Sheet view(View v){add(rows,v,0);return this;}
        Sheet items(String[] names,DialogInterface.OnClickListener action){
            for(int i=0;i<names.length;i++){
                int k=i;
                TextView v=add(rows,button(names[i],PAPER,INK,()->{dismiss();action.onClick(this,k);}),6);
                v.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);pad(v,16,12);
            }
            return negative("Закрыть",null);
        }
        Sheet multi(String[] names,boolean[] checked,DialogInterface.OnMultiChoiceClickListener action){
            for(int i=0;i<names.length;i++){
                int k=i;CheckBox cb=add(rows,mark(),5);cb.setBackground(bg(PAPER,13));pad(cb,12,8);
                cb.setText(names[i]);cb.setTextSize(16);cb.setChecked(checked[i]);
                cb.setOnCheckedChangeListener((v,on)->action.onClick(this,k,on));
            }
            return this;
        }
        Sheet negative(String label,DialogInterface.OnClickListener action){
            put(buttons,button(label,SOFT,GREEN,()->{dismiss();if(action!=null)action.onClick(this,-2);}),0,-2,0,1);
            return this;
        }
        Sheet neutral(String label,DialogInterface.OnClickListener action){
            add(rows,button(label,PAPER,label.equals("Удалить")?RED:GREEN,()->{dismiss();action.onClick(this,-3);}),8);
            return this;
        }
        Sheet accept(String label,DialogInterface.OnClickListener action){
            if(buttons.getChildCount()>0)put(buttons,new View(DoskaActivity.this),8,1,0,0);
            positive=put(buttons,button(label,GREEN,WHITE,()->{dismiss();if(action!=null)action.onClick(this,-1);}),0,-2,0,1.22f);
            return this;
        }
        Sheet locked(){setCancelable(false);return this;}
        Sheet open(){
            add(panel,scroller,3).setLayoutParams(new LinearLayout.LayoutParams(-1,-2,1));
            if(buttons.getChildCount()>0)add(panel,buttons,14);
            show();
            Window window=getWindow();
            window.setLayout(Math.min(dp(480),getResources().getDisplayMetrics().widthPixels-dp(28)),-2);
            return this;
        }
    }
    void pick(LocalDate current,java.util.function.Consumer<LocalDate> cb){
        Sheet dialog=new Sheet().heading("Выберите дату");
        LinearLayout holder=layout(false);
        LocalDate[] month={current.withDayOfMonth(1)};
        class CalendarView {
            void draw(){
                holder.removeAllViews();
                LinearLayout bar=add(holder,layout(true),6);
                for(int dir:new int[]{-1,0,1}){
                    if(dir==0){
                        String s=month[0].format(java.time.format.DateTimeFormatter.ofPattern("LLLL yyyy",RU));
                        TextView v=put(bar,text(s.substring(0,1).toUpperCase(RU)+s.substring(1),17,INK,true),0,-2,0,1);
                        v.setGravity(Gravity.CENTER);continue;
                    }
                    TextView v=put(bar,button(dir<0?"‹":"›",SOFT,GREEN,()->{month[0]=month[0].plusMonths(dir);draw();}),44,44,0,0);
                    pad(v,0,0);v.setTextSize(23);v.setContentDescription(dir<0?"Предыдущий месяц":"Следующий месяц");
                }
                LinearLayout row=add(holder,layout(true),12);
                for(String day:SHORT)put(row,text(day,13,MUTE,true),0,-2,0,1).setGravity(Gravity.CENTER);
                int offset=month[0].getDayOfWeek().getValue()-1;
                for(int i=0;i<42;i++){
                    if(i%7==0)row=add(holder,layout(true),3);
                    LocalDate value=month[0].plusDays(i-offset);
                    boolean chosen=value.equals(current),today=value.equals(LocalDate.now());
                    TextView v=put(row,button(""+value.getDayOfMonth(),chosen?GREEN:today?SOFT:WHITE,
                            chosen?WHITE:value.getMonth()!=month[0].getMonth()?MUTE:INK,
                            ()->{dialog.dismiss();cb.accept(value);}),0,39,0,1);
                    pad(v,0,0);v.setSelected(chosen);v.setContentDescription(value.format(java.time.format.DateTimeFormatter.ofPattern("d MMMM yyyy",RU)));
                }
            }
        }
        new CalendarView().draw();
        dialog.view(holder).negative("Отмена",null).accept("Сегодня",(d,i)->cb.accept(LocalDate.now())).open();
    }
    void timePicker(String label,int value,java.util.function.IntConsumer done){
        Sheet s=new Sheet().heading(label+" урока");
        LinearLayout row=add(s.rows,layout(true),12);
        EditText[] entries=new EditText[2];
        for(int i=0;i<2;i++){
            int max=i==0?24:60,step=i==0?1:5;
            if(i==1)put(row,text("  :  ",25,MUTE,true),-2,-2,0,0);
            LinearLayout col=put(row,layout(false),0,-2,0,1);
            EditText field=entries[i]=input();
            field.setTextSize(30);field.setGravity(Gravity.CENTER);field.setSingleLine();
            field.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
            field.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(2)});
            field.setText(String.format(RU,"%02d",i==0?value/60:value%60));field.setSelectAllOnFocus(true);
            field.setContentDescription(i==0?"Часы":"Минуты");
            for(int dir:new int[]{1,-1}){
                if(dir==-1)add(col,field,7);
                add(col,button((dir>0?"+":"−")+step,PAPER,GREEN,()->{
                    int now=field.length()==0?0:Integer.parseInt(field.getText().toString());
                    field.setText(String.format(RU,"%02d",Math.floorMod(now+dir*step,max)));
                }),7);
            }
        }
        TextView error=label(s.rows,"",14,RED,7);error.setVisibility(View.GONE);
        s.negative("Отмена",null).accept("Готово",null).open();
        s.positive.setOnClickListener(v->{
            try{
                int h=Integer.parseInt(entries[0].getText().toString()),m=Integer.parseInt(entries[1].getText().toString());
                if(h<24&&m<60&&h>=0&&m>=0){s.dismiss();done.accept(h*60+m);return;}
            }catch(NumberFormatException ignored){}
            error.setText("Укажите время от 00:00 до 23:59");error.setVisibility(View.VISIBLE);
        });
    }
}

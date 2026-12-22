package ru.doska;

import java.time.*;
import java.util.*;
import java.util.regex.*;

public final class Parser {
    static final String[] SUBJECTS={"Математика","Алгебра","Геометрия","Русский язык","Литература","Английский язык","Физика","Химия","Биология","История","География","Обществознание","Информатика","Окружающий мир","Музыка","ИЗО","Технология","Физкультура","Немецкий язык","Другое"};
    private static final String[] signals={"арифмет|таблиц. умнож|вычисли|пример","уравнен|многочлен|неравенств|логарифм|функци","теорем|треуголь|угол|биссектр|окружност","падеж|суффикс|орфогр|причасти|глагол|диктант|морфем","стихотвор|наизусть|роман|пушкин|лермонтов|рассказ","workbook|unit |exercise|english|past simple|student.s book","скорост|ускорени|ньютон|напряжени|электрич|оптик","реакци|валентност|оксид|кислот|химич","фотосинтез|клетк|растени|генетик|митоз","революци|царствован|импери|средневек|войн","материк|контурн|климат|океан|столиц","правоотношен|социум|гражданств|конституци","python|алгоритм|программир|двоичн|паскаль","окружающ","нотн|композитор","нарисова|акварел","сшить|изготовить","отжиман|бег на","deutsch|arbeitsbuch"};
    static String norm(String text){return text.toLowerCase(Locale.ROOT).replace('ё','е').trim();}
    static String duplicateKey(String text){
        return norm(text).replace('\u00a0',' ').replace('–','-').replace('—','-')
                .replaceAll("\\s+"," ").replaceAll("\\s*([,;:])\\s*","$1")
                .replaceAll("([№§])\\s+","$1").replaceFirst("[.]$","").trim();
    }
    static String explicit(String raw){
        String s=norm(raw);
        for(String subject:SUBJECTS) if(Pattern.compile("(?<!\\p{L})"+norm(subject)+"(?!\\p{L})").matcher(s).find()) return subject;
        if(s.matches("^(русс?\\.?|русский)( я[зз]\\.?)?([ :.–-].*)?$"))return SUBJECTS[3];
        if(s.matches("^(англ\\.?|английский)( яз\\.?)?([ :.–-].*)?$"))return SUBJECTS[5];
        if(s.matches("^матем?\\..*"))return SUBJECTS[0];
        if(s.matches("^лит-?ра.*"))return SUBJECTS[4];
        return null;
    }
    static String guess(String text){
        String s=norm(text);
        for(int i=0;i<signals.length;i++) if(Pattern.compile(signals[i]).matcher(s).find())return SUBJECTS[i];
        return "Другое";
    }
    static List<String> split(String text){
        List<String> out=new ArrayList<>();
        String block="";
        boolean seen=false;
        for(String raw:text.split("[\\r\\n;]+")){
            String line=raw.trim();
            if(line.isEmpty()) continue;
            if(explicit(line)!=null){
                if(seen){out.add(block);block="";}
                seen=true;
            }
            block+=(block.isEmpty()?"":"\n")+line;
        }
        out.add(block);
        return out;
    }
    static final String[] DAYS={"понедельник(?:у|а)?","вторник(?:у|а)?","сред[ауе]","четверг(?:у|а)?","пятниц[ауе]","суббот[ауе]","воскресень[ею]"};
    static final String[] MONTHS={"января","февраля","марта","апреля","мая","июня","июля","августа","сентября","октября","ноября","декабря"};
    static LocalDate due(String text, LocalDate today){
        String s=norm(text);
        Matcher date=Pattern.compile("(?<![\\d.])(\\d{1,2})[./-](\\d{1,2})(?:[./-](\\d{4}|\\d{2}))?(?!\\d)").matcher(s);
        while(date.find()){
            if(s.substring(0,date.start()).matches("(?s).*(?:стр?\\.?|№|упр\\.?|§)\\s*$"))continue;
            if(date.group().contains("-") && date.group(3)==null && !s.substring(0,date.start()).matches("(?s).*(?:на|к)\\s+$"))continue;
            try {
                int year=date.group(3)==null?today.getYear():Integer.parseInt(date.group(3));
                LocalDate d=LocalDate.of(year<100?year+2000:year,Integer.parseInt(date.group(2)),Integer.parseInt(date.group(1)));
                return date.group(3)==null&&d.isBefore(today)?d.plusYears(1):d;
            }catch(DateTimeException ignored){}
        }
        for(int i=0;i<12;i++){
            Matcher m=Pattern.compile("(?<!\\d)(\\d{1,2})\\s+"+MONTHS[i]).matcher(s);
            if(m.find())try{
                LocalDate d=LocalDate.of(today.getYear(),i+1,Integer.parseInt(m.group(1)));
                return d.isBefore(today)?d.plusYears(1):d;
            }catch(DateTimeException ignored){}
        }
        if(s.contains("послезавтра"))return today.plusDays(2);
        if(s.contains("завтра"))return today.plusDays(1);
        if(s.contains("сегодня"))return today;
        for(int i=0;i<7;i++) if(Pattern.compile("\\b"+DAYS[i]+"\\b").matcher(s).find())
            return today.with(java.time.temporal.TemporalAdjusters.next(DayOfWeek.of(i+1)));
        return null;
    }
    static LocalDate next(LocalDate today,int mask){
        for(int i=1;i<=7;i++){
            LocalDate d=today.plusDays(i);
            if((mask & (1<<(d.getDayOfWeek().getValue()-1)))!=0)return d;
        }
        return today.plusDays(1);
    }
}

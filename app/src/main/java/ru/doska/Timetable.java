package ru.doska;

import java.time.*;
import java.time.format.*;
import java.util.*;

final class Timetable {
    private static final DateTimeFormatter EXIF = DateTimeFormatter
            .ofPattern("uuuu:MM:dd HH:mm:ss", Locale.ROOT).withResolverStyle(ResolverStyle.STRICT);
    static LocalDateTime captured(String stamp, LocalDateTime cameraFallback) {
        if (stamp != null) try {
            LocalDateTime parsed = LocalDateTime.parse(stamp.trim(), EXIF);
            if (parsed.getYear() >= 1970) return parsed;
        } catch (DateTimeException ignored) {}
        return cameraFallback;
    }
    static final class Lesson {
        final int day, start, end;
        final String subject;
        Lesson(int day,int start,int end,String subject) {
            if(day<1||day>7||start<0||start>=end||end>=1440||
               !Arrays.asList(Parser.SUBJECTS).contains(subject)||"Другое".equals(subject))
                throw new IllegalArgumentException("Invalid lesson");
            this.day=day;this.start=start;this.end=end;this.subject=subject;
        }
        String range(){return time(start)+" – "+time(end);}
        String encode(){return day+"|"+start+"|"+end+"|"+subject;}
    }
    static String time(int minutes){return String.format(Locale.ROOT,"%02d:%02d",minutes/60,minutes%60);}
    final List<Lesson> lessons = new ArrayList<>();
    Timetable(Collection<String> records){
        for(String row:records)try {
            String[] f=row.split("\\|");
            if(f.length==4)lessons.add(new Lesson(Integer.parseInt(f[0]),Integer.parseInt(f[1]),Integer.parseInt(f[2]),f[3]));
        } catch(IllegalArgumentException ignored){}
        lessons.sort(Comparator.comparingInt((Lesson l)->l.day).thenComparingInt(l->l.start));
    }
    Lesson conflict(Lesson proposed,Lesson replacing){
        for(Lesson l:lessons)
            if(l!=replacing && l.day==proposed.day && proposed.start<l.end && l.start<proposed.end)return l;
        return null;
    }
    int days(String subject){
        int bits=0;
        for(Lesson l:lessons)if(l.subject.equals(subject))bits|=1<<(l.day-1);
        return bits;
    }
    Lesson at(LocalDateTime stamp){
        if(stamp==null)return null;
        int minute=stamp.getHour()*60+stamp.getMinute();
        Lesson found=null;
        for(Lesson l:lessons)if(l.day==stamp.getDayOfWeek().getValue()&&l.start<=minute&&minute<l.end){
            if(found!=null)return null;
            found=l;
        }
        return found;
    }
    String subject(String text, LocalDateTime at){
        String explicit=Parser.explicit(text);
        if(explicit!=null)return explicit;
        Lesson lesson=at(at);
        return lesson==null?"Другое":lesson.subject;
    }
}

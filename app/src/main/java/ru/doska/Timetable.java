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
    static boolean validName(String s){
        return s!=null&&!s.trim().isEmpty()&&s.length()<=64&&!s.contains("|")&&!s.contains("\n")&&!"Другое".equals(s.trim());
    }
    static final class Lesson {
        final int day, start, end;
        final String subject,room;
        Lesson(int day,int start,int end,String subject) { this(day,start,end,subject,""); }
        Lesson(int day,int start,int end,String subject,String room) {
            if(day<1||day>7||start<0||start>=end||end>=1440||
               !validName(subject)||room.contains("|")||room.contains("\n")||room.length()>14)
                throw new IllegalArgumentException("Invalid lesson");
            this.day=day;this.start=start;this.end=end;this.subject=subject.trim();this.room=room.trim();
        }
        String range(){return time(start)+" – "+time(end);}
        String encode(){return day+"|"+start+"|"+end+"|"+subject+(room.isEmpty()?"":"|"+room);}
    }
    static String time(int minutes){return String.format(Locale.ROOT,"%02d:%02d",minutes/60,minutes%60);}
    final List<Lesson> lessons = new ArrayList<>();
    Timetable(Collection<String> records){
        for(String row:records)try {
            String[] f=row.split("\\|");
            if(f.length==4||f.length==5)lessons.add(new Lesson(Integer.parseInt(f[0]),Integer.parseInt(f[1]),Integer.parseInt(f[2]),f[3],f.length==5?f[4]:""));
        } catch(IllegalArgumentException ignored){}
        lessons.sort(Comparator.comparingInt((Lesson l)->l.day).thenComparingInt(l->l.start));
    }
    Lesson conflict(Lesson proposed,Lesson replacing){
        for(Lesson l:lessons)
            if(l!=replacing && l.day==proposed.day && proposed.start<l.end && l.start<proposed.end)return l;
        return null;
    }
    static final class Merge {
        final Set<String> records=new HashSet<>();
        final List<Lesson> removed=new ArrayList<>();
        int added,duplicates;
        boolean overlap;
    }
    Merge merge(int day,List<Lesson> incoming){
        Merge result=new Merge();
        for(Lesson l:lessons)result.records.add(l.encode());
        Timetable batch=new Timetable(Collections.emptySet());
        for(Lesson row:incoming){
            Lesson l=new Lesson(day,row.start,row.end,row.subject,row.room);
            if(batch.conflict(l,null)!=null){result.overlap=true;return result;}
            batch.lessons.add(l);
            if(result.records.contains(l.encode())){result.duplicates++;continue;}
            for(Lesson old:lessons)if(old.day==day&&old.start<l.end&&old.end>l.start
                    &&result.records.remove(old.encode()))result.removed.add(old);
            result.records.add(l.encode());result.added++;
        }
        return result;
    }
    String roomFor(int day,String subject){
        String room="";
        for(Lesson l:lessons)if(l.day==day&&l.subject.equals(subject)){
            if(l.room.isEmpty()||!room.isEmpty()&&!room.equals(l.room))return "";
            room=l.room;
        }
        return room;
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

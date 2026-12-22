package ru.doska;
import java.io.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class ScheduleTest {
    @Test public void acceptTimeRanges(){
        assertArrayEquals(new int[]{485,530},ScheduleReader.times("8:05 — 08:50"));
        assertArrayEquals(new int[]{675,722},ScheduleReader.times("11.15–12.02"));
        for(String s:new String[]{"12:00–12:00","13:00–12:05","25:10-26:00","10:75–11:25","08:00","08:009:00"})
            assertNull(s,ScheduleReader.times(s));
    }
    @Test public void abbreviatedNames(){
        assertEquals("Информатика",ScheduleReader.subject("Основы информатики и вычислительн..."));
        assertEquals("ИЗО",ScheduleReader.subject("Изобразительное искусство"));
        assertEquals("Литература",ScheduleReader.subject("литература"));
        assertEquals("Робототехника",ScheduleReader.subject("Робототехника"));
    }
    @Test public void oldScheduleAndNewRooms(){
        Timetable table=new Timetable(List.of("3|480|525|История","3|535|580|Химия|18Б"));
        assertEquals("3|480|525|История",table.lessons.get(0).encode());
        assertEquals("3|535|580|Химия|18Б",table.lessons.get(1).encode());
        assertEquals("18Б",table.roomFor(3,"Химия"));assertEquals("",table.roomFor(2,"Химия"));
    }
    @Test public void editDayAndRepeatImport(){
        Timetable table=new Timetable(List.of("3|480|525|История"));
        List<Timetable.Lesson> rows=List.of(new Timetable.Lesson(3,480,525,"Робототехника","101"),
            new Timetable.Lesson(3,525,570,"Робототехника","102"));
        Timetable.Merge first=table.merge(4,rows);
        assertEquals(2,first.added);assertTrue(first.removed.isEmpty());assertFalse(first.overlap);
        Timetable saved=new Timetable(first.records);
        assertEquals(3,saved.lessons.size());assertEquals("",saved.roomFor(4,"Робототехника"));
        Timetable.Merge again=saved.merge(4,rows);
        assertEquals(0,again.added);assertEquals(2,again.duplicates);
        assertEquals(first.records,again.records);
    }
    @Test public void conflictsRequireAction(){
        Timetable table=new Timetable(List.of("1|480|525|История","1|530|575|Алгебра"));
        Timetable.Lesson a=new Timetable.Lesson(1,490,535,"История","13");
        Timetable.Lesson b=new Timetable.Lesson(1,530,600,"Алгебра","5");
        assertTrue(table.merge(1,List.of(a,b)).overlap);
        assertEquals(2,table.merge(1,List.of(a)).removed.size());
        assertEquals(2,table.lessons.size());
    }
    @Test public void rejectCorruptionWithoutReplacingModel()throws Exception{
        File dst=File.createTempFile("old-model",".onnx");
        try{
            try(FileOutputStream s=new FileOutputStream(dst)){s.write(33);}
            for(int n:new int[]{7,ScheduleModel.SIZE,ScheduleModel.SIZE+1}){
                assertThrows(IOException.class,()->ScheduleModel.install(new ByteArrayInputStream(new byte[n]),dst,p->{}));
                assertEquals(1,dst.length());
            }
        }finally{dst.delete();}
    }
}

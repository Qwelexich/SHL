package ru.doska;
import java.time.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class TimetableTest {
    private final LocalDateTime t=LocalDateTime.of(2026,12,22,10,35);
    private final Timetable table=new Timetable(Arrays.asList("2|600|645|Алгебра","2|655|700|Физика","4|480|525|Алгебра","invalid"));
    @Test public void pictureTimeIsWallClock(){
        assertEquals(t,Timetable.captured("2026:12:22 10:35:00",t.plusDays(2)));
        assertNull(Timetable.captured(null,null));
        assertNull(Timetable.captured("2026:02:30 10:35:00",null));
        assertEquals(t,Timetable.captured("0000:00:00 00:00:00",t));
    }
    @Test public void scheduleIncludesStartOnly(){
        assertEquals("Алгебра",table.at(t.minusMinutes(35)).subject);
        assertNull(table.at(t.plusMinutes(10)));
        assertEquals("Физика",table.at(t.plusMinutes(20)).subject);
        assertNull(table.at(t.plusDays(1)));
        assertNull(table.at(null));
    }
    @Test public void textAndFallback(){
        assertEquals("Алгебра",table.subject("№ 44",t));
        assertEquals("История",table.subject("История, стр. 23",t));
        assertEquals("Другое",table.subject("№ 44",null));
        assertEquals("Другое",table.subject("стр. 14",t.plusMinutes(13)));
        assertEquals(t.toLocalDate().plusDays(2),Parser.next(t.toLocalDate(),table.days("Алгебра")));
    }
    @Test public void conflictsAndDuplicates(){
        Timetable.Lesson old=table.at(t);
        assertEquals("2|600|645|Алгебра",old.encode());
        assertNull(table.conflict(old,old));
        assertSame(old,table.conflict(new Timetable.Lesson(2,590,601,"Информатика"),null));
        assertNull(table.conflict(new Timetable.Lesson(2,645,655,"История"),null));
        assertNull(new Timetable(Arrays.asList(old.encode(),"2|601|645|Химия")).at(t));
    }
    @Test(expected=IllegalArgumentException.class) public void reversed(){new Timetable.Lesson(1,60,55,"История");}
}

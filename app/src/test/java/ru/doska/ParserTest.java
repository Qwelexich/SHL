package ru.doska;
import org.junit.Test;
import static org.junit.Assert.*;
import java.time.*;

public class ParserTest {
    @Test public void copiesIgnoreCaseAndSpacingButRetainNumberGroups(){
        assertEquals(Parser.duplicateKey("Решить уравнения № 301, 302."),
                Parser.duplicateKey("  решить УРАВНЕНИЯ\n№301,302  "));
        assertNotEquals(Parser.duplicateKey("№ 7, 8"),Parser.duplicateKey("№ 78"));
        assertNotEquals(Parser.duplicateKey("упр. 19"),Parser.duplicateKey("упр. 20"));
        assertNotEquals(Parser.duplicateKey("прочитать § 11"),Parser.duplicateKey("выучить § 11"));
    }
    private final LocalDate today=LocalDate.of(2026,12,18);
    @Test public void relative(){
        assertEquals(today.plusDays(2),Parser.due("На послезавтра",today));
        assertEquals(today.plusDays(1),Parser.due("ЗАВТРА",today));
        assertEquals(today,Parser.due("сегодня",today));
    }
    @Test public void weekdays(){
        assertEquals(today.plusDays(7),Parser.due("на пятницу",today));
        assertEquals(today.plusDays(5),Parser.due("в среду",today));
        assertEquals(today.plusDays(3),Parser.due("понедельник",today));
    }
    @Test public void rollover(){
        assertEquals(LocalDate.of(2027,1,7),Parser.due("к 7 января",today));
        assertEquals(LocalDate.of(2027,1,20),Parser.due("20.01",today));
        assertEquals(LocalDate.of(2026,11,30),Parser.due("на 30.11.26",today));
        assertNull(Parser.due("31.02.2027",today));
    }
    @Test public void numbers(){
        assertNull(Parser.due("стр. 11-12, № 5.2",today));
        assertNull(Parser.due("§ 3.4",today));
        assertEquals(today.plusDays(1),Parser.due("упр. 4.5 на завтра",today));
    }
    @Test public void schedule(){
        assertEquals(today.plusDays(1),Parser.next(today,0));
        assertEquals(today.plusDays(3),Parser.next(today,1|16));
        assertEquals(today.plusDays(7),Parser.next(today,16));
        assertEquals(today.plusDays(2),Parser.next(today,64));
    }
    @Test public void subjects(){
        assertEquals("Русский язык",Parser.explicit("Рус. яз. Упр. 44"));
        assertEquals("Алгебра",Parser.guess("Решить уравнение"));
        assertEquals("Литература",Parser.guess("Выучить стихотворение"));
        assertEquals("Другое",Parser.guess("задание 3"));
        assertEquals("Биология",Parser.explicit("ДЗ: Биология"));
    }
    @Test public void multiple(){
        assertEquals(2,Parser.split("На завтра\nАлгебра\n№ 3\nИстория: § 4").size());
        assertEquals(2,Parser.split("Музыка: гамма; Физика: стр. 20").size());
        assertEquals(1,Parser.split("Открыть тетрадь\nрешить задачи").size());
    }
}

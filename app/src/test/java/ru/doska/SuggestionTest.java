package ru.doska;
import org.junit.Test;
import static org.junit.Assert.*;
import java.time.LocalDate;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.Arrays;

public class SuggestionTest {
    @Test public void notesWithoutTopic() {
        for (String text:new String[]{"", "Р. Т. у 4, 5 стр 12","к среде № 33 и 35","§ 17 до заголовка",
                "На 14 февраля: §12, 13", "Р.т.: Упр. 44 с. 31", "Тетрадь 15, 17 письменно",
                "С. 14 (чтение)", "Стр. 29 упр. 9", "к воскресенью № 23", "Д/з. ответить на вопросы в конце",
                "к субботе выполнить тест на листочке"}) {
            assertFalse(text,Suggestion.hasEvidence(text));
        }
    }
    @Test public void dates() {
        LocalDate d=LocalDate.of(2026,12,18);
        assertEquals(d.plusDays(5),Parser.due("к среде № 33",d));
        assertEquals(d.plusDays(7),Parser.due("к пятнице выучить",d));
        assertEquals(d.plusDays(6),Parser.due("к четвергу",d));
        assertEquals(d.plusDays(2),Parser.due("к воскресенью",d));
    }
    @Test public void usefulTopic() {
        for(String text:new String[]{"Решить x²+4=5", "§ 8, стр. 32 сила тока", "Стих Пушкина",
                "Читать о круговороте воды","Составить схему кровообращения","Present Simple"})
            assertTrue(text,Suggestion.hasEvidence(text));
    }
    @Test public void confidence() {
        float[] z=new float[20]; Arrays.fill(z,0f);
        assertEquals(19,Suggestion.accept("системы уравнений",new SubjectNet.Result(40,z)));
        z[1]=7;
        assertEquals(1,Suggestion.accept("системы уравнений",new SubjectNet.Result(40,z)));
        assertEquals(19,Suggestion.accept("стр. 9",new SubjectNet.Result(40,z)));
        assertEquals(19,Suggestion.accept("системы уравнений",new SubjectNet.Result(0,z)));
        z[2]=6.9f;
        assertEquals(19,Suggestion.accept("системы уравнений",new SubjectNet.Result(40,z)));
    }
    @Test public void twoCompetingSubjectsNeedConfirmation() {
        float[] z=new float[20];z[4]=7;z[3]=6.8f;
        SubjectNet.Result r=new SubjectNet.Result(41,z);
        assertEquals(19,Suggestion.accept("разбор стихотворения",r));
        assertArrayEquals(new int[]{4,3},Suggestion.alternatives("разбор стихотворения",r));
        assertEquals(0,Suggestion.alternatives("№ 3, 5 на среду",r).length);
        z[19]=10;
        assertEquals(0,Suggestion.alternatives("завтра подготовиться",new SubjectNet.Result(5,z)).length);
    }
    @Test public void damagedFile() {
        assertThrows(IOException.class,()->new SubjectNet(ByteBuffer.allocate(63)));
        assertThrows(IOException.class,()->new SubjectNet(ByteBuffer.allocate(1024)));
    }
    @Test public void encoding() {
        assertArrayEquals(SchoolFeatures.encode("Ёжик"),SchoolFeatures.encode("ежик"));
        assertArrayEquals(SchoolFeatures.encode("стр. 99, № 42"),SchoolFeatures.encode("§ 3"));
        assertTrue(SchoolFeatures.encode("√4=2").length>1);
        assertTrue(SchoolFeatures.encode("а".repeat(9000)).length<10);
    }
}

package ru.doska;
import org.junit.Test;
import java.util.Arrays;
import static org.junit.Assert.*;

public class ReferencesTest {
    private static Board.Line line(String s,int score){
        Board.Line l=new Board.Line();l.raw=s;l.text=s;l.score=score;return l;
    }
    @Test public void abbreviationExpansion(){
        assertEquals("Р. т. упр. 6, 8, стр. 34",References.format("wu6,8p34"));
        assertEquals("Д/з. § 21–23",References.format("dg21-23"));
        assertEquals("стр. 1, № 91",References.format("p1n91"));
        assertEquals("Рис. № 3",References.format("rn3"));
        assertEquals("Тетрадь, упр. 27, стр. 19 (чтение)",References.format("iu27p19t"));
    }
    @Test public void invalidTokens(){
        for(String c:new String[]{"","?","u","u-4","12p","pp2","9?9","123456","u15,","u7,false"})
            assertEquals(c,"",References.format(c));
    }
    @Test public void singleGuessCannotReplace(){
        Board.Line l=line("стр. 18",80);
        References.combine(l,Arrays.asList(line("p19",91),line("?",95),line("p17",83)));
        assertEquals("стр. 18",l.text);
        assertEquals("стр. 19",l.reference);
        assertTrue(l.check);
    }
    @Test public void agreementKeepsAlternative(){
        Board.Line l=line("стр. з4",71);
        References.combine(l,Arrays.asList(line("p34",94),line("p34",90)));
        assertEquals("стр. 34",l.text);assertEquals("стр. з4",l.alternative);
        assertTrue(l.check);
    }
    @Test public void ordinaryWordsRemain(){
        Board.Line l=line("Повторить правило на стр. 21",91);
        References.combine(l,Arrays.asList(line("?",94),line("?",96)));
        assertEquals("Повторить правило на стр. 21",l.text);
    }
    @Test public void preservesActionAndEquationDespiteStableDigits(){
        for(String text:new String[]{"Повторить правило на стр. 26","Стр. 26, ответить письменно","x + 2 = 6","География стр. 26"}){
            Board.Line l=line(text,86);
            References.combine(l,Arrays.asList(line("p26",98),line("p26",97)));
            assertEquals(text,l.text);
        }
    }
    @Test public void noInventedReading(){
        Board.Line l=line("стр. 86",82);
        References.combine(l,Arrays.asList(line("p86t",96),line("p86t",94)));
        assertEquals("стр. 86 (…)",l.text);
        assertEquals("стр. 86 (…)",l.reference);
    }
    @Test public void keepsSeparateNumbers(){
        Board.Line l=line("упр. 6, 8",88);
        References.combine(l,Arrays.asList(line("u68",96),line("u68",94)));
        assertEquals("упр. 6, 8",l.text);
        Board.Line a=line("5, 135",93);
        References.combine(a,Arrays.asList(line("5135",96),line("5135",97)));
        assertEquals("5, 135",a.text);
    }
}

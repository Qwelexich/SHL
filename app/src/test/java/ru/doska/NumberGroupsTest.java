package ru.doska;
import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.*;

public class NumberGroupsTest {
    private static Board.Line line(String text,int score){
        Board.Line l=new Board.Line();l.text=text;l.raw=text;l.score=score;return l;
    }
    private static GlyphReader.Sign mark(char label,int x,int y,int w,int h,int confidence){
        GlyphReader.Sign g=new GlyphReader.Sign(new LineFinder.Box(x,y,x+w,y+h,w*h/3));
        g.best=label;g.score=confidence;return g;
    }
    private static GlyphReader.Sign sign(char label,int x){return mark(label,x,5,14,30,95);}
    @Test public void visibleCommaSeparatesTwoExercises(){
        Board.Line old=line("упр. 68, стр. 34",87);
        NumberGroups.combine(old,Arrays.asList(line("u68p34",94),line("u68p34",92)),
            Arrays.asList(sign('у',2),sign('6',22),mark('1',38,28,3,7,92),sign('8',48),
                          sign('с',71),sign('3',96),sign('4',116)));
        assertEquals("упр. 6, 8, стр. 34",old.text);
        assertEquals("упр. 68, стр. 34",old.alternative);
        assertTrue(old.check);
    }
    @Test public void retainZeroAndLeaveUnknownWordsUnexpanded(){
        Board.Line old=line("стр. 6",71);
        NumberGroups.combine(old,Arrays.asList(line("p6",91),line("p6",87)),
                Arrays.asList(sign('с',0),sign('6',21),mark('0',40,14,15,20,91),
                              sign('(',68),sign('з',86),sign(')',115)));
        assertEquals("стр. 60 (…)",old.text);
        assertEquals("стр. 6",old.raw);
    }
    @Test public void noArithmeticInterpolation(){
        Board.Line old=line("упр. 31, 33",91);
        NumberGroups.combine(old,Arrays.asList(line("?",91),line("?",87)),
                Arrays.asList(sign('у',0),sign('3',21),sign('1',41),sign('3',71),sign('3',90)));
        assertEquals("упр. 31, 33",old.text);
    }
    @Test public void joinedPageLettersRequireIndependentEvidence(){
        var signs=Arrays.asList(sign('1',0),sign('5',20),mark('т',46,7,45,29,79),sign('2',98),sign('7',119));
        Board.Line old=line("15 стр 28",71);
        NumberGroups.combine(old,Arrays.asList(line("15p27",88),line("15p26",85)),signs);
        assertEquals("15, стр. 27",old.text);
        Board.Line no=line("15 т 27",91);
        NumberGroups.combine(no,Arrays.asList(line("?",98),line("?",99)),signs);
        assertEquals("15 т 27",no.text);
    }
}

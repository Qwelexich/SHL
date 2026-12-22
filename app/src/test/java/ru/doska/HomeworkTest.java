package ru.doska;
import java.util.*;
import static org.junit.Assert.*;
import org.junit.Test;
public class HomeworkTest {
    @Test public void notes(){
        assertEquals("Р. т. упр. 6, 8, стр. 32", Homework.clean("P.T. y 6, 8, crp32"));
        assertEquals("упр. 5, стр. 16",Homework.clean("y5,cip.16"));
        assertEquals("стр. 18",Homework.clean("c.18"));
        assertEquals("Рис. № 42",Homework.clean("puc.N42"));
    }
    @Test public void avoidChangingExamples(){
        assertEquals("16.00 = 4 p.m.",Homework.clean("16.00 = 4 p.m."));
        assertEquals("C3PO",Homework.clean("C3PO"));
        assertEquals("решить 15-16",Homework.clean("решить 15-16"));
    }
    @Test public void uncertainDigitsAreNeitherAddedNorDiscarded(){
        for(String s:new String[]{"121314","123456","стр. /8","стр. 6 g","c.21g","с. 999 (Ex 2)","§ 12 в3","1,125","unit5стр. 18"}){
            Board.Line a=new Board.Line();a.check=true;a.text=Homework.clean(s);
            assertEquals(s,Homework.digits(s),Homework.digits(Homework.draft(a)));
        }
        assertTrue(Homework.anchor("СТР. 57"));
        assertTrue(Homework.anchor("д/з"));
    }
    @Test public void scope(){
        Board.Line a=new Board.Line(),b=new Board.Line();
        a.text="упр. 33";a.r=140;a.b=40;
        b.text="5 + 6";b.x=420;b.r=500;b.b=40;
        Homework.select(Arrays.asList(a,b));
        assertTrue(a.selected);assertFalse(b.selected);
    }
    private Board.Line at(int x,int y,int w,int h,String text,int score){
        Board.Line l=new Board.Line();
        l.x=x;l.y=y;l.r=x+w;l.b=y+h;l.text=text;l.raw=text;l.score=score;
        return l;
    }
    @Test public void punctuationAndUnrelatedFiguresAreNotHomework(){
        Board.Line a=at(10,20,325,72,"упр. 16, стр. 27",88);
        Board.Line b=at(294,72,11,15,"9",83);
        Board.Line c=at(43,108,97,46,"18, 19",85);
        Board.Line d=at(412,61,97,34,"4.2",69);
        Board.Line e=at(24,213,167,40,"прочитать текст",87);
        Homework.select(Arrays.asList(a,b,c,d,e));
        assertTrue(a.selected);assertTrue(c.selected);assertTrue(e.selected);
        assertFalse(b.selected);assertFalse(d.selected);
    }
    @Test public void secondColumnWithoutInstructionStaysEditable(){
        Board.Line a=at(20,24,170,41,"стр. 36",88);
        Board.Line b=at(375,133,141,32,"Р. т. 8",82);
        b.reference=b.text;b.raw="д т";
        Board.Line c=at(381,44,174,42,"К пятнице",90);
        Homework.select(Arrays.asList(a,b,c));
        assertTrue(a.selected);assertFalse(b.selected);assertTrue(c.selected);
        assertEquals("Р. т. 8",Homework.draft(b));
    }
    @Test public void weakPageFragmentRequiresEvidence(){
        Board.Line main=at(10,20,400,80,"упр. 5, стр. 123",90);
        Board.Line faint=at(500,340,50,22,"стр. 27.",63);
        Homework.select(Arrays.asList(main,faint));
        assertTrue(main.selected);assertFalse(faint.selected);
        assertEquals("стр. 27.",faint.text);
        Homework.select(Collections.singletonList(faint));
        assertTrue(faint.selected);
        faint.reference="стр. 27";
        Homework.select(Arrays.asList(main,faint));
        assertTrue(faint.selected);
    }
}

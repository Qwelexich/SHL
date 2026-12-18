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
    @Test public void consecutive(){
        Board.Line a=new Board.Line(),b=new Board.Line();
        a.text="121314";Homework.reconcile(a,b);assertEquals("упр. 12, 13, 14",a.text);
        assertEquals("121314",a.alternative);assertTrue(a.check);
        a.text="123456";Homework.reconcile(a,b);assertEquals("123456",a.text);
    }
    @Test public void scope(){
        Board.Line a=new Board.Line(),b=new Board.Line();
        a.text="упр. 33";a.r=140;a.b=40;
        b.text="5 + 6";b.x=420;b.r=500;b.b=40;
        Homework.select(Arrays.asList(a,b));
        assertTrue(a.selected);assertFalse(b.selected);
    }
}

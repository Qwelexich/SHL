package ru.doska;
import org.junit.Test;
import static org.junit.Assert.*;
public class CropBoxTest {
    CropBox c=new CropBox(1200,600);
    void drag(int x,int y,int u,int v){
        c.begin(x,y,15);c.drag(u,v,24);c.finish(false,24);
    }
    void verify(int left,int top,int right,int bottom){
        assertArrayEquals(new float[]{left,top,right,bottom},new float[]{c.l,c.t,c.r,c.b},.01f);
    }
    @Test public void reverse(){drag(860,410,80,50);verify(80,50,860,410);}
    @Test public void corner(){drag(0,0,80,45);drag(1199,599,1100,550);verify(80,45,1101,551);}
    @Test public void clampedMove(){drag(90,60,390,260);drag(200,150,2000,777);verify(900,400,1200,600);}
    @Test public void emptyDrag(){drag(90,60,390,260);drag(540,480,544,484);verify(90,60,390,260);}
    @Test public void edges(){drag(600,0,601,400);drag(600,600,600,310);verify(0,400,1200,424);}
    @Test public void cancel(){drag(90,60,390,260);c.begin(90,60,12);c.drag(180,120,12);c.finish(true,12);verify(90,60,390,260);c.reset();assertTrue(c.full());}
    @Test public void tapSelectsNearestLineWithoutLeavingImage(){
        var lines=java.util.Arrays.asList(new LineFinder.Box(1,1,300,51,100),new LineFinder.Box(5,70,294,120,80));
        assertTrue(c.selectLine(113,64,28,lines));verify(0,63,301,127);
        assertFalse(c.selectLine(910,341,28,lines));verify(0,63,301,127);
        assertTrue(c.selectLine(29,13,28,lines));verify(0,0,307,58);
        assertFalse(c.selectLine(-1,15,28,lines));
    }
}

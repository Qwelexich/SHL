package ru.doska;
import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.*;

public class LineFinderTest {
    private static void rect(int[] p,int x,int y,int width,int height,int v){
        for(int j=0;j<height;j++)Arrays.fill(p,(y+j)*300+x,(y+j)*300+x+width,v);
    }
    @Test public void positiveAndNegative() {
        for(int background:new int[]{0xfffafafa,0xff114135}){
            int fg=background==0xfffafafa?0xff171717:0xffeaeaea;
            int[] p=new int[300*168];Arrays.fill(p,background);
            for(int y:new int[]{20,87})for(int x=32;x<215;x+=24){
                rect(p,x,y,3,33,fg);rect(p,x,y,15,3,fg);rect(p,x+12,y,3,33,fg);
            }
            LineFinder f=new LineFinder(p,300,168);
            assertEquals(background!=0xfffafafa,f.dark);
            var lines=f.lines();
            assertEquals(2,lines.size());assertEquals(20,lines.get(0).y);assertEquals(87,lines.get(1).y);
            for(var line:lines){assertTrue(line.width()>150);assertEquals(33,line.height());}
        }
    }
    @Test public void blank() {
        int[] p=new int[300*160];Arrays.fill(p,0xffeeeeee);
        assertTrue(new LineFinder(p,300,160).lines().isEmpty());
        assertTrue(new LineFinder(new int[1],1,1).lines().isEmpty());
    }
    @Test public void multipleColumnsAndBaselinesDoNotBecomeOneStrip(){
        int[] p=new int[300*142];Arrays.fill(p,0xfffcfbfa);
        for(int y:new int[]{9,52,94})for(int start:new int[]{12,185})
            for(int x=start;x<start+90;x+=18){
                rect(p,x,y,3,28,0xff202020);rect(p,x,y,12,3,0xff202020);
                rect(p,x+9,y,3,28,0xff202020);
            }
        var boxes=new LineFinder(p,300,142).lines();
        assertEquals(6,boxes.size());
        for(int i=0;i<6;i++) {
            assertTrue(boxes.get(i).width()<110);
            assertEquals(28,boxes.get(i).height());
            assertEquals(i%2==0?12:185,boxes.get(i).x);
        }
    }
    @Test public void tightChalkDigitsStayReadable(){
        int[] p=new int[56*43];Arrays.fill(p,0xff123e42);
        for(int x:new int[]{5,30})for(int y=3;y<40;y++)for(int dx=0;dx<20;dx++){
            if(dx<3||dx>16||y<6||y>36||Math.abs(y-21)<2)p[y*56+x+dx]=0xffececec;
        }
        var boxes=new LineFinder(p,56,43).lines();
        assertEquals(1,boxes.size());
        assertTrue(boxes.get(0).width()>=44);
        assertTrue(boxes.get(0).height()>=35);
    }
    @Test public void isolatedLinesIgnored() {
        int[] p=new int[300*160];Arrays.fill(p,0xffeeeeee);
        rect(p,0,9,294,2,0xff000000);rect(p,24,16,2,139,0xff000000);
        assertTrue(new LineFinder(p,300,160).lines().isEmpty());
        assertThrows(IllegalArgumentException.class,()->new LineFinder(p,200,142));
    }
    @Test public void slantedDividerSeparatesTwoWritingPanels(){
        int w=600,h=330;
        int[] p=new int[w*h];
        Arrays.fill(p,0xff0f3f39);
        for(int y=0;y<h;y++)Arrays.fill(p,y*w+291+y/30,y*w+300+y/30,0xfff4f4f4);
        for(int x:new int[]{210,232,254,323,345,367}){
            for(int y=130;y<183;y++){
                Arrays.fill(p,y*w+x,y*w+x+(y<133?15:3),0xffeaeaea);
                Arrays.fill(p,y*w+x+12,y*w+x+15,0xffeaeaea);
            }
        }
        var boxes=new LineFinder(p,w,h).lines();
        assertEquals(2,boxes.size());
        assertTrue(boxes.get(0).r<290);
        assertTrue(boxes.get(1).x>300);
    }
}

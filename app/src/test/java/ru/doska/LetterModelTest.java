package ru.doska;
import java.io.*;
import java.util.*;
import java.nio.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class LetterModelTest {
    private static String read(String path,String uncertain,String lexicon)throws Exception{
        String alphabet="_абвгд123., ";
        float[] data=new float[path.length()*alphabet.length()];
        Arrays.fill(data,-20);
        for(int i=0;i<path.length();i++){
            int base=i*alphabet.length();
            data[base+alphabet.indexOf(path.charAt(i))]=1;
            if(uncertain.charAt(i)!='-')data[base+alphabet.indexOf(uncertain.charAt(i))]=.9f;
        }
        LetterModel model=new LetterModel(new ByteArrayInputStream(lexicon.getBytes("UTF-8")));
        return model.read(FloatBuffer.wrap(data),alphabet,.5);
    }
    @Test public void repeatsAndNumbers()throws Exception{
        assertEquals("11, 23",read("11_1, 23","аа-а--вг",""));
    }
    @Test public void uncertainLetter()throws Exception{
        assertEquals("абвг",read("абдг","--в-","w абвг 80\n"));
    }
    @Test public void noUnseenCompletion()throws Exception{
        assertEquals("абдг",read("абдг","----","w абвг 80\n"));
    }
    private Board.Line line(String value){
        Board.Line l=new Board.Line();l.raw=value;l.text=value;l.score=75;return l;
    }
    @Test public void separateExercises(){
        assertTrue(Board.losesList("упр. 6, 8, стр. 41","упр. 618, стр. 41"));
        assertFalse(Board.losesList("упр. 6, 8, стр. 41","упр. 6, 8, стр. 42"));
    }
    @Test public void restoreOnlyWithAgreement(){
        Board.Line l=line("№ 7"), extra=line("№ 37"), second=line("37");
        List<Board.Line> votes=Arrays.asList(l,extra);
        Board.restoreNumber(l,second,votes);assertEquals("№ 7",l.text);
        l.reference="№ 37";
        Board.restoreNumber(l,second,Collections.singletonList(l));assertEquals("№ 7",l.text);
        Board.restoreNumber(l,second,votes);assertEquals("№ 37",l.text);
        assertTrue(l.check);assertEquals("№ 7",l.alternative);
    }
}

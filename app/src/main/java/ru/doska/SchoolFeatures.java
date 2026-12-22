package ru.doska;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.*;

/** Identical encoder used when preparing the examples and in Android. */
public final class SchoolFeatures {
    private static final long MASK=(1L<<60)-1;
    private static final Pattern WORD=Pattern.compile("[а-яa-zäöüßα-ω]+|[0-9]+|[+×÷=²³√π]");
    // Remove generic diary notation shared by subjects; dates and numbers stay in the displayed note.
    private static final Pattern NOTE=Pattern.compile("(?<![а-яa-z])(?:д\\s*[./]?\\s*з|р\\s*\\.\\s*т|стр(?:аниц[ауеы]?)?|упр(?:ажнени[еяй])?|параграф|задани[еяй]|номер|с(?=\\.?\\s*[0-9]))(?![а-яa-z])\\.?|[№§]");
    private static final Set<String> COMMON=new HashSet<>(Arrays.asList(
        "по","на","из","и","в","за","для","с","во","или","от","со","не","к","при","это","что","как",
        "сегодня","завтра","послезавтра","понедельник","вторник","среду","четверг","пятницу","субботу","воскресенье",
        "сделать","выполнить","переписать","прочитать","читать","подготовить","домашнее","домашняя","работа",
        "повторить","выучить","решить","устно","письменно","тетради","тетрадь","ответить","вопросы","вопрос","записать",
        "класс","учебник","учебнике","задать","тема","тему","конспект","упражнения","подготовиться","образцу","повторение"));
    private static final class Keys {
        long[] a=new long[512];int length=0;
        void add(int type,String s,int start,int end){
            long v=0xcbf29ce484222325L;
            for(int i=start;i<end;i++)v=(v^s.charAt(i))*0x100000001b3L;
            if(length==a.length)a=Arrays.copyOf(a,2*length);
            a[length++]=((long)type<<60)|((v^(v>>>32))&MASK);
        }
        void add(int type,String s){add(type,s,0,s.length());}
        long[] unique(){
            Arrays.sort(a,0,length);
            int k=0;
            for(int i=0;i<length;i++)if(k==0||a[i]!=a[k-1])a[k++]=a[i];
            return Arrays.copyOf(a,k);
        }
    }
    public static String normalize(String s){
        String n=Normalizer.normalize(s.substring(0,Math.min(s.length(),1200)).toLowerCase(Locale.ROOT),Normalizer.Form.NFC)
                .replace('ё','е').replace('і','и').replace('−','-');
        return NOTE.matcher(n).replaceAll(" ");
    }
    public static long[] encode(String text){
        Keys k=new Keys();
        Matcher matcher=WORD.matcher(normalize(text));
        ArrayList<String> w=new ArrayList<>(),root=new ArrayList<>();
        int count=0;
        while(matcher.find()&&w.size()<52){
            String a=matcher.group();
            if(a.length()>40||COMMON.contains(a))continue;
            if(Character.isDigit(a.charAt(0))){count++;continue;}
            if(a.length()==1&&"×=+÷²³√π".indexOf(a.charAt(0))<0)continue;
            w.add(a);root.add(a.substring(0,Math.min(5,a.length())));
        }
        if(w.isEmpty()){k.add(0,count>0?"#number":"#empty");return k.unique();}
        for(int i=0;i<w.size();i++){
            String a=w.get(i);
            k.add(0,a);
            if(a.length()>=5)k.add(1,root.get(i));
            String padded="^"+a+"$";
            for(int n=3;n<=7&&n<padded.length();n++){
                for(int j=0;j+n<=padded.length();j++)k.add(n<=4?2:3,padded,j,j+n);
            }
            if(i==0)continue;
            String prev=w.get(i-1);
            k.add(4,prev+" "+a);
            k.add(5,root.get(i-1)+" "+root.get(i));
            String pair=prev+" "+a;
            for(int pre=2;pre<=Math.min(4,prev.length());pre++)
                for(int post=2;post<=Math.min(4,a.length());post++)
                    k.add(6,pair,prev.length()-pre,prev.length()+1+post);
            if(i>1)k.add(7,root.get(i-2)+" "+root.get(i));
        }
        return k.unique();
    }
}

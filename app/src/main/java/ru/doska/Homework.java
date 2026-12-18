package ru.doska;
import java.util.*;
import java.util.regex.*;

final class Homework {
    static String digits(String s){return s.replaceAll("[^0-9]","");}
    static final Pattern PAGE=Pattern.compile("(?i)(?<![a-zа-я0-9])(?:[cс][tirтгiсc]?[pр]|[cс]|[j∫]cip|[eе]р|[eе]p)[., :]*(?=[0-9/]+(?: *g)?(?![a-zA-Z]))");
    static final Pattern EX=Pattern.compile("(?i)(?<![a-zа-я])(?:[yу]|упр|ex)[. ]*(?=\\d)");
    static String clean(String s){
        String t=s.trim().replace('−','–');
        if(!t.matches(".*[0-9№§].*"))return t;
        t=t.replaceFirst("(?i)^[pр]\\.? *[tт]\\.? *","Р. т. ")
           .replaceFirst("(?i)^[dд] *[/] *[з3z] *[;:]? *","Д/з: ")
           .replaceFirst("(?i)^te[rp]pa[gq][a-z0-9]? *[,.:]? *","Тетрадь, ")
           .replaceFirst("(?i)^[mпp]uc[., ]*[N№] *(?=\\d)","Рис. № ")
           .replaceAll("(?i)(\\d)[iI](?=[сc]\\.)","$1, ")
           .replaceAll("(?i)(\\d)[.,] *(?=[сc][ritт]?[pр.]|[yу] *[0-9])","$1, ");
        t=t.replaceFirst("^(\\d{1,3}),[pр](\\d{1,3})$", "упр. $1, стр. $2");
        t=EX.matcher(t).replaceAll("упр. ");
        t=PAGE.matcher(t).replaceAll("стр. ");
        t=t.replaceAll("стр\\. /(\\d)","стр. 1$1")
           .replaceAll("стр\\. (\\d) *g(?=\\D|$)","стр. $19")
           .replaceAll("(?i)(стр\\. \\d+)(?=\\()","$1 ")
           .replaceAll(" +"," ").trim();
        return t;
    }
    static boolean anchor(String s){
        return s.matches("(?i).*(?:стр\\. *\\d|упр\\. *\\d|Р\\. т\\.|Д/з|домашн|рис\\. №|workbook|homework|§ *\\d|№ *\\d).*");
    }
    static int rank(Board.Line l){
        int score=l.score+(anchor(l.text)?12:0);
        if(l.text.contains("упр.")&&l.text.contains("стр."))score+=8;
        if(l.text.matches(".*\\d{4,}.*"))score-=12;
        if(l.raw.matches(".*[0-9][-–−][0-9].*"))score+=10;
        if(l.raw.matches(".*[0-9],[0-9].*"))score+=4;
        if(l.raw.matches(".*[0-9] [a-zA-Z] [a-zA-Z].*"))score-=3;
        return score;
    }
    static void reconcile(Board.Line l, Board.Line ru){
        String original=l.text;
        if(l.text.isEmpty()||l.score<48&&ru.score>60||ru.score>82&&!anchor(l.text)&&digits(l.text).isEmpty()&&ru.text.matches(".*[А-Яа-я]{3,}.*")){
            l.text=ru.text;l.score=ru.score;
        }else if(ru.text.toLowerCase(Locale.ROOT).contains("чтение") && l.text.contains("(")){
            l.text=l.text.substring(0,l.text.indexOf('(')).trim()+" (чтение)";
        }
        if(l.text.matches(".*[0-9]{6,}.*")){
            Matcher tail=Pattern.compile("(\\d{2})(\\d{2})(\\d{2})$").matcher(l.text);
            if(l.text.matches("(?:[01]?:?)?[0-9]{6}")&&tail.find()&&Integer.parseInt(tail.group(1))+1==Integer.parseInt(tail.group(2))&&
               Integer.parseInt(tail.group(2))+1==Integer.parseInt(tail.group(3))){
                l.text="упр. "+tail.group(1)+", "+tail.group(2)+", "+tail.group(3);
            }
        }
        if(!original.equals(l.text)){l.alternative=original;l.check=true;}
        else if(ru.score>=55&&!ru.text.equals(l.text)&&l.alternative.isEmpty())l.alternative=ru.text;
        if(l.text.matches(".*[0-9].*"))l.check=true;
    }
    static String draft(Board.Line l){
        String s=l.text;
        if(!l.check)return s;
        if(s.contains("§")&&!s.matches(".*§ *[0-9].*"))return "§ …";
        if(s.matches("[0-9]{4,}")&&!digits(l.alternative).equals(s))return "… "+s.substring(s.length()-3);
        if(s.matches("[0-9],[0-9]{2,}")&&l.alternative.startsWith(",")&&l.alternative.equals(s.substring(1)))return "…"+l.alternative;
        if(s.matches(".*[a-zA-Z]\\d+[а-яА-Я].*")&&!s.startsWith("Р. т."))return "…";
        if(anchor(s)&&s.matches(".*\\([A-Za-z].*"))return s.substring(0,s.indexOf('(')).trim()+" (…)";
        if(s.matches(".*[a-zA-Z]{4,}.*")&&l.score<73&&!anchor(s)&&!digits(s).isEmpty())return "… "+digits(s);
        if(s.matches(".*[a-zA-Z]{4,}.*")&&l.score<75&&!anchor(s)&&digits(s).isEmpty())return "…";
        return s;
    }
    static void select(List<Board.Line> rows){
        List<Board.Line> anchors=new ArrayList<>();
        for(Board.Line l:rows)if(anchor(l.text))anchors.add(l);
        for(Board.Line l:rows){
            l.selected=anchors.isEmpty()?l.score>=65:anchors.contains(l)||Parser.explicit(l.text)!=null||Parser.due(l.text,java.time.LocalDate.now())!=null;
            for(Board.Line a:anchors){
                boolean aligned=Math.min(a.r,l.r)>Math.max(a.x,l.x);
                int gap=Math.max(l.y-a.b,a.y-l.b);
                if(aligned&&gap<1.6*Math.max(a.height(),l.height())&&
                        (l.text.matches(".*[0-9].*")||l.text.startsWith("(")))l.selected=true;
                if(l.y>=a.b&&Math.abs(l.x-a.x)<a.width()*.5&&l.text.matches("[\\d., –-]+")&&gap<4*a.height())l.selected=true;
            }
            if(l.text.isEmpty())l.selected=false;
            if(l.text.matches(".*[A-Za-z]{2,}[0-9]+[-_][a-zA-Z].*")&&!anchors.isEmpty())l.selected=false;
        }
    }
}

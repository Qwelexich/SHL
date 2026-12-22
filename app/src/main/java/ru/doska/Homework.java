package ru.doska;
import java.util.*;
import java.util.regex.*;

final class Homework {
    static String digits(String s){return s.replaceAll("[^0-9]","");}
    static final Pattern PAGE=Pattern.compile("(?iu)(?<![a-zа-я0-9])(?:[cс][tirтгiсc]?[pр]|[cс]|[j∫]cip|[eе]р|[eе]p)[., :]*(?=[0-9]+(?![0-9a-zа-я]))");
    static final Pattern EX=Pattern.compile("(?i)(?<![a-zа-я])(?:[yу]|упр|ex)[. ]*(?=\\d)");
    static String clean(String s){
        String t=s.trim().replace('−','–');
        if(!t.matches(".*[0-9№§].*"))return t;
        t=t.replaceFirst("(?i)^[pр]\\.? *[tт]\\.? *","Р. т. ")
           .replaceFirst("(?i)^[dд] *[/] *[з3z] *[;:]? *","Д/з: ")
           .replaceFirst("(?i)^te[rp]pa[gq][a-z]? *[,.:]? *","Тетрадь, ")
           .replaceFirst("(?i)^[mпp]uc[., ]*[N№] *(?=\\d)","Рис. № ")
           .replaceAll("(?i)(\\d)[iI](?=[сc]\\.)","$1, ")
           .replaceAll("(?i)(\\d)[.,] *(?=[сc][ritт]?[pр.]|[yу] *[0-9])","$1, ");
        t=t.replaceFirst("^(\\d{1,3}),[pр](\\d{1,3})$", "упр. $1, стр. $2");
        t=EX.matcher(t).replaceAll("упр. ");
        t=PAGE.matcher(t).replaceAll("стр. ");
        t=t.replaceAll("(?i)(стр\\. \\d+)(?=\\()","$1 ")
           .replaceAll(" +"," ").trim();
        return t;
    }
    static boolean anchor(String s){
        return s.matches("(?iu).*(?:стр\\. *\\d|упр\\. *\\d|Р\\. т\\.|Д/з|домашн|рис\\. №|workbook|homework|§ *\\d|№ *\\d).*");
    }
    static String draft(Board.Line l){
        // Preserve the actual reading, including long numbers and mixed alphabets.
        // Uncertain lines remain editable and get a review badge in the UI.
        return l.text;
    }
    private static final Pattern ACTION=Pattern.compile("(?iu)\\b(?:прочитать|читать|ответить|повторить|пересказать|выписать|записать|составить|выучить|решить|доделать|перевести|наизусть|подготовить|письменно|устно|чтение|конспект|learn|translate|write|read)\\b");
    static boolean instruction(String s){
        return ACTION.matcher(s).find()||s.matches("(?iu).*(?:^|\\s)(?:на завтра|по выбору|ответы на вопросы|к уроку|проверить|дописать)(?:\\s|$).*");
    }
    private static final Pattern NUMBERS=Pattern.compile("[0-9][0-9., –-]*");
    private static final Pattern DATE=Pattern.compile("(?iu)(?:.*\\b(?:на|до|к)\\s+.*|.*\\p{L}{4,}.*|\\d\\d[./]\\d\\d(?:[./]\\d{2,4})?)");
    private static boolean assignment(Board.Line l){
        if(!anchor(l.text)&&!ACTION.matcher(l.text).find())return false;
        if(l.score!=0&&l.score<60)return false;
        // A marker guessed only by the reference reader on one unrelated shape is weak evidence.
        if(l.text.equals(l.reference)&&!anchor(clean(l.raw))&&digits(l.text).length()<=1
                &&!l.text.equals(l.symbols))return false;
        return true;
    }
    private static boolean adjacent(Board.Line l, Board.Line a){
        int overlap=Math.min(a.r,l.r)-Math.max(a.x,l.x);
        if(overlap<=0||l.score<62||l.height()<a.height()*.28)return false;
        if(Math.min(a.b,l.b)-Math.max(a.y,l.y)>.58*Math.min(l.height(),a.height()))return false;
        int gap=Math.max(l.y-a.b,a.y-l.b);
        if(l.text.startsWith("(")&&l.text.length()>=5)return gap<a.height()*.9&&l.score>=70;
        if(!NUMBERS.matcher(l.text).matches())return false;
        if(l.y<a.y)return gap<a.height()*.82&&digits(l.text).length()>=3&&l.score>=70;
        if(gap<a.height()*1.25)return l.score>=72||digits(l.text).length()>=2;
        return gap<a.height()*3.5&&Math.abs(l.x-a.x)<a.width()*.48&&digits(l.text).length()>=2&&l.score>=74;
    }
    static void select(List<Board.Line> rows){
        List<Board.Line> anchors=new ArrayList<>();
        for(Board.Line l:rows)if(assignment(l))anchors.add(l);
        // Faint fragments in the margin can look like a page abbreviation.
        // Keep them available for review without letting them pull in neighbouring numbers.
        boolean strong=false;
        for(Board.Line a:anchors)if(a.score>=80)strong=true;
        if(strong)anchors.removeIf(a->{
            if(a.score<=0||a.score>=76||instruction(a.text)||Parser.explicit(a.text)!=null)return false;
            if(a.text.matches(".*[0-9]{3,}[-–][0-9]{3,}[а-яa-z].*"))return true;
            return a.score<70&&a.text.matches("(?iu)стр[.] *[0-9]+[.]?")
                    &&!digits(a.text).equals(digits(a.reference))
                    &&!digits(a.text).equals(digits(a.symbols));
        });
        java.time.LocalDate today=java.time.LocalDate.now();
        for(Board.Line l:rows){
            boolean detail=Parser.explicit(l.text)!=null||
                    l.score>=73&&DATE.matcher(l.text).matches()&&Parser.due(l.text,today)!=null;
            boolean choose=anchors.contains(l)||detail;
            if(!choose&&anchors.isEmpty())choose=l.score>=(rows.size()<=4?55:82);
            if(!choose)for(Board.Line a:anchors)if(adjacent(l,a)){choose=true;break;}
            l.selected=choose&&!l.text.isEmpty();
        }
    }
}

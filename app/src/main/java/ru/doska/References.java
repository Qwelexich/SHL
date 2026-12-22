package ru.doska;
import java.util.*;
import java.util.regex.Pattern;

/** The number reader writes one token per marker or visible digit. It never completes a sequence. */
final class References {
    private static final Pattern VALID=Pattern.compile(
            "d?[wbri]?(?:[upng]?[0-9]{1,4}(?:[,-][0-9]{1,4})*)"
            +"(?:[upng][0-9]{1,4}(?:[,-][0-9]{1,4})*){0,2}[t?]?");
    static String format(String code) {
        if(code.length()>48||!VALID.matcher(code).matches())return "";
        StringBuilder text=new StringBuilder();
        for(int i=0;i<code.length();i++){
            char c=code.charAt(i);
            if(c>='0'&&c<='9'){text.append(c);continue;}
            if(c==','){text.append(", ");continue;}
            if(c=='-'){text.append("–");continue;}
            if(i>0&&Character.isDigit(code.charAt(i-1))&&c!='?'&&c!='t')text.append(", ");
            switch(c){
                case 'w':text.append("Р. т. ");break;
                case 'u':text.append("упр. ");break;
                case 'p':text.append("стр. ");break;
                case 'n':text.append("№ ");break;
                case 'b':text.append("Учебник, ");break;
                case 'd':text.append("Д/з. ");break;
                case 'r':text.append("Рис. ");break;
                case 'i':text.append("Тетрадь, ");break;
                case 't':text.append(" (чтение)");break;
                case 'g':text.append("§ ");break;
                case '?':text.append(" (…)");break;
                default:return "";
            }
        }
        return text.toString().trim();
    }
    static void combine(Board.Line main,List<Board.Line> votes){
        Board.Line best=null;int rank=-1,agree=0;
        String oldDigits=Homework.digits(main.text);
        for(Board.Line v:votes){
            String prediction=format(v.raw);
            if(prediction.isEmpty())continue;
            String digits=Homework.digits(v.raw);
            int equal=0,exact=0;
            for(Board.Line w:votes){
                if(digits.equals(Homework.digits(w.raw)))equal++;
                if(v.raw.equals(w.raw))exact++;
            }
            int score=v.score+equal*7+exact*5+(oldDigits.equals(digits)?9:0);
            if(score>rank){rank=score;best=v;agree=equal;}
        }
        if(best==null||best.score<52)return;
        String formatted=format(best.raw),digits=Homework.digits(best.raw);
        boolean marker=best.raw.matches(".*[wupnbdrig].*");
        boolean agrees=!digits.isEmpty()&&oldDigits.equals(digits);
        boolean stable=agree>=2&&best.score>=72;
        if(!stable&&!agrees&&best.score<70)return;
        boolean use=marker&&(agrees&&best.score>=64||stable);
        // A single short accidental shape must not turn a word or a drawing into homework.
        if(oldDigits.isEmpty()&&digits.length()==1&&!Homework.anchor(main.text))use=false;
        if(main.text.matches(".*[=+×].*")||Homework.instruction(main.text)||Parser.explicit(main.text)!=null)use=false;
        // A second reading can merge two numbers. Keep the existing separator.
        if(agrees&&main.text.matches(".*[0-9][,–. -] *[0-9].*")&&
            !formatted.matches(".*[0-9][,–. -] *[0-9].*"))use=false;
        if(formatted.endsWith("(чтение)")&&!main.text.toLowerCase(Locale.ROOT).contains("чтение"))
            formatted=formatted.substring(0,formatted.lastIndexOf('('))+"(…)";
        main.reference=formatted;
        if(use){
            if(!main.text.equals(formatted)&&!main.text.isEmpty())main.alternative=main.text;
            if(formatted.endsWith("(…)")){
                int start=main.text.indexOf('(');
                if(start>=0&&main.text.endsWith(")")&&main.score>80&&agrees)
                    formatted=formatted.substring(0,formatted.length()-3)+main.text.substring(start);
            }
            main.text=formatted;main.score=best.score;
        }
        main.check=true;
    }
    private References(){}
}

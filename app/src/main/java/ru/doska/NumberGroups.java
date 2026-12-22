package ru.doska;
import java.util.*;
import java.util.regex.*;
import ru.doska.GlyphReader.Sign;

/** Reconcile visible digits with the line readings. No arithmetic completion of missing digits. */
final class NumberGroups {
    private static final Pattern PAGE=Pattern.compile("p([0-9]{1,4}(?:-[0-9]{1,4})?)");
    private static final Pattern EX=Pattern.compile("u([0-9]{1,4}(?:,[0-9]{1,4})*)");
    static final class Run {
        final StringBuilder code=new StringBuilder();
        int n,score,min=100;
        boolean uncertain,bracket;
        int mean(){return n==0?0:score/n;}
        void digit(Sign a){
            code.append(a.best);score+=a.score;min=Math.min(min,a.score);n++;
        }
        String value(){return code.toString();}
        boolean ready(){return n>0&&!uncertain&&min>=47&&mean()>=66;}
    }
    private final List<Sign> signs;
    private final List<Board.Line> votes;
    private final int h;
    private final Board.Line line;
    private final String prior;
    private NumberGroups(Board.Line line,List<Board.Line> votes,List<Sign> signs){
        this.line=line;this.votes=votes;this.signs=signs;
        int max=1;
        for(Sign a:signs)max=Math.max(max,a.box.height());
        h=max;
        prior=line.text+" "+line.raw+" "+line.alternative;
    }
    private int count(String key){
        int n=0;
        for(Board.Line v:votes)if(v.raw.contains(key))n++;
        return n;
    }
    private String consensus(Pattern pattern){
        Map<String,Integer> counts=new LinkedHashMap<>();
        for(Board.Line v:votes){
            Matcher m=pattern.matcher(v.raw);
            if(m.find())counts.merge(m.group(1),1,Integer::sum);
        }
        for(Map.Entry<String,Integer> item:counts.entrySet())if(item.getValue()>=2)return item.getKey();
        return "";
    }
    private boolean tiny(Sign a){
        return a.box.height()<h*.32||a.box.width()>a.box.height()*3.5;
    }
    private boolean dot(Sign a,Sign prev){
        if(tiny(a)||a.best==','||a.best=='.')return true;
        if(prev==null)return false;
        int hp=prev.box.height();
        return a.box.height()<hp*.57&&a.box.width()<hp*.25&&a.box.y>=prev.box.y+hp*.40;
    }
    private Run after(int marker,int end){
        Run r=new Run();
        Sign first=signs.get(marker),last=null;
        char pending=0;
        for(int i=marker+1;i<end;i++){
            Sign a=signs.get(i);
            if(a.box.r<=first.box.r||a.box.x<first.box.x+.47*first.box.width())continue;
            if(a.box.width()>a.box.height()*5)continue;
            if(a.best=='-'&&a.score>75&&a.box.width()>=a.box.height()*1.7){
                if(last!=null)pending='-';
                continue;
            }
            if(dot(a,last)){
                if(last!=null&&a.box.x>=last.box.r-1)pending=',';
                continue;
            }
            if(last!=null&&a.box.x-last.box.r>h*.87)break;
            if(last==null&&a.box.x-first.box.r>h*1.05){r.uncertain=true;break;}
            if((a.best=='('||a.best==')')&&a.score>=60&&last!=null){
                r.bracket=a.best=='(';break;
            }
            if(a.best=='/'||a.best=='!'){
                if(last==null)r.uncertain=true;
                break;
            }
            if(!Character.isDigit(a.best)||a.score<35){
                r.uncertain=true;
                break;
            }
            if(pending!=0&&last!=null)r.code.append(pending);
            pending=0;
            r.digit(a);last=a;
        }
        return r;
    }
    private int exercise(){
        for(int i=0;i<signs.size()-1;i++){
            Sign a=signs.get(i);
            if(a.best=='у'&&a.score>=72&&a.box.height()>=.46*h)return i;
        }
        return -1;
    }
    private int page(int ex){
        int c=-1;
        boolean supported=count("p")>=2||prior.contains("стр.");
        for(int i=ex+1;i<signs.size()-1;i++){
            Sign a=signs.get(i);
            if(tiny(a))continue;
            if(a.best=='('&&a.score>=72&&c>=0)break;
            if(a.best=='с'&&a.score>=64&&c<0)c=i;
            if(a.best=='р'&&a.score>=60&&supported){
                if(c>=0&&i-c<=4&&a.box.x-signs.get(c).box.x<h*1.4)return i;
                if(c<0&&i>ex+1&&(i<=4||ex>=0))return i;
            }
            if(c>=0&&a.box.x>signs.get(c).box.r+h*1.1)break;
        }
        return c;
    }
    private boolean workbook(){
        if(prior.toLowerCase(Locale.ROOT).contains("р. т.")||count("w")>=2)return true;
        if(signs.size()<3)return false;
        Sign a=signs.get(0),b=signs.get(1);
        return a.best=='р'&&b.best=='т'&&a.score>=75&&b.score>=75;
    }

    /**
     * Cursive 'стр.' can form a single connected stroke. Read the number
     * groups on both sides only if the page reader also sees a marker.
     * Require two confident glyphs on the left when the exercise mark is lost.
     */
    private boolean joinedMarker(){
        if(count("p")<2)return false;
        for(int i=2;i<signs.size()-1;i++){
            Sign marker=signs.get(i);
            if(marker.best!='т'||marker.score<64||marker.box.width()<marker.box.height()*1.14)continue;
            Run page=after(i,signs.size());
            if(!page.ready()||page.n<2||page.value().length()!=page.n)continue;
            int j=i-1;
            while(j>0){
                Sign s=signs.get(j),prev=signs.get(j-1);
                boolean low=s.box.y>=prev.box.y+.39*prev.box.height()&&s.box.width()<=.28*prev.box.height();
                if(dot(s,prev)||low)j--;else break;
            }
            if(j<1)continue;
            Sign last=signs.get(j);
            StringBuilder left=new StringBuilder();
            int sum=0;
            while(j>=0){
                Sign s=signs.get(j--);
                if(tiny(s)||!Character.isDigit(s.best)||s.score<55||
                        last.box.x-s.box.r>h*.35||Math.abs(last.box.middle()-s.box.middle())>h*.34)break;
                left.insert(0,s.best);sum+=s.score;last=s;
            }
            if(left.length()<2||left.length()>4||sum/left.length()<78)continue;
            String pair=left+"p"+page.value();
            boolean confirms=false;
            for(Board.Line v:votes)if(v.raw.contains(pair)&&v.score>=72)confirms=true;
            boolean strong=sum/left.length()>=88&&page.mean()>=75&&marker.score>=70;
            if(!confirms&&!strong)continue;
            // Do not infer the meaning of the first number if no abbreviation was seen.
            if(count("u")>=2||prior.contains("упр."))pair="u"+pair;
            String formatted=References.format(pair);
            if(formatted.isEmpty())continue;
            line.symbols=formatted;
            if(!line.text.equals(formatted)){
                line.alternative=line.text;line.text=formatted;
                line.score=(page.mean()+sum/left.length())/2;
            }
            line.check=true;
            return true;
        }
        return false;
    }
    // The full page marker can occupy three components. Its first stroke may look
    // like a stray digit when separated from the following letters.
    private int pageStart(int pg,int ex){
        if(signs.get(pg).best!='р'||pg<2)return pg;
        Sign p=signs.get(pg);
        for(int i=Math.max(ex+1,pg-3);i<pg;i++){
            Sign a=signs.get(i);
            if(a.best=='с'&&a.score>=53&&p.box.x-a.box.x<h*1.35)return i;
        }
        Sign t=signs.get(pg-1),c=signs.get(pg-2);
        if(pg-2>ex&&(t.best=='т'||t.best=='-'&&t.box.width()>t.box.height())&&
           (c.best=='?'||c.best=='(')&&p.box.x-c.box.x<h&&c.box.height()>=.22*h)return pg-2;
        return pg;
    }
    private String resolve(Run run,Pattern pattern){
        String stable=consensus(pattern);
        if(run.ready()){
            // A well-supported longer reading may contain a joined glyph in the isolated pass.
            if(!stable.isEmpty()&&Homework.digits(stable).length()>run.n&&run.mean()<82&&
                    !run.bracket&&run.value().indexOf('-')<0)return stable;
            return run.value();
        }
        if(!stable.isEmpty())return stable;
        return "";
    }
    private void apply(){
        if(prior.matches(".*[=+×].*")||Homework.instruction(line.text)||Parser.explicit(line.text)!=null)return;
        int ex=exercise(),pg=page(ex);
        if(pg<0){joinedMarker();return;}
        if(count("p")<2&&!prior.contains("стр.")&&!prior.matches("(?iu).*[сc][.,].*"))return;
        Run page=after(pg,signs.size());
        String pageCode=resolve(page,PAGE);
        if(pageCode.isEmpty()||!pageCode.matches("[0-9]{1,4}(-[0-9]{1,4})?"))return;
        Run task=ex>=0?after(ex,pageStart(pg,ex)):null;
        String taskCode=task==null?"":resolve(task,EX);
        if(ex>=0&&taskCode.isEmpty())return;
        if(ex<0&&(count("u")>=2||line.text.contains("упр.")))return;
        if(ex<0&&signs.get(pg).best=='р'&&pg>4)return;
        if(ex<0&&pg>3&&count("d")==0&&!prior.contains("Д/з"))return;
        if(!page.ready()&&(task==null||!task.ready()))return;
        StringBuilder code=new StringBuilder();
        if(count("d")>=2||prior.contains("Д/з"))code.append('d');
        if(workbook())code.append('w');
        else if(count("i")>=2||prior.toLowerCase(Locale.ROOT).contains("тетрадь"))code.append('i');
        else if(count("b")>=2)code.append('b');
        if(task!=null)code.append('u').append(taskCode);
        code.append('p').append(pageCode);
        if(prior.toLowerCase(Locale.ROOT).contains("чтение")&&count("t")>=1)code.append('t');
        else if(page.bracket||count("?")>=2&&prior.indexOf('(')>=0)code.append('?');
        String candidate=References.format(code.toString());
        if(candidate.isEmpty()||candidate.equals(line.text))return;
        line.symbols=candidate;
        String before=Homework.digits(line.text),after=Homework.digits(candidate);
        boolean strong=page.ready();
        boolean confirmed=after.equals(before)||after.equals(Homework.digits(line.alternative))||
                after.equals(Homework.digits(line.raw));
        boolean agree=false;
        for(Board.Line v:votes)if(Homework.digits(v.raw).contains(after)&&v.score>=66)agree=true;
        boolean aligned=task!=null?task.ready()||taskCode.equals(consensus(EX)):signs.get(pg).score>=69;
        if(!confirmed&&!(aligned&&strong&&(agree||page.mean()>=73||consensus(PAGE).isEmpty())))return;
        // A two-network match on the full number takes precedence over a cropped fragment.
        if(!confirmed&&line.score>=90&&before.length()>after.length()&&line.text.equals(line.reference)
                &&before.equals(Homework.digits(line.raw))&&!page.bracket)return;
        if(!line.text.isEmpty()&&!line.text.equals(line.reference))line.alternative=line.text;
        line.text=candidate;line.check=true;
        line.score=task==null||!task.ready()?Math.min(96,page.mean()):Math.min(96,(task.mean()+Math.max(60,page.mean()))/2);
    }
    static void combine(Board.Line line,List<Board.Line> votes,List<Sign> signs){
        if(signs.size()<2)return;
        new NumberGroups(line,votes,signs).apply();
    }
}

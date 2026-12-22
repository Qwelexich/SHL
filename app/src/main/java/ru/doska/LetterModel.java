package ru.doska;

import java.io.*;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Shallow fusion of visual CTC paths and a character trigram model. */
final class LetterModel {
    private final Map<String,Integer> triples=new HashMap<>(), contexts=new HashMap<>(), words=new HashMap<>();
    LetterModel(InputStream stream) throws IOException {
        try(BufferedReader br=new BufferedReader(new InputStreamReader(stream,StandardCharsets.UTF_8))){
            String row;
            while((row=br.readLine())!=null){
                String[] parts=row.split(" ");
                int count=Integer.parseInt(parts[2]);
                if(parts[0].equals("w"))words.put(parts[1],count);
                else{
                    triples.put(parts[1],count);
                    contexts.merge(parts[1].substring(0,2),count,Integer::sum);
                }
            }
        }
    }
    private double transition(String context,char c){
        double count=triples.getOrDefault(context+c,0);
        double total=contexts.getOrDefault(context,0);
        return Math.log(32*(count+.25)/(total+8));
    }
    private double end(String word,String context){
        if(word.length()<3)return 0;
        return transition(context,'$')+Math.min(8,2*Math.log1p(words.getOrDefault(word,0)));
    }
    private static final class Path {
        String text="",word="",context="^^";
        int last;
        double score;
        double rank;
    }
    String read(FloatBuffer data,String alphabet,double weight){
        int n=alphabet.length();
        float[] row=new float[n];
        List<Path> paths=new ArrayList<>();
        paths.add(new Path());
        while(data.hasRemaining()){
            data.get(row);
            int best=0;
            for(int i=1;i<n;i++)if(row[i]>row[best])best=i;
            char token=alphabet.charAt(best);
            // Never replace a digit, separator or symbol by a language-model guess.
            boolean ambiguous=best==0||Character.isLetter(token);
            int[] ids={best, -1, -1, -1};
            if(ambiguous)for(int i=0;i<n;i++){
                if(i==best||row[i]<row[best]-6||i!=0&&!Character.isLetter(alphabet.charAt(i)))continue;
                for(int j=1;j<ids.length;j++)if(ids[j]<0||row[i]>row[ids[j]]){
                    for(int k=ids.length-1;k>j;k--)ids[k]=ids[k-1];
                    ids[j]=i;break;
                }
            }
            if(best==0&&ids[1]<0){for(Path p:paths)p.last=0;continue;}
            List<Path> candidates=new ArrayList<>(paths.size()*4);
            for(Path p:paths)for(int id:ids){
                if(id<0)break;
                Path q=new Path();
                q.text=p.text;q.word=p.word;q.context=p.context;q.last=id;
                q.score=p.score+row[id]-row[best];
                if(id!=0&&p.last!=id){
                    char c=alphabet.charAt(id);
                    q.text+=c;
                    if(Character.isLetter(c)){
                        q.score+=weight*(transition(q.context,c)-1.0);
                        q.word+=c;q.context=q.context.substring(1)+c;
                    }else{
                        q.score+=weight*end(q.word,q.context);
                        q.word="";q.context="^^";
                    }
                }
                q.rank=q.score+(data.hasRemaining()?0:weight*end(q.word,q.context));
                candidates.add(q);
            }
            candidates.sort((a,b)->Double.compare(b.rank,a.rank));
            paths.clear();
            outer:for(Path q:candidates){
                for(Path p:paths)if(p.last==q.last&&p.text.equals(q.text))continue outer;
                paths.add(q);
                if(paths.size()==6)break;
            }
        }
        Path winner=paths.get(0);
        for(Path p:paths)if(p.score+weight*end(p.word,p.context)>winner.score+weight*end(winner.word,winner.context))winner=p;
        return winner.text.trim();
    }
}

package ru.doska;
import java.io.*;
import java.util.*;
import java.nio.*;
import java.nio.channels.FileChannel;

public final class Eval {
    public static void main(String[] args) throws Exception {
        SubjectNet m;
        try (FileInputStream in = new FileInputStream(args[0])) {
            FileChannel f = in.getChannel();
            m = new SubjectNet(f.map(FileChannel.MapMode.READ_ONLY, 0, f.size()));
        }
        System.err.println("parameters=" + m.parameters() + " bits=" + m.bits);
        if (args.length == 1) {
            BufferedReader b = new BufferedReader(new InputStreamReader(System.in, "UTF-8"));
            String s;
            while ((s = b.readLine()) != null) {
                SubjectNet.Result r = m.predict(s);
                int chosen=Suggestion.accept(s,r);
                String decision=chosen==SubjectNet.OTHER?"Уточните предмет":Parser.SUBJECTS[chosen];
                System.out.printf(Locale.ROOT, "%s\t%d\t%.3f\t%.3f\t%d\t%s%n", decision,r.best,r.score,r.margin,r.matched,s);
            }
            return;
        }
        long begin = System.nanoTime();
        List<String> kinds = Arrays.asList("title","topic","question","excerpt","seed","short","noise","independent","control");
        List<String> parts = Arrays.asList("train","val","test","board","eval");
        int total = 0, ok = 0;
        try (BufferedReader in = new BufferedReader(new InputStreamReader(new FileInputStream(args[1]), "UTF-8"));
             PrintWriter out = new PrintWriter(new BufferedWriter(new FileWriter(args[3])))) {
            int k = -1;
            String line;
            while ((line = in.readLine()) != null) {
                k++;
                if (!line.startsWith(args[2]+"\t")) continue;
                String[] t = line.split("\t", 5);
                SubjectNet.Result r = m.predict(t[4]);
                total++;
                if (r.best == Integer.parseInt(t[3])) ok++;
                out.print(k+"\t"+parts.indexOf(t[0])+"\t"+kinds.indexOf(t[2])+"\t"+t[3]+"\t"+r.matched);
                for (float v : r.logits) out.print("\t"+v);
                out.println();
            }
            if (total == 0 || out.checkError()) throw new IOException("empty split or write error");
        }
        System.err.printf(Locale.ROOT,"%s n=%d acc=%.5f total=%.2fs%n",args[2],total,ok/(double)total,(System.nanoTime()-begin)/1e9);
    }
}

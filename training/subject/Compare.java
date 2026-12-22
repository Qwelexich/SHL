package ru.doska;
import java.io.*;
import java.util.*;
import java.nio.channels.FileChannel;

public final class Compare {
    private static final class Totals {
        int n, right, given, correct, guess, parserGiven, parserRight;
        void add(int expected, int top, int proposed, int simple) {
            n++;
            if (top == expected) right++;
            if (expected == proposed) correct++;
            if (proposed != SubjectNet.OTHER) given++;
            if (expected == simple) guess++;
            if (simple != SubjectNet.OTHER) {
                parserGiven++;
                if (expected == simple) parserRight++;
            }
        }
        void show(String name) {
            System.out.printf(Locale.ROOT,
                    "%s n=%d top1=%d/%d %.4f chosen=%d/%d accepted_or_control=%d rule_top1=%d rule_proposed=%d rule_right=%d%n",
                    name, n,right,n,(double) right/n,given,n,correct,guess,parserGiven,parserRight);
        }
    }
    public static void main(String[] args) throws Exception {
        SubjectNet m;
        try (FileInputStream in = new FileInputStream(args[0])) {
            FileChannel f = in.getChannel();
            m = new SubjectNet(f.map(FileChannel.MapMode.READ_ONLY, 0, f.size()));
        }
        int expectedCount = Integer.parseInt(args[4]);
        Map<String,Totals> parts = new TreeMap<>();
        Totals all = new Totals();
        List<String> subjects = Arrays.asList(Parser.SUBJECTS);
        List<String> kinds = Arrays.asList("title","topic","question","excerpt","seed","short","noise","independent","control");
        try (BufferedReader in = new BufferedReader(new InputStreamReader(new FileInputStream(args[1]), "UTF-8"));
             PrintWriter out = new PrintWriter(new BufferedWriter(new FileWriter(args[3])))) {
            int k = -1;
            String line;
            while ((line = in.readLine()) != null) {
                k++;
                if (!line.startsWith(args[2]+"\t")) continue;
                String[] t = line.split("\t", 5);
                SubjectNet.Result r = m.predict(t[4]);
                int label = Integer.parseInt(t[3]);
                int id = Suggestion.accept(t[4], r);
                int rule = subjects.indexOf(Parser.guess(t[4]));
                parts.computeIfAbsent(t[2], x -> new Totals()).add(label,r.best,id,rule);
                all.add(label,r.best,id,rule);
                out.print(k+"\t"+("test".equals(args[2])?2:4)+"\t"+kinds.indexOf(t[2])+"\t"+t[3]+"\t"+r.matched);
                for (float v : r.logits) out.print("\t"+v);
                out.println();
            }
            if (all.n != expectedCount || out.checkError()) throw new IOException("unexpected sample count or write error");
        }
        all.show(args[2]);
        for (String p : parts.keySet()) parts.get(p).show(p);
    }
}

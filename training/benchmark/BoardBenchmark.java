package ru.doska;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.*;
import java.util.List;
import java.util.*;

/** Desktop evaluation of the same Java code, line detector and weights used by Android. */
public final class BoardBenchmark {
    private final Path models;
    private int total, correct, groups, hits, chars, edits, nonEmpty, words, falseNumbers;
    private final List<Long> elapsed = new ArrayList<>();
    private BoardBenchmark(Path models) { this.models = models; }

    private static String groups(String text) {
        return text.replaceAll("[^0-9]+"," ").trim();
    }

    private static int distance(String a, String b) {
        int[] row = new int[b.length()+1];
        for (int j=0; j<row.length; j++) row[j]=j;
        for (int i=1; i<=a.length(); i++) {
            int old = row[0];
            row[0] = i;
            for (int j=1; j<=b.length(); j++) {
                int next = row[j];
                row[j] = Math.min(Math.min(row[j-1],row[j])+1,old+(a.charAt(i-1)==b.charAt(j-1)?0:1));
                old = next;
            }
        }
        return row[b.length()];
    }

    private static String normalize(String s) {
        return s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", "");
    }

    private boolean textMode;
    private void run(BufferedImage image, String expected) throws Exception {
        int w=image.getWidth(), h=image.getHeight();
        long t = System.nanoTime();
        Board engine = new Board(image.getRGB(0,0,w,h,null,0,w),w,h,
                name->new FileInputStream(models.resolve(name).toFile()));
        StringBuilder all = new StringBuilder(), chosen = new StringBuilder();
        StringJoiner tokens = new StringJoiner(" ");
        for (Board.Line line : engine.read(i->{})) {
            String s = Homework.digits(Homework.draft(line));
            all.append(s);
            if (line.selected) {
                chosen.append(s);
                tokens.add(Homework.draft(line));
            }
        }
        elapsed.add(System.nanoTime()-t);
        if (textMode) {
            String ref = normalize(expected), got = normalize(tokens.toString());
            if (ref.isEmpty()) throw new IllegalArgumentException("Expected letters or digits");
            total++;
            chars += ref.length();
            edits += distance(ref, got);
            if (ref.equals(got)) correct++;
            if (!got.isEmpty()) nonEmpty++;
            return;
        }
        String digits = Homework.digits(expected);
        if (digits.isEmpty()) {
            words++;
            if (!chosen.isEmpty()) falseNumbers++;
            return;
        }
        total++;
        if (digits.contentEquals(all)) hits++;
        if (digits.contentEquals(chosen)) correct++;
        if (groups(expected).equals(groups(tokens.toString()))) groups++;
        if (!chosen.isEmpty()) nonEmpty++;
        chars+=digits.length();
        edits+=distance(digits,chosen.toString());
    }

    private void report() {
        if (textMode) {
            if (total == 0) throw new IllegalArgumentException("Empty text benchmark");
            System.out.printf(Locale.ROOT,
                    "text lines=%d selected exact=%d nonempty=%d edits=%d chars=%d CER=%.4f%n",
                    total, correct, nonEmpty, edits, chars, (double) edits / chars);
            return;
        }
        Collections.sort(elapsed);
        System.out.printf(Locale.ROOT,
            "numeric lines=%d selected exact=%d groups exact=%d all exact=%d nonempty=%d edits=%d digits=%d CER=%.4f controls=%d false digits=%d median=%.1fms%n",
            total,correct,groups,hits,nonEmpty,edits,chars,edits/(double)Math.max(1,chars),words,falseNumbers,
            elapsed.isEmpty()?0:elapsed.get(elapsed.size()/2)/1e6);
    }

    private static String label(Random r,int i) {
        int a=1+r.nextInt(39), b=1+r.nextInt(160), c=1+r.nextInt(44);
        return switch(i%12) {
            case 0 -> "Р.т. у"+a+", "+c+", стр. "+b;
            case 1 -> "с. "+b+"-"+(b+1+r.nextInt(5));
            case 2 -> "Тетрадь, у"+a+" с. "+b;
            case 3 -> "стр. "+b;
            case 4 -> "№ "+b+", "+(b+1);
            case 5 -> "упр. "+a+" стр."+b;
            case 6 -> "У "+a+", "+(a+1)+", "+(a+2);
            case 7 -> "§ "+a+"-"+(a+1);
            case 8 -> String.valueOf(b);
            case 9 -> "Рис. № "+b;
            case 10 -> "выучить правило";
            default -> "ответить на вопросы";
        };
    }

    // Test-only rendering. JDK fonts and a new draw call for each whole line.
    private void generated(long seed, int n) throws Exception {
        Random r=new Random(seed);
        String[] fonts={Font.SERIF,Font.SANS_SERIF,Font.MONOSPACED};
        for(int i=0;i<n;i++) {
            String text=label(r,i);
            Font face=new Font(fonts[(i/12+i)%3], r.nextBoolean()?Font.ITALIC:Font.PLAIN, 21+r.nextInt(29));
            FontMetrics metrics;
            BufferedImage tmp=new BufferedImage(1,1,BufferedImage.TYPE_INT_RGB);
            Graphics2D g=tmp.createGraphics();
            metrics=g.getFontMetrics(face);g.dispose();
            int w=metrics.stringWidth(text)+30,h=metrics.getHeight()+12;
            BufferedImage im=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);
            g=im.createGraphics();
            boolean dark=r.nextBoolean();
            g.setColor(dark?new Color(15,57,51):new Color(246,245,241));
            g.fillRect(0,0,w,h);
            g.rotate((r.nextDouble()-.5)*.045,w*.5,h*.5);
            g.setFont(face);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            int k=r.nextInt(115), v=dark?241-k:18+k;
            g.setColor(new Color(v,v,v));
            g.drawString(text,14,metrics.getAscent()+6);
            g.dispose();
            run(im,text);
        }
    }

    private void manifest(Path file) throws Exception {
        Path root=file.toAbsolutePath().getParent();
        for (String line:Files.readAllLines(file)) {
            if(line.isBlank()||line.startsWith("#"))continue;
            String[] f=line.split("\\t",-1);
            if(f.length!=6)throw new IllegalArgumentException("Expected 6 columns");
            BufferedImage im=ImageIO.read(root.resolve(f[0]).toFile());
            int x=Integer.parseInt(f[1]), y=Integer.parseInt(f[2]);
            run(im.getSubimage(x,y,Integer.parseInt(f[3])-x,Integer.parseInt(f[4])-y),f[5]);
        }
    }

    public static void main(String[] args) throws Exception {
        BoardBenchmark b=new BoardBenchmark(Path.of(args[0]));
        if(args.length>1 && args[1].equals("--text")) {
            if(args.length!=3) throw new IllegalArgumentException("--text labels.tsv");
            b.textMode=true;
            b.manifest(Path.of(args[2]));
        } else if(args.length>1&&!args[1].equals("--generated")) b.manifest(Path.of(args[1]));
        else b.generated(args.length>2?Long.parseLong(args[2]):513L,args.length>3?Integer.parseInt(args[3]):240);
        b.report(); // Do not emit file names or text fragments in the report.
    }
}

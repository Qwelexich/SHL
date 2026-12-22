package ru.doska;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** Read-only evaluator. Input rows stay in a memory-mapped asset; no copy of the matrix. */
public final class SubjectNet {
    public static final int CLASSES = 20, OTHER = CLASSES - 1;
    private static final int MAGIC = 0x314b5344, HEADER = 64, PREFIX = 65537;
    final ByteBuffer file;
    public final int rows, width, bits;
    private final int keyBase, gainBase, headBase, vectorBase, stride;
    private final int[] prefix = new int[PREFIX];
    private final float[] head;

    public SubjectNet(ByteBuffer input) throws IOException {
        file = input.slice().asReadOnlyBuffer().order(ByteOrder.LITTLE_ENDIAN);
        if (file.limit() < HEADER || file.getInt(0) != MAGIC || file.getInt(4) != 1
                || file.getInt(20) != CLASSES || file.getInt(24) != 1 || file.getInt(32) != 16)
            throw new IOException("Unknown DSK header");
        bits = file.getInt(8);
        rows = file.getInt(12);
        width = file.getInt(16);
        stride = file.getInt(28);
        if ((bits != 4 && bits != 8) || rows < 1000 || rows > 5000000 || width < 8
                || width > 2048 || width % 8 != 0 || stride != 4 + width * bits / 8)
            throw new IOException("Invalid DSK shape");
        keyBase = HEADER + PREFIX * 4;
        gainBase = keyBase + 8 * rows;
        headBase = gainBase + 4 * rows;
        vectorBase = headBase + (CLASSES + 1) * width * 4;
        if (vectorBase + (long) stride * rows != file.limit()) throw new IOException("Truncated DSK");
        for (int i = 0; i < PREFIX; i++) {
            prefix[i] = file.getInt(HEADER + 4 * i);
            if (prefix[i] < 0 || prefix[i] > rows || (i > 0 && prefix[i] < prefix[i - 1]))
                throw new IOException("Invalid DSK index");
        }
        if (prefix[0] != 0 || prefix[PREFIX - 1] != rows) throw new IOException("Incomplete index");
        head = new float[(CLASSES + 1) * width];
        for (int i = 0; i < head.length; i++) head[i] = file.getFloat(headBase + 4 * i);
    }

    public long parameters() { return (long) (rows + 1 + CLASSES) * width; }

    private int find(long key) {
        int p = (int) (key >>> 47);
        int a = prefix[p], b = prefix[p + 1] - 1;
        while (a <= b) {
            int m = (a + b) >>> 1;
            long v = file.getLong(keyBase + 8 * m);
            if (v == key) return m;
            if (v < key) a = m + 1;
            else b = m - 1;
        }
        return -1;
    }

    public static final class Result {
        public final int matched, best;
        public final float[] logits;
        public final double score, margin;
        Result(int count, float[] z) {
            matched = count;
            logits = z;
            int k = 0;
            for (int i = 1; i < z.length; i++) if (z[i] > z[k]) k = i;
            best = k;
            double sum = 0, second = 0;
            for (int i = 0; i < z.length; i++) {
                double value = Math.exp(z[i] - z[k]);
                sum += value;
                if (i != k) second = Math.max(second, value);
            }
            score = 1.0 / sum;
            margin = (1.0 - second) / sum;
        }
    }

    public Result predict(String text) {
        return predictKeys(SchoolFeatures.encode(text));
    }

    Result predictKeys(long[] keys) {
        int[] ids = new int[keys.length];
        float[] gains = new float[keys.length];
        int n = 0;
        float sq = 0;
        for (long key : keys) {
            int id = find(key);
            if (id < 0) continue;
            float a = file.getFloat(gainBase + 4 * id);
            ids[n] = id;
            gains[n++] = a;
            sq += a * a;
        }
        float[] h = new float[width];
        System.arraycopy(head, 0, h, 0, width);
        float norm = sq > 0 ? (float) (1.0 / Math.sqrt(sq)) : 0;
        for (int i = 0; i < n; i++) {
            int pos = vectorBase + stride * ids[i];
            float gain = gains[i] * norm * file.getFloat(pos);
            pos += 4;
            if (bits == 4) {
                for (int j = 0; j < width; j += 2) {
                    int pair = file.get(pos++) & 255;
                    h[j] += gain * ((pair & 15) - 8);
                    h[j + 1] += gain * ((pair >>> 4) - 8);
                }
            } else {
                for (int j = 0; j < width; j++) h[j] += gain * ((file.get(pos++) & 255) - 128);
            }
        }
        for (int j = 0; j < width; j++) h[j] /= Math.sqrt(1 + h[j] * h[j]);
        float[] z = new float[CLASSES];
        for (int c = 0; c < CLASSES; c++) {
            int k = (c + 1) * width;
            float v = 0;
            for (int j = 0; j < width; j++) v += h[j] * head[k + j];
            z[c] = v;
        }
        return new Result(n, z);
    }
}

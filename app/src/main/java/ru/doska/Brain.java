package ru.doska;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.channels.FileChannel;

/** Weights are a signed uncompressed APK asset. Loading is deferred to the inference worker. */
final class Brain {
    private static volatile SubjectNet net;
    private static final String ASSET = "subject.dsk";
    static File legacy(Context c) { return new File(c.getFilesDir(), "qwen.gguf"); }

    private static synchronized SubjectNet get(Context c) throws IOException {
        if (net != null) return net;
        try (AssetFileDescriptor asset = c.getAssets().openFd(ASSET);
             FileInputStream stream = asset.createInputStream()) {
            SubjectNet candidate = new SubjectNet(stream.getChannel().map(
                    FileChannel.MapMode.READ_ONLY, asset.getStartOffset(), asset.getLength()));
            if (candidate.parameters() != 1_500_000_000L || candidate.bits != 4)
                throw new IOException("Unexpected model");
            net = candidate;
        }
        return net;
    }

    static SubjectNet.Result run(Context c, String text) {
        try {
            return get(c.getApplicationContext()).predict(text);
        } catch (IOException | RuntimeException | OutOfMemoryError error) {
            android.util.Log.w("Doska", "Subject model unavailable", error);
            return null;
        }
    }
}

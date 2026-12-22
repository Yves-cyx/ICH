package com.yingjian.feiyi.feature.sketch;

import android.util.AtomicFile;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Saves and reads run on the same queue, including during Activity recreation. */
final class InkStore {
    static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private final File folder;
    record Item(String key, String title, long updated) {}

    InkStore(File privateFiles, String book) { folder = new File(new File(privateFiles, "sketches"), book); }
    static String fresh() { return UUID.randomUUID().toString(); }

    private AtomicFile file(String key) throws IOException {
        if (key == null || !key.matches("[a-f0-9-]{36}")) throw new IOException("Invalid sketch id");
        if (!folder.isDirectory() && !folder.mkdirs()) throw new IOException("Sketch storage unavailable");
        return new AtomicFile(new File(folder, key+".ink"));
    }

    InkSheet load(String key) throws IOException {
        try (var input = new BufferedInputStream(file(key).openRead())) {
            return InkSheet.read(input);
        }
    }

    List<Item> list() {
        ArrayList<Item> entries = new ArrayList<>();
        File[] files = folder.listFiles();
        if (files == null) return entries;
        HashSet<String> seen = new HashSet<>();
        for (File path : files) {
            if (!path.getName().matches("[a-f0-9-]{36}\\.ink(\\.bak)?")) continue;
            String id = path.getName().substring(0,36);
            if (!seen.add(id)) continue;
            try {
                AtomicFile record = file(id);
                try (var input = new BufferedInputStream(record.openRead())) {
                    entries.add(new Item(id, InkSheet.readTitle(input), record.getBaseFile().lastModified()));
                }
            } catch (IOException broken) {
                entries.add(new Item(id, "暂时无法读取", path.lastModified()));
            }
        }
        entries.sort(Comparator.comparingLong(Item::updated).reversed());
        return entries;
    }

    void save(String key, InkSheet snapshot) throws IOException {
        AtomicFile record = file(key);
        FileOutputStream output = record.startWrite();
        try {
            BufferedOutputStream buffer = new BufferedOutputStream(output);
            snapshot.write(buffer);
            buffer.flush();
            record.finishWrite(output);
        } catch (IOException | RuntimeException failure) {
            record.failWrite(output);
            throw failure;
        }
    }

    void delete(String key) throws IOException {
        AtomicFile record = file(key);
        record.delete();
        if (record.getBaseFile().exists()) throw new IOException("Sketch retained");
    }
}

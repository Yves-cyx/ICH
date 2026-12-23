package com.yingjian.feiyi.feature.sketch;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Device-independent marks. Snapshots share only completed, immutable strokes. */
final class InkSheet {
    private static final int MAGIC = 0x49434801;
    record Mark(int color, float width, boolean erase, float[] points) {}
    private final ArrayList<Mark> strokes = new ArrayList<>();
    private int cursor;
    String role;
    String title = "";
    int opacity = 36;

    InkSheet(String role) {
        this.role = switch (role) {
            case "lady", "warrior", "scholar" -> role;
            default -> "scholar";
        };
    }

    InkSheet snapshot() {
        var copy = new InkSheet(role);
        copy.title = title;
        copy.opacity = opacity;
        copy.strokes.addAll(strokes);
        copy.cursor = cursor;
        return copy;
    }

    List<Mark> visible() { return Collections.unmodifiableList(strokes.subList(0, cursor)); }
    boolean canUndo() { return cursor > 0; }
    boolean canRedo() { return cursor < strokes.size(); }
    void undo() { if (canUndo()) cursor--; }
    void redo() { if (canRedo()) cursor++; }

    void add(int color, float width, boolean erase, float[] points) {
        if (!(width > 0 && width <= 200) || points.length < 2 || points.length % 2 != 0)
            throw new IllegalArgumentException("Unpaired coordinates or invalid brush");
        for (float point : points)
            if (!(point >= 0 && point <= 1)) throw new IllegalArgumentException("Point outside the sheet");
        if (canRedo()) strokes.subList(cursor, strokes.size()).clear();
        strokes.add(new Mark(color, width, erase, points.clone()));
        cursor++;
    }

    void write(OutputStream stream) throws IOException {
        DataOutputStream out = new DataOutputStream(stream);
        out.writeInt(MAGIC);
        out.writeUTF(title);
        out.writeUTF(role);
        out.writeInt(opacity);
        out.writeInt(cursor);
        out.writeInt(strokes.size());
        for (Mark mark : strokes) {
            out.writeInt(mark.color);
            out.writeFloat(mark.width);
            out.writeBoolean(mark.erase);
            out.writeInt(mark.points.length);
            for (float point : mark.points) out.writeFloat(point);
        }
        out.flush();
    }

    static String readTitle(InputStream stream) throws IOException {
        DataInputStream in = new DataInputStream(stream);
        if (in.readInt() != MAGIC) throw new IOException("Unknown draft");
        return in.readUTF();
    }

    static InkSheet read(InputStream stream) throws IOException {
        DataInputStream in = new DataInputStream(stream);
        String title = readTitle(stream);
        String role = in.readUTF();
        InkSheet sheet = new InkSheet(role);
        sheet.title = title;
        sheet.opacity = in.readInt();
        int active = in.readInt();
        int count = in.readInt();
        if (active < 0 || active > count || count > 200000 || sheet.opacity < 0 || sheet.opacity > 100 || !sheet.role.equals(role))
            throw new IOException("Invalid header");
        for (int i=0; i<count; i++) {
            int color = in.readInt();
            float size = in.readFloat();
            boolean erase = in.readBoolean();
            int n = in.readInt();
            if (n < 2 || n > 2000000 || n%2 != 0) throw new IOException("Invalid stroke");
            float[] points = new float[n];
            for (int p=0; p<n; p++) points[p] = in.readFloat();
            try {
                sheet.add(color, size, erase, points);
            } catch (IllegalArgumentException invalid) {
                throw new IOException("Invalid coordinates", invalid);
            }
        }
        sheet.cursor = active;
        return sheet;
    }
}

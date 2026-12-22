package com.yingjian.feiyi.feature.sketch;

import static org.junit.Assert.*;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import org.junit.Test;

public class InkSheetTest {
    private final InkSheet sheet = new InkSheet("warrior");
    private final float[] line = {.1f,.65f,.72f,.98f};

    @Test public void erasingIsAnEditableStrokeAndNewMarksTruncateRedo() {
        sheet.add(0xff372011, 12, false, line);
        sheet.add(0, 18, true, new float[]{.25f,.75f});
        assertTrue(sheet.visible().get(1).erase());
        sheet.undo();
        assertEquals(1, sheet.visible().size());
        assertTrue(sheet.canRedo());
        sheet.add(0xff115566, 7, false, new float[]{.3f,.45f});
        sheet.redo();
        assertFalse(sheet.canRedo());
        assertEquals(2, sheet.visible().size());
        assertEquals(0xff115566, sheet.visible().get(1).color());
    }

    @Test public void savedDrawingCanResumeAndRedoAfterRestart() throws Exception {
        sheet.title = "立冬 · 戏";
        sheet.opacity = 29;
        sheet.add(0xff372011, 14, false, line);
        sheet.add(0xffaa2211, 7, true, new float[]{.33f,.45f});
        sheet.undo();
        ByteArrayOutputStream file = new ByteArrayOutputStream();
        sheet.write(file);
        InkSheet read = InkSheet.read(new ByteArrayInputStream(file.toByteArray()));
        assertEquals("立冬 · 戏", read.title);
        assertEquals("warrior", read.role);
        assertEquals(29, read.opacity);
        assertEquals(1, read.visible().size());
        assertArrayEquals(line, read.visible().get(0).points(), .0001f);
        assertEquals(14, read.visible().get(0).width(), .001f);
        assertTrue(read.canRedo());
        read.redo();
        assertTrue(read.visible().get(1).erase());
        read.undo();
        read.undo();
        read.undo();
        assertTrue(read.visible().isEmpty());
        assertFalse(read.canUndo());
    }

    @Test public void savingAndContinuingInParallelKeepDifferentRevisions() {
        sheet.add(0, 17, false, line);
        InkSheet snapshot = sheet.snapshot();
        line[0] = .66f;
        sheet.undo();
        sheet.role = "lady";
        assertEquals("warrior", snapshot.role);
        assertEquals(.1f, snapshot.visible().get(0).points()[0], .001f);
        assertTrue(sheet.visible().isEmpty());
    }

    @Test public void rejectsInvalidStrokesAndTruncatedDraftsInsteadOfPaintingOverThem() throws Exception {
        assertThrows(IllegalArgumentException.class, () -> sheet.add(1, 2, false, new float[]{.6f}));
        assertThrows(IllegalArgumentException.class, () -> sheet.add(1, 2, false, new float[]{.3f, Float.NaN}));
        assertThrows(IllegalArgumentException.class, () -> sheet.add(1, 2, false, new float[]{-1, .5f}));
        sheet.add(1, 4, false, line);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        sheet.write(bytes);
        byte[] full = bytes.toByteArray();
        assertThrows(IOException.class, () -> InkSheet.read(new ByteArrayInputStream(full, 0, full.length-3)));
        full[0] = 0;
        assertThrows(IOException.class, () -> InkSheet.read(new ByteArrayInputStream(full)));
    }
}

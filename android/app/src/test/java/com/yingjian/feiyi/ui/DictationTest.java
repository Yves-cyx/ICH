package com.yingjian.feiyi.ui;

import java.util.Arrays;
import org.junit.Test;
import static com.yingjian.feiyi.ui.Dictation.Route.*;
import static org.junit.Assert.*;

public class DictationTest {
    @Test public void systemWindowDoesNotRequireOurMicrophonePermission() {
        assertEquals(SYSTEM_WINDOW, Dictation.route(true, true, false));
        assertEquals(SYSTEM_WINDOW, Dictation.route(true, false, false));
    }

    @Test public void onlyRequestPermissionIfAnEmbeddedRecognizerCanUseIt() {
        assertEquals(REQUEST_PERMISSION, Dictation.route(false, true, false));
        assertEquals(RECOGNIZER, Dictation.route(false, true, true));
        assertEquals(KEYBOARD, Dictation.route(false, false, true));
        assertEquals(KEYBOARD, Dictation.route(false, false, false));
    }

    @Test public void missingSpeechLeavesExistingSelectionUntouched() {
        assertNull(Dictation.edit(2, 0, 2, null));
        assertNull(Dictation.edit(2, 0, 2, Arrays.asList(null, "", "  ")));
    }

    @Test public void replacesOnlySelectedTextWithFirstUsefulResult() {
        String draft = "请问古琴是什么";
        var edit = Dictation.edit(draft.length(), 4, 2, Arrays.asList(null, " ", " 皮影戏 ", "皮影"));
        assertEquals("请问皮影戏是什么", new StringBuilder(draft)
                .replace(edit.start(), edit.end(), edit.text()).toString());
        assertFalse(edit.truncated());
    }

    @Test public void missingCursorAppendsAndLimitRespectsReplacedCharacters() {
        assertEquals(new Dictation.Edit(3, 3, "扎染", false),
                Dictation.edit(3, -1, -1, Arrays.asList("扎染")));
        assertEquals(new Dictation.Edit(4, 6, "扎染", true),
                Dictation.edit(500, 4, 6, Arrays.asList("扎染工坊")));
        assertEquals("", Dictation.edit(499, 1, 1, Arrays.asList("🎭")).text());
    }
}

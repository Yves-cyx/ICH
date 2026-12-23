package com.yingjian.feiyi.ui;

import java.util.List;

/** Speech is only an edit to the draft. The user still sends it explicitly. */
final class Dictation {
    private Dictation() {}

    enum Route { SYSTEM_WINDOW, REQUEST_PERMISSION, RECOGNIZER, KEYBOARD }

    static Route route(boolean window, boolean service, boolean microphoneGranted) {
        if (window) return Route.SYSTEM_WINDOW;
        if (!service) return Route.KEYBOARD;
        return microphoneGranted ? Route.RECOGNIZER : Route.REQUEST_PERMISSION;
    }

    record Edit(int start, int end, String text, boolean truncated) {}

    static Edit edit(int length, int anchor, int caret, List<String> alternatives) {
        if (alternatives == null) return null;
        for (String candidate : alternatives) {
            if (candidate == null || candidate.trim().isEmpty()) continue;
            String text = candidate.trim();
            int start = Math.min(anchor, caret), end = Math.max(anchor, caret);
            if (start < 0 || end > length) start = end = length;
            int space = Math.max(0, 500 - (length - (end - start)));
            if (text.length() <= space) return new Edit(start, end, text, false);
            if (space > 0 && Character.isHighSurrogate(text.charAt(space - 1))) space--;
            return new Edit(start, end, text.substring(0, space), true);
        }
        return null;
    }
}

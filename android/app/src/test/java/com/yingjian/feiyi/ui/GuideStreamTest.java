package com.yingjian.feiyi.ui;

import java.io.IOException;
import java.util.ArrayList;
import okio.Buffer;
import org.junit.Test;
import static org.junit.Assert.*;

public class GuideStreamTest {
    private static final String FIRST =
            "data: {\"choices\":[{\"delta\":{\"content\":\"青花\"}}]}\n\n";

    @Test public void joinsOnlyVisibleText() throws Exception {
        Buffer input = new Buffer().writeUtf8(": keep-alive\n\n")
                .writeUtf8("data: {\"choices\":[{\"delta\":{\"reasoning_content\":\"private\"}}]}\n\n")
                .writeUtf8(FIRST)
                .writeUtf8("data: {\"choices\":[{\"delta\":{\"content\":\"瓷\"},\"finish_reason\":\"length\"}]}\n")
                .writeUtf8("data: {\"choices\":[]}\n\ndata: [DONE]\n");
        var updates = new ArrayList<String>();
        var answer = DirectDeepSeek.readStream(input, updates::add);
        assertEquals("青花",updates.get(0));
        assertEquals("青花瓷",answer.content);
        assertTrue(answer.truncated);
    }

    @Test(expected=IOException.class) public void missingTerminatorCannotBecomeHistory() throws Exception {
        DirectDeepSeek.readStream(new Buffer().writeUtf8(FIRST), value -> {});
    }

    @Test(expected=IOException.class) public void rejectsProviderErrors() throws Exception {
        DirectDeepSeek.readStream(new Buffer().writeUtf8("data: {\"error\":{}}\n\n"), value -> {});
    }
}

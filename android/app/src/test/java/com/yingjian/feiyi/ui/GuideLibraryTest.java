package com.yingjian.feiyi.ui;

import com.google.gson.Gson;
import com.yingjian.feiyi.data.Models.ChatTurn;
import com.yingjian.feiyi.data.Models.Heritage;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class GuideLibraryTest {
    private final Heritage puppet = row("中国皮影戏", "陕西 · 华县", "表演");
    private final Heritage dye = row("白族扎染技艺", "云南 · 大理", "工艺");
    private final List<Heritage> items = List.of(puppet, dye);

    private Heritage row(String title, String place, String kind) {
        var entry = new Heritage();
        entry.title = title;
        entry.region = place;
        entry.category = kind;
        entry.description = title + "的介绍";
        entry.features = title + "的特色";
        entry.background = title + "的历史";
        return entry;
    }

    @Test public void matchesEntryBeforeInheritedTopic() {
        var topic = GuideTopic.describe("水帘洞戏台");
        assertTrue(GuideLibrary.find(items, topic, "影人怎么动？", false).startsWith("中国皮影戏"));
        assertTrue(GuideLibrary.find(items, topic, "了解扎染的历史", false).contains("扎染技艺的历史"));
        assertTrue(GuideLibrary.find(items, topic, "从哪里看？", true).contains("皮影戏的特色"));
        assertTrue(GuideLibrary.find(items, null, "大理", false).contains(dye.title));
        assertTrue(GuideLibrary.find(items, null, "明天天气", false).contains("没有找到"));
    }

    @Test public void exportsOnlyOnlineHistoryAndTransientMarkersNeverReachApi() {
        ChatTurn last = new ChatTurn("user", "新问题");
        var local = new ChatTurn("assistant", "本机摘录", true);
        var rows = List.of(new ChatTurn("user", "此前的问题"), local, last);
        assertEquals(List.of(last), GuideLibrary.onlineContext(rows, 13));
        assertFalse(new Gson().toJson(local).contains("local"));
    }
}

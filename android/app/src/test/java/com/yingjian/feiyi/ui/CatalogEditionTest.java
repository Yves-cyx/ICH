package com.yingjian.feiyi.ui;

import com.yingjian.feiyi.data.Models.Heritage;
import com.yingjian.feiyi.data.Models.HeritageExperience;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.Test;
import static org.junit.Assert.*;

public class CatalogEditionTest {
    private List<Heritage> make(int total) {
        List<Heritage> entries = new ArrayList<>();
        for (int i = 1; i <= total; i++) {
            Heritage e = new Heritage();
            e.id = i;
            e.title = "项目" + i;
            e.category = i % 2 == 0 ? "工艺" : "表演";
            e.region = i == 2 ? "浙江 · 龙泉" : "云南 · 大理";
            if (i % 3 == 0) e.experiences = List.of(new HeritageExperience());
            entries.add(e);
        }
        return entries;
    }

    @Test public void bothApprovedOrdersAndLabels() {
        var all = make(59);
        var a = CatalogEdition.compose(all, "", "", false, false);
        var b = CatalogEdition.compose(all, "", "", false, true);
        assertEquals(List.of(5L,57L,59L,11L,24L,37L), ids(a.get(0)));
        assertEquals(List.of(11L,15L,57L,1L,42L), ids(b.get(0)));
        assertEquals("苏州缂丝", CatalogEdition.title("苏州缂丝织造技艺", true));
        assertEquals("缂丝织造", CatalogEdition.title("苏州缂丝织造技艺", false));
        assertEquals("大理", CatalogEdition.location("云南 · 大理", true));
        assertEquals("江西 · 景德镇", CatalogEdition.location("江西 · 景德镇", false));
        assertEquals(1L, all.get(0).id);
    }

    @Test public void arbitraryServerSizesNeverDropRepeatOrOverlapCards() {
        for (boolean loom : new boolean[]{true, false}) for (int size = 0; size <= 127; size++) {
            var visited = new HashSet<Long>();
            for (var sheet : CatalogEdition.compose(make(size), "", "", false, loom)) {
                for (int i = 0; i < sheet.entries().size(); i++) {
                    assertTrue(visited.add(sheet.entries().get(i).id));
                    var a = sheet.frames()[i];
                    assertTrue(a.x() >= 0 && a.x() + a.width() <= 364 && a.bottom() <= 647);
                    for (int j = 0; j < i; j++) {
                        var b = sheet.frames()[j];
                        assertTrue(a.bottom() <= b.y() || b.bottom() <= a.y()
                                || a.x() + a.width() <= b.x() || b.x() + b.width() <= a.x());
                    }
                }
            }
            assertEquals(size, visited.size());
        }
    }

    @Test public void filtersCombineAndSearchKeepsRelevanceOverEditorialOrder() {
        var all = make(12);
        assertEquals(List.of(2L), ids(CatalogEdition.compose(all, " 龙泉 ", "工艺", false, false).get(0)));
        assertEquals(List.of(6L, 12L), ids(CatalogEdition.compose(all, "", "工艺", true, true).get(0)));
        assertTrue(CatalogEdition.compose(all, "龙泉", "表演", false, true).isEmpty());
        assertEquals(Long.valueOf(1L), ids(CatalogEdition.compose(all, "项目1", "", false, true).get(0)).get(0));
    }

    @Test public void wideImagesKeepFacesAndTheBottomOfTheStageInFrame() {
        assertTrue(CatalogEdition.focus(33) < .3f); // 粤剧
        assertTrue(CatalogEdition.focus(46) < .2f); // 南音
        assertTrue(CatalogEdition.focus(53) < .2f); // 花儿
        assertTrue(CatalogEdition.focus(56) > .7f); // 舟山锣鼓
        assertEquals(.5f, CatalogEdition.focus(Long.MAX_VALUE), 0);
        for (int id = 1; id <= 59; id++)
            assertTrue(CatalogEdition.focus(id) >= 0 && CatalogEdition.focus(id) <= 1);
    }

    private List<Long> ids(CatalogEdition.Sheet sheet) {
        return sheet.entries().stream().map(item -> item.id).collect(Collectors.toList());
    }
}

package com.yingjian.feiyi.data;

import com.yingjian.feiyi.data.Models.Heritage;
import com.yingjian.feiyi.data.Models.HeritagePage;
import org.junit.Test;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

public class CatalogRequestsTest {
    private Heritage item(long id) {
        Heritage h = new Heritage();
        h.id = id;
        return h;
    }

    @Test public void paginatedSearchKeepsFiltersAndReadsTheFinalPartialPage() throws Exception {
        var pages = new CatalogRequests(2);
        var q = pages.select("南京", "工艺");
        List<Integer> calls = new ArrayList<>();
        var found = pages.load(q, (term, category, page, size) -> {
            assertEquals("南京", term);
            assertEquals("工艺", category);
            assertEquals(Integer.valueOf(2), size);
            calls.add(page);
            return new HeritagePage(page == 1 ? List.of(item(2), item(12)) : List.of(item(26)), 3L);
        });
        assertEquals(List.of(1, 2), calls);
        assertTrue(pages.publish(q, found));
        assertEquals(3, pages.itemsOr(List.of()).size());
        assertEquals(26L, pages.itemsOr(List.of()).get(2).id);
    }

    @Test public void overlappingRequestsCannotReplaceNewResultsOrTheFullCatalog() {
        var pages = new CatalogRequests(30);
        List<Heritage> offline = List.of(item(3), item(5));
        var first = pages.select("皮影", "");
        pages.select("皮", "");
        var newest = pages.select("皮影", "");
        assertSame(offline, pages.itemsOr(offline));
        assertTrue(pages.publish(newest, List.of(item(7))));
        assertFalse(pages.publish(first, List.of(item(9))));
        assertEquals(7L, pages.itemsOr(offline).get(0).id);
        assertNull(pages.select("皮影", ""));
        assertNull(pages.select("", ""));
        assertFalse(pages.publish(newest, List.of()));
        assertSame(offline, pages.itemsOr(offline));
    }

    @Test public void neverPublishesAnIncompleteResultAfterDataChanges() {
        var pages = new CatalogRequests(2);
        var q = pages.select("", "工艺");
        assertThrows(IOException.class, () -> pages.load(q, (term, category, page, size) -> {
            assertNull(term);
            return new HeritagePage(page == 1 ? List.of(item(1), item(2)) : List.of(item(2)), 3L);
        }));
        assertEquals(5, pages.itemsOr(List.of(item(5))).get(0).id);
    }

    @Test public void zeroRemoteMatchesDifferFromOfflineAndSupersededQueriesStopLoading() throws Exception {
        var pages = new CatalogRequests(2);
        var first = pages.select("缂丝", "");
        var next = pages.select("测试", "");
        assertNull(pages.load(first, (a,b,c,d) -> { throw new AssertionError("outdated search"); }));
        List<Heritage> none = pages.load(next, (a,b,c,d) -> {
            assertNull(b);
            return new HeritagePage(List.of(), 0L);
        });
        assertTrue(pages.publish(next, none));
        assertTrue(pages.itemsOr(List.of(item(1))).isEmpty());
    }
}

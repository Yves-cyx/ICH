package com.yingjian.feiyi.ui;

import com.yingjian.feiyi.data.Models.Heritage;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.Test;

import static org.junit.Assert.*;

public class LegacyFavoritesTest {
    private static final String ACCOUNT = "https://example.invalid/#42";
    private final Map<String, Boolean> old = new HashMap<>();

    private LegacyFavorites read() {
        return new LegacyFavorites(key -> Boolean.TRUE.equals(old.get(key)), old::remove);
    }

    private static Heritage item(long id) {
        Heritage item = new Heritage();
        item.id = id;
        return item;
    }

    @Test public void guestAndAccountsStayIsolatedAcrossApiHosts() {
        old.put("guest/1", true);
        old.put(ACCOUNT + "/2", true);
        old.put(ACCOUNT + "/3", false);
        old.put("/3", true);
        Heritage first = item(1);
        Heritage second = item(2);
        List<Heritage> catalog = List.of(first, second, item(3));

        assertEquals(List.of(first), read().localItems("guest", catalog));
        assertEquals(List.of(second), read().localItems(ACCOUNT, catalog));
        assertTrue(read().localItems("", catalog).isEmpty());
        assertTrue(read().localItems("https://other.invalid/#42", catalog).isEmpty());
        assertTrue(read().localItems("https://example.invalid/#4", catalog).isEmpty());
    }

    @Test public void missingCatalogAndEmptyCloudDoNotLoseBookmarks() {
        old.put(ACCOUNT + "/1", true);
        assertTrue(read().localItems(ACCOUNT, List.of()).isEmpty());
        read().acknowledge(ACCOUNT, List.of());
        Heritage first = item(1);
        assertEquals(List.of(first), read().localItems(ACCOUNT, List.of(first)));
    }

    @Test public void confirmedCopiesAreNotRestoredAfterRemoteDeletion() {
        old.put(ACCOUNT + "/1", true);
        old.put(ACCOUNT + "/2", true);
        old.put("guest/1", true);
        Heritage first = item(1);
        Heritage second = item(2);
        read().acknowledge(ACCOUNT, List.of(first));
        read().acknowledge(ACCOUNT, List.of());
        assertEquals(List.of(second), read().localItems(ACCOUNT, List.of(first, second)));
        assertTrue(read().contains("guest", 1));
    }

    @Test public void explicitRemovalOnlyClearsTheActiveScope() {
        old.put(ACCOUNT + "/1", true);
        old.put("guest/1", true);
        read().acknowledge("guest", List.of(item(1)));
        assertTrue(read().contains("guest", 1));
        read().discard("guest", 1);
        assertFalse(read().contains("guest", 1));
        assertTrue(read().contains(ACCOUNT, 1));
    }
}

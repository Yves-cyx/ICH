package com.yingjian.feiyi.ui;

import static org.junit.Assert.*;

import com.yingjian.feiyi.data.Models.Heritage;
import com.yingjian.feiyi.navigation.ExperienceLinks;
import com.yingjian.feiyi.navigation.ExperienceLinks.Target;
import java.util.List;
import org.junit.Test;

public final class FeaturedDyeTest {
    @Test public void matchesRealCatalogTitleWithoutAssumingASeedOrProjectNumber() {
        Heritage other = new Heritage();
        other.id = 57;
        other.title = "其他扎染技艺";
        other.artKey = "tie_dye";
        Heritage another = new Heritage();
        another.id = 376;
        another.title = "其他传统技艺";
        Heritage actual = new Heritage();
        actual.id = 901;
        actual.title = "白族扎染技艺";
        assertNull(FeaturedDye.find(List.of(other, another)));
        assertSame(actual, FeaturedDye.find(List.of(other, another, actual)));
        actual.title = "白族扎染";
        assertSame(actual, FeaturedDye.find(List.of(actual)));
    }

    @Test public void offlineEntryIsSearchableButNeverACloudIdentity() {
        Heritage local = FeaturedDye.readingCopy();
        assertTrue(local.id < 0);
        assertNull(FeaturedDye.find(List.of(local)));
        assertNull(FeaturedDye.find(List.of()));
        assertEquals(List.of(local), CatalogSearch.match(List.of(local), "　大理 "));
        assertTrue(CatalogSearch.match(List.of(local), "剪纸").isEmpty());
    }

    @Test public void offlineEntryHasOneDirectTieDyeRoute() {
        var links = ExperienceLinks.forEntry(FeaturedDye.readingCopy());
        assertEquals(List.of(new ExperienceLinks.Link(Target.DYE, null)), links);
    }
}

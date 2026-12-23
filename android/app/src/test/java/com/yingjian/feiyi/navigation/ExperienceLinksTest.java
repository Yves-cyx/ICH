package com.yingjian.feiyi.navigation;

import com.yingjian.feiyi.data.Models.Heritage;
import com.yingjian.feiyi.data.Models.HeritageExperience;
import com.yingjian.feiyi.navigation.ExperienceLinks.Link;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

import static com.yingjian.feiyi.navigation.ExperienceLinks.Target.*;
import static com.yingjian.feiyi.navigation.ExperienceLinks.forEntry;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class ExperienceLinksTest {
    private static Heritage entry(long id, String art, HeritageExperience... associations) {
        Heritage entry = new Heritage();
        entry.id = id;
        entry.artKey = art;
        entry.experiences = Arrays.asList(associations);
        return entry;
    }

    private static HeritageExperience association(String type, String asset) {
        HeritageExperience exp = new HeritageExperience();
        exp.type = type;
        exp.assetId = asset;
        return exp;
    }

    @Test public void shadowHasAllFourDestinationsInOrderIncludingTheOriginalStage() {
        Heritage shadow = entry(1, "shadow",
                association("stage", "shadow-figure"), association("viewer", "shadow-figure"),
                association("stage", "shadow-figure"), association("viewer", "shadow-figure"));
        List<Link> expected = List.of(new Link(WATERFALL, null), new Link(STAGE, null),
                new Link(CREATE, null), new Link(VIEWER, "shadow-figure"));
        assertEquals(expected, forEntry(shadow));
        shadow.experiences = null;
        assertEquals(expected, forEntry(shadow));
    }

    @Test public void serverLinksOverrideCachedDefaultsAndOpenEachCraftDirectly() {
        Heritage entry = entry(1, "shadow", association("drawing", "paper_cut"),
                association("drawing", "tie_dye"), association("drawing", "wood_type"));
        assertEquals(List.of(new Link(PAPER, null), new Link(DYE, null), new Link(TYPE, null)),
                forEntry(entry));
    }

    @Test public void everyViewerLinkKeepsItsOwnExhibit() {
        for (String asset : List.of("kangxi-blue-white-vase", "met-prince-lu-guqin",
                "fitzwilliam-cloisonne-censer", "qianlong-carved-lacquer-box", "shadow-figure")) {
            assertEquals(List.of(new Link(VIEWER, asset)),
                    forEntry(entry(80, null, association("viewer", asset))));
        }
    }

    @Test public void migratedCatalogRecognizesExactSeedEntriesOnly() {
        assertEquals(List.of(new Link(PAPER, null)), forEntry(entry(3, "paper")));
        assertEquals(List.of(new Link(VIEWER, "kangxi-blue-white-vase")), forEntry(entry(5, "porcelain")));
        assertEquals(List.of(new Link(VIEWER, "met-prince-lu-guqin")), forEntry(entry(6, "guqin")));
        assertEquals(List.of(new Link(VIEWER, "fitzwilliam-cloisonne-censer")), forEntry(entry(25, "porcelain")));
        assertEquals(List.of(new Link(DYE, null)), forEntry(entry(57, "tie_dye")));
        assertEquals(List.of(new Link(TYPE, null)), forEntry(entry(58, "wood_type")));
        assertEquals(List.of(new Link(VIEWER, "qianlong-carved-lacquer-box")),
                forEntry(entry(59, "carved_lacquer")));
        assertTrue(forEntry(entry(26, "carved_lacquer")).isEmpty());
        assertTrue(forEntry(entry(18, "paper")).isEmpty());
        assertTrue(forEntry(entry(13, "porcelain")).isEmpty());
        assertTrue(forEntry(entry(57, "brocade")).isEmpty());
        assertTrue(forEntry(entry(58, null)).isEmpty());
        assertTrue(forEntry(entry(0x100000001L, "shadow")).isEmpty());
    }

    @Test public void invalidLinksAreIgnoredAndUnknownAssetsOpenOnlyGenericEntries() {
        assertTrue(forEntry(null).isEmpty());
        Heritage item = entry(73, null, null, association(null, null), association("viewer", " "),
                association("coming-soon", "shadow-figure"), association("stage", "future-play"),
                association("viewer", "future-piece"), association("drawing", "future-craft"),
                association("drawing", "another-craft"));
        assertEquals(List.of(new Link(STAGE, null), new Link(VIEWER, null), new Link(WORKSHOP, null)),
                forEntry(item));
    }
}

package com.yingjian.feiyi.ui;

import com.yingjian.feiyi.feature.viewer.Exhibit;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import org.junit.Test;
import static org.junit.Assert.*;

public class JourneyTest {
    @Test public void all729AnswerSequencesHaveAnIllustrationAndVenue() {
        Set<String> titles = new HashSet<>();
        for (int value = 0; value < 729; value++) {
            int[] answers = new int[6];
            int n = value;
            for (int i = 0; i < answers.length; i++, n /= 3) answers[i] = n % 3;
            InterestQuiz.Result result = InterestQuiz.score(answers);
            InterestPortrait portrait = InterestPortrait.forAxis(result.primary());
            titles.add(portrait.title());
            assertFalse(portrait.topic().isEmpty());
            assertFalse(InterestVenues.select(result.scores(), new int[6], Collections.emptyList()).isEmpty());
        }
        assertEquals(6, titles.size());
    }

    @Test public void stampsHaveUniqueFourCharacterSeals() {
        Set<String> names = new HashSet<>();
        for (Passport.Stamp stamp : Passport.Stamp.values()) {
            assertEquals(4, stamp.glyphs.length());
            assertTrue(names.add(stamp.glyphs));
        }
        assertEquals(7, names.size());
    }

    @Test public void passportNamespacesCannotBecomePathsOrCollideWithGuest() {
        String key = Passport.bookName("https://host:8096/#3");
        assertFalse(key.contains("/"));
        assertNotEquals(key, Passport.bookName("https://host:8096/#4"));
        assertNotEquals(key, Passport.bookName("guest"));
        assertNotEquals(Passport.bookName("%2F"), Passport.bookName("/"));
    }

    @Test public void duplicateAndObsoleteExhibitsDoNotCompleteGallery() {
        Set<String> required = new HashSet<>();
        for (Exhibit item : Exhibit.values()) required.add(item.assetId);
        assertEquals(5, required.size());
        Set<String> seen = new HashSet<>(required);
        seen.remove(Exhibit.PORCELAIN.assetId);
        seen.add("removed");
        seen.add(Exhibit.GUQIN.assetId);
        assertFalse(Passport.complete(seen, required));
        seen.add(Exhibit.PORCELAIN.assetId);
        assertTrue(Passport.complete(seen, required));
        assertFalse(Passport.complete(seen, Collections.emptySet()));
    }

    @Test public void eachExhibitAndCraftHasSpecificGuideAndRoute() {
        for (Exhibit item : Exhibit.values()) {
            assertEquals(item.label, GuideTopic.describe(item.label).destination());
            assertEquals(item.label, GuideTopic.describe(item.title).destination());
        }
        assertEquals("水帘洞戏台", GuideTopic.describe("中国皮影戏").destination());
        for (String craft : Arrays.asList("折纸剪花","扎染开布","木活字印刷")) {
            GuideTopic guide = GuideTopic.describe(craft);
            assertEquals(craft, guide.destination());
            assertFalse(guide.tip().isEmpty());
            assertTrue(guide.contextualize(guide.first()).contains(craft));
            assertEquals(craft,guide.contextualize(craft));
        }
    }

    @Test public void recommendationsChangeWithFavoritesWithoutChangingQuiz() {
        int[] scores = {3,1,0,2,0,0};
        var results = InterestVenues.select(scores, new int[]{0,0,3,0,0,0}, Collections.singletonList("昆曲"));
        assertEquals("opera", results.get(0).id());
        assertArrayEquals(new int[]{3,1,0,2,0,0}, scores);
    }

    @Test public void assistantDoesNotInventCatalogLinks() {
        GuideTopic topic = GuideTopic.describe("蔚县剪纸");
        assertEquals("蔚县剪纸", topic.linkText("看看蔚县剪纸"));
        assertEquals("剪纸", topic.linkText("剪纸里的阴刻"));
        assertTrue(topic.linkText("蓝染的纹样").isEmpty());
        assertEquals("怎么做", GuideTopic.describe(null).contextualize("怎么做"));
    }
}

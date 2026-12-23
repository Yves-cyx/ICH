package com.yingjian.feiyi.navigation;

import com.yingjian.feiyi.data.Models.Heritage;
import com.yingjian.feiyi.data.Models.HeritageExperience;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Resolve catalog associations without depending on an Activity or a network connection. */
public final class ExperienceLinks {
    public enum Target { WATERFALL, STAGE, CREATE, VIEWER, PAPER, DYE, TYPE, WORKSHOP }

    /** Only a specific gallery exhibit has an assetId. A null viewer asset opens the general gallery. */
    public record Link(Target target, String assetId) {}

    private static final String SHADOW = "shadow-figure";
    private static final String VASE = "kangxi-blue-white-vase";
    private static final String GUQIN = "met-prince-lu-guqin";
    private static final String ENAMEL = "fitzwilliam-cloisonne-censer";
    private static final String LACQUER = "qianlong-carved-lacquer-box";

    private ExperienceLinks() {}

    public static List<Link> forEntry(Heritage entry) {
        if (entry == null) return Collections.emptyList();
        Set<Link> links = new LinkedHashSet<>();
        if (entry.experiences == null || entry.experiences.isEmpty()) {
            addCachedLinks(entry, links);
        } else {
            for (HeritageExperience exp : entry.experiences) {
                if (exp == null || exp.type == null || exp.assetId == null) continue;
                String asset = exp.assetId.trim();
                if (!asset.isEmpty()) add(links, exp.type.trim(), asset);
            }
        }
        return new ArrayList<>(links);
    }

    private static void add(Set<Link> links, String type, String asset) {
        switch (type) {
            case "stage" -> {
                if (SHADOW.equals(asset)) links.add(new Link(Target.WATERFALL, null));
                links.add(new Link(Target.STAGE, null));
                if (SHADOW.equals(asset)) links.add(new Link(Target.CREATE, null));
            }
            case "viewer" -> {
                String exhibit = switch (asset) {
                    case SHADOW, VASE, GUQIN, ENAMEL, LACQUER -> asset;
                    default -> null;
                };
                links.add(new Link(Target.VIEWER, exhibit));
            }
            case "drawing" -> {
                Target craft = switch (asset) {
                    case "paper_cut" -> Target.PAPER;
                    case "tie_dye" -> Target.DYE;
                    case "wood_type" -> Target.TYPE;
                    default -> Target.WORKSHOP;
                };
                links.add(new Link(craft, null));
            }
        }
    }

    // Room v2 rows have no associations. Several unrelated crafts share an artKey,
    // and new seed IDs may already have been used by a custom installation.
    private static void addCachedLinks(Heritage entry, Set<Link> links) {
        long id = entry.id;
        String key = entry.artKey;
        if (id == 1 && "shadow".equals(key)) {
            add(links, "stage", SHADOW);
            add(links, "viewer", SHADOW);
        } else if (id == 3 && "paper".equals(key)) {
            add(links, "drawing", "paper_cut");
        } else if (id == 5 && "porcelain".equals(key)) {
            add(links, "viewer", VASE);
        } else if (id == 6 && "guqin".equals(key)) {
            add(links, "viewer", GUQIN);
        } else if (id == 25 && "porcelain".equals(key)) {
            add(links, "viewer", ENAMEL);
        } else if ((id == 57 && "tie_dye".equals(key)) || (id == 58 && "wood_type".equals(key))) {
            add(links, "drawing", key);
        } else if (id == 59 && "carved_lacquer".equals(key)) {
            add(links, "viewer", LACQUER);
        }
    }
}

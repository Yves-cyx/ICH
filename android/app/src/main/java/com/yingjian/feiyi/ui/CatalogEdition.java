package com.yingjian.feiyi.ui;

import com.yingjian.feiyi.data.Models.Heritage;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Both approved editorial sequences share the same public catalog and search ranking. */
final class CatalogEdition {
    private CatalogEdition() {}

    enum Treatment { PHOTO, VERTICAL, THEATRE }
    record Frame(int x, int y, int width, int height, Treatment type) {
        Frame(int x, int y, int width, int height) {
            this(x, y, width, height, Treatment.PHOTO);
        }

        int bottom() { return y + height + (type == Treatment.PHOTO ? 31 : 0); }
    }

    // Coordinates in the 364-unit type area of the 400-unit reference sheet.
    private static final Frame[] VESSEL = {
            new Frame(0, 0, 195, 303, Treatment.VERTICAL),
            new Frame(209, 0, 155, 108),
            new Frame(209, 159, 155, 113),
            new Frame(0, 326, 364, 127),
            new Frame(0, 506, 143, 104),
            new Frame(157, 506, 207, 104)
    };
    private static final Frame[] LOOM = {
            new Frame(0, 0, 364, 197, Treatment.VERTICAL),
            new Frame(0, 216, 147, 97),
            new Frame(0, 360, 147, 103),
            new Frame(161, 216, 203, 278, Treatment.VERTICAL),
            new Frame(0, 514, 364, 129, Treatment.THEATRE)
    };
    private static final Frame[] PAIR = {new Frame(0, 0, 175, 134), new Frame(189, 0, 175, 134)};
    private static final Frame[] SINGLE = {new Frame(0, 0, 364, 183)};
    private static final long[] FIRST = {5, 57, 59, 11, 24, 37, 13, 15, 3, 1, 42};
    private static final long[] SECOND = {11, 15, 57, 1, 42, 5, 59, 24, 37, 3, 6};

    record Sheet(List<Heritage> entries, Frame[] frames) {
        int height() {
            int bottom = 0;
            for (int i = 0; i < entries.size(); i++) bottom = Math.max(bottom, frames[i].bottom());
            return bottom;
        }
    }

    static List<Sheet> compose(List<Heritage> source, String query, String category,
                               boolean interactive, boolean loomFirst) {
        List<Heritage> matches = CatalogSearch.match(source, query);
        matches.removeIf(item -> (!category.isEmpty() && !category.equals(item.category))
                || (interactive && (item.experiences == null || item.experiences.isEmpty())));
        boolean search = !CatalogSearch.normalize(query).isEmpty();
        if (!search) {
            long[] order = loomFirst ? SECOND : FIRST;
            matches.sort(Comparator.comparingInt(item -> rank(order, item.id)));
        }
        List<Sheet> sheets = new ArrayList<>();
        boolean loom = loomFirst;
        for (int i = 0; i < matches.size();) {
            int left = matches.size() - i;
            Frame[] layout;
            if (left == 1) layout = SINGLE;
            else if (search || left == 2) layout = PAIR;
            else if (left == 3) layout = VESSEL;
            else if (left <= 5) layout = LOOM;
            else if (left == 6) layout = VESSEL;
            else layout = loom ? LOOM : VESSEL;
            int end = Math.min(i + layout.length, matches.size());
            sheets.add(new Sheet(Collections.unmodifiableList(matches.subList(i, end)), layout));
            i = end;
            loom = !loom;
        }
        return sheets;
    }

    private static int rank(long[] order, long id) {
        for (int i = 0; i < order.length; i++) if (order[i] == id) return i;
        return order.length;
    }

    static String title(String title, boolean vertical) {
        // Short labels are presentation only. Details, speech and search use the official name.
        return switch (title) {
            case "景德镇手工制瓷" -> "手工制瓷";
            case "白族扎染技艺" -> "白族扎染";
            case "北京雕漆技艺" -> "雕漆技艺";
            case "苏州缂丝织造技艺" -> vertical ? "苏州缂丝" : "缂丝织造";
            case "宜兴紫砂陶制作技艺" -> "紫砂陶艺";
            case "木偶戏（泉州提线木偶戏）" -> "提线木偶戏";
            case "木偶戏（漳州布袋木偶戏）" -> "布袋木偶戏";
            case "泥塑（惠山泥人）" -> "惠山泥人";
            case "泥塑（天津泥人张）" -> "泥人张";
            case "福州脱胎漆器髹饰技艺" -> "脱胎漆器";
            case "蒙古族长调民歌（乌珠穆沁长调）" -> "蒙古族长调";
            case "新疆维吾尔木卡姆艺术（十二木卡姆）" -> "十二木卡姆";
            case "木活字印刷技术" -> "木活字印刷";
            default -> title.replaceFirst("（.*）$", "").replaceFirst("技艺$", "");
        };
    }

    static String location(String region, boolean compact) {
        if (region == null) return "";
        return compact && region.contains("·") ? region.substring(region.lastIndexOf('·') + 1).trim() : region;
    }

    static float focus(long id) {
        // Fraction of vertical overflow to crop from the top of each photograph.
        if (id < 1 || id > Integer.MAX_VALUE) return .5f;
        return switch ((int) id) {
            case 7 -> .68f;
            case 11, 59 -> .45f;
            case 14, 19, 39, 46, 53 -> .08f;
            case 33, 36, 37, 44, 54 -> .22f;
            case 21, 29, 55 -> .38f;
            case 45, 48, 56 -> .85f;
            default -> .5f;
        };
    }
}

package com.yingjian.feiyi.ui;

import com.yingjian.feiyi.data.Models.ChatTurn;
import com.yingjian.feiyi.data.Models.Heritage;
import java.util.ArrayList;
import java.util.List;

/** Retrieval only: use actual public records, never pretend a local extract came from a model. */
final class GuideLibrary {
    private GuideLibrary() {}

    static String find(List<Heritage> entries, GuideTopic topic, String prompt, boolean detailed) {
        String query = CatalogSearch.normalize(prompt);
        Heritage best = null;
        int high = 0;
        for (Heritage entry : entries) {
            if (entry.title == null || entry.title.isEmpty()) continue;
            int rank = score(entry, query);
            if (rank > high) {
                best = entry;
                high = rank;
            }
        }
        // Follow-ups in a gallery or workshop inherit the selected subject.
        if (best == null && topic != null && !topic.title().isEmpty()) {
            for (Heritage entry : entries) {
                if (entry.title == null) continue;
                int rank = score(entry, topic.title());
                if (rank > high) { high = rank; best = entry; }
            }
        }
        if (best == null) {
            List<String> results = new ArrayList<>();
            for (Heritage entry : entries) {
                String city = CatalogEdition.location(entry.region, true);
                if ((city.length() >= 2 && query.contains(city))
                        || (entry.category != null && !entry.category.isEmpty() && query.contains(entry.category))) {
                    results.add(entry.title);
                    if (results.size() == 5) break;
                }
            }
            if (!results.isEmpty()) return "本机图鉴中可以查到" + String.join("、", results) + "。";
            return "本机图鉴里没有找到对应条目。可以输入项目名称，例如「中国皮影戏」「白族扎染技艺」或「木活字印刷技术」。";
        }
        String main = best.description;
        String more = best.features;
        if (query.matches(".*(?:历史|年代|起源|由来|背景|来历|什么时候).*") && present(best.background)) {
            main = best.background;
        } else if (query.matches(".*(?:特点|特征|材料|特色|为什么|留白).*") && present(best.features)) {
            more = best.description;
            main = best.features;
        }
        if (!present(main)) main = best.summary;
        StringBuilder extract = new StringBuilder(best.title);
        if (present(best.region)) extract.append("  ·  ").append(best.region);
        if (present(main)) extract.append("\n\n").append(main);
        if (detailed && present(more) && !more.equals(main)) extract.append("\n\n").append(more);
        if (detailed && present(best.background) && !best.background.equals(main))
            extract.append("\n\n").append(best.background);
        if (topic != null && present(topic.destination()) && score(best, topic.title()) > 0)
            extract.append("\n\n").append(topic.tip());
        return extract.toString();
    }

    private static boolean present(String text) { return text != null && !text.trim().isEmpty(); }

    private static int score(Heritage item, String query) {
        String name = item.title;
        if (query.contains(name)) return 100 + name.length();
        String brief = CatalogEdition.title(name, false);
        if (brief.length() >= 2 && query.contains(brief)) return 70 + brief.length();
        for (String keyword : new String[]{"皮影", "剪纸", "扎染", "活字", "景德镇", "古琴", "雕漆",
                "景泰蓝", "云锦", "缂丝", "木偶", "青瓷", "紫砂", "端砚"}) {
            if (name.contains(keyword) && query.contains(keyword)) return 60;
        }
        if (name.contains("皮影") && (query.contains("水帘洞") || query.contains("影人"))) return 45;
        if (name.contains("景德镇") && query.contains("青花")) return 45;
        if (name.contains("剪纸") && query.contains("剪花")) return 45;
        return query.length() >= 2 && name.contains(query) ? 40 : 0;
    }

    static List<ChatTurn> onlineContext(List<ChatTurn> turns, int limit) {
        int first = Math.max(0, turns.size() - limit);
        // Everything up to and including the last local exchange stays on this device.
        for (int i = turns.size() - 1; i >= first; i--) {
            if (turns.get(i).local) {
                first = i + 1;
                break;
            }
        }
        return new ArrayList<>(turns.subList(first, turns.size()));
    }
}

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
        String direct = guidedAnswer(topic, query);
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
        if (direct != null) {
            extract.append("\n\n").append(direct);
            if (!detailed) return extract.toString();
        }
        if (present(main)) extract.append("\n\n").append(main);
        if (detailed && present(more) && !more.equals(main)) extract.append("\n\n").append(more);
        if (detailed && present(best.background) && !best.background.equals(main))
            extract.append("\n\n").append(best.background);
        if (topic != null && present(topic.destination()) && score(best, topic.title()) > 0)
            extract.append("\n\n").append(topic.tip());
        return extract.toString();
    }

    // The prewritten prompts must be useful in airplane mode. These are short
    // interpretive notes, kept distinct from the quoted database text and online messages.
    private static String guidedAnswer(GuideTopic topic, String query) {
        if (topic == null) return null;
        boolean first = query.equals(topic.first());
        if (!first && !query.equals(topic.second())) return null;
        return switch (topic.destination()) {
            case "木活字印刷" -> first
                    ? "字模和纸面对面，墨迹转印时会左右翻转。把「月」字先刻成反字，揭纸后看到的就是正字。试着对照字盘和印样里的那一撇。"
                    : "木活字把每个字刻在单独的木块上，一页印完可以拆开，换个顺序再排。雕版把整页图文刻在一块版上，适合反复印同一页。";
            case "折纸剪花" -> first
                    ? "在折边上留一段不剪，像给相邻的花瓣留一座小桥。只在两座桥之间剪出弧线，展开时花瓣就连在一起。"
                    : "阴刻把纹样的线条刻掉，透出背后的颜色。阳刻留下线条，刻去它周围的纸。对着光看窗花，看看轮廓是由亮处还是由纸面勾出来的。";
            case "扎染开布" -> first
                    ? "绑紧的布层挤在一起，染液很难渗进去。解开线结，原先藏在里面的布就留下浅色。松一点的地方，蓝色会沿纤维慢慢晕开。"
                    : "先让下摆浸入染液，再缓缓放低布面。把布提起时，最早入染的下摆停留最久，颜色最深。重复浸染下摆，还能把深浅拉得更开。";
            case "皮影" -> first
                    ? "皮料挡住光，镂空的地方让光穿过去。影人缩到一方幕上，盔甲的边缘和鳞片仍能一层层看清。转到侧面，再看看这几道亮线。"
                    : "上臂和前臂在肘部叠合，用小连接点固定，仍能绕它转动。拖动展馆里的手杆，观察腕、肘、肩三个点各自画出的弧线。";
            case "水帘洞戏台" -> first
                    ? "手杆牵着手腕，前臂绕肘转，上臂再绕肩转。主杆托住身体，手杆抬高时，影人就能只举起手臂。"
                    : "让身体先轻轻提起，向前挪一步，再稍稍落下。着地前停一瞬，步子就显得重。连着做两次短而快的提落，脚步就轻了。";
            case "青花瓷" -> first
                    ? "匠人用含钴的青料在瓷坯上画纹样，再罩透明釉，入窑高温烧成。蓝色在釉层下面，浓淡能显出落笔时青料的多少。"
                    : "先找人物的视线和手势，再顺着它看旁边的人或物。慢慢转动瓶子，留意树石、栏杆在哪里分隔了相邻的场景。";
            case "古琴" -> first
                    ? "十三个琴徽标出弦上常用的泛音位置。先找正中的七徽，它在有效弦长的中点，再往两端看，左右的徽位相互对应。"
                    : "散音是直接拨动空弦，声音较厚，余韵铺得开。泛音要轻触徽位，拨弦后迅速离开，音色清亮。切换展馆里的两段示范，听听尾音。";
            case "雕漆" -> first
                    ? "漆涂在胎体上，一层阴干，再髹下一层。积到能下刀的厚度，才从漆层中刻出高低起伏的花纹。顺着盒沿看，最容易辨认层次。"
                    : "木雕直接在木材上运刀。雕漆先在胎体外积起漆层，再从漆层里刻出纹样。看龙纹下方的细密底纹，那里也留着一层漆。";
            case "景泰蓝" -> first
                    ? "掐丝是把细金属丝弯成轮廓，固定在胎体上。点蓝是将不同颜色的珐琅釉料填进这些小格。看一朵花，花瓣的边和面各出自一道工序。"
                    : "釉料烧熔后会下沉，格子里容易留下凹处。匠人补入釉料，再次入炉，反复填烧，让釉面接近金属丝的高度，最后一起磨平。";
            default -> null;
        };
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

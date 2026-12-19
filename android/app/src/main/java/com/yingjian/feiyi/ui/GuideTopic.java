package com.yingjian.feiyi.ui;

/** Local guides are available before the user connects an AI service. */
record GuideTopic(String title, String tip, String first, String second, String destination, String catalogKey) {
    static GuideTopic describe(String value) {
        String name = value == null ? "" : value.trim();
        if (name.contains("剪纸") || name.contains("剪花"))
            return new GuideTopic(name, "先沿折边剪一个小缺口，展开看对称的留白。保留几处连接，花纹才能连成一片。",
                    "怎样剪出连在一起的花瓣？", "阴刻和阳刻有什么区别？", "折纸剪花", "剪纸");
        if (name.contains("扎染"))
            return new GuideTopic(name, "先扎两处结，把布的一半拖入染液停一会儿，再提起解结，对照布面深浅。",
                    "为什么绳结下面会留白？", "怎样做出由浅到深的蓝色？", "扎染开布", "");
        if (name.contains("活字"))
            return new GuideTopic(name, "挑一句诗，把字排好，刷墨后覆纸。揭纸时看看哪些笔画吃墨最足。",
                    "字模为什么要刻成反字？", "木活字和雕版印刷有什么不同？", "木活字印刷", "");
        if (name.equals("皮影") || name.contains("武将皮影"))
            return new GuideTopic(name, "先看盔甲上的镂空，再转到侧面，观察手臂和躯干在哪里相连。",
                    "武将皮影的甲片为什么要镂空？", "这些关节如何连接？", "皮影", "皮影");
        if (name.contains("皮影") || name.contains("水帘洞"))
            return new GuideTopic(name, "留意影人的肩、肘和腕，想一想操纵杆怎样把手上的动作传到幕布上。",
                    "影人的关节怎么活动？", "怎样让影人走出轻重缓急？", "水帘洞戏台", "皮影");
        if (name.contains("青花") || name.contains("景德镇"))
            return new GuideTopic(name, "把瓶子转一圈，比较瓶颈和腹部的纹样，看看画面怎样顺着器形展开。",
                    "青花的蓝色是怎么烧出来的？", "怎样读懂瓶身上的人物纹样？", "青花瓷", "景德镇");
        if (name.contains("古琴"))
            return new GuideTopic(name, "从琴面的小圆点找起。它们叫琴徽，可以帮助演奏者确定位置。",
                    "为什么琴面上有十三个徽？", "泛音和散音听起来有什么不同？", "古琴", "古琴");
        if (name.contains("雕漆"))
            return new GuideTopic(name, "转动盒身，沿纹饰边缘观察层次，看看高处和凹处的光影。",
                    "雕漆的厚度是怎样积累起来的？", "雕漆和木雕有哪些区别？", "雕漆", "");
        if (name.contains("景泰蓝") || name.contains("掐丝珐琅"))
            return new GuideTopic(name, "找找相邻色块之间的细线。它们分隔釉料，也勾出了纹样的轮廓。",
                    "掐丝和点蓝各起什么作用？", "景泰蓝为什么要多次烧制？", "景泰蓝", "景泰蓝");
        return new GuideTopic(name, "从一个细节问起，沿着材料、声音或当地人的生活，追一追它的来历。",
                "初次接触，最值得留意什么？", "它和当地人的日常生活有什么联系？", "", name);
    }

    String linkText(String answer) {
        if (!title.isEmpty() && answer.contains(title)) return title;
        return !catalogKey.isEmpty() && answer.contains(catalogKey) ? catalogKey : "";
    }

    String contextualize(String question) {
        String prefix = "关于「" + title + "」，";
        return title.isEmpty() || question.contains(title) ? question : prefix + question;
    }
}

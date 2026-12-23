package com.yingjian.feiyi.ui;

import com.yingjian.feiyi.data.Models.Heritage;
import com.yingjian.feiyi.data.Models.HeritageExperience;
import com.yingjian.feiyi.data.Models.HeritageSource;
import java.util.Collections;
import java.util.List;

/** Local reading copy of the Dali entry in database/init.sql, never a server identifier. */
final class FeaturedDye {
    static final long LOCAL = Long.MIN_VALUE;
    private FeaturedDye() {}

    static Heritage find(List<Heritage> catalog) {
        for (Heritage entry : catalog) {
            if (entry.id > 0 && ("白族扎染技艺".equals(entry.title) || "白族扎染".equals(entry.title))) return entry;
        }
        return null;
    }

    static Heritage readingCopy() {
        Heritage item = new Heritage();
        item.id = LOCAL;
        item.title = "白族扎染技艺";
        item.region = "云南 · 大理";
        item.category = "传统技艺";
        item.artKey = "tie_dye";
        item.summary = "一针一线扎起白布，入靛染蓝，拆线见花。";
        item.description = "在大理周城，白族手艺人先在白布上描出花样，沿着纹样缝扎，再把布浸入染缸。扎紧的地方不容易染上蓝色。拆开线结，原先藏在褶皱里的白色就成了花纹。";
        item.features = "扎染常用植物蓝靛。线结的松紧、布料的叠法都会影响染液渗入的深浅。展开布面时，可以留意花纹边缘由蓝到白的过渡。";
        item.background = "扎染古称“绞缬”。云南大理周城村以手工织染闻名，花草等自然形态常出现在当地的扎染纹样中。";
        HeritageExperience dye = new HeritageExperience();
        dye.type = "drawing";
        dye.assetId = "tie_dye";
        item.experiences = Collections.singletonList(dye);
        HeritageSource source = new HeritageSource();
        source.title = "中国非物质文化遗产网 · Ⅷ-26 · 2006";
        source.url = "https://www.ihchina.cn/project_details/14304.html";
        item.sources = Collections.singletonList(source);
        return item;
    }
}

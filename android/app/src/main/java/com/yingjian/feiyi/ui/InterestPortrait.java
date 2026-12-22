package com.yingjian.feiyi.ui;

record InterestPortrait(String title, String invitation, String topic) {
    static InterestPortrait forAxis(InterestQuiz.Axis axis) {
        return switch (axis) {
            case CRAFT -> new InterestPortrait("匠心造物者", "你愿意多停一会儿，看一团泥、一块木头在手中慢慢有了形状。", "木活字印刷");
            case ART -> new InterestPortrait("丹青拾色者", "一片叶子的留白，一朵花的对称，都是你看懂一幅纹样的起点。", "剪纸");
            case OPERA -> new InterestPortrait("戏梦寻声者", "你会留意影人转身前的一顿，也想知道幕后的手怎样让角色有了神采。", "皮影戏");
            case MUSIC -> new InterestPortrait("弦音知己", "琴声渐弱的时候，你还想听听余音，看看指尖怎样改变音色。", "古琴");
            case CUSTOMS -> new InterestPortrait("烟火寻迹者", "你想走进灯火和人群，听当地人讲一盏灯、一场巡游的来历。", "灯彩");
            case GAMES -> new InterestPortrait("游艺行者", "你喜欢亲手试一试，在收线和放线之间体会一只风筝的平衡。", "风筝");
        };
    }
}

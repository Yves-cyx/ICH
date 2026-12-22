CREATE DATABASE IF NOT EXISTS feiyi CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
USE feiyi;

CREATE TABLE IF NOT EXISTS member (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  username VARCHAR(24) NOT NULL UNIQUE,
  password_hash VARCHAR(100) NOT NULL,
  nickname VARCHAR(24) NOT NULL,
  bio VARCHAR(160) NOT NULL DEFAULT '',
  token_version BIGINT NOT NULL DEFAULT 0
);

-- 兼容旧版数据库：仅在 member 表缺少 token_version 列时补充（改密后递增以失效旧 JWT）。
SET @has_token_version = (
  SELECT COUNT(*)
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'member'
    AND COLUMN_NAME = 'token_version'
);
SET @add_token_version = IF(
  @has_token_version = 0,
  'ALTER TABLE member ADD COLUMN token_version BIGINT NOT NULL DEFAULT 0 AFTER bio',
  'SELECT 1'
);
PREPARE stmt_add_token_version FROM @add_token_version;
EXECUTE stmt_add_token_version;
DEALLOCATE PREPARE stmt_add_token_version;

CREATE TABLE IF NOT EXISTS heritage (
  id BIGINT PRIMARY KEY,
  title VARCHAR(48) NOT NULL,
  category VARCHAR(24) NOT NULL,
  region VARCHAR(32) NOT NULL,
  summary VARCHAR(180) NOT NULL,
  description TEXT NOT NULL,
  art_key VARCHAR(24) NOT NULL,
  cover_url VARCHAR(255) NULL,
  features TEXT NULL,
  background TEXT NULL,
  sources JSON NULL,
  experiences JSON NULL
);

-- 兼容旧版数据库：仅在 heritage 表缺少 cover_url 列时补充。
SET @has_cover_url = (
  SELECT COUNT(*)
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'heritage'
    AND COLUMN_NAME = 'cover_url'
);
SET @add_cover_url = IF(
  @has_cover_url = 0,
  'ALTER TABLE heritage ADD COLUMN cover_url VARCHAR(255) NULL AFTER art_key',
  'SELECT 1'
);
PREPARE stmt_add_cover_url FROM @add_cover_url;
EXECUTE stmt_add_cover_url;
DEALLOCATE PREPARE stmt_add_cover_url;

SET @has_features = (
  SELECT COUNT(*)
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'heritage'
    AND COLUMN_NAME = 'features'
);
SET @add_features = IF(
  @has_features = 0,
  'ALTER TABLE heritage ADD COLUMN features TEXT NULL AFTER cover_url',
  'SELECT 1'
);
PREPARE stmt_add_features FROM @add_features;
EXECUTE stmt_add_features;
DEALLOCATE PREPARE stmt_add_features;

SET @has_background = (
  SELECT COUNT(*)
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'heritage'
    AND COLUMN_NAME = 'background'
);
SET @add_background = IF(
  @has_background = 0,
  'ALTER TABLE heritage ADD COLUMN background TEXT NULL AFTER features',
  'SELECT 1'
);
PREPARE stmt_add_background FROM @add_background;
EXECUTE stmt_add_background;
DEALLOCATE PREPARE stmt_add_background;

SET @has_sources = (
  SELECT COUNT(*)
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'heritage'
    AND COLUMN_NAME = 'sources'
);
SET @add_sources = IF(
  @has_sources = 0,
  'ALTER TABLE heritage ADD COLUMN sources JSON NULL AFTER background',
  'SELECT 1'
);
PREPARE stmt_add_sources FROM @add_sources;
EXECUTE stmt_add_sources;
DEALLOCATE PREPARE stmt_add_sources;

SET @has_experiences = (
  SELECT COUNT(*)
  FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'heritage'
    AND COLUMN_NAME = 'experiences'
);
SET @add_experiences = IF(
  @has_experiences = 0,
  'ALTER TABLE heritage ADD COLUMN experiences JSON NULL AFTER sources',
  'SELECT 1'
);
PREPARE stmt_add_experiences FROM @add_experiences;
EXECUTE stmt_add_experiences;
DEALLOCATE PREPARE stmt_add_experiences;

-- 同一账号只能收藏同一条目一次，记录时间用于列表排序。
CREATE TABLE IF NOT EXISTS heritage_favorite (
  member_id BIGINT NOT NULL,
  heritage_id BIGINT NOT NULL,
  created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (member_id, heritage_id),
  FOREIGN KEY (member_id) REFERENCES member(id) ON DELETE CASCADE,
  FOREIGN KEY (heritage_id) REFERENCES heritage(id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS puppet_work (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  owner_id BIGINT NOT NULL,
  name VARCHAR(32) NOT NULL,
  shape VARCHAR(16) NOT NULL,
  palette VARCHAR(16) NOT NULL,
  x DECIMAL(6,5) NOT NULL,
  y DECIMAL(6,5) NOT NULL,
  angle DECIMAL(6,2) NOT NULL,
  FOREIGN KEY (owner_id) REFERENCES member(id),
  INDEX ix_work_owner (owner_id, id)
);

-- 工坊成品 PNG 元数据；同一账号按 client_id 幂等去重，图片保存在服务端文件目录。
CREATE TABLE IF NOT EXISTS craft_work (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  owner_id BIGINT NOT NULL,
  client_id VARCHAR(36) NOT NULL,
  kind VARCHAR(16) NOT NULL,
  title VARCHAR(64) NOT NULL,
  created_at VARCHAR(32) NOT NULL,
  schema_version INT NOT NULL,
  storage_key VARCHAR(128) NOT NULL,
  size_bytes BIGINT NOT NULL,
  uploaded_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  FOREIGN KEY (owner_id) REFERENCES member(id) ON DELETE CASCADE,
  UNIQUE KEY uk_craft_work_owner_client (owner_id, client_id),
  INDEX ix_craft_work_owner_kind (owner_id, kind, created_at, id)
);

-- 个人偏好设置（外观与 AI 助手偏好）；未写入时由服务端返回默认值。
CREATE TABLE IF NOT EXISTS member_preferences (
  member_id BIGINT PRIMARY KEY,
  theme_mode VARCHAR(16) NOT NULL DEFAULT 'system',
  accent_color VARCHAR(16) NOT NULL DEFAULT 'cinnabar',
  assistant_enabled TINYINT(1) NOT NULL DEFAULT 0,
  response_style VARCHAR(16) NOT NULL DEFAULT 'brief',
  updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  FOREIGN KEY (member_id) REFERENCES member(id) ON DELETE CASCADE
);

-- 个人 6 题非遗兴趣画像结果（每账号保留最近一次测评）。
CREATE TABLE IF NOT EXISTS member_personality (
  member_id BIGINT PRIMARY KEY,
  quiz_version VARCHAR(32) NOT NULL,
  choices_json JSON NOT NULL,
  scores_json JSON NOT NULL,
  primary_axis VARCHAR(16) NOT NULL,
  secondary_axis VARCHAR(16) NULL,
  type_code VARCHAR(32) NOT NULL,
  title VARCHAR(48) NOT NULL,
  description VARCHAR(255) NOT NULL,
  completed_at VARCHAR(32) NOT NULL,
  updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  FOREIGN KEY (member_id) REFERENCES member(id) ON DELETE CASCADE
);

INSERT IGNORE INTO heritage (id, title, category, region, summary, description, art_key, cover_url) VALUES
(1,'中国皮影戏','表演','陕西 · 华县','一盏灯、一方幕，演出千百年的故事。','皮影戏以兽皮或纸板制成的影偶为主角。艺人隔着幕布操纵影偶，灯光把形象投在幕上，配合唱腔和乐器讲述故事。陕西华县皮影以刀工细密、线条清劲闻名。\n\n观看时不妨留意人物的关节。艺人通过几根操纵杆，就能让角色转身、拱手和跨步。2011 年，中国皮影戏列入联合国教科文组织人类非物质文化遗产代表作名录。','shadow',NULL),
(2,'南京云锦','工艺','江苏 · 南京','织金入锦，光线掠过便显出不同颜色。','南京云锦以色彩层次丰富、纹样庄重著称。织造时，拽花工在织机上方提起经线，织手在下方按纹样配色穿梭，两人配合才能完成复杂图案。\n\n观察锦面，可以看到不同色线在同一块纹样中的交替和过渡。','brocade',NULL),
(3,'蔚县剪纸','工艺','河北 · 蔚县','刀刻与点染相遇，纸上便多了几分生气。','蔚县剪纸常使用薄宣纸，艺人先用刻刀镂刻图样，再点染色彩。戏曲脸谱、门神和花鸟都是常见题材。\n\n与只用单色纸的剪纸相比，蔚县剪纸经常在镂空之外利用色彩区分角色和层次。','paper',NULL),
(4,'昆曲','表演','江苏 · 昆山','慢听水磨腔，听见旋律里的细致转折。','昆曲源于昆山一带，唱腔细腻舒展，讲究字音、行腔和身段之间的配合。《牡丹亭》中的《游园》《惊梦》是常见的舞台折子。\n\n一段唱词往往会拉长一个字的发音，演员的眼神和手势也会随旋律移动。','opera',NULL),
(5,'景德镇手工制瓷','工艺','江西 · 景德镇','从泥坯到釉色，火候决定器物的表情。','手工制瓷包括制泥、拉坯、修坯、绘画、施釉与烧成等工序。以青花瓷为例，纹样绘在坯体上，罩以透明釉后烧制。\n\n青花的浓淡和线条受到用笔、颜料浓度和烧成条件共同影响。','porcelain',NULL),
(6,'古琴艺术','音乐','中国 · 多地','七弦之间，散音、按音与泛音各有余韵。','古琴常用散音、按音和泛音三类音色。散音直接拨弦，按音由左手按住琴弦后奏出，泛音则通过轻触特定位置取得清亮音色。\n\n古琴谱常用减字谱记录指法。听的时候可以留意左手在弦上移动形成的滑音。','guqin',NULL),
(7,'苏绣','工艺','江苏 · 苏州','一缕丝线拆成细丝，绣出毛发与光泽。','苏绣常以丝线表现花鸟、人物与山水。绣工根据画面的明暗和质感调整针脚方向与丝线粗细。观察双面绣时，可以翻看绣面，比较两侧的图案和针脚。','brocade','/images/heritage/heritage-07.jpg'),
(8,'湘绣','工艺','湖南 · 长沙','顺着毛发生长的方向行针，让虎狮更显生动。','湘绣讲究以针线表现对象的质感，狮虎题材尤其有代表性。绣工让不同深浅的丝线交错衔接，使毛发既能看出根根线条，又有整体的明暗变化。','brocade','/images/heritage/heritage-08.jpg'),
(9,'蜀绣','工艺','四川 · 成都','在绸缎上用疏密不同的针脚表现花叶与鳞片。','蜀绣在成都一带流传，常见花鸟、鱼虫等题材，也用于服饰和屏风。绣工会随对象的形态改变针脚的长短和方向，让平面的绣面呈现层次。','brocade','/images/heritage/heritage-09.jpg'),
(10,'粤绣（广绣）','工艺','广东 · 广州','满幅的花鸟与明快配色，是广绣常见的面貌。','广绣是粤绣的一支，常用于陈设、服饰等织物。绣面常以花鸟组织繁密的构图，借助丝线的色泽和针脚的走向表现羽毛、枝叶与花瓣。','brocade','/images/heritage/heritage-10.jpg'),
(11,'苏州缂丝织造技艺','工艺','江苏 · 苏州','纬线只在需要的地方穿过经线，织出清楚的图案边界。','缂丝采用通经断纬的织造方式。经线贯穿织面，织工用装有各色纬线的小梭在相应区域往返，分块织成纹样。细看色块相接处，可以辨认织物特有的轮廓。','brocade','/images/heritage/heritage-11.jpg'),
(12,'蜀锦织造技艺','工艺','四川 · 成都','让多色丝线在经纬交织中形成连续纹样。','蜀锦是成都一带的传统丝织品。织工在织机上安排各组丝线的交织次序，使花纹和底色同步生成。锦面常见重复排列的吉祥纹样，可以循着边缘寻找纹样的重复单位。','brocade','/images/heritage/heritage-12.jpg'),
(13,'龙泉青瓷烧制技艺','工艺','浙江 · 龙泉','青釉在火中显色，釉层深浅随器形变化。','龙泉青瓷要经过制坯、施釉和烧成等环节。粉青、梅子青是有代表性的釉色。器物的凸棱与凹处往往呈现不同的釉色深浅，能帮助观察釉层与造型的关系。','porcelain','/images/heritage/heritage-13.jpg'),
(14,'德化瓷烧制技艺','工艺','福建 · 德化','温润的白瓷适合表现人物衣褶与器物轮廓。','德化制瓷以白瓷见长，瓷塑是其代表性作品之一。匠人先完成造型与细部，再经烧制让坯体和釉面呈现温润的白色。观察人物瓷塑时，可以留意衣褶的转折。','porcelain','/images/heritage/heritage-14.jpg'),
(15,'宜兴紫砂陶制作技艺','工艺','江苏 · 宜兴','拍打、围接泥片，做出紫砂壶的器身。','宜兴紫砂以当地紫砂泥为原料。制作紫砂壶时，传统手工成型常用拍打身筒或镶接泥片等方法，匠人再装接壶嘴、壶把并修整接缝。成品可见紫砂泥本身的色泽与肌理。','porcelain','/images/heritage/heritage-15.jpg'),
(16,'泥塑（惠山泥人）','工艺','江苏 · 无锡','一团泥既能塑成胖娃娃，也能捏出戏台上的人物。','惠山泥人有以模具成型为主的粗货，也有手工捏塑的细货。大阿福是常见的形象，手捏戏文则以戏曲人物为题材，用姿态和衣饰表现角色。','porcelain','/images/heritage/heritage-16.jpg'),
(17,'泥塑（天津泥人张）','工艺','天津','捏出姿态，再用色彩补足人物神情。','天津泥人张以着色泥塑见长，题材包括市井人物、风俗和故事。创作者先用泥塑造身体、衣褶与表情，再施彩突出特征，一组泥塑也能通过人物之间的动作讲述情节。','porcelain','/images/heritage/heritage-17.jpg'),
(18,'杨柳青木版年画','工艺','天津 · 杨柳青','木版印出轮廓，手工彩绘补上神采。','杨柳青年画把木版印刷与手工彩绘结合起来。画面线条经过刻版和印制，人物面部等细节再由画工着色。抱鱼娃娃等题材借日常物象表达吉祥祝愿。','paper','/images/heritage/heritage-18.jpg'),
(19,'桃花坞木版年画','工艺','江苏 · 苏州','不同色版依次套印，拼成一幅苏州年画。','桃花坞木版年画以木版套色印刷为主要手段。画工先把线稿和各色区域分配到不同版面，再逐次对准印刷。画面题材既有节令装饰，也有城市生活与民间故事。','paper','/images/heritage/heritage-19.jpg'),
(20,'武强木版年画','工艺','河北 · 武强','简洁的线条和鲜明的套色，让门神格外醒目。','武强木版年画以木版印制，常见门神、戏曲故事等题材。印制时利用线版和色版形成轮廓与色块，明快的配色便于在门墙等日常张贴场景中辨识画面。','paper','/images/heritage/heritage-20.jpg'),
(21,'徽墨制作技艺','工艺','安徽 · 绩溪','烟料和胶经过加工，压成可以研磨的墨锭。','徽墨以烟料和胶等为原料，经过和料、捶捣、入模与晾干等工序制成。墨模可在墨锭表面留下纹样或文字。使用时加水研磨，水量和研磨程度会影响墨色的浓淡。','paper','/images/heritage/heritage-21.jpg'),
(22,'宣纸制作技艺','工艺','安徽 · 泾县','青檀树皮与稻草经多道工序变成书画用纸。','宣纸制作要将青檀树皮和沙田稻草分别处理成浆，再经捞纸、压榨和晒纸等环节成纸。捞纸时，纸帘从浆水中带出一层纤维，操作的节奏影响纸张的均匀程度。','paper','/images/heritage/heritage-22.jpg'),
(23,'歙砚制作技艺','工艺','江西 · 婺源','顺着砚石的纹理取形，磨出蓄墨的砚堂。','歙砚使用歙石制成，婺源是相关砚石产地和申报地区之一。工匠根据石料形状和纹理安排砚面，经过雕琢与打磨形成用于研墨、蓄墨的部位。','paper','/images/heritage/heritage-23.jpg'),
(24,'端砚制作技艺','工艺','广东 · 肇庆','在细润的端石上雕出砚堂与墨池。','端砚制作包括选石、设计、雕刻与打磨。匠人要兼顾石材的天然纹理和实用需要，安排研墨的平面与蓄墨的位置，并可利用石料原有的花纹组织装饰。','paper','/images/heritage/heritage-24.jpg'),
(25,'景泰蓝制作技艺','工艺','北京','铜丝勾出边线，彩色釉料填进纹样。','景泰蓝也称铜胎掐丝珐琅。匠人在铜胎上以细铜丝围出图案，再填入珐琅釉料，经烧制、补釉、打磨等工序完成。器面的金属线能帮助辨认不同色块的边界。','porcelain','/images/heritage/heritage-25.jpg'),
(26,'福州脱胎漆器髹饰技艺','工艺','福建 · 福州','布与漆形成壳体，脱去内胎后留下轻巧器身。','传统脱胎工艺先制内胎，再糊布上漆，待漆布层成形后脱去内胎。匠人继续在壳体上髹漆、研磨和装饰，使器身兼有轻便的特点与细致的表面效果。','porcelain','/images/heritage/heritage-26.jpg'),
(27,'东阳木雕','工艺','浙江 · 东阳','以不同深浅的刀法，在木板上刻出前后层次。','东阳木雕常用于建筑和家具装饰，平面浮雕是其常见形式。匠人在同一块木板上控制雕刻的深浅，使花木、人物和景物在有限的厚度中呈现空间关系。','brocade','/images/heritage/heritage-27.jpg'),
(28,'临夏砖雕','工艺','甘肃 · 临夏','把花草和吉祥纹样刻入青砖，用于建筑装饰。','临夏砖雕可用于照壁、门楼等部位。匠人利用砖面刻出不同深浅的纹样，并把多块砖组合成更大的画面。图案常随着建筑构件的形状和观看距离安排。','brocade','/images/heritage/heritage-28.jpg'),
(29,'京剧','表演','北京','唱腔、锣鼓与程式化身段在同一舞台配合。','京剧表演将唱、念、做、打融入角色塑造，常用西皮、二黄等声腔。行当各有表演方式。观看武戏时，可以留意锣鼓如何和亮相、转身及动作停顿配合。','opera','/images/heritage/heritage-29.jpg'),
(30,'越剧','表演','浙江 · 嵊州','用委婉的唱腔在舞台上推进人物情感。','越剧发源于浙江嵊州一带，后来在上海等地发展。曲调和表演细腻，许多剧目重视人物情感。《梁山伯与祝英台》可用来观察唱段怎样串联叙事与抒情。','opera','/images/heritage/heritage-30.jpg'),
(31,'黄梅戏','表演','安徽 · 安庆','明快的曲调与贴近口语的唱词相互衬托。','黄梅戏在安庆一带形成并发展，曲调与地方民歌有密切联系。《天仙配》等剧目运用独唱和对唱讲述故事。留意一句唱词如何用旋律延展日常语句。','opera','/images/heritage/heritage-31.jpg'),
(32,'豫剧','表演','河南','梆子敲出节奏，唱腔随人物情绪起伏。','豫剧属于梆子声腔系统，在河南广泛流传。不同唱腔板式能配合紧张叙事或舒缓抒情，表演也会利用念白、动作和锣鼓变化推动情节。','opera','/images/heritage/heritage-32.jpg'),
(33,'粤剧','表演','广东','粤语唱念配合器乐伴奏，展现岭南戏曲风貌。','粤剧流传于广东等地，演出结合唱念、身段及武打。不同剧目可使用多种曲调和伴奏方式。听人物对唱时，可以比较语音声调与旋律走向之间的关系。','opera','/images/heritage/heritage-33.jpg'),
(34,'川剧','表演','四川','多种声腔同台，高腔还能听见帮腔呼应。','川剧汇集高腔、昆腔、胡琴、弹戏和灯调等声腔。高腔表演常以锣鼓配合，并借帮腔回应台上人物的演唱，形成独唱和集体声音之间的呼应。','opera','/images/heritage/heritage-34.jpg'),
(35,'秦腔','表演','陕西','梆子点出节拍，板胡托住起伏鲜明的唱腔。','秦腔在西北地区流传，板胡是常见伴奏乐器。旋律可借不同唱调和节奏表现欢快、悲壮等情绪。观察一个唱段时，可留意伴奏怎样提示演员的节奏转换。','opera','/images/heritage/heritage-35.jpg'),
(36,'评剧','表演','河北 · 滦南','明白易懂的唱词，擅长表现人物的日常生活。','评剧与冀东地区的莲花落等民间表演有关，后来逐步发展为成熟剧种。其唱腔和语言贴近生活，许多剧目通过人物对话和唱段展开家庭或社会故事。','opera','/images/heritage/heritage-36.jpg'),
(37,'梨园戏','表演','福建 · 泉州','步法、手势和眼神都遵循细致的表演程式。','梨园戏流传于闽南，演出使用当地语言，保留了富有特色的传统程式。欣赏时可观察演员如何用细小的脚步、手势和身体重心变化交代人物动作。','opera','/images/heritage/heritage-37.jpg'),
(38,'高甲戏','表演','福建 · 泉州','丑角用不同的脚步和姿态刻画人物。','高甲戏是闽南传统剧种，表演兼有文戏和武戏，丑角艺术颇具特色。演员常把夸张的动作和节奏用于喜剧场面，让角色的身份和性格在亮相时便能显现。','opera','/images/heritage/heritage-38.jpg'),
(39,'花鼓戏（长沙花鼓戏）','表演','湖南 · 长沙','从地方小戏发展而来，用方言唱日常故事。','长沙花鼓戏在湖南中部一带流传，唱腔吸收地方民歌等音乐素材。早期剧目多围绕劳动和生活场景，表演常凭简短的唱答和动作塑造鲜活人物。','opera','/images/heritage/heritage-39.jpg'),
(40,'茂腔','表演','山东 · 高密','唱句末尾的腔调转折，让地方声腔容易辨认。','茂腔流传于山东胶东等地，曲调与当地民间音乐关系密切。唱词多贴近日常语言，听唱段时可留意拖腔怎样承接末尾字音并表现人物心绪。','opera','/images/heritage/heritage-40.jpg'),
(41,'赣剧','表演','江西 · 南昌','高腔、昆腔和弹腔等在同一剧种中保有各自特色。','赣剧形成于江西的地方戏曲传承，包含多种声腔。不同声腔在旋律、节奏和伴奏方式上各有特点，演员可借此表现剧情的张弛和人物的情感变化。','opera','/images/heritage/heritage-41.jpg'),
(42,'木偶戏（泉州提线木偶戏）','表演','福建 · 泉州','艺人在上方牵线，让木偶抬手、作揖与行走。','泉州提线木偶戏的木偶以细线连接头部和肢体，艺人通过线的拉放控制动作，配合唱腔与伴奏演戏。观众可以留意木偶转身时头、身与步伐的协调。','shadow','/images/heritage/heritage-42.jpg'),
(43,'木偶戏（漳州布袋木偶戏）','表演','福建 · 漳州','手伸入偶身，用指掌完成转头、举手和武打。','漳州布袋木偶戏也称掌中木偶戏。艺人将手伸入布袋式偶身，以手指和手掌操纵木偶的头和双臂，借助灵活的动作呈现人物交锋与舞台笑料。','shadow','/images/heritage/heritage-43.jpg'),
(44,'藏戏（拉萨觉木隆）','表演','西藏 · 拉萨','角色戴上面具，在唱、念和舞步之间展开故事。','藏戏结合歌唱、舞蹈和叙事，面具是许多剧目用来识别角色的元素。演出可见于节庆场合。表演中，集体舞步与角色唱段共同组织故事的节奏。','opera','/images/heritage/heritage-44.jpg'),
(45,'侗族大歌','音乐','贵州 · 黎平','多声部相互应和，歌声有时模仿山间虫鸟。','侗族大歌通常由歌队共同演唱，多声部在没有乐器伴奏的情况下交织。除了自然声响，歌词也可讲述生活经验与人际往来。听唱时可辨认低声部与高声部如何配合。','guqin','/images/heritage/heritage-45.jpg'),
(46,'南音','音乐','福建 · 泉州','洞箫与横抱的琵琶伴着闽南语慢唱。','南音流传于闽南，演唱和器乐传统并存。琵琶、洞箫、二弦、三弦等可参与合奏。聆听时可留意各件乐器在慢速曲调中如何相互衬托。','guqin','/images/heritage/heritage-46.jpg'),
(47,'西安鼓乐','音乐','陕西 · 西安','吹管与打击乐交错，既可行进演奏，也有坐奏形式。','西安鼓乐在西安及周边流传，由多件吹管和打击乐器配合。不同演奏场合会采用不同的编制和曲目，锣鼓的节奏能够和管乐旋律组成层次。','guqin','/images/heritage/heritage-47.jpg'),
(48,'江南丝竹','音乐','上海','几件乐器共奏一支曲调，各自添入细小变化。','江南丝竹是江南地区的器乐合奏，常用二胡、笛、箫、琵琶等乐器。演奏者围绕共同曲调加花、衔接，使各声部既能听出同一旋律，也保有各自的细节。','guqin','/images/heritage/heritage-48.jpg'),
(49,'广东音乐','音乐','广东 · 广州','高胡带出清亮的旋律，其他乐器在旁衬托。','广东音乐在珠江三角洲一带流传，是具有岭南特色的器乐合奏传统。近代常以高胡担任主奏，配以扬琴等乐器。不同乐器可用滑音或加花丰富曲调。','guqin','/images/heritage/heritage-49.jpg'),
(50,'蒙古族长调民歌（乌珠穆沁长调）','音乐','内蒙古 · 西乌珠穆沁旗','拉长音节并加上装饰音，让旋律舒展开来。','长调民歌在蒙古族的礼俗与生活中传唱，旋律常以悠长的拖腔表现宽广的音域。演唱者可以在一个音节上运用多处转折，听来具有舒展的时间感。','guqin','/images/heritage/heritage-50.jpg'),
(51,'蒙古族呼麦','音乐','内蒙古','同一位歌者同时发出低沉基音和清晰泛音。','呼麦以独特的发声和共鸣方式，使同一位演唱者的发声呈现出可分辨的多个音高。低音为声音铺底，高处的泛音可以组合成旋律，形成鲜明的声响层次。','guqin','/images/heritage/heritage-51.jpg'),
(52,'新疆维吾尔木卡姆艺术（十二木卡姆）','音乐','新疆','十二套大型乐曲把歌唱、器乐和舞蹈连在一起。','十二木卡姆是新疆维吾尔木卡姆的主要类型之一。每套木卡姆由多个部分组成，演出结合独唱、合唱、器乐和舞蹈。聆听时可以留意音乐从舒缓段落转入歌舞段落时节拍的变化。','guqin','/images/heritage/heritage-52.jpg'),
(53,'花儿（莲花山花儿会）','音乐','甘肃 · 康乐','歌手在山间聚会，以民歌轮流唱答。','花儿是西北地区多民族传唱的民歌。莲花山花儿会上，歌手按流传的曲调和格式组织歌词，现场唱答是交流的一种方式，内容可涉及劳动、生活与情感。','guqin','/images/heritage/heritage-53.jpg'),
(54,'陕北民歌（信天游）','音乐','陕西 · 延安','两句唱词一呼一应，旋律在高低之间展开。','信天游是陕北民歌的重要形式，常以两句构成一段，首句可借景或取物起兴，次句转入要表达的情感。演唱时的拖腔和音程变化，使简短的语言有较大的伸展空间。','guqin','/images/heritage/heritage-54.jpg'),
(55,'潮州音乐','音乐','广东 · 潮州','弦诗、细乐和锣鼓等不同合奏形式各有音色。','潮州音乐在潮汕地区流传，有弦诗乐、细乐、锣鼓乐等表演形式。乐手根据场合组合乐器，并借装饰音和节奏变化表现同一曲调的不同风格。','guqin','/images/heritage/heritage-55.jpg'),
(56,'舟山锣鼓','音乐','浙江 · 舟山','锣、鼓、钹与吹管呼应，形成鲜明的节奏起落。','舟山锣鼓是舟山地区流传的民间合奏，常见于当地节庆等集体活动。演奏时，不同大小的锣鼓以各自的节奏交替或重叠，呈现强弱和疏密的变化。','guqin','/images/heritage/heritage-56.jpg');

-- 为已导入但尚未填写封面的 7–56 号条目补齐默认封面路径，保留已有非空值。
UPDATE heritage
SET cover_url = CONCAT('/images/heritage/heritage-', LPAD(id, 2, '0'), '.jpg')
WHERE id BETWEEN 7 AND 56 AND cover_url IS NULL;

-- 工坊和展馆条目的文字、来源和入口随新记录一起写入。旧库已有同 ID 时保留整条原记录。
INSERT IGNORE INTO heritage
  (id, title, category, region, summary, description, art_key, cover_url, features, background, sources, experiences)
VALUES
  (57, '白族扎染技艺', '工艺', '云南 · 大理',
   '一针一线扎起白布，入靛染蓝，拆线见花。',
   '在大理周城，白族手艺人先在白布上描出花样，沿着纹样缝扎，再把布浸入染缸。扎紧的地方不容易染上蓝色。拆开线结，原先藏在褶皱里的白色就成了花纹。',
   'tie_dye', NULL,
   '扎染常用植物蓝靛。线结的松紧、布料的叠法都会影响染液渗入的深浅。展开布面时，可以留意花纹边缘由蓝到白的过渡。',
   '扎染古称“绞缬”。云南大理周城村以手工织染闻名，花草等自然形态常出现在当地的扎染纹样中。',
   CAST('[{"title":"中国非物质文化遗产网 · Ⅷ-26 · 2006","url":"https://www.ihchina.cn/project_details/14304.html"}]' AS JSON),
   CAST('[{"type":"drawing","assetId":"tie_dye"}]' AS JSON)),
  (58, '木活字印刷技术', '工艺', '浙江 · 瑞安',
   '一字一块木，排成一页，印完再拆开。',
   '在瑞安东源村，谱师从字盘中捡出需要的木活字，逐行排成书版。校对后刷墨、覆纸、刷印，揭开纸张，一页宗谱便有了清晰的字迹。',
   'wood_type', NULL,
   '工匠把木料制成字模，逐字书写、雕刻。每个字都能单独取放，印完一页，拆下的字还可以用来排下一页。',
   '东源村的木活字印刷与编修宗谱相伴。当地把用木活字编印宗谱的手艺称作“梓辑”。',
   CAST('[{"title":"中国非物质文化遗产网 · Ⅷ-135 · 2008","url":"https://www.ihchina.cn/project_details/14566.html"},{"title":"中国活字印刷术资源采集成果 · 概述篇","url":"https://www.ihchina.cn/project_details/28312"}]' AS JSON),
   CAST('[{"type":"drawing","assetId":"wood_type"}]' AS JSON)),
  (59, '北京雕漆技艺', '工艺', '北京',
   '层层髹漆，待漆层积厚，再下刀雕出起伏的纹样。',
   '北京雕漆的花纹藏在一层层漆里。工匠在器物的胎体上反复涂刷天然漆，积出足够的厚度，再用刀刻出图案。转动展馆里的乾隆雕漆龙纹盒，看看光线掠过盒盖时，龙纹与底纹之间有哪些高低变化。',
   'carved_lacquer', NULL,
   '髹漆是把漆涂在器物表面。漆层积得越厚，雕刻时可利用的深度就越大。细看纹样的边缘，可以辨认出刀刻留下的转折。',
   '元、明、清三代，南北各地的雕漆技法在北京交融。1904 年，萧乐安和李茂隆在北京开办雕漆作坊“继古斋”。',
   CAST('[{"title":"中国非物质文化遗产网 · Ⅷ-50 · 2006","url":"https://www.ihchina.cn/project_details/14357.html"}]' AS JSON),
   CAST('[{"type":"viewer","assetId":"qianlong-carved-lacquer-box"}]' AS JSON));

-- 补齐非遗详情扩展字段（仅填充 NULL，保留已有人工编辑值）。
UPDATE heritage SET features = COALESCE(features, '艺人隔着幕布操纵影偶，灯光把形象投在幕上，配合唱腔和乐器讲述故事。'), background = COALESCE(background, '流传于陕西 · 华县等地，2011 年列入联合国教科文组织人类非物质文化遗产代表作名录。皮影戏以兽皮或纸板制成的影偶为主角。'), sources = COALESCE(sources, CAST('[]' AS JSON)), experiences = COALESCE(experiences, CAST('[{"type":"stage","assetId":"shadow-figure"},{"type":"viewer","assetId":"shadow-figure"}]' AS JSON)) WHERE id = 1;
UPDATE heritage SET features = COALESCE(features, '织造时，拽花工在织机上方提起经线，织手在下方按纹样配色穿梭，两人配合才能完成复杂图案。'), background = COALESCE(background, '南京云锦属工艺类传统非物质文化遗产，代表地区为江苏 · 南京。南京云锦以色彩层次丰富、纹样庄重著称。'), sources = COALESCE(sources, CAST('[]' AS JSON)), experiences = COALESCE(experiences, CAST('[]' AS JSON)) WHERE id = 2;
UPDATE heritage SET features = COALESCE(features, '戏曲脸谱、门神和花鸟都是常见题材。'), background = COALESCE(background, '蔚县剪纸属工艺类传统非物质文化遗产，代表地区为河北 · 蔚县。蔚县剪纸常使用薄宣纸，艺人先用刻刀镂刻图样，再点染色彩。'), sources = COALESCE(sources, CAST('[]' AS JSON)), experiences = COALESCE(experiences, CAST('[{"type":"drawing","assetId":"paper_cut"}]' AS JSON)) WHERE id = 3;
UPDATE heritage SET features = COALESCE(features, '《牡丹亭》中的《游园》《惊梦》是常见的舞台折子。'), background = COALESCE(background, '昆曲属表演类传统非物质文化遗产，代表地区为江苏 · 昆山。昆曲源于昆山一带，唱腔细腻舒展，讲究字音、行腔和身段之间的配合。'), sources = COALESCE(sources, CAST('[]' AS JSON)), experiences = COALESCE(experiences, CAST('[]' AS JSON)) WHERE id = 4;
UPDATE heritage SET features = COALESCE(features, '以青花瓷为例，纹样绘在坯体上，罩以透明釉后烧制。'), background = COALESCE(background, '景德镇手工制瓷属工艺类传统非物质文化遗产，代表地区为江西 · 景德镇。手工制瓷包括制泥、拉坯、修坯、绘画、施釉与烧成等工序。'), sources = COALESCE(sources, CAST('[]' AS JSON)), experiences = COALESCE(experiences, CAST('[{"type":"viewer","assetId":"kangxi-blue-white-vase"}]' AS JSON)) WHERE id = 5;
UPDATE heritage SET features = COALESCE(features, '散音直接拨弦，按音由左手按住琴弦后奏出，泛音则通过轻触特定位置取得清亮音色。'), background = COALESCE(background, '古琴艺术属音乐类传统非物质文化遗产，代表地区为中国 · 多地。古琴常用散音、按音和泛音三类音色。'), sources = COALESCE(sources, CAST('[]' AS JSON)), experiences = COALESCE(experiences, CAST('[{"type":"viewer","assetId":"met-prince-lu-guqin"}]' AS JSON)) WHERE id = 6;
UPDATE heritage SET features = COALESCE(features, '绣工根据画面的明暗和质感调整针脚方向与丝线粗细。'), background = COALESCE(background, '苏绣属工艺类国家级非物质文化遗产代表性项目（名录编号与年份：Ⅶ-18 · 2006，申报地区或单位：江苏省苏州市）。苏绣常以丝线表现花鸟、人物与山水。'), sources = COALESCE(sources, CAST('[{"title":"中国非物质文化遗产网 · Ⅶ-18 · 2006","url":"https://www.ihchina.cn/project_details/13978.html"}]' AS JSON)), experiences = COALESCE(experiences, CAST('[]' AS JSON)) WHERE id = 7;
UPDATE heritage SET features = COALESCE(features, '绣工让不同深浅的丝线交错衔接，使毛发既能看出根根线条，又有整体的明暗变化。'), background = COALESCE(background, '湘绣属工艺类国家级非物质文化遗产代表性项目（名录编号与年份：Ⅶ-19 · 2006，申报地区或单位：湖南省长沙市）。湘绣讲究以针线表现对象的质感，狮虎题材尤其有代表性。'), sources = COALESCE(sources, CAST('[{"title":"中国非物质文化遗产网 · Ⅶ-19 · 2006","url":"https://www.ihchina.cn/project_details/13982.html"}]' AS JSON)), experiences = COALESCE(experiences, CAST('[]' AS JSON)) WHERE id = 8;
UPDATE heritage SET features = COALESCE(features, '绣工会随对象的形态改变针脚的长短和方向，让平面的绣面呈现层次。'), background = COALESCE(background, '蜀绣属工艺类国家级非物质文化遗产代表性项目（名录编号与年份：Ⅶ-21 · 2006，申报地区或单位：四川省成都市）。蜀绣在成都一带流传，常见花鸟、鱼虫等题材，也用于服饰和屏风。'), sources = COALESCE(sources, CAST('[{"title":"中国非物质文化遗产网 · Ⅶ-21 · 2006","url":"https://www.ihchina.cn/project_details/13985.html"}]' AS JSON)), experiences = COALESCE(experiences, CAST('[]' AS JSON)) WHERE id = 9;
UPDATE heritage SET features = COALESCE(features, '绣面常以花鸟组织繁密的构图，借助丝线的色泽和针脚的走向表现羽毛、枝叶与花瓣。'), background = COALESCE(background, '粤绣（广绣）属工艺类国家级非物质文化遗产代表性项目（名录编号与年份：Ⅶ-20 · 2006，申报地区或单位：广东省广州市）。广绣是粤绣的一支，常用于陈设、服饰等织物。'), sources = COALESCE(sources, CAST('[{"title":"中国非物质文化遗产网 · Ⅶ-20 · 2006","url":"https://www.ihchina.cn/project_details/13983.html"}]' AS JSON)), experiences = COALESCE(experiences, CAST('[]' AS JSON)) WHERE id = 10;
UPDATE heritage SET features = COALESCE(features, '经线贯穿织面，织工用装有各色纬线的小梭在相应区域往返，分块织成纹样。'), background = COALESCE(background, '苏州缂丝织造技艺属工艺类国家级非物质文化遗产代表性项目（名录编号与年份：Ⅷ-15 · 2006，申报地区或单位：江苏省苏州市）。缂丝采用通经断纬的织造方式。'), sources = COALESCE(sources, CAST('[{"title":"中国非物质文化遗产网 · Ⅷ-15 · 2006","url":"https://www.ihchina.cn/project_details/19978.html"}]' AS JSON)), experiences = COALESCE(experiences, CAST('[]' AS JSON)) WHERE id = 11;
UPDATE heritage SET features = COALESCE(features, '织工在织机上安排各组丝线的交织次序，使花纹和底色同步生成。'), background = COALESCE(background, '蜀锦织造技艺属工艺类国家级非物质文化遗产代表性项目（名录编号与年份：Ⅷ-16 · 2006，申报地区或单位：四川省成都市）。蜀锦是成都一带的传统丝织品。'), sources = COALESCE(sources, CAST('[{"title":"中国非物质文化遗产网 · Ⅷ-16 · 2006","url":"https://www.ihchina.cn/project_details/14280.html"}]' AS JSON)), experiences = COALESCE(experiences, CAST('[]' AS JSON)) WHERE id = 12;
UPDATE heritage SET features = COALESCE(features, '粉青、梅子青是有代表性的釉色。'), background = COALESCE(background, '龙泉青瓷烧制技艺属工艺类国家级非物质文化遗产代表性项目（名录编号与年份：Ⅷ-9 · 2006，申报地区或单位：浙江省龙泉市）。龙泉青瓷要经过制坯、施釉和烧成等环节。'), sources = COALESCE(sources, CAST('[{"title":"中国非物质文化遗产网 · Ⅷ-9 · 2006","url":"https://www.ihchina.cn/project_details/20103.html"}]' AS JSON)), experiences = COALESCE(experiences, CAST('[]' AS JSON)) WHERE id = 13;
UPDATE heritage SET features = COALESCE(features, '匠人先完成造型与细部，再经烧制让坯体和釉面呈现温润的白色。'), background = COALESCE(background, '德化瓷烧制技艺属工艺类国家级非物质文化遗产代表性项目（名录编号与年份：Ⅷ-11 · 2006，申报地区或单位：福建省德化县）。德化制瓷以白瓷见长，瓷塑是其代表性作品之一。'), sources = COALESCE(sources, CAST('[{"title":"中国非物质文化遗产网 · Ⅷ-11 · 2006","url":"https://www.ihchina.cn/project_details/14274.html"}]' AS JSON)), experiences = COALESCE(experiences, CAST('[]' AS JSON)) WHERE id = 14;
UPDATE heritage SET features = COALESCE(features, '制作紫砂壶时，传统手工成型常用拍打身筒或镶接泥片等方法，匠人再装接壶嘴、壶把并修整接缝。'), background = COALESCE(background, '宜兴紫砂陶制作技艺属工艺类国家级非物质文化遗产代表性项目（名录编号与年份：Ⅷ-1 · 2006，申报地区或单位：江苏省宜兴市）。宜兴紫砂以当地紫砂泥为原料。'), sources = COALESCE(sources, CAST('[{"title":"中国非物质文化遗产网 · Ⅷ-1 · 2006","url":"https://www.ihchina.cn/project_details/14261.html"}]' AS JSON)), experiences = COALESCE(experiences, CAST('[]' AS JSON)) WHERE id = 15;
UPDATE heritage SET features = COALESCE(features, '大阿福是常见的形象，手捏戏文则以戏曲人物为题材，用姿态和衣饰表现角色。'), background = COALESCE(background, '泥塑（惠山泥人）属工艺类国家级非物质文化遗产代表性项目（名录编号与年份：Ⅶ-47 · 2006，申报地区或单位：江苏省无锡市）。惠山泥人有以模具成型为主的粗货，也有手工捏塑的细货。'), sources = COALESCE(sources, CAST('[{"title":"中国非物质文化遗产网 · Ⅶ-47 · 2006","url":"https://www.ihchina.cn/project_details/14041.html"}]' AS JSON)), experiences = COALESCE(experiences, CAST('[]' AS JSON)) WHERE id = 16;
UPDATE heritage SET features = COALESCE(features, '创作者先用泥塑造身体、衣褶与表情，再施彩突出特征，一组泥塑也能通过人物之间的动作讲述情节。'), background = COALESCE(background, '泥塑（天津泥人张）属工艺类国家级非物质文化遗产代表性项目（名录编号与年份：Ⅶ-47 · 2006，申报地区或单位：天津市）。天津泥人张以着色泥塑见长，题材包括市井人物、风俗和故事。'), sources = COALESCE(sources, CAST('[{"title":"中国非物质文化遗产网 · Ⅶ-47 · 2006","url":"https://www.ihchina.cn/project_details/14039.html"}]' AS JSON)), experiences = COALESCE(experiences, CAST('[]' AS JSON)) WHERE id = 17;
UPDATE heritage SET features = COALESCE(features, '画面线条经过刻版和印制，人物面部等细节再由画工着色。'), background = COALESCE(background, '杨柳青木版年画属工艺类国家级非物质文化遗产代表性项目（名录编号与年份：Ⅶ-1 · 2006，申报地区或单位：天津市）。杨柳青年画把木版印刷与手工彩绘结合起来。'), sources = COALESCE(sources, CAST('[{"title":"中国非物质文化遗产网 · Ⅶ-1 · 2006","url":"https://www.ihchina.cn/project_details/13899.html"}]' AS JSON)), experiences = COALESCE(experiences, CAST('[]' AS JSON)) WHERE id = 18;
UPDATE heritage SET features = COALESCE(features, '画工先把线稿和各色区域分配到不同版面，再逐次对准印刷。'), background = COALESCE(background, '桃花坞木版年画属工艺类国家级非物质文化遗产代表性项目（名录编号与年份：Ⅶ-3 · 2006，申报地区或单位：江苏省苏州市）。桃花坞木版年画以木版套色印刷为主要手段。'), sources = COALESCE(sources, CAST('[{"title":"中国非物质文化遗产网 · Ⅶ-3 · 2006","url":"https://www.ihchina.cn/project_details/13902.html"}]' AS JSON)), experiences = COALESCE(experiences, CAST('[]' AS JSON)) WHERE id = 19;
UPDATE heritage SET features = COALESCE(features, '印制时利用线版和色版形成轮廓与色块，明快的配色便于在门墙等日常张贴场景中辨识画面。'), background = COALESCE(background, '武强木版年画属工艺类国家级非物质文化遗产代表性项目（名录编号与年份：Ⅶ-2 · 2006，申报地区或单位：河北省武强县）。武强木版年画以木版印制，常见门神、戏曲故事等题材。'), sources = COALESCE(sources, CAST('[{"title":"中国非物质文化遗产网 · Ⅶ-2 · 2006","url":"https://www.ihchina.cn/project_details/13901.html"}]' AS JSON)), experiences = COALESCE(experiences, CAST('[]' AS JSON)) WHERE id = 20;
UPDATE heritage SET features = COALESCE(features, '墨模可在墨锭表面留下纹样或文字。'), background = COALESCE(background, '徽墨制作技艺属工艺类国家级非物质文化遗产代表性项目（名录编号与年份：Ⅷ-73 · 2006，申报地区或单位：安徽省绩溪县）。徽墨以烟料和胶等为原料，经过和料、捶捣、入模与晾干等工序制成。'), sources = COALESCE(sources, CAST('[{"title":"中国非物质文化遗产网 · Ⅷ-73 · 2006","url":"https://www.ihchina.cn/project_details/14398.html"}]' AS JSON)), experiences = COALESCE(experiences, CAST('[]' AS JSON)) WHERE id = 21;
UPDATE heritage SET features = COALESCE(features, '捞纸时，纸帘从浆水中带出一层纤维，操作的节奏影响纸张的均匀程度。'), background = COALESCE(background, '宣纸制作技艺属工艺类国家级非物质文化遗产代表性项目（名录编号与年份：Ⅷ-65 · 2006，申报地区或单位：安徽省泾县）。宣纸制作要将青檀树皮和沙田稻草分别处理成浆，再经捞纸、压榨和晒纸等环节成纸。'), sources = COALESCE(sources, CAST('[{"title":"中国非物质文化遗产网 · Ⅷ-65 · 2006","url":"https://www.ihchina.cn/project_details/19637.html"}]' AS JSON)), experiences = COALESCE(experiences, CAST('[]' AS JSON)) WHERE id = 22;
UPDATE heritage SET features = COALESCE(features, '工匠根据石料形状和纹理安排砚面，经过雕琢与打磨形成用于研墨、蓄墨的部位。'), background = COALESCE(background, '歙砚制作技艺属工艺类国家级非物质文化遗产代表性项目（名录编号与年份：Ⅷ-74 · 2006，申报地区或单位：江西省婺源县）。歙砚使用歙石制成，婺源是相关砚石产地和申报地区之一。'), sources = COALESCE(sources, CAST('[{"title":"中国非物质文化遗产网 · Ⅷ-74 · 2006","url":"https://www.ihchina.cn/project_details/14401.html"}]' AS JSON)), experiences = COALESCE(experiences, CAST('[]' AS JSON)) WHERE id = 23;
UPDATE heritage SET features = COALESCE(features, '匠人要兼顾石材的天然纹理和实用需要，安排研墨的平面与蓄墨的位置，并可利用石料原有的花纹组织装饰。'), background = COALESCE(background, '端砚制作技艺属工艺类国家级非物质文化遗产代表性项目（名录编号与年份：Ⅷ-75 · 2006，申报地区或单位：广东省肇庆市）。端砚制作包括选石、设计、雕刻与打磨。'), sources = COALESCE(sources, CAST('[{"title":"中国非物质文化遗产网 · Ⅷ-75 · 2006","url":"https://www.ihchina.cn/project_details/19604.html"}]' AS JSON)), experiences = COALESCE(experiences, CAST('[]' AS JSON)) WHERE id = 24;
UPDATE heritage SET features = COALESCE(features, '匠人在铜胎上以细铜丝围出图案，再填入珐琅釉料，经烧制、补釉、打磨等工序完成。'), background = COALESCE(background, '景泰蓝制作技艺属工艺类国家级非物质文化遗产代表性项目（名录编号与年份：Ⅷ-43 · 2006，申报地区或单位：北京市崇文区）。景泰蓝也称铜胎掐丝珐琅。'), sources = COALESCE(sources, CAST('[{"title":"中国非物质文化遗产网 · Ⅷ-43 · 2006","url":"https://www.ihchina.cn/project_details/14341.html"}]' AS JSON)), experiences = COALESCE(experiences, CAST('[{"type":"viewer","assetId":"fitzwilliam-cloisonne-censer"}]' AS JSON)) WHERE id = 25;
UPDATE heritage SET features = COALESCE(features, '匠人继续在壳体上髹漆、研磨和装饰，使器身兼有轻便的特点与细致的表面效果。'), background = COALESCE(background, '福州脱胎漆器髹饰技艺属工艺类国家级非物质文化遗产代表性项目（名录编号与年份：Ⅷ-54 · 2006，申报地区或单位：福建省福州市）。传统脱胎工艺先制内胎，再糊布上漆，待漆布层成形后脱去内胎。'), sources = COALESCE(sources, CAST('[{"title":"中国非物质文化遗产网 · Ⅷ-54 · 2006","url":"https://www.ihchina.cn/project_details/14362.html"}]' AS JSON)), experiences = COALESCE(experiences, CAST('[]' AS JSON)) WHERE id = 26;
UPDATE heritage SET features = COALESCE(features, '匠人在同一块木板上控制雕刻的深浅，使花木、人物和景物在有限的厚度中呈现空间关系。'), background = COALESCE(background, '东阳木雕属工艺类国家级非物质文化遗产代表性项目（名录编号与年份：Ⅶ-43 · 2006，申报地区或单位：浙江省东阳市）。东阳木雕常用于建筑和家具装饰，平面浮雕是其常见形式。'), sources = COALESCE(sources, CAST('[{"title":"中国非物质文化遗产网 · Ⅶ-43 · 2006","url":"https://www.ihchina.cn/project_details/14026.html"}]' AS JSON)), experiences = COALESCE(experiences, CAST('[]' AS JSON)) WHERE id = 27;
UPDATE heritage SET features = COALESCE(features, '匠人利用砖面刻出不同深浅的纹样，并把多块砖组合成更大的画面。'), background = COALESCE(background, '临夏砖雕属工艺类国家级非物质文化遗产代表性项目（名录编号与年份：Ⅶ-38 · 2006，申报地区或单位：甘肃省临夏县）。临夏砖雕可用于照壁、门楼等部位。'), sources = COALESCE(sources, CAST('[{"title":"中国非物质文化遗产网 · Ⅶ-38 · 2006","url":"https://www.ihchina.cn/project_details/14016.html"}]' AS JSON)), experiences = COALESCE(experiences, CAST('[]' AS JSON)) WHERE id = 28;
UPDATE heritage SET features = COALESCE(features, '行当各有表演方式。'), background = COALESCE(background, '京剧属表演类国家级非物质文化遗产代表性项目（名录编号与年份：Ⅳ-28 · 2006，申报地区或单位：北京市）。京剧表演将唱、念、做、打融入角色塑造，常用西皮、二黄等声腔。'), sources = COALESCE(sources, CAST('[{"title":"中国非物质文化遗产网 · Ⅳ-28 · 2006","url":"https://www.ihchina.cn/project_details/13201.html"}]' AS JSON)), experiences = COALESCE(experiences, CAST('[]' AS JSON)) WHERE id = 29;
UPDATE heritage SET features = COALESCE(features, '曲调和表演细腻，许多剧目重视人物情感。'), background = COALESCE(background, '越剧属表演类国家级非物质文化遗产代表性项目（名录编号与年份：Ⅳ-53 · 2006，申报地区或单位：浙江省）。越剧发源于浙江嵊州一带，后来在上海等地发展。'), sources = COALESCE(sources, CAST('[{"title":"中国非物质文化遗产网 · Ⅳ-53 · 2006","url":"https://www.ihchina.cn/project_details/13267.html"}]' AS JSON)), experiences = COALESCE(experiences, CAST('[]' AS JSON)) WHERE id = 30;
UPDATE heritage SET features = COALESCE(features, '《天仙配》等剧目运用独唱和对唱讲述故事。'), background = COALESCE(background, '黄梅戏属表演类国家级非物质文化遗产代表性项目（名录编号与年份：Ⅳ-60 · 2006，申报地区或单位：安徽省安庆市）。黄梅戏在安庆一带形成并发展，曲调与地方民歌有密切联系。'), sources = COALESCE(sources, CAST('[{"title":"中国非物质文化遗产网 · Ⅳ-60 · 2006","url":"https://www.ihchina.cn/project_details/13280.html"}]' AS JSON)), experiences = COALESCE(experiences, CAST('[]' AS JSON)) WHERE id = 31;
UPDATE heritage SET features = COALESCE(features, '不同唱腔板式能配合紧张叙事或舒缓抒情，表演也会利用念白、动作和锣鼓变化推动情节。'), background = COALESCE(background, '豫剧属表演类国家级非物质文化遗产代表性项目（名录编号与年份：Ⅳ-23 · 2006，申报地区或单位：河南省）。豫剧属于梆子声腔系统，在河南广泛流传。'), sources = COALESCE(sources, CAST('[{"title":"中国非物质文化遗产网 · Ⅳ-23 · 2006","url":"https://www.ihchina.cn/project_details/13186.html"}]' AS JSON)), experiences = COALESCE(experiences, CAST('[]' AS JSON)) WHERE id = 32;
UPDATE heritage SET features = COALESCE(features, '不同剧目可使用多种曲调和伴奏方式。'), background = COALESCE(background, '粤剧属表演类国家级非物质文化遗产代表性项目（名录编号与年份：Ⅳ-36 · 2006，申报地区或单位：广东省文化厅）。粤剧流传于广东等地，演出结合唱念、身段及武打。'), sources = COALESCE(sources, CAST('[{"title":"中国非物质文化遗产网 · Ⅳ-36 · 2006","url":"https://www.ihchina.cn/project_details/13222.html"}]' AS JSON)), experiences = COALESCE(experiences, CAST('[]' AS JSON)) WHERE id = 33;
UPDATE heritage SET features = COALESCE(features, '高腔表演常以锣鼓配合，并借帮腔回应台上人物的演唱，形成独唱和集体声音之间的呼应。'), background = COALESCE(background, '川剧属表演类国家级非物质文化遗产代表性项目（名录编号与年份：Ⅳ-12 · 2006，申报地区或单位：四川省）。川剧汇集高腔、昆腔、胡琴、弹戏和灯调等声腔。'), sources = COALESCE(sources, CAST('[{"title":"中国非物质文化遗产网 · Ⅳ-12 · 2006","url":"https://www.ihchina.cn/project_details/13161.html"}]' AS JSON)), experiences = COALESCE(experiences, CAST('[]' AS JSON)) WHERE id = 34;
UPDATE heritage SET features = COALESCE(features, '旋律可借不同唱调和节奏表现欢快、悲壮等情绪。'), background = COALESCE(background, '秦腔属表演类国家级非物质文化遗产代表性项目（名录编号与年份：Ⅳ-16 · 2006，申报地区或单位：陕西省）。秦腔在西北地区流传，板胡是常见伴奏乐器。'), sources = COALESCE(sources, CAST('[{"title":"中国非物质文化遗产网 · Ⅳ-16 · 2006","url":"https://www.ihchina.cn/project_details/13165.html"}]' AS JSON)), experiences = COALESCE(experiences, CAST('[]' AS JSON)) WHERE id = 35;
UPDATE heritage SET features = COALESCE(features, '其唱腔和语言贴近生活，许多剧目通过人物对话和唱段展开家庭或社会故事。'), background = COALESCE(background, '评剧属表演类国家级非物质文化遗产代表性项目（名录编号与年份：Ⅳ-51 · 2006，申报地区或单位：河北省滦南县）。评剧与冀东地区的莲花落等民间表演有关，后来逐步发展为成熟剧种。'), sources = COALESCE(sources, CAST('[{"title":"中国非物质文化遗产网 · Ⅳ-51 · 2006","url":"https://www.ihchina.cn/project_details/13257.html"}]' AS JSON)), experiences = COALESCE(experiences, CAST('[]' AS JSON)) WHERE id = 36;
UPDATE heritage SET features = COALESCE(features, '欣赏时可观察演员如何用细小的脚步、手势和身体重心变化交代人物动作。'), background = COALESCE(background, '梨园戏属表演类国家级非物质文化遗产代表性项目（名录编号与年份：Ⅳ-2 · 2006，申报地区或单位：福建省泉州市）。梨园戏流传于闽南，演出使用当地语言，保留了富有特色的传统程式。'), sources = COALESCE(sources, CAST('[{"title":"中国非物质文化遗产网 · Ⅳ-2 · 2006","url":"https://www.ihchina.cn/project_details/13140.html"}]' AS JSON)), experiences = COALESCE(experiences, CAST('[]' AS JSON)) WHERE id = 37;
UPDATE heritage SET features = COALESCE(features, '演员常把夸张的动作和节奏用于喜剧场面，让角色的身份和性格在亮相时便能显现。'), background = COALESCE(background, '高甲戏属表演类国家级非物质文化遗产代表性项目（名录编号与年份：Ⅳ-48 · 2006，申报地区或单位：福建省泉州市）。高甲戏是闽南传统剧种，表演兼有文戏和武戏，丑角艺术颇具特色。'), sources = COALESCE(sources, CAST('[{"title":"中国非物质文化遗产网 · Ⅳ-48 · 2006","url":"https://www.ihchina.cn/project_details/13247.html"}]' AS JSON)), experiences = COALESCE(experiences, CAST('[]' AS JSON)) WHERE id = 38;
UPDATE heritage SET features = COALESCE(features, '早期剧目多围绕劳动和生活场景，表演常凭简短的唱答和动作塑造鲜活人物。'), background = COALESCE(background, '花鼓戏（长沙花鼓戏）属表演类国家级非物质文化遗产代表性项目（名录编号与年份：Ⅳ-112 · 2011，申报地区或单位：湖南省花鼓戏剧院）。长沙花鼓戏在湖南中部一带流传，唱腔吸收地方民歌等音乐素材。'), sources = COALESCE(sources, CAST('[{"title":"中国非物质文化遗产网 · Ⅳ-112 · 2011","url":"https://www.ihchina.cn/project_details/13504.html"}]' AS JSON)), experiences = COALESCE(experiences, CAST('[]' AS JSON)) WHERE id = 39;
UPDATE heritage SET features = COALESCE(features, '唱词多贴近日常语言，听唱段时可留意拖腔怎样承接末尾字音并表现人物心绪。'), background = COALESCE(background, '茂腔属表演类国家级非物质文化遗产代表性项目（名录编号与年份：Ⅳ-67 · 2006，申报地区或单位：山东省高密市）。茂腔流传于山东胶东等地，曲调与当地民间音乐关系密切。'), sources = COALESCE(sources, CAST('[{"title":"中国非物质文化遗产网 · Ⅳ-67 · 2006","url":"https://www.ihchina.cn/project_details/13300.html"}]' AS JSON)), experiences = COALESCE(experiences, CAST('[]' AS JSON)) WHERE id = 40;
UPDATE heritage SET features = COALESCE(features, '不同声腔在旋律、节奏和伴奏方式上各有特点，演员可借此表现剧情的张弛和人物的情感变化。'), background = COALESCE(background, '赣剧属表演类国家级非物质文化遗产代表性项目（名录编号与年份：Ⅳ-144 · 2011，申报地区或单位：江西省赣剧院）。赣剧形成于江西的地方戏曲传承，包含多种声腔。'), sources = COALESCE(sources, CAST('[{"title":"中国非物质文化遗产网 · Ⅳ-144 · 2011","url":"https://www.ihchina.cn/project_details/13558.html"}]' AS JSON)), experiences = COALESCE(experiences, CAST('[]' AS JSON)) WHERE id = 41;
UPDATE heritage SET features = COALESCE(features, '观众可以留意木偶转身时头、身与步伐的协调。'), background = COALESCE(background, '木偶戏（泉州提线木偶戏）属表演类国家级非物质文化遗产代表性项目（名录编号与年份：Ⅳ-92 · 2006，申报地区或单位：福建省泉州市）。泉州提线木偶戏的木偶以细线连接头部和肢体，艺人通过线的拉放控制动作，配合唱腔与伴奏演戏。'), sources = COALESCE(sources, CAST('[{"title":"中国非物质文化遗产网 · Ⅳ-92 · 2006","url":"https://www.ihchina.cn/project_details/13429.html"}]' AS JSON)), experiences = COALESCE(experiences, CAST('[]' AS JSON)) WHERE id = 42;
UPDATE heritage SET features = COALESCE(features, '艺人将手伸入布袋式偶身，以手指和手掌操纵木偶的头和双臂，借助灵活的动作呈现人物交锋与舞台笑料。'), background = COALESCE(background, '木偶戏（漳州布袋木偶戏）属表演类国家级非物质文化遗产代表性项目（名录编号与年份：Ⅳ-92 · 2006，申报地区或单位：福建省漳州市）。漳州布袋木偶戏也称掌中木偶戏。'), sources = COALESCE(sources, CAST('[{"title":"中国非物质文化遗产网 · Ⅳ-92 · 2006","url":"https://www.ihchina.cn/project_details/13431.html"}]' AS JSON)), experiences = COALESCE(experiences, CAST('[]' AS JSON)) WHERE id = 43;
UPDATE heritage SET features = COALESCE(features, '演出可见于节庆场合。'), background = COALESCE(background, '藏戏（拉萨觉木隆）属表演类国家级非物质文化遗产代表性项目（名录编号与年份：Ⅳ-80 · 2006，申报地区或单位：西藏自治区）。藏戏结合歌唱、舞蹈和叙事，面具是许多剧目用来识别角色的元素。'), sources = COALESCE(sources, CAST('[{"title":"中国非物质文化遗产网 · Ⅳ-80 · 2006","url":"https://www.ihchina.cn/project_details/13348.html"}]' AS JSON)), experiences = COALESCE(experiences, CAST('[]' AS JSON)) WHERE id = 44;
UPDATE heritage SET features = COALESCE(features, '除了自然声响，歌词也可讲述生活经验与人际往来。'), background = COALESCE(background, '侗族大歌属音乐类国家级非物质文化遗产代表性项目（名录编号与年份：Ⅱ-28 · 2006，申报地区或单位：贵州省黎平县）。侗族大歌通常由歌队共同演唱，多声部在没有乐器伴奏的情况下交织。'), sources = COALESCE(sources, CAST('[{"title":"中国非物质文化遗产网 · Ⅱ-28 · 2006","url":"https://www.ihchina.cn/project_details/12465.html"}]' AS JSON)), experiences = COALESCE(experiences, CAST('[]' AS JSON)) WHERE id = 45;
UPDATE heritage SET features = COALESCE(features, '琵琶、洞箫、二弦、三弦等可参与合奏。'), background = COALESCE(background, '南音属音乐类国家级非物质文化遗产代表性项目（名录编号与年份：Ⅱ-71 · 2006，申报地区或单位：福建省泉州市）。南音流传于闽南，演唱和器乐传统并存。'), sources = COALESCE(sources, CAST('[{"title":"中国非物质文化遗产网 · Ⅱ-71 · 2006","url":"https://www.ihchina.cn/project_details/12600.html"}]' AS JSON)), experiences = COALESCE(experiences, CAST('[]' AS JSON)) WHERE id = 46;
UPDATE heritage SET features = COALESCE(features, '不同演奏场合会采用不同的编制和曲目，锣鼓的节奏能够和管乐旋律组成层次。'), background = COALESCE(background, '西安鼓乐属音乐类国家级非物质文化遗产代表性项目（名录编号与年份：Ⅱ-61 · 2006，申报地区或单位：陕西省）。西安鼓乐在西安及周边流传，由多件吹管和打击乐器配合。'), sources = COALESCE(sources, CAST('[{"title":"中国非物质文化遗产网 · Ⅱ-61 · 2006","url":"https://www.ihchina.cn/project_details/12586.html"}]' AS JSON)), experiences = COALESCE(experiences, CAST('[]' AS JSON)) WHERE id = 47;
UPDATE heritage SET features = COALESCE(features, '演奏者围绕共同曲调加花、衔接，使各声部既能听出同一旋律，也保有各自的细节。'), background = COALESCE(background, '江南丝竹属音乐类国家级非物质文化遗产代表性项目（名录编号与年份：Ⅱ-40 · 2006，申报地区或单位：上海市）。江南丝竹是江南地区的器乐合奏，常用二胡、笛、箫、琵琶等乐器。'), sources = COALESCE(sources, CAST('[{"title":"中国非物质文化遗产网 · Ⅱ-40 · 2006","url":"https://www.ihchina.cn/project_details/12529.html"}]' AS JSON)), experiences = COALESCE(experiences, CAST('[]' AS JSON)) WHERE id = 48;
UPDATE heritage SET features = COALESCE(features, '近代常以高胡担任主奏，配以扬琴等乐器。'), background = COALESCE(background, '广东音乐属音乐类国家级非物质文化遗产代表性项目（名录编号与年份：Ⅱ-49 · 2006，申报地区或单位：广东省广州市）。广东音乐在珠江三角洲一带流传，是具有岭南特色的器乐合奏传统。'), sources = COALESCE(sources, CAST('[{"title":"中国非物质文化遗产网 · Ⅱ-49 · 2006","url":"https://www.ihchina.cn/project_details/12551.html"}]' AS JSON)), experiences = COALESCE(experiences, CAST('[]' AS JSON)) WHERE id = 49;
UPDATE heritage SET features = COALESCE(features, '演唱者可以在一个音节上运用多处转折，听来具有舒展的时间感。'), background = COALESCE(background, '蒙古族长调民歌（乌珠穆沁长调）属音乐类国家级非物质文化遗产代表性项目（名录编号与年份：Ⅱ-3 · 2021，申报地区或单位：内蒙古自治区锡林郭勒盟西乌珠穆沁旗）。长调民歌在蒙古族的礼俗与生活中传唱，旋律常以悠长的拖腔表现宽广的音域。'), sources = COALESCE(sources, CAST('[{"title":"中国非物质文化遗产网 · Ⅱ-3 · 2021","url":"https://www.ihchina.cn/project_details/23641.html"}]' AS JSON)), experiences = COALESCE(experiences, CAST('[]' AS JSON)) WHERE id = 50;
UPDATE heritage SET features = COALESCE(features, '低音为声音铺底，高处的泛音可以组合成旋律，形成鲜明的声响层次。'), background = COALESCE(background, '蒙古族呼麦属音乐类国家级非物质文化遗产代表性项目（名录编号与年份：Ⅱ-4 · 2006，申报地区或单位：内蒙古自治区）。呼麦以独特的发声和共鸣方式，使同一位演唱者的发声呈现出可分辨的多个音高。'), sources = COALESCE(sources, CAST('[{"title":"中国非物质文化遗产网 · Ⅱ-4 · 2006","url":"https://www.ihchina.cn/project_details/12414.html"}]' AS JSON)), experiences = COALESCE(experiences, CAST('[]' AS JSON)) WHERE id = 51;
UPDATE heritage SET features = COALESCE(features, '每套木卡姆由多个部分组成，演出结合独唱、合唱、器乐和舞蹈。'), background = COALESCE(background, '新疆维吾尔木卡姆艺术（十二木卡姆）属音乐类国家级非物质文化遗产代表性项目（名录编号与年份：Ⅱ-70 · 2006，申报地区或单位：新疆维吾尔自治区）。十二木卡姆是新疆维吾尔木卡姆的主要类型之一。'), sources = COALESCE(sources, CAST('[{"title":"中国非物质文化遗产网 · Ⅱ-70 · 2006","url":"https://www.ihchina.cn/project_details/12595.html"}]' AS JSON)), experiences = COALESCE(experiences, CAST('[]' AS JSON)) WHERE id = 52;
UPDATE heritage SET features = COALESCE(features, '莲花山花儿会上，歌手按流传的曲调和格式组织歌词，现场唱答是交流的一种方式，内容可涉及劳动、生活与情感。'), background = COALESCE(background, '花儿（莲花山花儿会）属音乐类国家级非物质文化遗产代表性项目（名录编号与年份：Ⅱ-20 · 2006，申报地区或单位：甘肃省康乐县）。花儿是西北地区多民族传唱的民歌。'), sources = COALESCE(sources, CAST('[{"title":"中国非物质文化遗产网 · Ⅱ-20 · 2006","url":"https://www.ihchina.cn/project_details/12436.html"}]' AS JSON)), experiences = COALESCE(experiences, CAST('[]' AS JSON)) WHERE id = 53;
UPDATE heritage SET features = COALESCE(features, '演唱时的拖腔和音程变化，使简短的语言有较大的伸展空间。'), background = COALESCE(background, '陕北民歌（信天游）属音乐类国家级非物质文化遗产代表性项目（名录编号与年份：Ⅱ-73 · 2008，申报地区或单位：陕西省延安市）。信天游是陕北民歌的重要形式，常以两句构成一段，首句可借景或取物起兴，次句转入要表达的情感。'), sources = COALESCE(sources, CAST('[{"title":"中国非物质文化遗产网 · Ⅱ-73 · 2008","url":"https://www.ihchina.cn/project_details/12602.html"}]' AS JSON)), experiences = COALESCE(experiences, CAST('[]' AS JSON)) WHERE id = 54;
UPDATE heritage SET features = COALESCE(features, '乐手根据场合组合乐器，并借装饰音和节奏变化表现同一曲调的不同风格。'), background = COALESCE(background, '潮州音乐属音乐类国家级非物质文化遗产代表性项目（名录编号与年份：Ⅱ-50 · 2006，申报地区或单位：广东省潮州市）。潮州音乐在潮汕地区流传，有弦诗乐、细乐、锣鼓乐等表演形式。'), sources = COALESCE(sources, CAST('[{"title":"中国非物质文化遗产网 · Ⅱ-50 · 2006","url":"https://www.ihchina.cn/project_details/12554.html"}]' AS JSON)), experiences = COALESCE(experiences, CAST('[]' AS JSON)) WHERE id = 55;
UPDATE heritage SET features = COALESCE(features, '演奏时，不同大小的锣鼓以各自的节奏交替或重叠，呈现强弱和疏密的变化。'), background = COALESCE(background, '舟山锣鼓属音乐类国家级非物质文化遗产代表性项目（名录编号与年份：Ⅱ-43 · 2006，申报地区或单位：浙江省舟山市）。舟山锣鼓是舟山地区流传的民间合奏，常见于当地节庆等集体活动。'), sources = COALESCE(sources, CAST('[{"title":"中国非物质文化遗产网 · Ⅱ-43 · 2006","url":"https://www.ihchina.cn/project_details/12534.html"}]' AS JSON)), experiences = COALESCE(experiences, CAST('[]' AS JSON)) WHERE id = 56;

-- 补齐首批 6 项的馆藏和名录链接。保留团队在部署库中校订过的来源。
UPDATE heritage SET sources = CAST('[{"title":"中国非遗网 · 华县皮影戏","url":"https://www.ihchina.cn/project_details/13401.html"},{"title":"联合国教科文组织 · 中国皮影戏","url":"https://ich.unesco.org/en/RL/chinese-shadow-puppetry-00421"}]' AS JSON)
WHERE id = 1 AND (sources IS NULL OR (JSON_TYPE(sources) = 'ARRAY' AND JSON_LENGTH(sources) = 0));
UPDATE heritage SET sources = CAST('[{"title":"中国非遗网 · 南京云锦木机妆花手工织造技艺","url":"https://www.ihchina.cn/project_details/14276"}]' AS JSON)
WHERE id = 2 AND (sources IS NULL OR (JSON_TYPE(sources) = 'ARRAY' AND JSON_LENGTH(sources) = 0));
UPDATE heritage SET sources = CAST('[{"title":"中国非遗网 · 蔚县剪纸","url":"https://www.ihchina.cn/project_details/20184.html"}]' AS JSON)
WHERE id = 3 AND (sources IS NULL OR (JSON_TYPE(sources) = 'ARRAY' AND JSON_LENGTH(sources) = 0));
UPDATE heritage SET sources = CAST('[{"title":"中国非遗网 · 昆曲","url":"https://www.ihchina.cn/project_details/13136.html"},{"title":"联合国教科文组织 · 昆曲","url":"https://ich.unesco.org/en/RL/kun-qu-opera-00004"}]' AS JSON)
WHERE id = 4 AND (sources IS NULL OR (JSON_TYPE(sources) = 'ARRAY' AND JSON_LENGTH(sources) = 0));
UPDATE heritage SET sources = CAST('[{"title":"中国非遗网 · 景德镇手工制瓷技艺","url":"https://www.ihchina.cn/project_details/14270.html"},{"title":"故宫博物院 · 青花瓷","url":"https://www.dpm.org.cn/collection/ceramic/227185.html"}]' AS JSON)
WHERE id = 5 AND (sources IS NULL OR (JSON_TYPE(sources) = 'ARRAY' AND JSON_LENGTH(sources) = 0));
UPDATE heritage SET sources = CAST('[{"title":"中国非遗网 · 古琴艺术","url":"https://www.ihchina.cn/project_details/11704/"},{"title":"联合国教科文组织 · 古琴艺术","url":"https://ich.unesco.org/en/RL/guqin-and-its-music-00061"}]' AS JSON)
WHERE id = 6 AND (sources IS NULL OR (JSON_TYPE(sources) = 'ARRAY' AND JSON_LENGTH(sources) = 0));

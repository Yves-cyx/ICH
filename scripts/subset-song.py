#!/usr/bin/env python3
"""Build the OFL Noto Serif SC subset used by the native headings."""
from pathlib import Path
import argparse
import re
from fontTools import subset
from fontTools.ttLib import TTFont
from fontTools.varLib.instancer import instantiateVariableFont

ROOT = Path(__file__).resolve().parents[1] / 'android/app/src/main'
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('font', type=Path, help='Path to NotoSerifSC-VF.ttf')
args = parser.parse_args()
font = TTFont(args.font)
assert font['name'].getDebugName(1).startswith('Noto Serif SC')
files = list((ROOT / 'res').rglob('*.xml')) + list((ROOT / 'java').rglob('*.java'))
files.append(ROOT / 'assets/heritage-catalog.json')
text = '遗境智游手工制瓷缂丝织造苏州紫砂陶艺雕漆技艺梨园戏泉州大理提线木偶戏已探索收藏作品印谱听松访客指尖戏台器物展馆手作工坊·—↗'
for file in sorted(files):
    text += ''.join(re.findall(r'[\u3000-\u303f\u3400-\u9fff\uff00-\uffef]', file.read_text(encoding='utf-8')))
chars = set(map(ord, text)) | set(range(32, 127)) | {0x201c, 0x201d, 0x2026}
options = subset.Options()
options.layout_features = ['kern', 'liga', 'locl', 'vert']
subsetter = subset.Subsetter(options=options)
subsetter.populate(unicodes=chars)
subsetter.subset(font)
instantiateVariableFont(font, {'wght': 530}, inplace=True, updateFontNames=False)
font.recalcTimestamp = False
font.save(ROOT / 'res/font/ich_song.ttf')
print(f"Noto Serif SC: {len(font.getBestCmap())} glyphs")

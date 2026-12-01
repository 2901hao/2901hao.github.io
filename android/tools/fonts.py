#!/usr/bin/env python3
"""生成安卓内置字体（android/assets/fonts）。需要 fonttools。
Ubuntu: sudo apt install fonts-noto-cjk python3-fonttools，Roboto 变量字体和站酷快乐体可用环境变量指定。
运行：python3 android/tools/fonts.py

只保留常用字（GB2312 全部 + Big5 常用字 + 假名 / 拉丁 / 俄文 / 标点 + 网站里出现过的字），
更生僻的字和表情符号由系统字体显示。"""
import os
import shutil
from fontTools import subset
from fontTools.ttLib import TTFont
from fontTools.varLib import instancer

ANDROID = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SITE = os.path.dirname(ANDROID)
OUT = os.path.join(ANDROID, 'assets', 'fonts')
CJK = os.environ.get('NOTO_CJK', '/usr/share/fonts/opentype/noto')
ROBOTO = os.environ.get('ROBOTO', '/usr/share/fonts/truetype/google-fonts/ofl/roboto/Roboto[wdth,wght].ttf')
ZCOOL = os.environ.get('ZCOOL', '')


def span(a, b):
    return set(range(a, b + 1))


def emoji(c):
    """这些交给系统的彩色表情字体"""
    return c >= 0x1F000 or (0x2600 <= c <= 0x27BF and chr(c) not in '★☆♀♂♠♣♥♦♡♪✓✔✕✖') or c in (0xFE0F, 0x200D)


def charset():
    s = set()
    for a, b in ((0x20, 0x7E), (0xA0, 0x24F), (0x2B0, 0x36F), (0x370, 0x3FF), (0x400, 0x4FF), (0x2000, 0x206F), (0x20A0, 0x20CF),
                 (0x2100, 0x22FF), (0x2300, 0x23CF), (0x2460, 0x257F), (0x25A0, 0x25FF), (0x3000, 0x312F), (0x31A0, 0x31FF), (0xFE30, 0xFE4F), (0xFF00, 0xFFEF)):
        s |= span(a, b)
    for hi in range(0xA1, 0xF8):
        for lo in range(0xA1, 0xFF):
            try:
                s.add(ord(bytes((hi, lo)).decode('gb2312')))
            except UnicodeDecodeError:
                pass
    for hi in range(0xA4, 0xC7):      # Big5 常用字
        for lo in list(range(0x40, 0x7F)) + list(range(0xA1, 0xFF)):
            if hi == 0xC6 and lo > 0x7E:
                break
            try:
                s.add(ord(bytes((hi, lo)).decode('big5')))
            except UnicodeDecodeError:
                pass
    for folder, _, files in os.walk(SITE):
        if os.path.relpath(folder, SITE).split(os.sep)[0] in ('.git', 'android', 'download', 'node_modules'):
            continue
        for f in files:
            if f.endswith(('.html', '.js', '.json')):
                with open(os.path.join(folder, f), encoding='utf-8', errors='ignore') as fh:
                    s |= {ord(ch) for ch in fh.read() if ord(ch) >= 0x20 and not 0xAC00 <= ord(ch) <= 0xD7A3}
    return {c for c in s if not emoji(c)}


def cut(font, chars, path):
    o = subset.Options()
    o.hinting = False
    o.desubroutinize = False
    o.layout_features = ['kern', 'liga', 'locl', 'ccmp', 'mark', 'mkmk', 'palt']
    o.drop_tables += ['vhea', 'vmtx', 'VORG', 'DSIG']
    o.name_IDs = ['*']
    o.notdef_outline = True
    s = subset.Subsetter(o)
    s.populate(unicodes=chars)
    s.subset(font)
    font.save(path)
    print('%-20s %6.2f MB' % (os.path.basename(path), os.path.getsize(path) / 1048576))


def main():
    os.makedirs(OUT, exist_ok=True)
    chars = charset()
    print(len(chars), 'characters')
    for src, name in (('NotoSansCJK-Regular.ttc', 'sans-400.otf'), ('NotoSansCJK-Bold.ttc', 'sans-700.otf'), ('NotoSerifCJK-SemiBold.ttc', 'serif-600.otf')):
        cut(TTFont(os.path.join(CJK, src), fontNumber=2), set(chars), os.path.join(OUT, name))   # 2 = 简体中文
    latin = {c for c in chars if c < 0x530 or 0x2000 <= c < 0x2200}
    for weight in (400, 500, 700):
        f = instancer.instantiateVariableFont(TTFont(ROBOTO), {'wght': weight, 'wdth': 100})
        cut(f, set(latin), os.path.join(OUT, 'roboto-%d.ttf' % weight))
    if ZCOOL:
        cut(TTFont(ZCOOL), set(chars), os.path.join(OUT, 'kuaile.ttf'))
    for f in ('LICENSE-OFL.txt', 'LICENSE-Roboto-Apache.txt', 'LICENSE-ZCOOL-OFL.txt'):
        shutil.copy(os.path.join(SITE, 'shared', 'fonts', f), os.path.join(OUT, f))


if __name__ == '__main__':
    main()

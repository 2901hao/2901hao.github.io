#!/usr/bin/env python3
"""从安卓矢量图 res/drawable/i_*.xml 生成网页 App 用的 app/icons.js，保证两端图标完全一致。"""
import glob, os, re, json
root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
icons = {}
for f in sorted(glob.glob(os.path.join(root, 'res/drawable/i_*.xml'))):
    d = ' '.join(re.findall(r'pathData="([^"]+)"', open(f, encoding='utf-8').read()))
    icons[os.path.basename(f)[2:-4]] = d
out = os.path.join(os.path.dirname(root), 'app', 'icons.js')
open(out, 'w').write('/* 由 android/tools/webicons.py 生成：和安卓 App 共用同一套 Material 图标 */\nwindow.AppIcons = ' + json.dumps(icons, separators=(',', ':')) + ';\n')
print(len(icons), 'icons')

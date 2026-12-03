#!/usr/bin/env python3
"""把 Material 图标（npm 包 @material-design-icons/svg，Apache 2.0）转成安卓矢量图 res/drawable/i_*.xml。
用法：npm pack @material-design-icons/svg，解压后 python3 android/tools/vectors.py 解压出的/package"""
import os
import re
import sys
from xml.etree import ElementTree as ET

ANDROID = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ANDROID, 'res', 'drawable')

# 名字: (图标集, 原名)
ICONS = {}
for n in ('chat_bubble', 'people', 'explore', 'forum', 'person', 'notifications', 'favorite', 'star'):
    ICONS[n] = ('filled', n)
for n, src in (('chat_bubble_o', 'chat_bubble_outline'), ('people_o', 'people'), ('explore_o', 'explore'), ('forum_o', 'forum'), ('person_o', 'person_outline'),
               ('notifications_o', 'notifications'), ('favorite_o', 'favorite_border'), ('star_o', 'star_border')):
    ICONS[n] = ('outlined', src)
for n in ('add search more_vert arrow_back send image add_photo_alternate mood edit repeat delete_outline group group_add push_pin notifications_off refresh '
          'local_fire_department settings dns system_update palette dark_mode vpn_key account_circle folder poll sports_esports emoji_events home logout '
          'login visibility_off campaign admin_panel_settings history flag battery_charging_full visibility schedule tune chevron_right close check check_circle radio_button_unchecked '
          'attach_file file_download open_in_new content_copy person_add reply bookmark_border mode_comment language download_done smartphone block info '
          'mail wifi_tethering expand_more bolt').split():
    ICONS[n] = ('outlined', n)


def circle(c):
    x, y, r = float(c.get('cx')), float(c.get('cy')), float(c.get('r'))
    return 'M%g,%ga%g,%g 0 1,0 %g,0a%g,%g 0 1,0 %g,0z' % (x - r, y, r, r, 2 * r, r, r, -2 * r)


def compact(d):
    """重新排版路径：安卓的解析器不认连写的小数（1.5.5）和连写的圆弧标志位（0 011），全部用空格分开"""
    num = re.compile(r'[+-]?(?:\d+\.?\d*|\.\d+)(?:[eE][+-]?\d+)?')
    out, cmd, i, n = [], '', 0, 0
    while i < len(d):
        ch = d[i]
        if ch in ' ,\t\r\n':
            i += 1
        elif ch.isalpha() and ch not in 'eE':
            cmd, n = ch, 0
            out.append(ch)
            i += 1
        elif cmd in 'aA' and n % 7 in (3, 4):
            assert ch in '01', d
            out.append(ch)
            n += 1
            i += 1
        else:
            m = num.match(d, i)
            assert m, d
            out.append(m.group())
            n += 1
            i = m.end()
    text = ''
    for t in out:
        text += t if t.isalpha() or not text or text[-1].isalpha() else ' ' + t
    return text


def main(pkg):
    os.makedirs(OUT, exist_ok=True)
    for name, (style, src) in sorted(ICONS.items()):
        root = ET.parse(os.path.join(pkg, style, src + '.svg')).getroot()
        paths = []
        for el in root.iter():
            tag = el.tag.split('}')[-1]
            if el.get('fill') == 'none' or el.get('opacity'):
                continue
            if tag == 'path':
                paths.append(el.get('d'))
            elif tag == 'circle':
                paths.append(circle(el))
            elif tag not in ('svg', 'g'):
                raise SystemExit('%s: 不支持的元素 %s' % (src, tag))
        body = ''.join('\n    <path android:fillColor="#FF000000" android:pathData="%s" />' % compact(d) for d in paths)
        with open(os.path.join(OUT, 'i_%s.xml' % name), 'w', encoding='utf-8') as f:
            f.write('<?xml version="1.0" encoding="utf-8"?>\n<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
                    '    android:width="24dp" android:height="24dp" android:viewportWidth="24" android:viewportHeight="24">%s\n</vector>\n' % body)
    print(len(ICONS), 'icons')


if __name__ == '__main__':
    main(sys.argv[1])

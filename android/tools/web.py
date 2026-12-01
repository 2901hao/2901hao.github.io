#!/usr/bin/env python3
"""把网站复制一份到 android/assets/web，打进安装包，让应用里的网页离线打开（不从网上加载页面）。
build.sh 打包前会自动运行；改了网页后重新打包即可。

字体不重复打包：网页用的字体样式改成指向安卓内置的 assets/fonts（应用里按 /_fonts/ 提供）。"""
import os
import shutil

ANDROID = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SITE = os.path.dirname(ANDROID)
OUT = os.path.join(ANDROID, 'assets', 'web')

FILES = ['index.html', 'favicon.ico']
FOLDERS = ['forum', 'school', 'sports', 'install', 'software', 'shared', 'app/icons']
# music/ 里是几十 MB 的视频，网站首页没有入口，不打包


def face(family, weight, file, fmt):
    return "@font-face { font-family: '%s'; font-style: normal; font-display: swap; font-weight: %s; src: url(/_fonts/%s) format('%s'); }\n" % (family, weight, file, fmt)


def font_css():
    sans = face('Noto Sans SC', '100 500', 'sans-400.otf', 'opentype') + face('Noto Sans SC', '600 900', 'sans-700.otf', 'opentype')
    out = {
        'noto-sans-sc.css': sans,
        'roboto.css': ''.join(face('Roboto', w, 'roboto-%d.ttf' % w, 'truetype') for w in (400, 500, 700)),
        'zcool-kuaile.css': face('ZCOOL KuaiLe', 400, 'kuaile.ttf', 'truetype'),
    }
    for region in ('SC', 'TC', 'HK', 'JP', 'KR'):
        out['noto-serif-%s-600.css' % region.lower()] = face('Noto Serif %s' % region, '100 900', 'serif-600.otf', 'opentype')
    return out


def main():
    shutil.rmtree(OUT, ignore_errors=True)
    os.makedirs(OUT)
    for f in FILES:
        shutil.copyfile(os.path.join(SITE, f), os.path.join(OUT, f))
    for folder in FOLDERS:
        for here, dirs, files in os.walk(os.path.join(SITE, folder)):
            dirs.sort()
            rel = os.path.relpath(here, SITE)
            if rel == os.path.join('shared', 'fonts'):
                # 只有 Tinos（纸白风的西文）原样带上
                files = [f for f in files if f.startswith('tinos') or f.startswith('LICENSE')]
            for f in sorted(files):
                if f.startswith('.'):
                    continue
                os.makedirs(os.path.join(OUT, rel), exist_ok=True)
                shutil.copyfile(os.path.join(here, f), os.path.join(OUT, rel, f))
    for name, css in font_css().items():
        with open(os.path.join(OUT, 'shared', 'fonts', name), 'w', encoding='utf-8') as fh:
            fh.write('/* 安卓内置版：由 android/tools/web.py 生成 */\n' + css)
    total = sum(os.path.getsize(os.path.join(h, f)) for h, _, fs in os.walk(OUT) for f in fs)
    print('web assets: %.2f MB' % (total / 1048576))


if __name__ == '__main__':
    main()

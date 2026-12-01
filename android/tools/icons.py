#!/usr/bin/env python3
"""用 android/tools/icon.png 生成全站和安卓的应用图标。需要 Pillow。运行：python3 android/tools/icons.py"""
import io
import os
from PIL import Image, ImageDraw, ImageFilter

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
SRC = os.path.join(ROOT, 'android', 'tools', 'icon.png')
BOX = (26, 24, 1229, 1214)      # 原图里圆角方形的范围（外面是白边）
RADIUS = 0.232                  # 圆角半径 / 边长

art = Image.open(SRC).convert('RGB').crop(BOX).resize((1024, 1024), Image.LANCZOS)


def mask(size, radius, inset=0):
    big = size * 4
    m = Image.new('L', (big, big), 0)
    ImageDraw.Draw(m).rounded_rectangle((inset * 4, inset * 4, big - 1 - inset * 4, big - 1 - inset * 4), radius * 4, fill=255)
    return m.resize((size, size), Image.LANCZOS)


def rounded(size):
    """透明圆角：网页图标、旧版安卓启动图标"""
    im = art.convert('RGBA')
    im.putalpha(mask(1024, int(1024 * RADIUS), 3))
    return im.resize((size, size), Image.LANCZOS)


def circle(size):
    im = full(1024, 0.78).convert('RGBA')
    im.putalpha(mask(1024, 512))
    return im.resize((size, size), Image.LANCZOS)


def backdrop(size):
    """放大并虚化的原图，当作四周的底色"""
    inner = art.crop((70, 70, 954, 954)).resize((size, size), Image.LANCZOS)
    return inner.filter(ImageFilter.GaussianBlur(size / 14))


def layer(size, scale):
    """缩到整张图的 scale 比例、居中的透明图层；缩得越小，边缘羽化越宽，免得看出方框"""
    side = int(1024 * scale)
    feather = max(2, side // (36 if scale < 0.9 else 200))
    piece = art.resize((side, side), Image.LANCZOS).convert('RGBA')
    piece.putalpha(mask(side, int(side * RADIUS), feather * 2).filter(ImageFilter.GaussianBlur(feather)))
    out = Image.new('RGBA', (1024, 1024), (0, 0, 0, 0))
    out.paste(piece, ((1024 - side) // 2, (1024 - side) // 2))
    return out.resize((size, size), Image.LANCZOS)


def full(size, scale):
    """铺满的方形图：四周是虚化底色"""
    canvas = backdrop(1024).convert('RGBA')
    canvas.alpha_composite(layer(1024, scale))
    return canvas.convert('RGB').resize((size, size), Image.LANCZOS)


def save(im, path):
    path = os.path.join(ROOT, path)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    im.save(path, optimize=True)


# 安卓
for name, k in (('mdpi', 1), ('hdpi', 1.5), ('xhdpi', 2), ('xxhdpi', 3), ('xxxhdpi', 4)):
    d = 'android/res/mipmap-%s/' % name
    save(rounded(round(48 * k)), d + 'ic_launcher.png')
    save(circle(round(48 * k)), d + 'ic_launcher_round.png')
    # 自适应图标：108dp 画布，只有中间 72dp 一定可见，主体缩到 66dp 内
    side = round(108 * k)
    save(layer(side, 66 / 108), d + 'ic_fg.png')
    save(backdrop(side), d + 'ic_bg.png')

# 网页 / iOS
save(full(180, 1.0), 'app/icons/icon-180.png')
save(rounded(192), 'app/icons/icon-192.png')
save(rounded(512), 'app/icons/icon-512.png')
save(full(512, 0.74), 'app/icons/icon-maskable-512.png')
save(rounded(32), 'app/icons/favicon-32.png')
rounded(64).save(os.path.join(ROOT, 'favicon.ico'), sizes=[(16, 16), (32, 32), (48, 48)])

# iOS 描述文件里嵌的图标
import plistlib
cfg = os.path.join(ROOT, 'install', '2901.mobileconfig')
with open(cfg, 'rb') as f:
    data = plistlib.load(f)
buf = io.BytesIO()
full(180, 1.0).save(buf, 'PNG', optimize=True)
data['PayloadContent'][0]['Icon'] = buf.getvalue()
with open(cfg, 'wb') as f:
    plistlib.dump(data, f)
print('icons done')

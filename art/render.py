"""Render ABTV artwork using Pillow and DejaVu Sans Bold."""
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont


root = Path(__file__).resolve().parent
res = root.parent / 'app/src/main/res'
ink = '#fb7299'
font = '/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf'
def scaled(img, n):
    return img.resize((n,n), Image.Resampling.LANCZOS)

def mark():
    mask = Image.new('L',(1200,1200))
    d = ImageDraw.Draw(mask)
    # Retro screen on a short pedestal with a negative-space play button.
    d.rounded_rectangle((78,168,1122,926),212,fill=255)
    d.rounded_rectangle((176,266,1024,828),123,fill=0)
    d.rounded_rectangle((352,1000,848,1084),42,fill=255)
    points = [(511,396),(511,698),(765,547)]
    d.polygon(points,fill=255)
    d.line(points+[points[0]],width=70,fill=255,joint='curve')
    for x,y in points:
        d.ellipse((x-35,y-35,x+35,y+35),fill=255)
    result = Image.new('RGB',mask.size,'white')
    result.putalpha(mask)
    return result

logo = mark()
icon = Image.new('RGB',(1024,1024),ink)
icon.paste(scaled(logo,910),(57,57),scaled(logo,910))
icon.save(root/'icon.png')
logo.save(root/'mark.png')
banner = Image.new('RGB',(1920,1080),ink)
d = ImageDraw.Draw(banner)
for y in range(1080):
    t=y/1080
    d.line((0,y,1920,y),fill=(int(255-16*t),int(139-70*t),int(169-43*t)))
for x,y,r in [(-90,1150,300),(2010,-70,300)]:
    for i in range(5):
        a=r+i*49
        d.ellipse((x-a,y-a,x+a,y+a),outline='#ff9bb7',width=9)
m=scaled(logo,564)
banner.paste(m,(173,248),m)
title = ImageFont.truetype(font, 326)
left, top, right, bottom = d.textbbox((0, 0), 'ABTV', font=title)
d.text((804-left, 508-(top+bottom)//2), 'ABTV', font=title, fill='white')
banner.save(root/'banner.png')
for density,px in [('mdpi',48),('hdpi',72),('xhdpi',96),('xxhdpi',144),('xxxhdpi',192)]:
    # 160 x 90 dp, including Android TV's 320 x 180 px xhdpi asset.
    drawables = res / ('drawable-' + density)
    drawables.mkdir(exist_ok=True)
    size = (px * 10 // 3, px * 15 // 8)
    banner.resize(size, Image.Resampling.LANCZOS).save(drawables/'banner.png')
    path=res/('mipmap-'+density)
    path.mkdir(exist_ok=True)
    legacy=icon.copy()
    mask=Image.new('L',legacy.size)
    ImageDraw.Draw(mask).rounded_rectangle((0,0,1023,1023),225,fill=255)
    legacy.putalpha(mask)
    scaled(legacy,px).save(path/'ic_launcher.png')
    layer=Image.new('RGBA',(1800,1800))
    layer.alpha_composite(logo,(300,300))
    scaled(layer,px*9//4).save(path/'foreground.png')
pink = Image.new('RGB',logo.size,ink)
pink.putalpha(logo.getchannel('A'))
scaled(pink,200).save(res/'drawable-xhdpi/mark.png')

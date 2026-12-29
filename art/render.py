"""Render abtv artwork using Pillow and DejaVu Sans Bold."""
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont
import math

root = Path(__file__).resolve().parent
res = root.parent / 'app/src/main/res'
ink = '#091629'
font = '/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf'
def scaled(img, n):
    return img.resize((n,n), Image.Resampling.LANCZOS)

def mark():
    mask = Image.new('L',(1200,1200))
    d = ImageDraw.Draw(mask)
    d.ellipse((85,160,1025,1100),fill=255)
    d.rounded_rectangle((800,510,1025,1100),95,fill=255)
    d.ellipse((285,360,825,900),fill=0)
    for start,end in [((490,495),(490,765)),((490,765),(710,630)),((710,630),(490,495))]:
        d.line([start,end],fill=255,width=52)
    d.polygon([(490,495),(490,765),(710,630)],fill=255)
    for x,y in [(490,495),(490,765),(710,630)]:
        d.ellipse((x-26,y-26,x+26,y+26),fill=255)
    grad = Image.new('RGB',(1,1200))
    for y in range(1200):
        t = y/1200
        grad.putpixel((0,y),(int(137-118*t),int(255-51*t),int(193+56*t)))
    result = grad.resize(mask.size)
    result.putalpha(mask)
    d = ImageDraw.Draw(result)
    d.rounded_rectangle((897,75,1124,212),70,fill='#ff9869')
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
    d.line((0,y,1920,y),fill=(8,int(21+11*t),int(42+14*t)))
for i in range(58):
    pts = []
    for x in range(-10,1940,4):
        y=910+3*i+145*math.sin(x/380+i/58)-max(0,x-1300)**2/1100
        pts.append((x,y))
    d.line(pts,(13,53+i,76+i),width=2)
    d.line([(1920-x,1080-y) for x,y in pts],(15,38+i,69+i),width=2)
m=scaled(logo,455)
banner.paste(m,(295,305),m)
d.text((790,519),'abtv',font=ImageFont.truetype(font,340),anchor='lm',fill='#f4f9ff')
banner.save(root/'banner.png')
banner.resize((320,180),Image.Resampling.LANCZOS).save(res/'drawable-xhdpi/banner.png')
for density,px in [('mdpi',48),('hdpi',72),('xhdpi',96),('xxhdpi',144),('xxxhdpi',192)]:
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
scaled(logo,200).save(res/'drawable-xhdpi/mark.png')

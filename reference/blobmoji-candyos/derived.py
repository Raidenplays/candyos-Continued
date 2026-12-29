# CandyOS: the 15.1 blobs that can be built from Blobmoji's own art.
import colorsys, os
from PIL import Image, ImageDraw, ImageOps, ImageChops
S='/tmp/blob/src/'; O='/tmp/blob/out/'
W,H=136,128
def load(n): return Image.open(S+n+'.png').convert('RGBA')
def save(im,seq): im.save(O+seq+'.png')

# A. facing right = the left-facing blob mirrored
for base,src in [('1f6b6','1f6b6'),('1f6b6_200d_2640','1f6b6_200d_2640'),('1f6b6_200d_2642','1f6b6_200d_2642'),
                 ('1f9ce','1f9ce'),('1f9ce_200d_2640','1f9ce_200d_2640'),('1f9ce_200d_2642','1f9ce_200d_2642'),
                 ('1f9d1_200d_1f9af','1f9d1_200d_1f9af'),('1f468_200d_1f9af','1f468_200d_1f9af'),('1f469_200d_1f9af','1f469_200d_1f9af'),
                 ('1f9d1_200d_1f9bc','1f9d1_200d_1f9bc'),('1f468_200d_1f9bc','1f468_200d_1f9bc'),('1f469_200d_1f9bc','1f469_200d_1f9bc'),
                 ('1f9d1_200d_1f9bd','1f9d1_200d_1f9bd'),('1f468_200d_1f9bd','1f468_200d_1f9bd'),('1f469_200d_1f9bd','1f469_200d_1f9bd'),
                 ('1f3c3','1f3c3'),('1f3c3_200d_2640','1f3c3_200d_2640'),('1f3c3_200d_2642','1f3c3_200d_2642')]:
    save(ImageOps.mirror(load(src)), base+'_200d_27a1')

def recolor(im, fn):
    px=im.load()
    for y in range(im.height):
        for x in range(im.width):
            r,g,b,a=px[x,y]
            if a: px[x,y]=fn(r,g,b)+(a,)
    return im

# B. lime: the lemon, green; brown mushroom: the mushroom's cap, brown
def to_green(r,g,b):
    h,l,s=colorsys.rgb_to_hls(r/255,g/255,b/255)
    if 0.05<h<0.2 and s>0.3:  # yellows/oranges
        h=0.25; s=min(1,s*0.62); l=l*0.80
    return tuple(int(c*255) for c in colorsys.hls_to_rgb(h,l,s))
save(recolor(load('1f34b'),to_green),'1f34b_200d_1f7e9')
def to_brown(r,g,b):
    h,l,s=colorsys.rgb_to_hls(r/255,g/255,b/255)
    if (h<0.08 or h>0.95) and s>0.45 and l<0.75:  # the red/orange cap
        h=0.07; s=0.42; l=l*0.78
    return tuple(int(c*255) for c in colorsys.hls_to_rgb(h,l,s))
save(recolor(load('1f344'),to_brown),'1f344_200d_1f7eb')

# C. broken chain: the chain split with a gap and a small burst
ch=load('26d3'); out=Image.new('RGBA',(W,H))
top=ch.crop((0,0,W,58)); bot=ch.crop((0,70,W,H))
out.alpha_composite(top.rotate(-8,resample=Image.BICUBIC,center=(W//2,58)),(-6,-4))
out.alpha_composite(bot.rotate(8,resample=Image.BICUBIC,center=(W//2,0)),(6,74))
boom=load('1f4a5').resize((60,56),Image.LANCZOS); out.alpha_composite(boom,(38,36))
save(out,'26d3_200d_1f4a5')

# phoenix: the bird in fire colours, with a flame tail and crest
def to_fire(r,g,b):
    h,l,s=colorsys.rgb_to_hls(r/255,g/255,b/255)
    if 0.45<h<0.7 and s>0.3:  # blues -> red/orange by lightness
        h=0.03+0.07*l; s=0.9
    return tuple(int(c*255) for c in colorsys.hls_to_rgb(h,l,s))
bird=recolor(load('1f426'),to_fire); out=Image.new('RGBA',(W,H))
fire=load('1f525')
tail=fire.rotate(-60,resample=Image.BICUBIC,expand=True).resize((84,80),Image.LANCZOS)
out.alpha_composite(tail,(58,2))
tail2=fire.rotate(-100,resample=Image.BICUBIC,expand=True).resize((70,62),Image.LANCZOS)
out.alpha_composite(tail2,(70,44))
crest=fire.resize((34,32),Image.LANCZOS); out.alpha_composite(crest,(18,8))
out.alpha_composite(bird,(0,6))
save(out,'1f426_200d_1f525')

# head shakes: the slightly smiling blob with motion arcs
def shake(horizontal):
    base=load('1f642'); out=Image.new('RGBA',(W,H))
    small=base.resize((112,105),Image.LANCZOS); out.alpha_composite(small,(12,12))
    d=ImageDraw.Draw(out); c=(110,110,120,255)
    if horizontal:
        for i,(x0) in enumerate((2,10)):
            d.arc((x0-40,24+i*6,x0+20,104-i*6),300,60,fill=c,width=4) if False else None
        d.arc((-14,30,22,98),300,60,fill=c,width=5); d.arc((-26,22,14,106),305,55,fill=c,width=4)
        d.arc((114,30,150,98),120,240,fill=c,width=5); d.arc((122,22,162,106),125,235,fill=c,width=4)
    else:
        d.arc((34,-10,102,20),20,160,fill=c,width=5); d.arc((26,-20,110,14),25,155,fill=c,width=4)
        d.arc((34,108,102,138),200,340,fill=c,width=5); d.arc((26,114,110,148),205,335,fill=c,width=4)
    return out
save(shake(True),'1f642_200d_2194'); save(shake(False),'1f642_200d_2195')

# families: adult/child busts side by side, as Blobmoji's own family blobs
def family(members):
    out=Image.new('RGBA',(W,H)); n=len(members)
    sizes={'a':(70,66),'c':(52,49)} if n<4 else {'a':(56,53),'c':(42,40)}
    ov=18 if n<4 else 14
    total=sum(sizes[m][0] for m in members)-(n-1)*ov
    x=(W-total)//2
    for m in members:
        w,h=sizes[m]; im=load('1f9d1' if m=='a' else '1f9d2').resize((w,h),Image.LANCZOS)
        out.alpha_composite(im,(x,H-h-14 if m=='a' else H-h-8)); x+=w-ov
    return out
save(family('aac'),'1f9d1_200d_1f9d1_200d_1f9d2')
save(family('aacc'),'1f9d1_200d_1f9d1_200d_1f9d2_200d_1f9d2')
save(family('ac'),'1f9d1_200d_1f9d2')
save(family('acc'),'1f9d1_200d_1f9d2_200d_1f9d2')
print(len(os.listdir(O)))

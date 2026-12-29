# CandyOS: original blob-style art for the Emoji 16.0/17.0 emoji Blobmoji never drew.
import io, colorsys, math
import cairosvg
from PIL import Image, ImageDraw, ImageOps, ImageFilter
S='/tmp/blob/src/'; O='/tmp/blob/out/'
W,H=136,128
YEL=(251,194,26); INK='#312c2c'
def load(n): return Image.open(S+n+'.png').convert('RGBA')
def svg(body, w=W, h=H):
    doc='<svg xmlns="http://www.w3.org/2000/svg" width="%d" height="%d" viewBox="0 0 %d %d">%s</svg>'%(w,h,w,h,body)
    return Image.open(io.BytesIO(cairosvg.svg2png(bytestring=doc.encode()))).convert('RGBA')
def save(im,seq): im.save(O+seq+'.png')
def recolor(im, fn):
    px=im.load()
    for y in range(im.height):
        for x in range(im.width):
            r,g,b,a=px[x,y]
            if a: px[x,y]=fn(r,g,b)+(a,)
    return im

def blank_face():
    f=load('1f642'); px=f.load()
    for y in range(H):
        for x in range(W):
            r,g,b,a=px[x,y]
            if a==255 and r<232: px[x,y]=YEL+(255,)
    return f

# 🫩 face with bags under eyes: heavy lids, purple bags, flat tired mouth
f=blank_face()
f.alpha_composite(svg('''
 <g fill="none" stroke="%s" stroke-width="6" stroke-linecap="round">
  <path d="M30 62 Q42 70 54 62"/><path d="M82 62 Q94 70 106 62"/>
  <path d="M52 98 Q68 94 84 98"/></g>
 <g fill="none" stroke="#8e6fb3" stroke-width="5" stroke-linecap="round" opacity=".9">
  <path d="M31 75 Q42 83 53 75"/><path d="M83 75 Q94 83 105 75"/></g>
 <g fill="#f7ac20"><ellipse cx="42" cy="56" rx="15" ry="5"/><ellipse cx="94" cy="56" rx="15" ry="5"/></g>
 <g fill="none" stroke="%s" stroke-width="5" stroke-linecap="round">
  <path d="M28 55 L56 55"/><path d="M80 55 L108 55"/></g>'''%(INK,INK)))
save(f,'1fae9')

# 🫪 distorted face: the blob warped in a wave, mismatched eyes, wobbly mouth
f=blank_face()
f.alpha_composite(svg('''
 <ellipse cx="44" cy="58" rx="7" ry="11" fill="%s"/><ellipse cx="94" cy="64" rx="11" ry="6" fill="%s"/>
 <path d="M40 96 q8 -8 16 0 t16 0 t16 0 t12 -2" fill="none" stroke="%s" stroke-width="6" stroke-linecap="round"/>'''%(INK,INK,INK)))
big=f.resize((W*4,H*4),Image.LANCZOS); dst4=Image.new('RGBA',(W*4,H*4)); sp=big.load(); dp=dst4.load()
for y in range(H*4):
    for x in range(W*4):
        sx=x+20*math.sin(y/36.0); sy=y+16*math.sin(x/44.0)
        if 0<=sx<W*4-1 and 0<=sy<H*4-1: dp[x,y]=sp[int(sx),int(sy)]
dst=dst4.resize((W,H),Image.LANCZOS)
save(dst,'1faea')

# 🫯 fight cloud: a dust cloud with a fist, a foot, stars and lightning
im=svg('''
 <g fill="#e3e1dc" stroke="#b8b5ae" stroke-width="3">
  <circle cx="40" cy="70" r="26"/><circle cx="70" cy="56" r="30"/><circle cx="98" cy="72" r="26"/>
  <circle cx="58" cy="90" r="24"/><circle cx="86" cy="92" r="22"/></g>
 <g fill="#e3e1dc"><circle cx="40" cy="70" r="23"/><circle cx="70" cy="56" r="27"/><circle cx="98" cy="72" r="23"/>
  <circle cx="58" cy="90" r="21"/><circle cx="86" cy="92" r="19"/><rect x="40" y="60" width="60" height="38"/></g>
 <g fill="#fbc21a" stroke="#c89c1f" stroke-width="2.5">
  <path d="M8 40 l12 4 l-2 -12 l8 9 l6 -10 l1 12 l11 -3 l-8 8 l9 6 l-12 0 l2 11 l-8 -8 l-6 9 l-1 -11 l-11 3 l8 -8 z"/>
  <path d="M112 18 l4 9 l9 -3 l-6 8 l8 5 l-10 1 l1 10 l-6 -7 l-6 8 l-1 -10 l-10 0 l8 -6 l-5 -9 l9 3 z"/></g>
 <path d="M76 22 l-10 18 h9 l-7 16 l18 -22 h-9 l6 -12 z" fill="#ffd54f" stroke="#c89c1f" stroke-width="2"/>
 <g fill="#fbc21a" stroke="#c89c1f" stroke-width="2.5">
  <rect x="104" y="86" width="24" height="18" rx="7"/><path d="M104 90 h-8 v10 h8"/></g>
 <g fill="#1976d2" stroke="#0d47a1" stroke-width="2.5"><path d="M10 92 h18 v12 h-22 q-4 0 -4 -4 q0 -8 8 -8z"/></g>
 <g stroke="%s" stroke-width="3" stroke-linecap="round"><path d="M110 90 v10"/><path d="M116 90 v10"/><path d="M122 90 v10"/></g>'''%INK)
save(im,'1faef')

# 🫈 hairy creature: a shaggy brown blob with peering eyes
pts=[]
for i in range(72):
    a=math.pi*2*i/72; r=50+(7 if i%2 else -3)
    cx,cy=68,70
    pts.append('%.1f,%.1f'%(cx+r*math.cos(a)*1.05, cy+r*math.sin(a)*0.98+(6 if math.sin(a)>0 else 0)))
im=svg('''
 <polygon points="%s" fill="#7b5a44"/>
 <ellipse cx="68" cy="72" rx="44" ry="42" fill="#8d6b52"/>
 <g stroke="#5f4334" stroke-width="3" stroke-linecap="round" fill="none">
  <path d="M40 40 q4 8 0 14"/><path d="M58 32 q4 8 0 14"/><path d="M78 32 q4 8 0 14"/><path d="M96 40 q4 8 0 14"/>
  <path d="M34 96 q4 8 0 14"/><path d="M100 96 q4 8 0 14"/><path d="M66 104 q4 8 0 12"/></g>
 <ellipse cx="54" cy="66" rx="10" ry="12" fill="#fff"/><ellipse cx="84" cy="66" rx="10" ry="12" fill="#fff"/>
 <circle cx="56" cy="69" r="6" fill="%s"/><circle cx="86" cy="69" r="6" fill="%s"/>
 <path d="M56 88 q12 6 24 0" fill="none" stroke="%s" stroke-width="5" stroke-linecap="round"/>'''%(' '.join(pts),INK,INK,INK))
save(im,'1fac8')

# 🧑‍🩰 ballet dancer: the dancer blob with a pink tutu and ballet shoes
def to_pink(r,g,b):
    h,l,s=colorsys.rgb_to_hls(r/255,g/255,b/255)
    if (h<0.06 or h>0.93) and s>0.5: h=0.93; s=0.62; l=min(0.86,l*1.35)
    return tuple(int(c*255) for c in colorsys.hls_to_rgb(h,l,s))
save(recolor(load('1f483'),to_pink),'1f9d1_200d_1fa70')

# 🫆 fingerprint: a whorl in the blob peach
rings=''.join('<path d="M%d %d a%d %d 0 1 1 %d 0" />'%(68-r,72,r,r*1.15,2*r) for r in range(8,52,8))
rings+=''.join('<path d="M%d %d a%d %d 0 0 0 %d 0" />'%(68-r,76,r,r*0.9,2*r) for r in range(16,48,8))
im=svg('<g fill="none" stroke="#c97b4a" stroke-width="5.5" stroke-linecap="round">%s</g>'%rings)
save(im,'1fac6')

# 🫍 orca: the whale in black and white with the eye patch
def to_orca(r,g,b):
    h,l,s=colorsys.rgb_to_hls(r/255,g/255,b/255)
    if 0.5<h<0.7 and s>0.25:
        return (250,250,250) if l>0.62 else (38,38,42)
    return (r,g,b)
orc=recolor(load('1f40b'),to_orca)
orc.alpha_composite(svg('<ellipse cx="78" cy="60" rx="13" ry="7" fill="#fafafa" transform="rotate(-12 78 60)"/>'))
save(orc,'1facd')

# 🪾 leafless tree: a bare brown tree
im=svg('''
 <g fill="none" stroke="#845b52" stroke-linecap="round" stroke-linejoin="round">
  <path d="M68 124 V64" stroke-width="16"/>
  <path d="M68 84 L40 56 L28 30" stroke-width="10"/><path d="M68 74 L98 48 L106 22" stroke-width="10"/>
  <path d="M68 66 L66 14" stroke-width="9"/>
  <path d="M40 56 L18 50" stroke-width="6"/><path d="M98 48 L122 46" stroke-width="6"/>
  <path d="M66 36 L50 22" stroke-width="5"/><path d="M66 30 L82 14" stroke-width="5"/>
  <path d="M28 30 L36 12" stroke-width="4"/><path d="M106 22 L96 8" stroke-width="4"/></g>
 <ellipse cx="68" cy="124" rx="30" ry="4" fill="#6d4c41" opacity=".35"/>''')
save(im,'1fabe')

# 🫜 root vegetable: a beetroot with leaves
im=svg('''
 <g fill="#5b8b30"><path d="M60 40 C40 30 30 8 44 4 C56 2 62 22 64 40z"/>
  <path d="M70 40 C74 18 86 0 98 6 C108 14 92 34 72 42z"/></g>
 <g stroke="#a0224f" stroke-width="4" stroke-linecap="round"><path d="M62 42 L56 14"/><path d="M70 42 L88 12"/></g>
 <path d="M68 40 C100 40 112 66 100 88 C92 102 78 108 70 124 C62 108 46 102 38 88 C26 66 36 40 68 40z" fill="#b0245a"/>
 <path d="M50 58 C46 68 46 78 52 88" fill="none" stroke="#d6578a" stroke-width="5" stroke-linecap="round"/>''')
save(im,'1fadc')

# 🛘 landslide: rocks and earth tumbling down a slope
im=svg('''
 <path d="M0 128 L0 40 L56 22 L136 108 L136 128 z" fill="#7cb342"/>
 <path d="M30 34 L56 22 L120 92 L96 128 L40 128 C60 100 40 70 30 34z" fill="#8d6e63"/>
 <path d="M44 40 C60 70 62 100 52 128" fill="none" stroke="#6d4c41" stroke-width="4"/>
 <g fill="#9e9e9e" stroke="#616161" stroke-width="3">
  <path d="M78 70 l16 -4 l10 10 l-4 14 l-16 2 l-8 -10z"/><path d="M98 96 l14 -2 l8 10 l-6 12 l-14 0 l-6 -10z"/>
  <path d="M62 98 l10 -2 l6 8 l-4 10 l-10 0 l-5 -8z"/></g>
 <g fill="#bcaaa4" opacity=".8"><circle cx="118" cy="120" r="8"/><circle cx="128" cy="112" r="6"/><circle cx="84" cy="122" r="6"/></g>''')
save(im,'1f6d8')

# 🪊 trombone: a brass trombone with its slide
im=svg('''
 <g fill="none" stroke="#f2b100" stroke-linecap="round" stroke-width="7">
  <path d="M14 44 H96"/><path d="M14 72 H112"/><path d="M14 44 Q4 58 14 72"/>
  <path d="M30 58 H120"/><path d="M96 44 Q108 44 108 52 Q108 58 100 58"/></g>
 <path d="M112 72 L132 54 L132 104 z" fill="#f2b100"/>
 <ellipse cx="132" cy="79" rx="6" ry="25" fill="#ffd54f"/>
 <g fill="none" stroke="#c88a00" stroke-width="3"><path d="M40 40 V48"/><path d="M40 54 V62"/><path d="M80 40 V48"/></g>
 <circle cx="30" cy="58" r="5" fill="#c88a00"/>''')
save(im,'1fa8a')

# 🪉 harp: column on the left, diagonal soundboard, curved neck on top, strings between
def neck_y(x):
    # the neck curve M30 22 C58 2 82 40 114 26, sampled for the string tops
    import math
    best=None
    for i in range(201):
        t=i/200.0
        px=(1-t)**3*30+3*(1-t)**2*t*58+3*(1-t)*t*t*82+t**3*114
        py=(1-t)**3*22+3*(1-t)**2*t*2+3*(1-t)*t*t*40+t**3*26
        if best is None or abs(px-x)<abs(best[0]-x): best=(px,py)
    return best[1]
def board_y(x): return 118-(x-38)*(84.0/72.0)
strings=''.join('<path d="M%d %.1f L%d %.1f" />'%(x,neck_y(x)+3,x,board_y(x)-4) for x in range(44,108,7))
im=svg('''
 <g fill="none" stroke="#7a4b1e" stroke-width="2.2">%s</g>
 <path d="M30 120 L38 120 L110 36 L104 30 Z" fill="#c8862a"/>
 <path d="M34 122 L112 34" stroke="#a5652a" stroke-width="5" stroke-linecap="round"/>
 <path d="M30 22 C58 2 82 40 114 26" fill="none" stroke="#e0a13a" stroke-width="10" stroke-linecap="round"/>
 <path d="M30 18 L30 120" stroke="#e8b04a" stroke-width="11" stroke-linecap="round"/>
 <ellipse cx="34" cy="122" rx="14" ry="4" fill="#a5652a"/>
 <circle cx="30" cy="16" r="7" fill="#f2c14e"/>'''%strings)
save(im,'1fa89')

# 🪎 treasure chest: a wooden chest with gold bands and coins
im=svg('''
 <path d="M14 58 Q14 26 68 26 Q122 26 122 58 Z" fill="#a1683a"/>
 <rect x="14" y="58" width="108" height="56" rx="4" fill="#8d5a2b"/>
 <g fill="#f2b100"><rect x="30" y="26" width="10" height="88"/><rect x="96" y="26" width="10" height="88"/>
  <rect x="14" y="54" width="108" height="8"/></g>
 <rect x="58" y="56" width="20" height="24" rx="3" fill="#ffd54f" stroke="#c88a00" stroke-width="2"/>
 <circle cx="68" cy="66" r="3" fill="#5d4037"/><path d="M68 66 v8" stroke="#5d4037" stroke-width="2"/>
 <g fill="#ffd54f" stroke="#c88a00" stroke-width="2"><ellipse cx="20" cy="118" rx="9" ry="5"/><ellipse cx="116" cy="120" rx="9" ry="5"/>
  <ellipse cx="124" cy="112" rx="8" ry="4.5"/></g>''')
save(im,'1fa8e')

# 🪏 shovel: wooden handle, grey blade
im=svg('''
 <g transform="rotate(35 68 64)">
  <rect x="62" y="0" width="12" height="80" rx="4" fill="#b07a46"/>
  <path d="M52 0 H84 V10 H52 Z" fill="#8d5a2b"/>
  <path d="M68 76 L68 84" stroke="#757575" stroke-width="10"/>
  <path d="M44 82 H92 V104 Q92 128 68 132 Q44 128 44 104 Z" fill="#9e9e9e"/>
  <path d="M52 88 V106 Q52 120 64 124" fill="none" stroke="#cfcfcf" stroke-width="4" stroke-linecap="round"/></g>''')
save(im,'1fa8f')

# 🫟 splatter: a purple paint splat
pts=[]
for i in range(40):
    a=math.pi*2*i/40; r=34+(14 if i%5==0 else 0)+(6 if i%3==0 else 0)
    pts.append('%.1f,%.1f'%(68+r*math.cos(a),66+r*math.sin(a)*0.92))
im=svg('''
 <polygon points="%s" fill="#8e44ad" stroke="#8e44ad" stroke-width="8" stroke-linejoin="round"/>
 <g fill="#8e44ad"><circle cx="18" cy="30" r="7"/><circle cx="120" cy="28" r="5"/><circle cx="122" cy="104" r="8"/>
  <circle cx="14" cy="100" r="5"/><circle cx="96" cy="124" r="4"/></g>
 <ellipse cx="56" cy="54" rx="10" ry="6" fill="#b06ad0" transform="rotate(-30 56 54)"/>'''%' '.join(pts))
save(im,'1fadf')

# 🇨🇶 Sark: Guernsey's waving flag shape, with Sark's cross and Normandy canton
gg=load('1f1ec_1f1ec'); mask=gg.split()[3]
shade=ImageOps.grayscale(gg)
flat=svg('''
 <rect width="136" height="128" fill="#ffffff"/>
 <rect x="0" y="56" width="136" height="17" fill="#e8112d"/><rect x="59" y="0" width="18" height="128" fill="#e8112d"/>
 <rect x="0" y="0" width="59" height="56" fill="#e8112d"/>
 <g fill="#f9dd16">
  <path d="M14 26 h14 l5 -4 l4 4 h9 l-4 5 h-14 l-5 3 l-5 -3 z"/>
  <path d="M14 42 h14 l5 -4 l4 4 h9 l-4 5 h-14 l-5 3 l-5 -3 z"/></g>''')
# keep the flag's wave: darken where Guernsey's white field is shaded
fp=flat.load(); sp=shade.load()
out=Image.new('RGBA',(W,H)); op=out.load(); mp=mask.load()
for y in range(H):
    for x in range(W):
        if mp[x,y]:
            k=min(1.0, sp[x,y]/235.0) if sp[x,y]>200 else 1.0
            r,g,b,_=fp[x,y]; op[x,y]=(int(r*k),int(g*k),int(b*k),mp[x,y])
edge=Image.new('RGBA',(W,H),(0,0,0,0))
edge.paste((190,190,190,255),(0,0),mask.filter(ImageFilter.MaxFilter(3)))
edge.alpha_composite(out)
save(edge,'1f1e8_1f1f6')
print('done')

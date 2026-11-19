"""Create Android notification artwork from the existing 72Virgin launcher icon.
The monochrome small icon uses a white dove with a transparent background.
The larger rich notification icon uses the original colorful app launcher.
"""
from pathlib import Path
from PIL import Image, ImageFilter
import zipfile, io, math

apk=Path('base/Virgin_native_voice_v28.apk')
with zipfile.ZipFile(apk) as z:
    original=Image.open(io.BytesIO(z.read('res/mipmap-xxxhdpi/ic_launcher.png'))).convert('RGBA')
w,h=original.size
alpha=Image.new('L',original.size,0)
source=original.load()
pixels=alpha.load()
for y in range(h):
    for x in range(w):
        r,g,b,a=source[x,y]
        # The existing icon is a white dove on a blue/pink rounded square.
        # Exclude the outside white corner background to preserve only the bird.
        central=(((x-w/2)/(w*.49))**2+((y-h/2)/(h*.49))**2)<1
        white=r>205 and g>205 and b>205
        if central and white and a>80:
            pixels[x,y]=255
small=Image.new('RGBA',(w,h),(255,255,255,0))
small.putalpha(alpha)
small=small.resize((96,96),Image.Resampling.LANCZOS)
dest=Path('app/src/main/res/drawable-nodpi')
dest.mkdir(parents=True,exist_ok=True)
small.save(dest/'ic_notification_dove.png',optimize=True)
original.resize((96,96),Image.Resampling.LANCZOS).save(dest/'ic_notification_color.png',optimize=True)
print("Created 72Virgin notification icons")

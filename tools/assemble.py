from pathlib import Path
import shutil,zipfile,re,sys
out=Path('72Virgin_v29_unsigned.apk')
shutil.copyfile('app/build/outputs/apk/release/app-release-unsigned.apk',out)
with zipfile.ZipFile(out,'a') as z:
 dex=[n for n in z.namelist() if re.fullmatch(r'classes(\d*)\.dex',n)]
 assert dex
 for i,name in enumerate(['main.dex','bridge.dex'],len(dex)+1):
  z.write(Path('base')/name,f'classes{i}.dex',compress_type=zipfile.ZIP_DEFLATED)
with zipfile.ZipFile(out) as z:assert z.testzip() is None

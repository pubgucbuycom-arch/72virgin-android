from pathlib import Path
import re,sys
dump=Path(sys.argv[1]).read_text()
found=dict((key.lower(),name.split(':')[-1]) for key,name in re.findall(r'\bresource (0x[\da-fA-F]+) ([^\s]+)',dump))
for line in Path('app/stable-ids.txt').read_text().splitlines():
 name,key=line.split(' = ')
 assert found.get(key.lower())==name.split(':')[-1],line

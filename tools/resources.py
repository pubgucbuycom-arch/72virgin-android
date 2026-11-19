from pathlib import Path
import xml.etree.ElementTree as ET
import shutil,sys
decoded=Path(sys.argv[1])
src=Path('app/src/main')
shutil.copytree(decoded/'res',src/'res',dirs_exist_ok=True)
android='http://schemas.android.com/apk/res/android'
ET.register_namespace('android',android)
def attr(k):return '{'+android+'}'+k
tree=ET.parse(decoded/'AndroidManifest.xml');root=tree.getroot()
package=root.attrib.pop('package')
assert package=='com.virgin72.app'
for k in list(root.attrib):
 if 'Version' in k or 'version' in k:root.attrib.pop(k)
for tag in ['uses-sdk']:
 for node in root.findall(tag):root.remove(node)
app=root.find('application');assert not app.get(attr('name'))
app.set(attr('name'),package+'.PushApplication')
app.attrib.pop(attr('debuggable'),None)
for node in app.iter():
 for k in ['name','parentActivityName']:
  v=node.get(attr(k),'')
  if v.startswith('.'):node.set(attr(k),package+v)
ET.SubElement(root,'uses-permission',{attr('name'):'android.permission.POST_NOTIFICATIONS'})
ET.SubElement(root,'uses-permission',{attr('name'):'android.permission.RECEIVE_BOOT_COMPLETED'})
settings=ET.SubElement(app,'activity',{attr('name'):package+'.NotificationSettingsActivity',attr('exported'):'true',attr('theme'):'@android:style/Theme.Material.Light.Dialog.Alert',attr('label'):'72Virgin Alerts'})
launcher=ET.SubElement(settings,'intent-filter')
ET.SubElement(launcher,'action',{attr('name'):'android.intent.action.MAIN'})
ET.SubElement(launcher,'category',{attr('name'):'android.intent.category.LAUNCHER'})
ET.SubElement(app,'activity',{attr('name'):package+'.NotificationOpenActivity',attr('exported'):'false',attr('label'):'72Virgin'})
ET.SubElement(app,'service',{attr('name'):package+'.PollingJob',attr('permission'):'android.permission.BIND_JOB_SERVICE',attr('exported'):'true'})
ET.SubElement(app,'meta-data',{attr('name'):'firebase_messaging_auto_init_enabled',attr('value'):'true'})
ET.SubElement(app,'meta-data',{attr('name'):'firebase_analytics_collection_enabled',attr('value'):'false'})
service=ET.SubElement(app,'service',{attr('name'):package+'.PhoneMessagingService',attr('exported'):'false'})
ET.SubElement(ET.SubElement(service,'intent-filter'),'action',{attr('name'):'com.google.firebase.MESSAGING_EVENT'})
tree.write(src/'AndroidManifest.xml',encoding='utf-8',xml_declaration=True)
public=src/'res/values/public.xml'
ids=ET.parse(public).getroot()
Path('app/stable-ids.txt').write_text(''.join(f"{package}:{n.get('type')}/{n.get('name')} = {n.get('id')}\n" for n in ids.findall('public')))

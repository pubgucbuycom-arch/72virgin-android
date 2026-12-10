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
queries=root.find('queries')
if queries is None: queries=ET.SubElement(root,'queries')
ET.SubElement(ET.SubElement(queries,'intent'),'action',{attr('name'):'android.intent.action.TTS_SERVICE'})
app=root.find('application');assert not app.get(attr('name'))
app.set(attr('name'),package+'.PushApplication')
app.attrib.pop(attr('debuggable'),None)
for node in app.iter():
 for k in ['name','parentActivityName']:
  v=node.get(attr(k),'')
  if v.startswith('.'):node.set(attr(k),package+v)
# Preserve exactly one original Android launcher component. Previous builds
# unintentionally added a second launcher for the notification settings screen.
launchers=[]
for component in list(app):
 if component.tag not in ('activity','activity-alias'):continue
 for filter_node in list(component.findall('intent-filter')):
  actions={v.get(attr('name')) for v in filter_node.findall('action')}
  cats={v.get(attr('name')) for v in filter_node.findall('category')}
  if 'android.intent.action.MAIN' in actions and 'android.intent.category.LAUNCHER' in cats:
   launchers.append((component,filter_node))
assert launchers, 'Bundled base APK must have one original launcher'
for component,filter_node in launchers[1:]:
 component.remove(filter_node)
assert sum(
  1 for component in list(app) if component.tag in ('activity','activity-alias')
  for filter_node in component.findall('intent-filter')
  if any(v.get(attr('name'))=='android.intent.action.MAIN' for v in filter_node.findall('action'))
  and any(v.get(attr('name'))=='android.intent.category.LAUNCHER' for v in filter_node.findall('category'))
)==1
print('Kept one 72Virgin launcher:',launchers[0][0].get(attr('name')))
for component in app.findall('activity'):
 if component.get(attr('name'))==package+'.MainActivity':
  # Verify the two existing HTTPS hosts without changing how MainActivity routes links.
  expected_hosts={'72virgin.com','www.72virgin.com'}
  verified_hosts=set()
  for web_filter in component.findall('intent-filter'):
   actions={x.get(attr('name')) for x in web_filter.findall('action')}
   categories={x.get(attr('name')) for x in web_filter.findall('category')}
   entries=web_filter.findall('data')
   schemes={x.get(attr('scheme')) for x in entries if x.get(attr('scheme'))}
   hosts={x.get(attr('host')) for x in entries if x.get(attr('host'))}
   if ('android.intent.action.VIEW' in actions
       and {'android.intent.category.DEFAULT','android.intent.category.BROWSABLE'} <= categories
       and schemes=={'https'} and hosts and hosts <= expected_hosts):
    assert not any(attr(k) in node.attrib for node in entries for k in ('path','pathPrefix','pathPattern','pathAdvancedPattern','pathSuffix')), 'App Links must preserve all site pages'
    web_filter.set(attr('autoVerify'),'true')
    verified_hosts.update(hosts)
  assert verified_hosts==expected_hosts, 'Missing the existing 72Virgin HTTPS link filter'
  component.set(attr('enableOnBackInvokedCallback'),'true')
  parent_theme=component.get(attr('theme')) or app.get(attr('theme')) or '@android:style/Theme.Material.Light.NoActionBar'
  component.set(attr('theme'),'@style/P72SingleLaunchTheme')
  # A silent system window avoids Android 12+ drawing a separate bird-only splash.
  for qualifier,modern in [('values',False),('values-v31',True)]:
   target=src/'res'/qualifier/'p72_single_launch.xml'
   target.parent.mkdir(parents=True,exist_ok=True)
   values=ET.Element('resources')
   style=ET.SubElement(values,'style',{'name':'P72SingleLaunchTheme','parent':parent_theme})
   ET.SubElement(style,'item',{'name':'android:windowBackground'}).text='@android:color/white'
   if modern:
    ET.SubElement(style,'item',{'name':'android:windowSplashScreenBackground'}).text='@android:color/white'
    ET.SubElement(style,'item',{'name':'android:windowSplashScreenAnimatedIcon'}).text='@android:color/transparent'
   ET.ElementTree(values).write(target,encoding='utf-8',xml_declaration=True)
if not any(x.get(attr('name'))=='android.permission.RECORD_AUDIO' for x in root.findall('uses-permission')):
 ET.SubElement(root,'uses-permission',{attr('name'):'android.permission.RECORD_AUDIO'})
ET.SubElement(root,'uses-permission',{attr('name'):'android.permission.ACCESS_NETWORK_STATE'})
ET.SubElement(root,'uses-permission',{attr('name'):'android.permission.POST_NOTIFICATIONS'})
ET.SubElement(root,'uses-permission',{attr('name'):'android.permission.RECEIVE_BOOT_COMPLETED'})
ET.SubElement(app,'activity',{attr('name'):package+'.PostedLinkBrowserActivity',attr('exported'):'false',attr('process'):':postedlinks',attr('theme'):'@android:style/Theme.Material.Light.NoActionBar',attr('label'):'72Virgin browser',attr('enableOnBackInvokedCallback'):'false'})
settings=ET.SubElement(app,'activity',{attr('name'):package+'.NotificationSettingsActivity',attr('exported'):'false',attr('theme'):'@android:style/Theme.Material.Light.Dialog.Alert',attr('label'):'Phone notifications'})
ET.SubElement(app,'activity',{attr('name'):package+'.OfflineOutboxPickerActivity',attr('exported'):'false',attr('theme'):'@android:style/Theme.Translucent.NoTitleBar',attr('excludeFromRecents'):'true'})
ET.SubElement(app,'activity',{attr('name'):package+'.NotificationOpenActivity',attr('exported'):'false',attr('label'):'72Virgin',attr('launchMode'):'singleTop',attr('documentLaunchMode'):'never'})
ET.SubElement(app,'service',{attr('name'):package+'.PollingJob',attr('permission'):'android.permission.BIND_JOB_SERVICE',attr('exported'):'true'})
ET.SubElement(app,'meta-data',{attr('name'):'firebase_messaging_auto_init_enabled',attr('value'):'true'})
ET.SubElement(app,'meta-data',{attr('name'):'firebase_analytics_collection_enabled',attr('value'):'false'})
service=ET.SubElement(app,'service',{attr('name'):package+'.PhoneMessagingService',attr('exported'):'false'})
ET.SubElement(ET.SubElement(service,'intent-filter'),'action',{attr('name'):'com.google.firebase.MESSAGING_EVENT'})
tree.write(src/'AndroidManifest.xml',encoding='utf-8',xml_declaration=True)
public=src/'res/values/public.xml'
ids=ET.parse(public).getroot()
Path('app/stable-ids.txt').write_text(''.join(f"{package}:{n.get('type')}/{n.get('name')} = {n.get('id')}\n" for n in ids.findall('public')))

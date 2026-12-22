"""Check the integrated sources, and optionally the built APK and decoded manifest."""
from pathlib import Path as P
import re,sys,zipfile,xml.etree.ElementTree as E
a='{http://schemas.android.com/apk/res/android}'
roots=[P(x)/'src/main' for x in ['app','modules/orbit/app','modules/buddy/app']]
names=['com.example','com.orbit.assistant','app.buddy.assistant']
def validate(documents):
    activities=set()
    launcher=[]
    private=False
    for root,namespace in documents:
        for node in root.findall('application/activity'):
            name=node.get(a+'name')
            if name.startswith('.'):name=namespace+name
            assert name not in activities,name
            activities.add(name)
            for cat in node.findall('intent-filter/category'):
                if cat.get(a+'name')=='android.intent.category.LAUNCHER': launcher.append(name)
        for node in root.findall('application/service'):
            if node.get(a+'name')=='com.orbit.assistant.local.OrbitLocalService':
                private=node.get(a+'exported')=='false' and not node.get(a+'process')
    assert private, 'Orbit Local must be private'
    assert launcher==['com.example.MainActivity'],launcher
    routes=re.findall('Feature\\("(Orbit|Buddy)", "(\\w+)"',P('app/src/main/java/com/example/hub/Features.kt').read_text())
    assert len(routes)==len(set(routes))==41
    for app,page in routes+[('Orbit','ShareToOrbit'),('Buddy','Share')]:
        ix=1 if app=='Orbit' else 2
        path=names[ix]+'.'+page+'Activity'
        assert path in activities,path
        assert (roots[ix]/'java'/(path.replace('.','/')+'.java')).exists(),path
    print(f'OK: {len(routes)} internal pages, two share handlers, one launcher, private Orbit Local service')
for folder in roots:
    for f in folder.rglob('*.xml'): E.parse(f)
validate([(E.parse(d/'AndroidManifest.xml').getroot(),n) for d,n in zip(roots,names)])
if len(sys.argv)>1:
    with zipfile.ZipFile(sys.argv[1]) as z:
        assert z.testzip() is None
        for so in ('libproot.so','libbuddyengine.so','libproot-loader.so','libtalloc.so'):
            assert z.getinfo('lib/arm64-v8a/'+so).file_size>0
        assert any(n.startswith('assets/linux/') for n in z.namelist())
if len(sys.argv)>2:
    r=E.parse(sys.argv[2]).getroot()
    assert r.get('package')=='com.aistudio.omniassistant.vrzk'
    validate([(r,r.get('package'))])

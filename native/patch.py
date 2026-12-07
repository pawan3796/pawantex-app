"""Customises the generated Capacitor Android project (run after `npx cap add android`)."""
import os, re, shutil, sys

ROOT = os.path.dirname(os.path.abspath(__file__))
APP = os.path.join(ROOT, '..', 'android', 'app')
MAIN = os.path.join(APP, 'src', 'main')
PKG = os.path.join(MAIN, 'java', 'com', 'pawantex', 'app')


def read(p):
    with open(p, encoding='utf-8') as f:
        return f.read()


def write(p, s):
    with open(p, 'w', encoding='utf-8') as f:
        f.write(s)


# 1. Java: our MainActivity + share plugin
os.makedirs(PKG, exist_ok=True)
for n in ('MainActivity.java', 'PtSharePlugin.java'):
    shutil.copy(os.path.join(ROOT, n), os.path.join(PKG, n))

# 2. Manifest: accept photos shared from WhatsApp, see WhatsApp installed, file provider
mf = os.path.join(MAIN, 'AndroidManifest.xml')
m = read(mf)
filters = '''
            <intent-filter>
                <action android:name="android.intent.action.SEND" />
                <category android:name="android.intent.category.DEFAULT" />
                <data android:mimeType="image/*" />
            </intent-filter>
            <intent-filter>
                <action android:name="android.intent.action.SEND_MULTIPLE" />
                <category android:name="android.intent.category.DEFAULT" />
                <data android:mimeType="image/*" />
            </intent-filter>
'''
if 'android.intent.action.SEND_MULTIPLE' not in m:
    i = m.index('android.intent.category.LAUNCHER')
    j = m.index('</intent-filter>', i) + len('</intent-filter>')
    m = m[:j] + filters + m[j:]
if '<queries>' not in m:
    m = m.replace('<application', '<queries>\n        <package android:name="com.whatsapp" />\n        <package android:name="com.whatsapp.w4b" />\n    </queries>\n\n    <application', 1)
if 'androidx.core.content.FileProvider' not in m:
    prov = '''
        <provider
            android:name="androidx.core.content.FileProvider"
            android:authorities="${applicationId}.fileprovider"
            android:exported="false"
            android:grantUriPermissions="true">
            <meta-data android:name="android.support.FILE_PROVIDER_PATHS" android:resource="@xml/file_paths" />
        </provider>
'''
    m = m.replace('</application>', prov + '    </application>', 1)
write(mf, m)

# 3. File provider paths (cache is where shared photos are written)
xd = os.path.join(MAIN, 'res', 'xml')
os.makedirs(xd, exist_ok=True)
write(os.path.join(xd, 'file_paths.xml'), '''<?xml version="1.0" encoding="utf-8"?>
<paths xmlns:android="http://schemas.android.com/apk/res/android">
    <external-path name="my_images" path="." />
    <cache-path name="my_cache_images" path="." />
    <files-path name="my_files" path="." />
</paths>
''')

# 4. Icons (made from native/icon.png)
from PIL import Image
res = os.path.join(MAIN, 'res')
shutil.rmtree(os.path.join(res, 'mipmap-anydpi-v26'), ignore_errors=True)
ic = Image.open(os.path.join(ROOT, 'icon.png')).convert('RGBA')
for d, sz in (('mdpi', 48), ('hdpi', 72), ('xhdpi', 96), ('xxhdpi', 144), ('xxxhdpi', 192)):
    od = os.path.join(res, 'mipmap-' + d)
    os.makedirs(od, exist_ok=True)
    im = ic.resize((sz, sz), Image.LANCZOS)
    for n in ('ic_launcher.png', 'ic_launcher_round.png', 'ic_launcher_foreground.png'):
        im.save(os.path.join(od, n))

# 5. Version number grows with every build so updates install over the old app
run = int(os.environ.get('GITHUB_RUN_NUMBER', '1'))
bg = os.path.join(APP, 'build.gradle')
g = read(bg)
g = re.sub(r'versionCode \d+', 'versionCode %d' % run, g)
g = re.sub(r'versionName "[^"]*"', 'versionName "1.%d"' % run, g)
write(bg, g)

print('patched OK, version', run)

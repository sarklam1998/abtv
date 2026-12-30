"""Check the packaged TV banner without requiring Android devices or Pillow."""
import re
import struct
import subprocess
import sys
import zipfile


def verify(aapt2, apk):
    def dump(*args):
        return subprocess.check_output([aapt2, 'dump', *args, apk], text=True)

    resources = dump('resources')
    manifest = dump('xmltree', '--file', 'AndroidManifest.xml')
    match = re.search(r'resource (0x[0-9a-f]+) drawable/banner\n((?: +\(.*\n)+)', resources)
    if not match:
        raise SystemExit(f'{apk}: missing drawable/banner')
    resource_id, variants = match.groups()
    banners = re.findall(r'android:banner\([^)]+\)=@(0x[0-9a-f]+)', manifest)
    if banners.count(resource_id) < 2:
        raise SystemExit(f'{apk}: expected drawable/banner on application and TV activity')
    paths = dict(re.findall(r'\((\w+dpi)\) \(file\) (\S+) type=PNG', variants))
    with zipfile.ZipFile(apk) as archive:
        for density, width in [('mdpi', 160), ('hdpi', 240), ('xhdpi', 320),
                               ('xxhdpi', 480), ('xxxhdpi', 640)]:
            if density not in paths:
                raise SystemExit(f'{apk}: missing {density} TV banner')
            with archive.open(paths[density]) as image:
                header = image.read(24)
            if header[:8] != b'\x89PNG\r\n\x1a\n' or struct.unpack('>II', header[16:]) != (width, width * 9 // 16):
                raise SystemExit(f'{apk}: invalid {density} banner dimensions')
    print(f'{apk}: TV banner OK (mdpi to xxxhdpi, xhdpi 320x180)')


if __name__ == '__main__':
    verify(*sys.argv[1:])

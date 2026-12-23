#!/usr/bin/env python3
"""Read APKs without extraction. Check that previews are independent and the full app retains all assets."""
import argparse
import hashlib
from pathlib import Path
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / 'android/app/src/main/assets'
PHOTOS = ROOT / 'server/src/main/resources/static/images'
APK = ROOT / 'android/app/build/outputs/apk'
ABI = {'arm64-v8a', 'armeabi-v7a', 'x86'}
LIBS = ['libimage_processing_util_jni.so', 'libmediapipe_tasks_vision_jni.so']


def check(path, preview):
    with ZipFile(path) as archive:
        names = set(archive.namelist())
        bad = archive.testzip()
        assert bad is None, f'{path} corrupt member {bad}'
        for lib in LIBS:
            arch = {n.split('/')[1] for n in names if n.startswith('lib/') and n.endswith('/' + lib)}
            assert arch == ABI, f'{lib} in {path} for {arch}, expected {ABI}'
        if preview:
            # Android's incremental packager may retain holes where large files used to live.
            padding = path.stat().st_size - sum(file.compress_size for file in archive.infolist())
            assert padding < 4 * 1024 * 1024, 'Rebuild with :app:clean to remove stale APK padding'
        files = {p.relative_to(SOURCE).as_posix(): p for p in SOURCE.rglob('*') if p.is_file()}
        files.update({'images/' + p.relative_to(PHOTOS).as_posix(): p for p in PHOTOS.rglob('*') if p.is_file()})
        stage = {p for p in files if p.startswith('waterfall/')}
        assert {'waterfall/hand_landmarker.task', 'waterfall/monkey.png', 'waterfall/mountain.png'} <= stage
        assert len([p for p in files if p.endswith('.glb')]) >= 5
        assert len([p for p in files if p.startswith('images/')]) >= 50
        for name, original in files.items():
            asset = 'assets/' + name
            if preview and name not in stage:
                assert asset not in names, f'Unneeded preview asset {asset}'
                continue
            assert asset in names, f'Missing {asset} from {path.name}'
            digest = hashlib.sha256(archive.read(asset)).hexdigest()
            assert digest == hashlib.sha256(original.read_bytes()).hexdigest(), f'Mismatch in {asset}'
        print(f'PASS {path.name}  {path.stat().st_size/1048576:.2f} MiB  '
              f'{len(stage if preview else files)} verified assets  {len(ABI)} ABIs')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--full', type=Path, default=APK / 'debug/app-debug.apk')
    parser.add_argument('--preview', type=Path, default=APK / 'waterfallPreview/app-waterfallPreview.apk')
    parser.add_argument('--release', type=Path)
    args = parser.parse_args()
    check(args.full, False)
    check(args.preview, True)
    if args.release:
        check(args.release, False)


if __name__ == '__main__':
    main()

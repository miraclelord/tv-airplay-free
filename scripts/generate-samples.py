"""Generate original moving test patterns; no downloaded video or audio content."""
import hashlib
import json
import os
from pathlib import Path
import subprocess

ROOT = Path(__file__).resolve().parents[1]
DEV = Path(os.environ.get('TV_AIRPLAY_DEV_ROOT', r'E:\lord\android-dev'))
FFMPEG = DEV / 'host-tools' / 'ffmpeg.exe'
ASSETS = ROOT / 'device-probe' / 'src' / 'main' / 'assets'
SAMPLES = [('480p-baseline.mp4', '640x480', 'baseline', '3.0'),
           ('720p-main.mp4', '1280x720', 'main', '3.1'),
           ('1080p-high.mp4', '1920x1080', 'high', '4.0')]


def main():
    ASSETS.mkdir(parents=True, exist_ok=True)
    (ROOT / 'reports').mkdir(exist_ok=True)
    manifest = []
    for name, size, profile, level in SAMPLES:
        target = ASSETS / name
        command = [str(FFMPEG), '-hide_banner', '-loglevel', 'warning', '-y',
                   '-f', 'lavfi', '-i', 'testsrc2=size=' + size + ':rate=30',
                   '-t', '3', '-an', '-c:v', 'libx264', '-preset', 'medium',
                   '-profile:v', profile, '-level:v', level, '-pix_fmt', 'yuv420p',
                   '-b:v', '1800k', '-maxrate', '2200k', '-bufsize', '4400k',
                   '-g', '30', '-threads', '2', '-movflags', '+faststart', str(target)]
        subprocess.run(command, check=True)
        manifest.append(dict(asset=name, resolution=size, profile=profile, level=level,
                             durationSeconds=3, fps=30, expectedFrames=90,
                             sha256=hashlib.sha256(target.read_bytes()).hexdigest(), command=command))
    (ASSETS / 'samples.json').write_text(json.dumps(manifest, indent=2), encoding='utf-8')
    (ROOT / 'reports' / 'samples.json').write_text(json.dumps(manifest, indent=2), encoding='utf-8')
    # Android TV launcher banner: locally authored geometry, no external artwork/fonts.
    from PIL import Image, ImageDraw
    image = Image.new('RGB', (320, 180), '#101923')
    draw = ImageDraw.Draw(image)
    draw.rounded_rectangle((70, 25, 250, 130), radius=8, fill='#203347', outline='#8DD9FF', width=5)
    draw.rectangle((150, 130, 170, 145), fill='#8DD9FF')
    draw.rectangle((120, 145, 200, 150), fill='#8DD9FF')
    draw.line([(95, 90), (120, 90), (135, 60), (155, 110), (175, 75), (225, 75)], fill='#F3F6FA', width=5)
    path = ROOT / 'device-probe' / 'src' / 'main' / 'res' / 'drawable-nodpi' / 'tv_banner.png'
    path.parent.mkdir(parents=True, exist_ok=True)
    image.save(path)


if __name__ == '__main__':
    main()

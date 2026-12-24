#!/usr/bin/env bash
# Makes a realistic folder of sample files in samples/Test69 (everything is generated here, nothing is downloaded).
set -u
sudo apt-get update -qq > /dev/null 2>&1
for p in ffmpeg zip 7zip p7zip-full fonts-dejavu-core; do sudo apt-get install -y -qq "$p" > /dev/null 2>&1 || true; done
which ffmpeg zip 7z
rm -rf samples/Test69; mkdir -p samples/Test69; cd samples/Test69
mkdir -p Pictures Videos Music Docs Archives Empty .hidden_folder "A folder with a really long name that does not fit on one line of the screen at all" Nested/one/two/three Dup1 Dup2
ff() { ffmpeg -nostdin -loglevel error -y "$@"; }
ff -f lavfi -i testsrc2=size=1600x1200 -frames:v 1 Pictures/landscape_01.jpg
ff -f lavfi -i testsrc=size=900x1600 -frames:v 1 Pictures/portrait_02.jpg
ff -f lavfi -i "mandelbrot=size=1200x800" -frames:v 1 Pictures/mandelbrot_03.png
ff -f lavfi -i "color=c=teal:size=800x800,drawbox=x=200:y=200:w=400:h=400:color=orange:t=fill" -frames:v 1 Pictures/square_04.png
ff -f lavfi -i "gradients=size=1080x1350:c0=red:c1=blue" -frames:v 1 Pictures/gradient_05.webp
ff -f lavfi -i "gradients=size=1920x1080:c0=green:c1=yellow" -frames:v 1 Pictures/gradient_06.jpg
ff -f lavfi -i "smptebars=size=1280x720" -frames:v 1 Pictures/bars_07.jpg
ff -f lavfi -i "testsrc2=size=320x240:rate=8" -t 2 Pictures/animated_08.gif
ff -f lavfi -i "cellauto=size=640x640" -frames:v 1 Pictures/cell_09.png
ff -f lavfi -i "life=size=640x480:mold=10:ratio=0.3" -frames:v 1 Pictures/life_10.png
ff -f lavfi -i testsrc2=size=1280x720:rate=30 -f lavfi -i sine=frequency=440 -t 25 -c:v libx264 -preset veryfast -pix_fmt yuv420p -c:a aac Videos/clip_landscape.mp4
ff -f lavfi -i testsrc=size=720x1280:rate=30 -f lavfi -i sine=frequency=550 -t 12 -c:v libx264 -preset veryfast -pix_fmt yuv420p -c:a aac Videos/clip_portrait.mp4
ff -f lavfi -i "mandelbrot=size=640x360:rate=24" -t 6 -c:v libx264 -preset veryfast -pix_fmt yuv420p Videos/fractal.mp4
for i in 1 2 3; do ff -f lavfi -i "sine=frequency=$((300+i*110))" -t $((10+i*7)) -metadata title="Song $i" -metadata artist="Sample Artist" -metadata album="Sample Album" -metadata track="$i" "Music/0$i - Song $i.mp3"; done
ff -f lavfi -i "sine=frequency=700" -t 9 Music/tone.ogg
printf 'Hello from the virtual phone.\nLine two\nLine three with ünïcödé – Tiếng Việt – 日本語\n' > Docs/note.txt
python3 - <<'PY'
import sqlite3, json, os
open('Docs/long_text.txt','w').write('\n'.join(f'{i:04d}  The quick brown fox jumps over the lazy dog.' for i in range(1,1500)))
open('Docs/page.html','w').write('<html><head><title>Sample page</title></head><body><h1>Heading</h1><p>Hello <b>bold</b> <a href="note.txt">link</a></p><ul><li>one</li><li>two</li></ul></body></html>')
json.dump({"name":"sample","list":[1,2,3],"nested":{"a":True,"b":None}},open('Docs/data.json','w'),indent=2)
open('Docs/readme.md','w').write('# Title\n\nSome **bold** text.\n\n- a\n- b\n')
open('Docs/table.csv','w').write('id,name,value\n'+'\n'.join(f'{i},item {i},{i*i}' for i in range(40)))
open('Docs/code.kt','w').write('package demo\n\nfun main() {\n    val list = listOf(1, 2, 3)\n    // print them\n    for (x in list) println("x = $x")\n}\n')
open('Docs/script.sh','w').write('#!/system/bin/sh\necho hello\nls /sdcard\n')
c=sqlite3.connect('Docs/sample.db'); c.execute('create table people(id integer primary key, name text, age int)'); c.execute('create table notes(id integer primary key, body text)')
c.executemany('insert into people(name,age) values(?,?)',[(f'Person {i}',20+i) for i in range(30)]); c.executemany('insert into notes(body) values(?)',[(f'Note number {i}',) for i in range(5)]); c.commit(); c.close()
# a tiny two-page PDF
def pdf(pages):
    objs=['<< /Type /Catalog /Pages 2 0 R >>','<< /Type /Pages /Kids [%s] /Count %d >>'%(' '.join(f'{4+2*i} 0 R' for i in range(len(pages))),len(pages)),'<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>']
    for i,t in enumerate(pages):
        s=f'BT /F1 36 Tf 80 700 Td ({t}) Tj ET'
        objs.append(f'<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Resources << /Font << /F1 3 0 R >> >> /Contents {5+2*i} 0 R >>'); objs.append(f'<< /Length {len(s)} >>\nstream\n{s}\nendstream')
    out='%PDF-1.4\n'; off=[]
    for n,o in enumerate(objs,1): off.append(len(out)); out+=f'{n} 0 obj\n{o}\nendobj\n'
    x=len(out); out+=f'xref\n0 {len(objs)+1}\n0000000000 65535 f \n'+''.join(f'{o:010d} 00000 n \n' for o in off)+f'trailer << /Size {len(objs)+1} /Root 1 0 R >>\nstartxref\n{x}\n%%EOF\n'
    open('Docs/document.pdf','w').write(out)
pdf(['Page one','Page two'])
PY
cp /usr/share/fonts/truetype/dejavu/DejaVuSans.ttf Docs/font.ttf 2>/dev/null || true
printf 'hidden\n' > .hidden_file.txt; printf 'x\n' > .hidden_folder/inside.txt; printf 'deep\n' > Nested/one/two/three/deep.txt
cp Pictures/bars_07.jpg Dup1/copy_a.jpg; cp Pictures/bars_07.jpg Dup2/copy_b.jpg; cp Docs/note.txt Dup1/; cp Docs/note.txt Dup2/note.txt
zip -q -r Archives/files.zip Docs/note.txt Docs/data.json Pictures/square_04.png Nested; tar czf Archives/files.tar.gz Docs/note.txt Docs/readme.md; (7z a -bd -y Archives/files.7z Docs/note.txt Docs/table.csv > /dev/null 2>&1 || true)
head -c 41943040 /dev/urandom > big_40MB.bin
APK=$(python3 - <<'PY'
import glob, os
try:
    import uiautomator2; p=os.path.dirname(uiautomator2.__file__); g=glob.glob(p+'/assets/*.apk'); print(g[0] if g else '')
except Exception: print('')
PY
)
[ -n "$APK" ] && cp "$APK" sample_app.apk
touch -d '2024-02-03 10:11' Docs/readme.md; touch -d '2025-06-07 08:09' Docs/table.csv; touch -d '2026-01-02 03:04' Pictures/bars_07.jpg; touch -d 'yesterday' Docs/data.json
find . -type f | wc -l

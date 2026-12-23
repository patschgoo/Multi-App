import sys, zipfile, collections, os
for p in sys.argv[1:]:
    c = collections.Counter(); u = collections.Counter()
    for i in zipfile.ZipFile(p).infolist():
        n = i.filename; k = n.split('/')[-1] if n.startswith('lib/') else 'dex' if n.endswith('.dex') else 'ocr models' if 'mlkit' in n else 'arsc' if n.endswith('.arsc') else 'res' if n.startswith('res/') else 'other'
        c[k] += i.compress_size; u[k] += i.file_size
    libs = sum(v for k, v in u.items() if k.endswith('.so'))
    print(f'## {os.path.basename(p)} apk={os.path.getsize(p)} libs_unpacked={libs}')
    for k, v in c.most_common(): print(f'   {k:45} {v:>9} {u[k]:>9}')

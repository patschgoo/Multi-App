import json,glob,collections,difflib
c=collections.defaultdict(collections.Counter); T={}
for f in sorted(glob.glob('res/**/result0.json',recursive=True)):
    n=f.split('/')[-2]
    for o in json.load(open(f)):
        for m in('original','auto'):
            e=o['ocr'][m]; k=(e.get('text'),e.get('boxes')); T.setdefault((m,k),len([x for x in T if x[0]==m])); c[m,n]['result %d'%T[m,k]]+=1
        c['picture',n][o['render']['auto']]+=1
for k,v in sorted(c.items()): print(k,dict(v))
for m in('original','auto'):
    v=[k for (x,k) in T if x==m]
    for k in v[1:4]:
        d=[l for l in difflib.unified_diff(v[0][0].split('\n'),k[0].split('\n'),lineterm='',n=0) if l[:2] not in('--','++','@@')]
        print(m,'differs from result 0 in text:',d[:14],'| boxes differ:',sum(a!=b for a,b in zip(v[0][1].split('|'),k[1].split('|'))),'of',len(v[0][1].split('|')))

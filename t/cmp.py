import json,glob,sys,difflib,re
R=sys.argv[1]
def load(n):
    d={}
    for f in glob.glob(f'{R}/**/{n}/result?.json',recursive=True):
        for o in json.load(open(f)): d[o['name']]=o
    return d
V={n:load(n) for n in('base','base2','small','final')}; truth=json.load(open(sys.argv[2]))
print({n:len(d) for n,d in V.items()})
b=V['base']
for n in('base2','small','final'):
    c=dict(corners=[0,0],live=[0,0],snap=[0,0],render=[0,0],ocr=[0,0]);bad=[]
    for k,o in b.items():
        p=V[n].get(k)
        if not p: bad.append((k,'missing'));continue
        assert p['input']==o['input'],k
        def t(w,x,y,l=''):
            c[w][1]+=1; c[w][0]+=x==y
            if x!=y: bad.append((k,w,l,str(x)[:60],str(y)[:60]))
        t('corners',o['corners'],p['corners']);t('snap',o.get('snap'),p.get('snap'))
        for i in range(4): t('live',o['live'][i],p['live'][i],i)
        for e in o['render']: t('render',o['render'][e],p['render'].get(e),e)
        for e in o['ocr']: t('ocr',(o['ocr'][e].get('text'),o['ocr'][e].get('boxes'),o['ocr'][e].get('error')),(p['ocr'][e].get('text'),p['ocr'][e].get('boxes'),p['ocr'][e].get('error')),e)
    print(n,c); print(*bad[:12],sep='\n')
for n,d in V.items():
    if not d: continue
    print(n,'ms detect %.0f live %.0f render %.0f ocr %.0f'%tuple(sum(x)/len(d) for x in([o['detectMs'] for o in d.values()],[o['liveMs'] for o in d.values()],[sum(o['renderMs'].values()) for o in d.values()],[sum(e['ms'] for e in o['ocr'].values()) for o in d.values()])))
def cer(a,c):
    a=re.sub(r'\s+','',a);c=re.sub(r'\s+','',c);p=list(range(len(c)+1))
    for i,x in enumerate(a,1):
        q=[i]
        for j,y in enumerate(c,1): q.append(min(p[j]+1,q[-1]+1,p[j-1]+(x!=y)))
        p=q
    return p[-1]/len(a)
for k,o in b.items():
    e=o['ocr']; s=''
    if k in truth:
        g=truth[k]; s=' wrong chars %.1f%% / %.1f%%'%tuple(100*cer(g['text'],e[m].get('text','')) for m in('original','auto'))
        if o['cornersF']!='none': s+=' corner err %.4f'%max(abs(float(v)-w) for pt,gg in zip(o['cornersF'].split(),g['corners']) for v,w in zip(pt.split(','),gg))
    print(k,o['size'],'page found' if o['corners']!='none' else 'NO PAGE',f"chars {len(e['original'].get('text',''))}/{len(e['auto'].get('text',''))}",s,e['original'].get('error',''))
import cv2,numpy as np
cv2.setNumThreads(4)
fs=sorted(glob.glob(f'{R}/**/base/raw/*.png',recursive=True)); tot=0; differ=0
for f in fs:
    g=glob.glob(f'{R}/**/final/raw/'+f.split('/')[-1],recursive=True)
    if not g: print('no final for',f); continue
    a=cv2.imread(f);c=cv2.imread(g[0]); tot+=1
    if a.shape!=c.shape: print('shape',f,a.shape,c.shape); continue
    d=cv2.absdiff(a,c); m=int(d.max())
    if m: differ+=1; print(f.split('/')[-1],'max diff',m,'pixels differing %.4f%%'%(100*np.count_nonzero(d.max(2))/d[...,0].size))
print('pictures compared pixel by pixel',tot,'different',differ)

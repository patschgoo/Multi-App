import json,glob,collections
T={};C=collections.defaultdict(collections.Counter);A=collections.defaultdict(collections.Counter);inp=collections.defaultdict(set);ms=collections.defaultdict(list)
for f in sorted(glob.glob('res/*/*.json')):
    job,run=f.split('/')[1:]; v=run.split('-')[0]; cpu=open(f'res/{job}/cpu.txt').read().strip()
    for o in json.load(open(f)):
        p=o['pic']; k=(o['text'],o['boxes']); n=T.setdefault((p,k),sum(1 for x in T if x[0]==p)); C[p,v][n]+=1; A[p,job,run,cpu][n]+=1; inp[p].add(o['input']); ms[v].append(o['ms'])
for k in sorted(C): print('SUM',k,dict(C[k]),'different inputs:',len(inp[k[0]]))
for k in sorted(A):
    if any(len(C[k[0],v])>1 for v in('base','final')): print('RUN',k,dict(A[k]))
for p in inp:
    v=[k for(x,k) in T if x==p]
    for i,k in enumerate(v[1:],1):
        a,b=v[0],k; print('DIFF',p,i,'same characters in another order' if sorted(''.join(a[0].split()))==sorted(''.join(b[0].split())) else 'characters differ', 'same lines' if sorted(a[0].split('\n'))==sorted(b[0].split('\n')) else 'lines differ')
print('MS',{v:round(sum(x)/len(x)) for v,x in ms.items()})

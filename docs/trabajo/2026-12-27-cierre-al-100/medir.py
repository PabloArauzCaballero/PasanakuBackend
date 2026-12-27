import subprocess as sp,re,sys,collections
from concurrent.futures import ThreadPoolExecutor
until=sys.argv[1] if len(sys.argv)>1 else None
g=lambda *a:sp.run(['git',*a],capture_output=True,text=True,errors='replace').stdout
refs=[r for r in g('for-each-ref','--format=%(refname)','refs/remotes/origin').split() if not r.endswith('/HEAD')]
def one(r):
    c=r
    if until:
        c=g('rev-list','-1','--before='+until,r).strip()
        if not c: return []
    dirs=[l.split('\t') for l in g('ls-tree','-r',c,'docs/trabajo/').splitlines()]
    return [(p,m.split()[2]) for m,p in dirs if re.search(r'2026-12-(1[7-9]|2\d)[^/]*/(.*/)?PLAN[^/]*\.md$',p)]
s=set()
with ThreadPoolExecutor(4) as ex:
    for x in ex.map(one,refs): s|=set(x)
bl=sorted({b for _,b in s}); out=sp.run(['git','cat-file','--batch'],input=('\n'.join(bl)+'\n').encode(),capture_output=True).stdout
C={};i=0
while i<len(out):
    j=out.index(b'\n',i);h=out[i:j].split();n=int(h[2]);C[h[0].decode()]=out[j+1:j+1+n].decode('utf8','replace');i=j+1+n+1
T=collections.defaultdict(set)
for p,b in s:
    f=p.split('/')[2]
    for l in C[b].splitlines():
        m=re.match(r'\|\s*\**`?(H\d+(?:\.S\d+)?(?:\.M\d+)?)`?\**\s*\|',l)
        if not m or '.M' not in m[1]: continue
        st=l.rstrip().rstrip('|').split('|')[-1].strip(' *`').upper()
        T[f,p,m[1]].add('HECHO' if st.startswith(('HECH','COMPROBAD')) else st[:14])
A=collections.defaultdict(lambda:[0,0])
for (f,_,_),v in T.items():
    k=re.sub(r'2026-12-\d\d-','',f); m=re.match(r'([a-z]\d+)',k); k=m[1] if m else k
    A[k][1]+=1; A[k][0]+='HECHO' in v
print(len(refs),'refs',len(s),'planes; total',sum(a[0] for a in A.values()),sum(a[1] for a in A.values()))
for k,a in sorted(A.items(),key=lambda x:-x[1][1]): print(k,*a,end=' | ')
print()
P=collections.defaultdict(lambda:collections.Counter()); X={}
txt={}
for p,b in s:
    f=p.split('/')[2]
    for l in C[b].splitlines():
        m=re.match(r'\|\s*\**`?(H\d+\S*?\.M\d+)`?\**\s*\|([^|]*)',l)
        if m: txt[f,p,m[1]]=m[2].strip()
with open(sys.argv[2] if len(sys.argv)>2 else '/dev/null','w') as o:
    for k in sorted(T):
        if 'HECHO' not in T[k]:
            st='/'.join(sorted(T[k])); P[k[0]][st]+=1
            o.write(f"{k[0]} | {k[2]} | {st} | {txt.get(k,'')[:170]}\n")
for f,c in sorted(P.items(),key=lambda x:-sum(x[1].values())): print(sum(c.values()),f,dict(c))

import subprocess,re,sys
M=open('M.txt').read().strip()
g=lambda *a,**k: subprocess.run(['git',*a],capture_output=True,text=True,errors='replace',**k).stdout
en=set(l.rstrip('\n') for l in open('enM.txt'))
hs=[];r=None
for l in open('../cmp.txt'):
    m=re.match(r'\[NUEVA\] (\S+)',l)
    if m:r=m.group(1);continue
    m=re.match(r'    ([0-9a-f]{9}) (\S+ \S+) \S+ (.*)',l)
    if m:hs.append((r,*m.groups()))
arbol={}
for l in g('ls-tree','-r',M).splitlines():
    a,p=l.split('\t',1);arbol[p]=a.split()[2]
need=set();J={}
for r,h,d,s in hs:
    fs=[]
    for l in g('show','--raw','--no-abbrev','--no-renames','--format=',h).splitlines():
        a,p=l.split('\t',1);_,_,o,n,_=a.split()
        if p.startswith('docs/') or p.endswith('.md') or re.search(r'clientes/dart|catalogo-|postman|operaciones.json|\.png$|/goldens/',p): continue
        if set(n)=={'0'} or n+'\t'+p in en: continue
        fs.append((p,o,n)); need|={x for x in(o,n,arbol.get(p)) if x and set(x)!={'0'}}
    J[h]=fs
if len(sys.argv)>1:
    print(len(need),file=sys.stderr); print('\n'.join(sorted(need))); sys.exit()
P=subprocess.Popen(['git','cat-file','--batch'],stdin=subprocess.PIPE,stdout=subprocess.PIPE);K={}
NOT=[0]
def b(x):
    if not x or set(x)=={'0'}: return []
    if x not in K:
        P.stdin.write((x+'\n').encode());P.stdin.flush();c=P.stdout.readline().decode().split()
        if c[-1]=='missing': NOT[0]+=1;K[x]=[]
        else: K[x]=P.stdout.read(int(c[2])).decode(errors='replace').split('\n');P.stdout.read(1)
    return K[x]
n=lambda s:re.sub(r'\s+','',s)
allM=None
for r,h,d,s in hs:
    tot=ok=0;falt=[]
    for p,o,nw in J[h]:
        O={n(x) for x in b(o)};A=[x for x in b(nw) if n(x) and n(x) not in O and len(n(x))>12]
        T={n(x) for x in b(arbol.get(p))}
        k=sum(n(x) in T for x in A);tot+=len(A);ok+=k
        if A and k/len(A)<.5: falt.append((p.split('/')[-1],len(A)-k, 'no esta en la union' if p not in arbol else ''))
    print(f'{r[-34:]:34} {h} {d} {ok}/{tot}',f'{100*ok//tot if tot else 100}%',s[:70],'|',falt[:5])

print('blobs que faltan',NOT[0],file=sys.stderr)

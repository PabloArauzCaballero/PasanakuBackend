import subprocess,re,sys,collections,runpy
M=sys.argv[1]; O='/home/user/PasanakuBackend/docs/trabajo/2026-12-25-d1-pases/ensayo/que-quedo-afuera.py'
g=lambda *a: subprocess.run(['git',*a],capture_output=True,text=True,errors='replace').stdout
en=set(l.rstrip('\n') for l in open('enM.txt'))
sub=set(g('log','--since=2026-12-20','--format=%s',M).split('\n'))
refs=[l.split() for l in g('for-each-ref','--format=%(refname) %(objectname)','refs/b').splitlines()]
raw=g('log','--raw','--no-abbrev','--no-renames','--no-merges','--since=2026-12-24','--format=@%H%x09%ci%x09%s',*[r for r,_ in refs],'--not',M)
C={};cur=None
for l in raw.splitlines():
    if l.startswith('@'):
        h,d,s=l[1:].split('\t',2);cur=C[h]=[d,s,0,0,[]]
    elif l.startswith(':'):
        p=l.split('\t',1)[1];b=l.split()[3]
        if p.startswith('docs/') or p.endswith('.md'): continue
        cur[2]+=1
        if b+'\t'+p not in en: cur[3]+=1;cur[4].append(p)
fuera={h:c for h,c in C.items() if c[3] and c[1] not in sub}
txt=open(O).read()
clas={m.group(2).replace('claude/',''):m.group(1) for m in re.finditer(r"^([OCPR]) \| ([^ |]+)",txt,re.M)}
porrama=collections.defaultdict(list)
for r,_ in refs:
    hs=set(g('rev-list','--no-merges','--since=2026-12-24',r,'--not',M).split())
    f=[h for h in hs if h in fuera]
    if f: porrama[r.replace('refs/b/claude/','').replace('refs/b/','')]=f
print('candidatos',len(C),'fuera',len(fuera),'ramas con algo',len(porrama))
# asigno cada commit a la rama mas chica que lo contiene
due={}
for r,f in sorted(porrama.items(),key=lambda x:len(x[1])):
    for h in f: due.setdefault(h,r)
gr=collections.defaultdict(list)
for h,r in due.items(): gr[r].append(h)
for r in sorted(gr):
    k=clas.get(r,'NUEVA')
    print(f'\n[{k}] {r} ({len(gr[r])})') if k in('NUEVA',) else None
    if k=='NUEVA':
        for h in sorted(gr[r],key=lambda h:C[h][0]): print('   ',h[:9],C[h][0][5:16],f'{C[h][3]}/{C[h][2]}',C[h][1][:120])
print('\nya clasificadas con algo afuera:',collections.Counter(clas[r] for r in gr if r in clas))

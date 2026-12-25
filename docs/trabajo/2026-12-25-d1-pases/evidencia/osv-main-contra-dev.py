import subprocess,re,json,urllib.request,sys
from concurrent.futures import ThreadPoolExecutor as T
def git(*a): return subprocess.run(['git',*a],capture_output=True,text=True,check=True).stdout
def pk(b):
    out=set()
    for f in git('ls-tree','-r','--name-only','origin/'+b).splitlines():
        if f.startswith('docs/'): continue
        n=f.rsplit('/',1)[-1]
        if n not in('gradle.lockfile','yarn.lock','pubspec.lock'): continue
        t=git('show',f'origin/{b}:{f}')
        if n=='gradle.lockfile':
            for l in t.splitlines():
                m=re.match(r'([^#:=]+):([^:]+):([^=]+)=(.*)',l)
                if m: out.add(('Maven',f'{m[1]}:{m[2]}',m[3],'prod' if 'runtimeClasspath' in m[4].split(',') else 'dev'))
        elif n=='yarn.lock':
            for m in re.finditer(r'resolution: "(@?[^@"]+)@npm:([^"]+)"',t): out.add(('npm',m[1],m[2],'npm'))
        else:
            for m in re.finditer(r'\n  (\w+):\n(?:    .*\n|      .*\n)*?    source: hosted\n    version: "([^"]+)"',t): out.add(('Pub',m[1],m[2],'pub'))
    return out
def post(u,d):
    return json.load(urllib.request.urlopen(urllib.request.Request(u,json.dumps(d).encode(),{'Content-Type':'application/json'}),timeout=60))
P={b:pk(b) for b in('main','dev')}
allp=sorted({x[:3] for b in P for x in P[b]})
V={}
ch=[allp[i:i+500] for i in range(0,len(allp),500)]
def q(c): return c,post('https://api.osv.dev/v1/querybatch',{'queries':[{'package':{'ecosystem':e,'name':n},'version':v} for e,n,v in c]})
with T(6) as ex:
    for c,r in ex.map(q,ch):
        for p,x in zip(c,r['results']): V[p]=[y['id'] for y in x.get('vulns',[])]
ids=sorted({i for v in V.values() for i in v})
def d(i):
    j=json.load(urllib.request.urlopen('https://api.osv.dev/v1/vulns/'+i,timeout=60))
    return i,(j.get('database_specific',{}).get('severity','?'),','.join(a for a in j.get('aliases',[]) if a.startswith('CVE')),(j.get('summary')or'')[:90])
with T(12) as ex: D=dict(ex.map(d,ids))
for b in P: print(b,'paquetes',len(P[b]),'vulnerables',len({x[:3] for x in P[b] if V[x[:3]]}))
def m(b): return {(x[0],x[1],i):(x[2],x[3]) for x in P[b] for i in V[x[:3]]}
A,B=m('main'),m('dev')
def show(t,K,M):
    print(f'\n## {t} ({len(K)})')
    for k in sorted(K,key=lambda k:({'CRITICAL':0,'HIGH':1,'MODERATE':2,'LOW':3}.get(D[k[2]][0],4),k)):print('|',D[k[2]][0],'|',k[1],M[k][0],'|',M[k][1],'|',k[2],D[k[2]][1],'|',D[k[2]][2],'|')
show('Aparecen al pasar de main a dev',B.keys()-A.keys(),B); show('Desaparecen',A.keys()-B.keys(),A); show('En las dos',A.keys()&B.keys(),B)

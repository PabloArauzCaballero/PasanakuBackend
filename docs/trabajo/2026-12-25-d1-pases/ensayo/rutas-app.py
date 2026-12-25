"""Las rutas que llama la app (apps/movil/lib) contra los contratos. Solo lee. Se corre desde la raiz de un checkout completo:
    python3 docs/trabajo/2026-12-25-d1-pases/ensayo/rutas-app.py
Falsos positivos conocidos: /version (archivo del sitio), audio.m4a (nombre de archivo) y /billetera/{x}/{x} (se arma con una variable)."""
import re,sys,pathlib
sys.path.insert(0,'scripts'); import verificar_rutas_frontend as v
C=v.rutas_del_contrato(); L=pathlib.Path('apps/movil/lib')
CALL=re.compile(r"\.(get|post|put|patch|delete|getUri|postUri)(?:<[^;()]*?>)?\(\s*")
def arg(t,i):
    d=0;q=None;j=i
    while j<len(t):
        c=t[j]
        if q:
            if c=='\\': j+=2; continue
            if c=='$' and t[j+1:j+2]=='{':
                k=1;j+=2
                while k and j<len(t):
                    k+= (t[j]=='{')-(t[j]=='}'); j+=1
                continue
            if c==q: q=None
        elif c in "'\"": q=c
        elif c in '([{': d+=1
        elif c in ')]}':
            if d==0: break
            d-=1
        elif c==',' and d==0: break
        j+=1
    return ' '.join(t[i:j].split())
DEFS=[re.compile(r"(?:static\s+)?(?:const|final|late final)\s+(?:String\s+)?(\w+)\s*=\s*((?:'[^']*'\s*)+)"),
      re.compile(r"String\s+(\w+)\([^)]*\)\s*=>\s*((?:'(?:[^'$]|\$\{(?:[^{}]|\{[^}]*\})*\}|\$\w+)*'\s*)+)"),
      re.compile(r"String\s+get\s+(\w+)\s*=>\s*((?:'[^']*'\s*)+)")]
glob={}
files={p:re.sub(r'(?m)^\s*//.*$','',p.read_text()) for p in L.rglob('*.dart')}
def defs(t):
    d={}
    for r in DEFS:
        for m in r.finditer(t): d.setdefault(m[1],''.join(re.findall(r"'((?:[^'$]|\$\{(?:[^{}]|\{[^}]*\})*\}|\$\w+)*)'",m[2])))
    return d
D={p:defs(t) for p,t in files.items()}
for d in D.values():
    for k,x in d.items():
        if '/' in x: glob.setdefault(k,x)
def lit(e): 
    m=re.match(r"^((?:'(?:[^'$]|\$\{(?:[^{}]|\{[^}]*\})*\}|\$\w+|\$)*'\s*)+)$",e)
    return ''.join(re.findall(r"'((?:[^'$]|\$\{(?:[^{}]|\{[^}]*\})*\}|\$\w+)*)'",m[1])) if m else None
def exp(s,d,n=0):
    def one(m):
        x=(m[1] or m[2]).strip(); b=re.match(r"(?:\w+\.)*(\w+)(?:\(.*\))?$",x,re.S); k=b and b[1]
        w=d.get(k) or (glob.get(k) if k and k.startswith(('_ruta','ruta','_base','base')) else None)
        return exp(w,d,n+1) if w and n<6 and ('/' in w) else '{x}'
    return re.sub(r"\$\{((?:[^{}]|\{[^}]*\})*)\}|\$(\w+)",one,s)
ok=0;mal=[];nr=[]
for p,t in sorted(files.items()):
    for m in CALL.finditer(t):
        e=arg(t,m.end()); s=lit(e)
        if s is None:
            b=re.match(r"(?:\w+\.)*(\w+)(?:\(.*\))?$",e,re.S); w=b and (D[p].get(b[1]) or glob.get(b[1])); 
            if w and '/' in w: s=w
        ln=t[:m.start()].count('\n')+1
        if s is None:
            if re.search(r'(dio|Dio|http|red|cliente)\w*\s*$',t[max(0,m.start()-25):m.start()]): nr.append((p,ln,m[1],e[:90]))
            continue
        r=exp(s,D[p]).split('?')[0]
        if not r.startswith('/'): 
            if '/' in r or r=='{x}': nr.append((p,ln,m[1],r[:90]))
            continue
        M=m[1].replace('Uri','').upper(); r=re.sub(r'^/api/v1','',r)
        if any(a==M and x.match(r) for a,_,x in C): ok+=1
        else: mal.append((M,r,str(p),ln))
print('con contrato',ok); print('SIN',len(mal)); [print('  ',*x) for x in mal]; print('SIN RESOLVER',len(nr)); [print('  ',p,l,a,e) for p,l,a,e in nr]

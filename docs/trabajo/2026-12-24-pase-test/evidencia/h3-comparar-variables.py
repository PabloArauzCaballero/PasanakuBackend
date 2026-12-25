import re,subprocess,sys,yaml
def show(ref,p):
    r=subprocess.run(['git','show',f'{ref}:{p}'],capture_output=True,text=True)
    return r.stdout if r.returncode==0 else None
refs=[('63f','63f1ed691'),('5b3','5b391ffd8'),('dev','HEAD')]
files=['docker-compose.coolify.yml','despliegue/coolify/web.yml','despliegue/coolify/backoffice.yml','despliegue/coolify/movil.yml']
rx=re.compile(r'(?<!\$)\$\{([A-Za-z_][A-Za-z0-9_]*)(?:(:?[-?+])([^}]*))?\}')
data={}
for f in files:
  for tag,ref in refs:
    t=show(ref,f)
    if t is None: continue
    doc=yaml.safe_load(t)
    for svc,d in doc['services'].items():
        def walk(o):
            if isinstance(o,str):
                for m in rx.finditer(o):
                    e=data.setdefault((f,m.group(1)),{}).setdefault(tag,{'svcs':set(),'forms':set()})
                    e['svcs'].add(svc); e['forms'].add((m.group(2) or '')+(m.group(3) or ''))
            elif isinstance(o,dict):
                for v in o.values(): walk(v)
            elif isinstance(o,list):
                for v in o: walk(v)
        walk(d)
    # bare passthrough (KEY: with no value)
    for svc,d in doc['services'].items():
        env=d.get('environment') or {}
        if isinstance(env,dict):
            for k,v in env.items():
                if v is None:
                    e=data.setdefault((f,k),{}).setdefault(tag,{'svcs':set(),'forms':set()}); e['svcs'].add(svc); e['forms'].add('(passthrough)')
for f in files:
  keys=sorted(k for (ff,k) in data if ff==f)
  print('=====',f,'total', {t:sum(1 for k in keys if t in data[(f,k)]) for t,_ in refs})
  for k in keys:
    e=data[(f,k)]
    forms={t:'|'.join(sorted(e[t]['forms'])) or '(sin omision)' for t in e}
    changed = len(set(e)) <3 or len(set(forms.values()))>1
    if changed:
      sv=sorted(e.get('dev',e[max(e)])['svcs'])
      print(k, ' '.join(f"{t}={forms.get(t,'--')}" for t,_ in refs), 'svcs='+','.join(sv[:6])+(f'+{len(sv)-6}' if len(sv)>6 else ''))

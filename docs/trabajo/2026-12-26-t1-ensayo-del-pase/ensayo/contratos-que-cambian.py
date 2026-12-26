"""Que pide el contrato nuevo que el viejo no pedia, por operacion: campos y parametros obligatorios, campos quitados, rutas quitadas."""
import subprocess,yaml,sys
A,B='a1cea2507','61372503e'
def g(c,p):
    r=subprocess.run(['git','show',f'{c}:{p}'],capture_output=True,text=True); return yaml.safe_load(r.stdout) if r.returncode==0 else None
def res(d,x,n=0):
    while isinstance(x,dict) and '$ref' in x:
        y=d
        for k in x['$ref'].lstrip('#/').split('/'): y=y[k]
        x=y
    return x
ps=subprocess.run(['git','ls-tree','-r','--name-only',B,'servicios'],capture_output=True,text=True).stdout.split()
for p in [x for x in ps if '/openapi/' in x and x.endswith('.yaml')]:
    a,b=g(A,p),g(B,p)
    if not a: continue
    for r,ms in a.get('paths',{}).items():
        for m,o in ms.items():
            if m not in('get','post','put','patch','delete'): continue
            n=b['paths'].get(r,{}).get(m)
            if n is None: print('QUITADA',m,r); continue
            pa={(res(a,q)['in'],res(a,q)['name']) for q in o.get('parameters',[]) if res(a,q).get('required')}
            pb={(res(b,q)['in'],res(b,q)['name']) for q in n.get('parameters',[]) if res(b,q).get('required')}
            if pb-pa: print('PARAMETRO NUEVO OBLIGATORIO',m,r,pb-pa)
            def cu(d,o):
                c=res(d,o.get('requestBody',{}) or {}).get('content',{}).get('application/json',{}).get('schema'); c=res(d,c) if c else {}
                return set(c.get('required',[]) or []),set((c.get('properties') or {}))
            (ra,qa),(rb,qb)=cu(a,o),cu(b,n)
            if rb-ra: print('CAMPO NUEVO OBLIGATORIO',m,r,rb-ra)
            if qa-qb: print('CAMPO QUITADO',m,r,qa-qb)
            sa,sb=set(map(str,o.get('responses',{}))),set(map(str,n.get('responses',{})))
            if '410' in sb-sa: print('RETIRADA (410)',m,r)

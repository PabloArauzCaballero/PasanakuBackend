import re,glob,os,subprocess
filas=[]
for svc in sorted(glob.glob('servicios/*/build.gradle.kts')):
    d=os.path.dirname(svc); txt=open(svc).read()
    rol=re.search(r'rol\.set\("(svc_\w+)"\)',txt); esq=re.search(r'esquema\.set\("(\w+)"\)',txt)
    if not rol: continue
    rol=rol.group(1); esq=esq.group(1) if esq else None
    for f in glob.glob(d+'/src/main/java/**/*.java',recursive=True):
        src=open(f).read()
        for m in re.finditer(r'deleteFrom\(\s*([A-Z_][A-Z0-9_]*)\s*\)',src):
            filas.append((d.split('/')[1],rol,f"{esq}.{m.group(1).lower()}",f,src[:m.start()].count('\n')+1))
        for m in re.finditer(r'(?i)DELETE\s+FROM\s+([a-z_]+\.[a-z_]+)',src):
            filas.append((d.split('/')[1],rol,m.group(1).lower(),f,src[:m.start()].count('\n')+1))
q=[]
for s,rol,t,f,l in filas:
    q.append(f"select '{s}|{rol}|{t}|{f}:{l}|'||coalesce((select has_table_privilege('{rol}','{t}','DELETE')::text from pg_class c join pg_namespace n on n.oid=c.relnamespace where n.nspname||'.'||c.relname='{t}'),'TABLA?')")
sql=';\n'.join(q)+';'
out=subprocess.run(['psql','-h','127.0.0.1','-p','5433','-U','pasanaku','-d','pasanaku','-At'],input=sql,capture_output=True,text=True,env={**os.environ,'PGPASSWORD':'pasanaku'})
print(out.stdout,out.stderr[:500])

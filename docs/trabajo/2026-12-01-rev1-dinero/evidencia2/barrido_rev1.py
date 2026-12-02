#!/usr/bin/env python3
"""REV1 · barrido independiente de candados de fila vs privilegio y RLS del rol real.
Uso: barrido_rev1.py <raiz_repo> <psql...>
Por cada forUpdate()/forShare()/forNoKeyUpdate()/forKeyShare()/FOR [NO KEY] UPDATE/FOR [KEY] SHARE en
servicios/*/src/main y plataforma/*/src/main (sin comentarios): tablas candidatas en las 30 lineas previas
(DSL.name("e","t"), FROM/JOIN e.t, y constantes TABLA del archivo). Para cada tabla y el rol svc_<esquema del servicio>:
 - UPDATE en alguna columna (sin el, 42501);
 - si la tabla tiene RLS: alguna politica UPDATE/ALL aplicable al rol (sin ella, FOR UPDATE devuelve CERO filas, en silencio).
Plataforma (Relevo): se evalua contra cada svc_* sobre su <esquema>.evento_dominio."""
import re, sys, pathlib, subprocess
raiz = pathlib.Path(sys.argv[1]); psql = sys.argv[2:]
LOCK = re.compile(r"for(Update|Share|NoKeyUpdate|KeyShare)\(\)|\bFOR\s+(NO\s+KEY\s+)?UPDATE\b|\bFOR\s+(KEY\s+)?SHARE\b")
T1 = re.compile(r'DSL\.name\(\s*"([a-z_]+)"\s*,\s*"([a-z_]+)"\s*\)'); T2 = re.compile(r"\b(?:FROM|JOIN)\s+([a-z_]+)\.([a-z_]+)", re.I)
def q(sql): return subprocess.run(psql+["-At","-c",sql],capture_output=True,text=True,check=True).stdout.strip()
def chequear(rol, tabla):
    if q(f"select to_regclass('{tabla}') is null")=="t": return "TABLA INEXISTENTE"
    priv = q(f"select has_any_column_privilege('{rol}','{tabla}','UPDATE')")=="t"
    rls = q(f"select relrowsecurity from pg_class where oid='{tabla}'::regclass")=="t"
    pol = q(f"select count(*) from pg_policies p where (p.schemaname||'.'||p.tablename)='{tabla}' and p.cmd in ('UPDATE','ALL') and ('public'=any(p.roles) or exists(select 1 from unnest(p.roles) r where pg_has_role('{rol}', r, 'MEMBER')))")
    estado = "OK" if priv and (not rls or int(pol)>0) else ("SIN UPDATE (42501)" if not priv else "RLS SIN POLITICA UPDATE (0 filas en silencio)")
    return f"{'UPDATE' if priv else 'sin-UPDATE'} rls={'si' if rls else 'no'} pol_upd={pol} -> {estado}"
filas=[]; malas=0
dirs=[(d, d.parent.parent.name) for d in raiz.glob("servicios/*/src/main")]+[(d,"plataforma") for d in raiz.glob("plataforma/*/src/main")]
for d,serv in sorted(dirs):
    for f in sorted(d.rglob("*.java")):
        L=f.read_text(encoding="utf-8").splitlines(); txt="\n".join(L)
        for i,l in enumerate(L):
            s=l.strip()
            if s.startswith(("//","*","/*")) or not LOCK.search(l): continue
            w="\n".join(L[max(0,i-30):i+1]); ts=T1.findall(w)+T2.findall(w)
            if not ts and "TABLA" in w:
                m=re.search(r'TABLA\w*\s*=\s*DSL\.table\(\s*DSL\.name\(\s*"([a-z_]+)"\s*,\s*"([a-z_]+)"',txt); ts=[m.groups()] if m else []
            ts=list(dict.fromkeys(".".join(t) for t in ts))
            rel=f.relative_to(raiz)
            if serv=="plataforma":
                for esq in q("select nspname from pg_namespace n join pg_class c on c.relnamespace=n.oid where c.relname='evento_dominio'").split():
                    r=chequear("svc_"+esq, esq+".evento_dominio"); filas.append((serv,"svc_"+esq,esq+".evento_dominio",f"{rel}:{i+1}",r)); malas+= not r.endswith("OK")
                continue
            rol="svc_"+serv.replace("-","_")
            if not ts: filas.append((serv,rol,"?",f"{rel}:{i+1}","TABLA NO RESUELTA")); malas+=1; continue
            for t in ts:
                r=chequear(rol,t); filas.append((serv,rol,t,f"{rel}:{i+1}",r)); malas+= not r.endswith("OK")
for x in filas: print("  ".join(x))
print(f"candados (fila,tabla): {len(filas)} · con problema: {malas}")
print("\n## funciones de la base con candado de fila (todas las de pg_proc, no solo restricciones.sql)")
print(q("select n.nspname||'.'||p.proname||'  security_definer='||p.prosecdef from pg_proc p join pg_namespace n on n.oid=p.pronamespace where p.prosrc ~* 'for\\s+(no\\s+key\\s+)?update|for\\s+(key\\s+)?share' and n.nspname not in ('pg_catalog','information_schema') order by 1"))

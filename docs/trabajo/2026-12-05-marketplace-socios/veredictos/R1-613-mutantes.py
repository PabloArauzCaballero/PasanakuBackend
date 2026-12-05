"""Mutantes propios de la revisora R1 (PR #613), distintos de los del PR: cada uno se aplica en una transaccion y se
corre adentro h1-invariantes.sql del head revisado (su ROLLBACK revierte el mutante). Uso, desde un checkout del head:
    PGHOST=... PGPORT=... PGUSER=... PGPASSWORD=... PGDATABASE=... python3 -I R1-613-mutantes.py
"""
import os, subprocess, re, sys
SUITE=os.environ.get("SUITE", "docs/trabajo/2026-12-05-marketplace-socios/evidencia/h1-invariantes.sql")
def psql(*a, entrada=None):
    return subprocess.run(["psql","-X","-q","-At",*a],input=entrada,text=True,capture_output=True)
def fdef(f): return psql("-c",f"SELECT pg_get_functiondef('publicidad.{f}'::regproc)").stdout
def fn(f, old, new):
    d=fdef(f); assert old in d, (f, old); return d.replace(old,new,1)+";\n"
M={
 "A1 sugerencia sin chequeo de comprador": fn("fn_pub_sugerencia_elegible","v_comprador IS DISTINCT FROM NEW.sugerida_por\n     OR ","") ,
 "A2 sugerencia sin chequeo de socio": fn("fn_pub_sugerencia_elegible","\n     OR v_socio IS DISTINCT FROM NEW.socio_comercial_id",""),
 "A3 sugerencia acepta RETENIDA": fn("fn_pub_sugerencia_elegible","('ENTREGA_CONFIRMADA', 'PAGADA')","('ENTREGA_CONFIRMADA', 'PAGADA', 'RETENIDA')"),
 "A4 sugerencia rechaza PAGADA": fn("fn_pub_sugerencia_elegible","('ENTREGA_CONFIRMADA', 'PAGADA')","('ENTREGA_CONFIRMADA')"),
 "A5 reseña rechaza ENTREGA_CONFIRMADA": fn("fn_pub_resena_elegible","('ENTREGA_CONFIRMADA', 'PAGADA')","('PAGADA')"),
 "A6 reseña inmutable sin compra": fn("fn_pub_resena_inmutable","NEW.compra_a_aliado_id IS DISTINCT FROM OLD.compra_a_aliado_id\n     OR ",""),
 "A7 reseña inmutable sin autor": fn("fn_pub_resena_inmutable","\n     OR NEW.escrita_por IS DISTINCT FROM OLD.escrita_por",""),
 "A8 respuesta: tupla sin respondida_por": fn("fn_pub_resena_inmutable","(NEW.respuesta_socio, NEW.respondida_por, NEW.respondida_en, NEW.clave_respuesta)\n         IS DISTINCT FROM (OLD.respuesta_socio, OLD.respondida_por, OLD.respondida_en, OLD.clave_respuesta)","(NEW.respuesta_socio, NEW.respondida_en, NEW.clave_respuesta)\n         IS DISTINCT FROM (OLD.respuesta_socio, OLD.respondida_en, OLD.clave_respuesta)"),
 "A9 respuesta: tupla sin respondida_en": fn("fn_pub_resena_inmutable","(NEW.respuesta_socio, NEW.respondida_por, NEW.respondida_en, NEW.clave_respuesta)\n         IS DISTINCT FROM (OLD.respuesta_socio, OLD.respondida_por, OLD.respondida_en, OLD.clave_respuesta)","(NEW.respuesta_socio, NEW.respondida_por, NEW.clave_respuesta)\n         IS DISTINCT FROM (OLD.respuesta_socio, OLD.respondida_por, OLD.clave_respuesta)"),
 "A10 respuesta: solo compara el texto": fn("fn_pub_resena_inmutable","(NEW.respuesta_socio, NEW.respondida_por, NEW.respondida_en, NEW.clave_respuesta)\n         IS DISTINCT FROM (OLD.respuesta_socio, OLD.respondida_por, OLD.respondida_en, OLD.clave_respuesta)","NEW.respuesta_socio IS DISTINCT FROM OLD.respuesta_socio"),
 "A11 sugerencia inmutable sin compra": fn("fn_pub_sugerencia_inmutable","NEW.compra_a_aliado_id IS DISTINCT FROM OLD.compra_a_aliado_id\n     OR ",""),
 "A12 sugerencia inmutable sin socio": fn("fn_pub_sugerencia_inmutable","\n     OR NEW.socio_comercial_id IS DISTINCT FROM OLD.socio_comercial_id",""),
 "A13 sugerencia inmutable sin autor": fn("fn_pub_sugerencia_inmutable","\n     OR NEW.sugerida_por IS DISTINCT FROM OLD.sugerida_por",""),
 "A14 sugerencia inmutable sin clave": fn("fn_pub_sugerencia_inmutable","\n     OR NEW.clave_idempotencia IS DISTINCT FROM OLD.clave_idempotencia",""),
 "A15 sin UNIQUE una denuncia por persona": "ALTER TABLE publicidad.denuncia_resena DROP CONSTRAINT uq_denuncia_resena_denunciante;\n",
 "A16 CHECK respuesta sin respondida_en": "ALTER TABLE publicidad.resena_compra DROP CONSTRAINT ck_resena_compra_respuesta; ALTER TABLE publicidad.resena_compra ADD CONSTRAINT ck_resena_compra_respuesta CHECK ((respuesta_socio IS NULL AND respondida_por IS NULL AND clave_respuesta IS NULL) OR (respuesta_socio IS NOT NULL AND respondida_por IS NOT NULL AND clave_respuesta IS NOT NULL));\n",
 "A17 sin trigger de elegibilidad de sugerencia": "DROP TRIGGER tg_sugerencia_socio_elegible ON publicidad.sugerencia_socio;\n",
 "A18 sin CHECK estrellas de sugerencia": "ALTER TABLE publicidad.sugerencia_socio DROP CONSTRAINT ck_sugerencia_socio_estrellas;\n",
 "A19 denuncia: clave nullable": "ALTER TABLE publicidad.denuncia_resena ALTER COLUMN clave_idempotencia DROP NOT NULL;\n",
}
suite=open(SUITE).read().replace("BEGIN;","",1)
vivos=0
for k,sql in M.items():
    r=psql("-v","ON_ERROR_STOP=1",entrada="BEGIN;\n"+sql+suite)
    m=re.findall(r"^(\d+)\|(\d+)$",r.stdout,re.M)
    if not m: print(k,"ERROR",r.stderr[-300:]); vivos+=1; continue
    p,f=m[-1]; st="MUERE" if int(f)>0 else "SOBREVIVE"
    if st=="SOBREVIVE": vivos+=1
    print(f"{k}: {p}|{f} -> {st}")
print("vivos",vivos)

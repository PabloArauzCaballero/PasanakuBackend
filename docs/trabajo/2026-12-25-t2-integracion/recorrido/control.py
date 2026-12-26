#!/usr/bin/env python3
"""T2 · control del ensayo local. Solo lee.

    control.py cuadre       FALLA si algo no cuadra, si una entrega pagada no tiene su asiento exacto, o si el consumo contable no esta como en TEST
    control.py variables    compara las variables con que corren los contenedores contra las que TEST toma del compose de Coolify

Lo que TEST vale de verdad vive en Coolify y no se ve desde aca: se compara contra el valor por OMISION de docker-compose.coolify.yml, y lo
que ahi no tiene omision se lista aparte. Nunca se imprime un secreto.
"""
import json, pathlib, re, subprocess, sys
import yaml
RAIZ = pathlib.Path(subprocess.run(["git", "-C", str(pathlib.Path(__file__).parent), "rev-parse", "--show-toplevel"], capture_output=True, text=True).stdout.strip())
SECRETA = re.compile(r"_SERVICIO_|SEMILLA|CLAVE|PEPPER|PIMIENTA|SECRET|LLAVE|CREDENCIAL|TOKEN|PASSWORD|API_KEY|PRIVATE")
IGUALES_EN_TEST = ("CONSUMO_DE_ASIENTOS_HABILITADO", "CONSUMO_DE_APORTES_HABILITADO")
# Lo que el ensayo lleva distinto de TEST a proposito. Cualquier otra diferencia hace FALLAR `variables`.
ACEPTADAS = [(re.compile(r + r"\Z"), m) for r, m in (
    (r"[A-Z_]+_SERVICIO_(CLAVE|TELEFONO|TOTP_SEMILLA)|CONTACTO_LLAVE(S|_VIGENTE)|PUBLICIDAD_ENTREGA_PEPPER|SOCIOS_CUENTAS_PIMIENTA|ENTREGAS_PROVEEDOR_DESEMBOLSO_SECRETO", "clave propia de cada ambiente"),
    (r"(COMPRA|TRANSFERENCIA|CUENTA_DESTINO|CUOTA)_EXIGIR_SEGUNDO_FACTOR", "la guia de TEST las carga en true"),
    (r"RETIRO_DESEMBOLSO_MODO|CRIBADO_LISTAS_SIMULADAS|QR_NEGOCIO_DE_PRUEBA_SOCIO", "doble declarado; la guia de TEST carga el mismo modo de prueba"),
    (r"INVERSIONES_(ALIADO_[A-Z_]+|ORDENES_HABILITADAS)", "aliado simulado: en TEST las ordenes estan apagadas"),
    (r"ENTREGAS_(ACH_SIMULADO_HABILITADO|ENTREGA_AUTOMATICA_HABILITADA|METODO_DESEMBOLSO|PROVEEDOR_DESEMBOLSO_(HABILITADO|ID))", "banco simulado: sin esto nadie cobra su turno en el ensayo"),
    (r"CUENTA_LOGICA_BANCO_PROPIO_BOB", "la guia de TEST carga 1.1.04, provisoria"),
    (r"IDENTIDAD_CORREO_(ALTA|ALTA_POR_RED|DINERO)$", "cupo de correos subido: todas las personas de prueba salen de una sola conexion"),
    (r"SOCIOS_KYB_NIVEL_KYC_MINIMO", "la guia de TEST carga BASICO"),
    (r"CRIBADO_DOBLE_(DISPONIBLE|REGISTROS)", "nombres sinteticos para provocar una coincidencia; las listas de verdad no se prueban"),
    (r"CONSUMO_DE_SOCIOS_HABILITADO|SOCIOS_RETIROS_(HABILITADOS|ENFRIAMIENTO)", "para poder probar el retiro del negocio; la espera real (PT72H) no se prueba"),
    (r"PILOTO_MAX_(GRUPOS|PERSONAS)", "el ensayo crea mas personas que el piloto"),
    (r"ALARMAS_VIGIA_HABILITADO|GRUPOS_PRECALENTAMIENTO_HABILITADO", "solo los enciende el despliegue"),
    (r"PORTAL_SOCIOS_URL|TABLEROS_URL|TRAZAS_HABILITADAS", "direcciones y trazas locales"))]
def sql(q):
    p = subprocess.run(["docker", "exec", "-i", "aportaya-postgres", "psql", "-U", "pasanaku", "-d", "pasanaku", "-X", "-qtA", "-F", "|", "-v", "ON_ERROR_STOP=1"], input=q, capture_output=True, text=True)
    if p.returncode: sys.exit("no pude leer la base: " + p.stderr.strip()[:300])
    return [l.split("|") for l in p.stdout.splitlines() if l]
def corriendo(s):
    p = subprocess.run(["docker", "inspect", "-f", "{{json .Config.Env}}", "aportaya-" + s], capture_output=True, text=True)
    return dict((x + "=").split("=", 1) if "=" not in x else x.split("=", 1) for x in json.loads(p.stdout)) if p.returncode == 0 else None
def de_test():
    d = yaml.safe_load((RAIZ / "docker-compose.coolify.yml").read_text())["services"]; r = {}
    for s, v in d.items():
        e = v.get("environment") or {}; e = e if isinstance(e, dict) else dict(x.split("=", 1) for x in e)
        r[s] = {}
        for k, x in e.items():
            x = "" if x is None else str(x); m = re.fullmatch(r"\$\{([A-Z0-9_]+)(?::?-(.*))?\}", x, re.S)
            r[s][k] = (None if m[2] is None else m[2]) if m else (None if "${" in x and ":-" not in x else x)
    return r
def cuadre():
    mal = []; t = de_test().get("nucleo-financiero", {}); n = corriendo("nucleo-financiero") or {}
    for v in IGUALES_EN_TEST:
        if n.get(v) != t.get(v): mal.append(f"nucleo-financiero corre con {v}={n.get(v)} y TEST lo lleva en {t.get(v)}: el ensayo no prueba lo mismo")
    d = sql("SELECT a.numero FROM nucleo_financiero.asiento_contable a LEFT JOIN nucleo_financiero.movimiento_contable m ON m.asiento_id=a.id GROUP BY a.numero HAVING coalesce(sum(m.debe),0) <> coalesce(sum(m.haber),0) OR count(m.*) < 2")
    if d: mal.append(f"asientos descuadrados o sin lineas: {[x[0] for x in d]}")
    b = sql("SELECT b.id FROM nucleo_financiero.cuenta_billetera b LEFT JOIN (SELECT cuenta_billetera_id c, sum(CASE sentido WHEN 'CREDITO' THEN monto ELSE -monto END) s FROM nucleo_financiero.movimiento_billetera GROUP BY 1) m ON m.c=b.id WHERE b.saldo_total<>coalesce(m.s,0) OR (b.saldo_disponible<0 AND NOT b.permite_saldo_negativo) OR b.saldo_retenido<0")
    if b: mal.append(f"billeteras distintas de sus movimientos: {[x[0][:8] for x in b]}")
    # Una entrega PAGADA (orden acreditada por el banco) descarga el pozo una sola vez y por su neto: un asiento por entrega.
    e = sql("""SELECT e.id, e.monto_neto_a_entregar, count(DISTINCT a.id), coalesce(sum(m.debe) FILTER (WHERE c.codigo='2.1.02'),0)
                 FROM entregas.entrega_fondo e JOIN entregas.orden_desembolso o ON o.entrega_id=e.id AND o.estado='ACREDITADA'
                 LEFT JOIN nucleo_financiero.asiento_contable a ON a.origen_id=e.id AND a.origen_tipo='ENTREGA'
                 LEFT JOIN nucleo_financiero.movimiento_contable m ON m.asiento_id=a.id LEFT JOIN nucleo_financiero.cuenta_contable c ON c.id=m.cuenta_id GROUP BY 1,2""")
    for i, neto, n_, pozo in e:
        if n_ != "1" or float(pozo) < float(neto): mal.append(f"entrega {i[:8]} pagada por {neto}: {n_} asientos, descarga del pozo {pozo}")
    p = sql("SELECT coalesce(sum(m.haber-m.debe),0) FROM nucleo_financiero.movimiento_contable m JOIN nucleo_financiero.cuenta_contable c ON c.id=m.cuenta_id WHERE c.codigo='2.1.01'")[0][0]
    q = sql("SELECT coalesce(sum(saldo_total),0) FROM nucleo_financiero.cuenta_billetera WHERE tipo='USUARIO' AND moneda='BOB'")[0][0]
    if p != q: mal.append(f"2.1.01 del mayor {p} y billeteras de personas {q}")
    print(f"entregas pagadas {len(e)}; 2.1.01 {p}; billeteras de personas {q}"); [print("FALLA ·", x) for x in mal]; print("CUADRE:", "FALLA" if mal else "OK"); return 1 if mal else 0
def variables():
    t = de_test(); dif, sin, solo_e, solo_t = {}, {}, {}, {}
    ver = lambda k, v: "<secreto>" if SECRETA.search(k) and v else (v if v != "" else "(vacia)")
    for s in sorted(p.name for p in (RAIZ / "servicios").iterdir()):
        n = corriendo(s)
        if n is None or s not in t: print("sin contenedor o fuera de TEST:", s); continue
        n = {k: v for k, v in n.items() if k not in ("PATH", "JAVA_HOME", "JAVA_VERSION", "LANG", "LANGUAGE", "LC_ALL", "JAVA_TOOL_OPTIONS")}
        for k in sorted(set(n) | set(t[s])):
            if k not in t[s]: solo_e.setdefault((k, ver(k, n[k])), []).append(s)
            elif k not in n: solo_t.setdefault((k, "sin omision" if t[s][k] is None else ver(k, t[s][k])), []).append(s)
            elif t[s][k] is None: sin.setdefault((k, ver(k, n[k])), []).append(s)
            elif n[k] != t[s][k]: dif.setdefault((k, ver(k, n[k]), ver(k, t[s][k])), []).append(s)
    w = lambda l: "todos" if len(l) > 14 else ",".join(l)
    print(f"== DIFIEREN ({len(dif)}): variable | ensayo | TEST por omision | servicios"); motivo = lambda k: next((m for r, m in ACEPTADAS if r.match(k)), None)
    [print(" | ".join(k), "|", w(v), "|", motivo(k[0]) or "SIN MOTIVO") for k, v in sorted(dif.items())]
    print(f"\n== TEST LAS CARGA EN COOLIFY, sin omision ({len(sin)}): no se pueden comparar desde el repositorio"); [print(k[0], "| ensayo", k[1], "|", w(v)) for k, v in sorted(sin.items())]
    print(f"\n== SOLO EN EL ENSAYO ({len(solo_e)})"); [print(" | ".join(k), "|", w(v)) for k, v in sorted(solo_e.items())]
    print(f"\n== SOLO EN TEST ({len(solo_t)})"); [print(" | ".join(k), "|", w(v)) for k, v in sorted(solo_t.items())]
    # Lo documentado por D1 desde la guia: si el ensayo lo lleva apagado, no prueba lo que TEST va a hacer.
    raras = sorted({k[0] for k in dif if not motivo(k[0])} | {k[0] for k in dif if "EXIGIR_SEGUNDO_FACTOR" in k[0] and not k[0].startswith("CUOTA") and k[1] != "true"})
    print("\nVARIABLES:", f"FALLA, difieren de TEST sin motivo: {raras}" if raras else "OK, solo difiere lo declarado"); return 1 if raras else 0
sys.exit({"cuadre": cuadre, "variables": variables}[sys.argv[1]]())

#!/usr/bin/env python3
"""E7 · el alta completa y la matriz negativa por HTTP (gateway y servicios REALES, PostgreSQL y Kafka reales), con dos operadores.

Uso: recorrido_nuevo.py <TMP del stack de despliegue/ensayos/ciclo_central_stack.sh>, con conversaciones tambien arriba. Datos sinteticos.

Unico doble: el buzon de correo. En perfil local el enlace no sale del servicio y la base guarda solo su HMAC, asi que el guion
reemplaza ese HMAC por el de un token propio (con la clave LOCAL del compose, que no es un secreto). El resto del camino de la
invitacion —consultar, enrolar TOTP, definir la clave, ingresar— es el real."""
import hashlib
import hmac
import pathlib
import secrets
import sys
import threading
import time
import uuid

RAIZ = pathlib.Path(__file__).resolve().parents[4]
sys.path.insert(0, str(RAIZ / "scripts"))
import ciclo_central_recorrido as c  # noqa: E402

TMP = pathlib.Path(sys.argv[1])
VERBOSO = "-v" in sys.argv
c.PYLIB, c.SECRETOS = TMP / "pylib", TMP / "secretos-e7"
c.OPERADORES = {"carga": ("SINT-E7-CAR", "+59170009701", "OPERADOR_PUBLICIDAD"),
                "aprueba": ("SINT-E7-APR", "+59170009702", "OPERADOR_PUBLICIDAD"),
                "cumplimiento": ("SINT-E7-CUM", "+59170009703", "OFICIAL_CUMPLIMIENTO"),
                "cumplimiento2": ("SINT-E7-CU2", "+59170009704", "OFICIAL_CUMPLIMIENTO"),
                "supervisa": ("SINT-E7-SUP", "+59170009705", "SUPERVISOR_CUMPLIMIENTO")}
CLAVE_LOCAL = "invitaciones-local-no-es-la-de-produccion-0001"
fallas, total = [], 0


class Bit:
    def linea(self, t=""):
        if VERBOSO:
            print(t[:420])


c.B = Bit()


def ver(que, r, estado, codigo=None):
    global total
    total += 1
    cod = r.get("codigo") if isinstance(r.cuerpo, dict) else None
    ok = r.estado == estado and (codigo is None or cod == codigo)
    print(f"{'PASS ' if ok else 'FALLA'} {que} -> {r.estado} {cod or ''}{'' if ok else f'  (se esperaba {estado} {codigo or str()}) {str(c.enmascarar(r.cuerpo))[:300]}'}")
    if not ok:
        fallas.append(que)
    return r


def cierto(que, ok, dato=""):
    global total
    total += 1
    print(f"{'PASS ' if ok else 'FALLA'} {que} {dato}")
    if not ok:
        fallas.append(que)


prep = c.preparar()
tok = {a: c.ingresar(t, prep["clave"], prep["huella"], s, a)[0] for a, (t, s) in prep["ops"].items()}
CARGA, APRUEBA = tok["carga"], tok["aprueba"]


def persona_verificada():
    """Una persona que se registra, manda documento y fotos, y a la que cumplimiento aprueba: sin tocar su nivel a mano."""
    t, s = prep["ops"]["cumplimiento"]
    c.CTX["tok_cum"], _ = c.ingresar(t, prep["clave"], prep["huella"], s, "cumplimiento")
    p = c.alta(prep, "representante legal")
    ruta = f"/socios/expedientes/{SONDA}"
    antes = c.http("GET", ruta, CARGA)["version"]
    ver("0 sin verificar todavia no puede representar", c.http("PUT", f"{ruta}/representante-legal", CARGA, {"version": antes, "correo": p["correo"]}, idem=True), 409, "AP-CU143-04")
    c.subir_fotos(p)
    ver("0 cumplimiento aprueba su identidad", c.aprobar(p), 200)
    cierto("0 kyc le otorgo BASICO", c.uno(f"SELECT nivel_kyc || '/' || estado FROM identidad.usuario WHERE id='{p['uid']}'") == "BASICO/ACTIVO")
    return p


def persona_de(usuario_id):
    """Abre la invitacion viva de esa persona como lo haria desde su correo y devuelve como ingresar."""
    token = secrets.token_urlsafe(32)
    firma = hmac.new(CLAVE_LOCAL.encode(), f"cuenta-token:{token}".encode(), hashlib.sha256).hexdigest()
    c.sql(f"UPDATE identidad.token_verificacion SET hash_token='{firma}' WHERE usuario_id='{usuario_id}' AND proposito='INVITACION_SOCIO' AND estado IN ('EMITIDO','ENVIADO')")
    q = ver("  consultar la invitacion", c.http("POST", "/cuenta/invitacion/consultar", cuerpo={"token": token}), 200)
    cierto("  pide segundo factor", q.get("requiereFactor") is True)
    f = ver("  iniciar el TOTP", c.http("POST", "/cuenta/invitacion/factor", cuerpo={"token": token}), 201)
    clave = "Clave-Sintetica-" + secrets.token_hex(6)
    codigo = c.totp(f["semilla"])
    ver("  definir clave y TOTP", c.http("POST", "/cuenta/invitacion/completar", cuerpo={"token": token, "claveNueva": clave, "factorId": f["factorId"], "codigo": codigo}), 200)
    r = c.http("POST", "/cuenta/invitacion/consultar", cuerpo={"token": token})
    cierto("  el enlace no sirve dos veces", r.estado >= 400, f"-> {r.estado} {r.get('codigo')}")
    return {"clave": clave, "semilla": f["semilla"], "usado": int(time.time()) // 30}


def ingresar(correo, p):
    paso = int(time.time()) // 30
    while int(time.time()) // 30 == paso and p.get("usado") == paso:
        time.sleep(0.5)   # un codigo TOTP sirve una sola vez: se espera el siguiente
    p["usado"] = int(time.time()) // 30
    r = c.http("POST", "/sesiones", cuerpo={"correo": correo, "credencial": p["clave"], "huellaDispositivo": f"web-{uuid.uuid4()}", "plataforma": "WEB", "factor": {"tipo": "TOTP", "valor": c.totp(p["semilla"])}})
    ver(f"  ingreso al portal con clave y TOTP", r, r.estado if r.estado in (200, 201) else 200)
    return r["tokenAcceso"]


def alta(nombre, n):
    """El alta completa de un negocio, hasta el paquete."""
    datos = {"razonSocial": f"{nombre} {n}", "nit": str(10**8 + n), "matriculaSeprec": f"SEP-{n}", "domicilioLegal": "Calle Ficticia 123", "emailContacto": f"n{n}@ejemplo.invalid"}
    e = ver("1 abrir el expediente", c.http("POST", "/socios/expedientes", CARGA, datos, idem=True), 201)
    sid, ruta = e["socioId"], f"/socios/expedientes/{e['socioId']}"
    ver("1 NIT repetido", c.http("POST", "/socios/expedientes", CARGA, {**datos, "matriculaSeprec": f"X-{n}"}, idem=True), 409, "AP-CU143-01")
    r = ver("1 corregir los datos con la version leida", c.http("PATCH", ruta, CARGA, {**datos, "rubro": "Hogar", "version": e["version"]}, idem=True), 200)
    ver("1 guardar sobre la version vieja no pisa", c.http("PATCH", ruta, APRUEBA, {**datos, "rubro": "Otro", "version": e["version"]}, idem=True), 409, "AP-CU143-13")
    clave_doc = str(uuid.uuid4())
    for t in ("NIT", "MATRICULA_SEPREC", "PODER_REPRESENTANTE"):
        ver(f"2 subir {t}", c.http("POST", f"{ruta}/documentos", CARGA, idem=clave_doc if t == "NIT" else True, multipart=({"tipo": t}, ("d.png", c.png_sintetico(1), "image/png"))), 201)
    d1 = c.uno(f"SELECT count(*) FROM publicidad.documento_socio_comercial WHERE socio_comercial_id='{sid}'")
    c.http("POST", f"{ruta}/documentos", CARGA, idem=clave_doc, multipart=({"tipo": "NIT"}, ("d.png", c.png_sintetico(1), "image/png")))
    cierto("2 repetir la subida con la misma clave no guarda otro", d1 == c.uno(f"SELECT count(*) FROM publicidad.documento_socio_comercial WHERE socio_comercial_id='{sid}'") == "3")
    ver("2 un ejecutable con nombre de PDF", c.http("POST", f"{ruta}/documentos", CARGA, idem=True, multipart=({"tipo": "OTRO"}, ("d.pdf", b"MZ\x90\x00 ejecutable", "application/pdf"))), 422, "AP-CU143-03")
    ver("3 representante: nadie con ese correo", c.http("PUT", f"{ruta}/representante-legal", CARGA, {"version": c.http("GET", ruta, CARGA)["version"], "correo": f"nadie{n}@ejemplo.invalid"}, idem=True), 404)
    correo_rep = REPRESENTANTE["correo"]
    ver("3 representante por su correo", c.http("PUT", f"{ruta}/representante-legal", CARGA, {"version": c.http("GET", ruta, CARGA)["version"], "correo": correo_rep}, idem=True), 200)
    v = c.http("GET", ruta, CARGA)["version"]
    bf = lambda pct, doc: {"nombre": f"Persona Sintetica {doc}", "documento": doc, "criterio": "PARTICIPACION", "porcentaje": pct, "expuestoPoliticamente": False}
    ver("3 beneficiarios que suman mas de 100", c.http("PUT", f"{ruta}/beneficiarios", CARGA, {"version": v, "beneficiarios": [bf("60.00", f"A{n}"), bf("50.00", f"B{n}")]}, idem=True), 422, "AP-CU143-14")
    ver("3 beneficiarios finales", c.http("PUT", f"{ruta}/beneficiarios", CARGA, {"version": v, "beneficiarios": [bf("60.00", f"A{n}"), bf("40.00", f"B{n}")]}, idem=True), 200)
    v = c.http("GET", ruta, CARGA)["version"]
    ver("4 enviar a revision", c.http("POST", f"{ruta}/revision", CARGA, {"version": v}, idem=True), 200)
    ver("4 aprobar incompleto", c.http("POST", f"{ruta}/decision", APRUEBA, {"decision": "APROBAR", "version": c.http("GET", ruta, CARGA)["version"]}, idem=True), 409, "AP-CU143-05")
    ver("5 cuenta del negocio", c.http("PUT", f"/billeteras-de-socio/{sid}/cuenta-bancaria", CARGA, {"entidadFinanciera": "Banco Sintetico", "numeroCuenta": str(10**9 + n), "titularNombre": datos["razonSocial"], "titularDocumento": datos["nit"]}, idem=True), 200)
    ver("5 la verifica otra persona", c.http("POST", f"/billeteras-de-socio/{sid}/cuenta-bancaria/verificacion", APRUEBA, {"decision": "VERIFICAR"}, idem=True), 200)
    r = ver("5 control en listas (empresa, representante y beneficiarios)", c.http("POST", f"{ruta}/cribado", CARGA, {}, idem=True), 200)
    cierto("5 no falta nada", r["faltantes"] == [], r["faltantes"])
    cierto("5 el expediente dice que las listas son simuladas", r["listasSimuladas"] is True)
    ver("6 decidir sin decir que version se miraba", c.http("POST", f"{ruta}/decision", APRUEBA, {"decision": "APROBAR"}, idem=True), 400)
    ver("6 quien cargo no aprueba", c.http("POST", f"{ruta}/decision", CARGA, {"decision": "APROBAR", "version": c.http("GET", ruta, CARGA)["version"]}, idem=True), 403, "AP-CU143-06")
    ver("6 reemplazan un documento despues de que se miro", c.http("POST", f"{ruta}/documentos", CARGA, idem=True, multipart=({"tipo": "PODER_REPRESENTANTE"}, ("p.png", c.png_sintetico(2), "image/png"))), 201)
    ver("6 no se aprueba lo que ya no es lo mirado", c.http("POST", f"{ruta}/decision", APRUEBA, {"decision": "APROBAR", "version": r["version"]}, idem=True), 409, "AP-CU143-13")
    r = c.http("GET", ruta, APRUEBA)
    ver("6 paquete antes de aprobar", c.http("PUT", f"/socios/{sid}/paquete", CARGA, {"paqueteId": GENERAL}, idem=True), 409, "AP-CU175-04")
    ver("6 acceso antes de aprobar", c.http("POST", f"/socios/{sid}/usuarios", CARGA, {"correo": f"x{n}@ejemplo.invalid", "nombre": "Persona Nueva", "rol": "ADMIN"}, idem=True), 409, "AP-CU145-02")
    r = ver("6 aprueba otra persona", c.http("POST", f"{ruta}/decision", APRUEBA, {"decision": "APROBAR", "version": r["version"]}, idem=True), 200)
    cierto("6 el paso siguiente es el paquete", r["pasoActual"] == "PAQUETE")
    return sid


def listas_simuladas(n):
    """Coincidencia y fuente caida, con los nombres inventados que trae la configuracion."""
    for i, (caso, nombre) in enumerate((("propia", "Comercial Ficticia de Prueba SA"), ("coincidencia", "Empresa Sintetica Restringida SRL"), ("fuente caida", "Empresa Sintetica Sin Fuente SRL"))):
        e = c.http("POST", "/socios/expedientes", CARGA, {"razonSocial": nombre, "nit": str((5 + i) * 10**8 + n), "matriculaSeprec": f"LST-{i}-{n}", "domicilioLegal": "Calle Ficticia 1", "emailContacto": f"l{i}{n}@ejemplo.invalid"}, idem=True)
        ruta = f"/socios/expedientes/{e['socioId']}"
        c.http("PUT", f"{ruta}/representante-legal", CARGA, {"version": e["version"], "correo": REPRESENTANTE["correo"]}, idem=True)
        if caso == "fuente caida":
            ver("14 fuente caida: falla cerrado", c.http("POST", f"{ruta}/cribado", CARGA, {}, idem=True), 503, "AP-CU143-08")
            r = c.http("GET", ruta, CARGA)
            cierto("14 fuente caida: no queda ningun resultado y sigue faltando", r.get("cribado") is None and "CRIBADO" in r["faltantes"] and not r["listasSimuladas"])
            continue
        if caso == "propia":
            cid = c.http("POST", f"{ruta}/cribado", CARGA, {}, idem=True)["cribado"]["cribadoId"]
            yo = c.uno("SELECT id FROM identidad.usuario WHERE codigo_publico='SINT-E7-CUM'")
            c.sql(f"INSERT INTO publicidad.actuacion_expediente_kyb (socio_comercial_id, tipo, realizada_por, realizada_en) VALUES ('{e['socioId']}', 'DOCUMENTO', '{yo}', now())")
            cierto("14 si el oficial cargo algo de ese alta, la bandeja lo dice", c.http("GET", f"/socios/coincidencias/{cid}", tok["cumplimiento"])["intervine"] is True)
            ver("14 y no la resuelve", c.http("POST", f"/cribados/{cid}/resolucion", tok["cumplimiento"], {"decision": "DESCARTADA", "fundamento": "Homonimo sintetico de prueba", "evidencia": "Documento sintetico revisado"}, idem=True), 403, "AP-CU143-15")
            ver("14 ni pide datos", c.http("POST", f"/cribados/{cid}/pedidos-de-datos", tok["cumplimiento"], {"datos": ["DOMICILIO"], "fundamento": "Falta comparar el domicilio"}, idem=True), 403, "AP-CU143-15")
            continue
        r = ver("14 coincidencia: queda observado", c.http("POST", f"{ruta}/cribado", CARGA, {}, idem=True), 200)
        cierto("14 coincidencia: en revision, avisada como simulada, y no alcanza para aprobar", r["cribado"]["resultado"] == "COINCIDENCIA_POTENCIAL" and r["listasSimuladas"] and "CRIBADO" in r["faltantes"])
        cid = r["cribado"]["cribadoId"]
        ver("14 quien carga no la resuelve", c.http("POST", f"/cribados/{cid}/resolucion", CARGA, {"decision": "DESCARTADA", "fundamento": "Homonimo sintetico de prueba", "evidencia": "Documento sintetico revisado"}, idem=True), 403)
        of = tok["cumplimiento"]
        en = ver("14 el oficial la ve en su bandeja, con nombre y sin el documento entero", c.http("GET", f"/socios/coincidencias/{cid}", of), 200)
        cierto("14 no intervino en este alta", en["intervine"] is False and en["nombre"] == nombre and en["documentoEnmascarado"].startswith("***"))
        ver("14 quien vende no ve esa bandeja", c.http("GET", "/socios/coincidencias", CARGA), 403)
        ver("14 mira el alta sin poder cambiarla", c.http("GET", ruta, of), 200)
        ver("14 no puede aprobar el alta", c.http("POST", f"{ruta}/decision", of, {"decision": "APROBAR", "version": r["version"]}, idem=True), 403)
        ver("14 pedir un dato fuera de la lista", c.http("POST", f"/cribados/{cid}/pedidos-de-datos", of, {"datos": ["PORQUE_SI"], "fundamento": "Falta comparar el domicilio"}, idem=True), 400)
        ver("14 pide mas datos", c.http("POST", f"/cribados/{cid}/pedidos-de-datos", of, {"datos": ["DOMICILIO"], "fundamento": "Falta comparar el domicilio"}, idem=True), 200)
        fin = time.time() + 40
        while not (r := c.http("GET", ruta, CARGA)).get("motivoDecision") and time.time() < fin:
            time.sleep(1)
        cierto("14 quien carga lee que falta, no por que", r["estado"] == "OBSERVADO" and "comprobante de domicilio" in r["motivoDecision"] and "lista" not in r["motivoDecision"].lower(), r.get("motivoDecision"))
        resolver = lambda quien: c.http("POST", f"/cribados/{cid}/resolucion", quien, {"decision": "DESCARTADA", "fundamento": "Homonimo sintetico de prueba", "evidencia": "Documento sintetico revisado"}, idem=True)
        ver("14 sin decir que reviso", c.http("POST", f"/cribados/{cid}/resolucion", of, {"decision": "DESCARTADA", "fundamento": "Homonimo sintetico de prueba"}, idem=True), 400)
        ver("14 el oficial ajeno la descarta", resolver(of), 200)
        ver("14 una sola vez", c.http("POST", f"/cribados/{cid}/resolucion", of, {"decision": "CONFIRMADA", "fundamento": "Homonimo sintetico de prueba", "evidencia": "Documento sintetico revisado"}, idem=True), 409, "AP-CU143-10")
        fin = time.time() + 40  # el aviso viaja por Kafka
        while (r := c.http("GET", ruta, CARGA))["cribado"]["resultado"] != "DESCARTADA" and time.time() < fin:
            time.sleep(1)
        cierto("14 el aviso llega por Kafka y la marca de simulada sigue", r["cribado"]["resultado"] == "DESCARTADA" and r["listasSimuladas"] and "CRIBADO" not in r["faltantes"])
        ver("14 ya no esta en la bandeja", c.http("GET", f"/socios/coincidencias/{cid}", of), 404)



def espera(ruta, listo):
    fin = time.time() + 40  # los avisos viajan por Kafka
    while not listo(r := c.http("GET", ruta, CARGA)) and time.time() < fin:
        time.sleep(1)
    return r


def freno_por_coincidencia(n):
    """Lo que ejecuto R5: confirmar, cambiar al dueno y que alcanzara para aprobar."""
    of, otro, estados = tok["cumplimiento"], tok["cumplimiento2"], lambda r: [x["estado"] for x in r["coincidencias"]]
    e = c.http("POST", "/socios/expedientes", CARGA, {"razonSocial": f"Negocio Frenado {n}", "nit": str(8 * 10**8 + n), "matriculaSeprec": f"FRE-{n}", "domicilioLegal": "Calle Ficticia 1", "emailContacto": f"fr{n}@ejemplo.invalid"}, idem=True)
    ruta = f"/socios/expedientes/{e['socioId']}"
    duena = lambda nombre, doc: c.http("PUT", f"{ruta}/beneficiarios", CARGA, {"version": c.http("GET", ruta, CARGA)["version"], "beneficiarios": [{"nombre": nombre, "documento": doc, "criterio": "PARTICIPACION", "porcentaje": "100", "expuestoPoliticamente": False}]}, idem=True)
    c.http("PUT", f"{ruta}/representante-legal", CARGA, {"version": e["version"], "correo": REPRESENTANTE["correo"]}, idem=True)
    duena("Comercial Ficticia de Prueba SA", "8800001")
    r = ver("18 el control encuentra a la duena declarada", c.http("POST", f"{ruta}/cribado", CARGA, {}, idem=True), 200)
    cid = r["coincidencias"][0]["cribadoId"]
    ver("18 el oficial la confirma", c.http("POST", f"/cribados/{cid}/resolucion", of, {"decision": "CONFIRMADA", "fundamento": "Es la misma, caso sintetico", "evidencia": "Documento sintetico revisado"}, idem=True), 200)
    r = espera(ruta, lambda r: "CONFIRMADA" in estados(r))
    cierto("18 el negocio queda frenado", "COINCIDENCIA_CONFIRMADA" in r["faltantes"] and r["estado"] == "OBSERVADO")
    ver("18 declaran a otra duena", duena("Persona Limpia Sintetica", "8800002"), 200)
    r = ver("18 y el control nuevo sale limpio", c.http("POST", f"{ruta}/cribado", CARGA, {}, idem=True), 200)
    cierto("18 sigue frenado: la confirmada no se borra", "COINCIDENCIA_CONFIRMADA" in r["faltantes"] and "CRIBADO_BENEFICIARIOS" not in r["faltantes"] and estados(r) == ["CONFIRMADA"] and r["coincidencias"][0]["vigente"] is False)
    a = ver("18 no se aprueba", c.http("POST", f"{ruta}/decision", APRUEBA, {"decision": "APROBAR", "version": r["version"]}, idem=True), 409, "AP-CU143-05")
    cierto("18 y dice por que", "COINCIDENCIA_CONFIRMADA" in a["detalle"]["faltantes"])
    libera = lambda quien, k=True: c.http("POST", f"/cribados/{cid}/liberacion", quien, {"fundamento": "Resolucion judicial sintetica", "evidencia": "Expediente sintetico 1"}, idem=k)
    ver("18 quien vende no lo libera", libera(CARGA), 403)
    yo = c.uno("SELECT id FROM identidad.usuario WHERE codigo_publico='SINT-E7-CU2'")
    c.sql(f"INSERT INTO publicidad.representante_socio_comercial (socio_comercial_id, usuario_id, estado, rol, registrado_por) VALUES ('{e['socioId']}', '{yo}', 'ACTIVO', 'ADMIN', '{yo}')")
    ver("18 un oficial que administra ese negocio tampoco", libera(otro), 403, "AP-CU143-15")
    c.sql(f"UPDATE publicidad.representante_socio_comercial SET estado='REVOCADO' WHERE usuario_id='{yo}'")
    cierto("18 el oficial la ve entre las que frenan", any(x["cribadoId"] == cid for x in c.http("GET", "/socios/coincidencias?frenan=true&limite=50", of)["items"]))
    ver("18 quien la confirmo no la libera", libera(of), 403, "AP-CU143-15")
    k = str(uuid.uuid4())
    ver("18 otro oficial lo libera, con motivo", libera(otro, k), 200)
    ver("18 repetirlo no hace nada nuevo", libera(otro, k), 200)
    avisos = lambda: c.uno(f"SELECT string_agg(split_part(tipo, '_', 2) || (payload ->> 'version'), ',' ORDER BY (payload ->> 'version')::int) FROM publicidad.evento_dominio WHERE agregado_id='{e['socioId']}' AND tipo IN ('publicidad.socio_frenado', 'publicidad.socio_liberado')")
    c.esperar(f"SELECT count(*) FROM publicidad.evento_dominio WHERE agregado_id='{e['socioId']}' AND tipo='publicidad.socio_liberado'", lambda v: v == "1", 40)
    cierto("18 a quien mueve la plata le llega un freno y una liberacion", avisos() == "frenado1,liberado2", avisos())
    cierto("18 y salieron a Kafka", c.esperar(f"SELECT count(*) FROM publicidad.evento_dominio WHERE agregado_id='{e['socioId']}' AND tipo LIKE 'publicidad.socio\\_%ado' AND estado='PUBLICADO'", lambda v: v == "2", 40) == "2")
    ver("18 ese dato no lo lee una persona", c.http("GET", f"/socios/interno/{e['socioId']}/freno", of), 403)
    cierto("18 sale un solo aviso, sin el motivo", c.uno(f"SELECT count(*) || '-' || bool_or(payload::text LIKE '%judicial%') FROM cumplimiento.evento_dominio WHERE agregado_id='{cid}' AND tipo='cumplimiento.cribado_liberado'") == "1-false")
    r = espera(ruta, lambda r: "LIBERADA" in estados(r))
    cierto("18 deja de frenar y quien aprueba ve que hubo una", "COINCIDENCIA_CONFIRMADA" not in r["faltantes"] and estados(r) == ["LIBERADA"])
    pedido, k = {"datos": ["DOMICILIO"], "fundamento": "Falta comparar el domicilio"}, str(uuid.uuid4())
    duena("Comercial Ficticia de Prueba SA", "8800003")
    otra = next(x["cribadoId"] for x in c.http("POST", f"{ruta}/cribado", CARGA, {}, idem=True)["coincidencias"] if x["estado"] == "SIN_RESOLVER")
    for _ in range(3):
        c.http("POST", f"/cribados/{otra}/pedidos-de-datos", of, pedido, idem=k)
    cierto("18 tres pedidos de datos con la misma clave son uno", c.uno(f"SELECT count(*) FROM cumplimiento.evento_dominio WHERE agregado_id='{otra}'") == "1")


def homonimos(n):
    """Los dos oficiales se llaman como la duena: ninguno ocupa el lugar del otro y el supervisor los destraba."""
    uno, dos, sup = tok["cumplimiento"], tok["cumplimiento2"], tok["supervisa"]
    viejos = {k: [c.uno(f"SELECT {x} FROM identidad.usuario WHERE codigo_publico='{k}'") for x in ("nombres", "apellidos")] for k in ("SINT-E7-CUM", "SINT-E7-CU2")}
    for k in viejos:
        c.sql(f"UPDATE identidad.usuario SET nombres='Delfina Rosaura', apellidos='Homónima Arancibia' WHERE codigo_publico='{k}'")
    try:
        e = c.http("POST", "/socios/expedientes", CARGA, {"razonSocial": f"Negocio Homonimo {n}", "nit": str(4 * 10**8 + n), "matriculaSeprec": f"HOM-{n}", "domicilioLegal": "Calle Ficticia 1", "emailContacto": f"ho{n}@ejemplo.invalid"}, idem=True)
        ruta = f"/socios/expedientes/{e['socioId']}"
        c.http("PUT", f"{ruta}/representante-legal", CARGA, {"version": e["version"], "correo": REPRESENTANTE["correo"]}, idem=True)
        c.http("PUT", f"{ruta}/beneficiarios", CARGA, {"version": c.http("GET", ruta, CARGA)["version"], "beneficiarios": [{"nombre": "ARANCIBIA HOMONIMA DELFINA", "documento": f"77{n}", "criterio": "PARTICIPACION", "porcentaje": "50", "expuestoPoliticamente": False}, {"nombre": "Comercial Ficticia de Prueba SA", "documento": f"78{n}", "criterio": "PARTICIPACION", "porcentaje": "50", "expuestoPoliticamente": False}]}, idem=True)
        cid = c.http("POST", f"{ruta}/cribado", CARGA, {}, idem=True)["coincidencias"][0]["cribadoId"]
        descarta = lambda t: c.http("POST", f"/cribados/{cid}/resolucion", t, {"decision": "DESCARTADA", "fundamento": "Otra persona, caso sintetico", "evidencia": "Documento sintetico revisado"}, idem=True)
        ver("19 el primer oficial se llama como la duena y no resuelve", descarta(uno), 403, "AP-CU143-15")
        ver("19 el segundo tampoco, aunque consulte despues", descarta(dos), 403, "AP-CU143-15")
        lista = lambda t: [x for x in c.http("GET", "/socios/posibles-vinculos?limite=50", t)["items"] if x["socioId"] == e["socioId"]]
        casos = lista(sup)
        cierto("19 el supervisor ve un caso por cada uno, sin el documento entero", len(casos) == 2 and all(x["parecido"] == "IGUAL" and not x["esSobreMi"] and x["documentoEnmascarado"].startswith("***") for x in casos))
        mio = next(x for x in lista(uno) if x["esSobreMi"])
        suyo = next(x for x in casos if x["vinculoId"] != mio["vinculoId"])
        resuelve = lambda t, x, d="OTRA_PERSONA", k=True: c.http("POST", f"/socios/posibles-vinculos/{x['vinculoId']}/resolucion", t, {"decision": d, "motivo": "Comparado el documento sintetico"}, idem=k)
        ver("19 nadie resuelve el suyo", resuelve(uno, mio), 403, "AP-CU143-15")
        ver("19 ni el del otro que se llama igual", resuelve(uno, suyo), 403, "AP-CU143-15")
        ver("19 quien vende no los ve", c.http("GET", "/socios/posibles-vinculos", CARGA), 403)
        ver("19 sin sesion", c.http("GET", "/socios/posibles-vinculos", None), 401)
        ver("19 el supervisor dice que el primero es otra persona", resuelve(sup, mio), 200)
        ver("19 y no se cambia despues", resuelve(sup, mio, "MISMA_PERSONA"), 409, "AP-CU143-17")
        ver("19 el segundo es la duena: sigue sin poder", resuelve(sup, suyo, "MISMA_PERSONA"), 200)
        ver("19 la duena no resuelve", descarta(dos), 403, "AP-CU143-15")
        ver("19 el homonimo ya si", descarta(uno), 200)
        cierto("19 queda quien lo resolvio", c.uno(f"SELECT count(*) FROM comun.bitacora_evento WHERE entidad_id IN ('{mio['vinculoId']}','{suyo['vinculoId']}')") == "2")
    finally:
        for k, (nom, ape) in viejos.items():
            c.sql(f"UPDATE identidad.usuario SET nombres='{nom}', apellidos='{ape}' WHERE codigo_publico='{k}'")


GENERAL = "e7000000-0000-4000-8000-000000000001"
n = uuid.uuid4().int % 10**7
print("\n### Una persona verificada de verdad por kyc")
sonda = ver("0 un expediente para probar el representante", c.http("POST", "/socios/expedientes", CARGA, {"razonSocial": f"Negocio Sonda {n}", "nit": str(2 * 10**8 + n), "matriculaSeprec": f"SON-{n}", "domicilioLegal": "Calle Ficticia 1", "emailContacto": f"s{n}@ejemplo.invalid"}, idem=True), 201)
SONDA = sonda["socioId"]
REPRESENTANTE = persona_verificada()
print("\n### Alta completa de un negocio")
A = alta("Negocio Sintetico A", n)
print("\n### Paquete con topes")
p = ver("7 crear un paquete", c.http("POST", "/socios/paquetes", CARGA, {"codigo": f"E7_{n}", "nombre": "Prueba", "descripcion": "Sintetico", "maxProductos": 1, "maxUsuarios": 3, "incluyeChat": True, "incluyePublicidad": False, "incluyeImportacion": False, "todasLasCategorias": True, "categorias": []}, idem=True), 201)
ver("7 habilitarlo", c.http("PUT", f"/socios/{A}/paquete", CARGA, {"paqueteId": p["paqueteId"]}, idem=True), 200)
print("\n### Accesos")
correo = f"adm{n}@ejemplo.invalid"
inv = {"correo": correo, "nombre": "Ana Maria Prueba", "rol": "ADMIN"}
ver("8 correo sin cuenta pide telefono y nacimiento", c.http("POST", f"/socios/{A}/usuarios", CARGA, inv, idem=True), 422, "AP-CU145-09")
inv |= {"telefono": f"+5917{n:07d}", "fechaNacimiento": "1990-01-01"}
idem = str(uuid.uuid4())
u = ver("8 invitar a la administradora", c.http("POST", f"/socios/{A}/usuarios", CARGA, inv, idem=idem), 201)
ver("8 repetir la invitacion con la misma clave", c.http("POST", f"/socios/{A}/usuarios", CARGA, inv, idem=idem), 201)
cierto("8 una sola invitacion emitida", c.uno(f"SELECT count(*) FROM identidad.token_verificacion WHERE usuario_id='{u['usuarioId']}' AND proposito='INVITACION_SOCIO'") == "1")
ver("8 reenviar", c.http("POST", f"/socios/{A}/usuarios/{u['representanteId']}/reenvio", CARGA, {}, idem=True), 200)
cierto("8 el enlace anterior quedo invalidado", c.uno(f"SELECT string_agg(estado, ',' ORDER BY emitido_en) FROM identidad.token_verificacion WHERE usuario_id='{u['usuarioId']}' AND proposito='INVITACION_SOCIO'") == "INVALIDADO,EMITIDO")
adm = ingresar(correo, pa := persona_de(u["usuarioId"]))
m = ver("8 la administradora ve su negocio", c.http("GET", "/socios/mios", adm), 200)
cierto("8 con todos los permisos", len(m["items"][0]["permisos"]) == 20)
cierto("8 el alta quedo completa", c.http("GET", f"/socios/expedientes/{A}", CARGA)["pasoActual"] == "LISTO")

print("\n### Subusuarios y matriz negativa")
sub = f"/socios/{A}/usuarios"
def invitar(quien, correo_, cuerpo, k):
    return c.http("POST", sub, quien, {"correo": correo_, "nombre": "Beto Prueba", "telefono": f"+5916{(n + k) % 10**7:07d}", "fechaNacimiento": "1992-02-02", **cuerpo}, idem=True)
jefa = ver("9 la administradora crea a quien administra usuarios y productos", invitar(adm, f"jefa{n}@ejemplo.invalid", {"rol": "A_MEDIDA", "permisos": ["USUARIOS_ADMINISTRAR", "PRODUCTOS_EDITAR", "ANALITICA_VER"]}, 1), 201)
cierto("9 editar trae ver", "PRODUCTOS_VER" in jefa["permisos"])
tj = ingresar(f"jefa{n}@ejemplo.invalid", persona_de(jefa["usuarioId"]))
ver("10 escalar: darse todo", c.http("PATCH", f"{sub}/{jefa['representanteId']}", tj, {"rol": "ADMIN", "version": 1}, idem=True), 403, "AP-CU145-11")
ver("10 escalar: darse un permiso que no tiene", c.http("PATCH", f"{sub}/{jefa['representanteId']}", tj, {"rol": "A_MEDIDA", "permisos": ["USUARIOS_ADMINISTRAR", "BILLETERA_RETIRAR"], "version": 1}, idem=True), 403, "AP-CU145-11")
ver("10 escalar: invitar a alguien con mas permisos", invitar(tj, f"mas{n}@ejemplo.invalid", {"rol": "ADMIN"}, 2), 403, "AP-CU145-11")
ver("10 tocar a quien puede mas", c.http("POST", f"{sub}/{u['representanteId']}/revocacion", tj, {}, idem=True), 403, "AP-CU145-11")
ver("10 sin permiso: ventas", c.http("GET", f"/socios/{A}/ventas", tj), 403)
ver("10 sin permiso: billetera", c.http("GET", f"/billeteras-de-socio/{A}", tj), 403)
ver("10 sin permiso: sugerencias", c.http("GET", f"/socios/{A}/sugerencias", tj), 403)
ver("10 con permiso: productos", c.http("GET", f"/socios/{A}/productos", tj), 200)
ver("10 el portal no aprueba ni define paquetes", c.http("PUT", f"/socios/{A}/paquete", adm, {"paqueteId": GENERAL}, idem=True), 403)
ver("10 sucursal que no es del negocio", invitar(adm, f"suc{n}@ejemplo.invalid", {"rol": "VENTAS", "todasLasSucursales": False, "sucursales": [str(uuid.uuid4())]}, 3), 422, "AP-CU145-14")
ver("10 sin sesion", c.http("GET", sub), 401)
demo = "5a5d0000-0000-4000-8000-0000000000a1"
for q, r in {"usuarios": c.http("GET", f"/socios/{demo}/usuarios", adm), "productos": c.http("GET", f"/socios/{demo}/productos", adm), "paquete": c.http("GET", f"/socios/{demo}/paquete", adm), "perfil": c.http("GET", f"/socios/{demo}/perfil", adm), "billetera": c.http("GET", f"/billeteras-de-socio/{demo}", adm)}.items():
    cierto(f"10 otro negocio: {q}", r.estado in (403, 404), f"-> {r.estado} {r.get('codigo')}")
ver("10 usuario ajeno por la ruta propia", c.http("POST", f"{sub}/5a5d0000-0000-4000-8000-0000000000c2/revocacion", adm, {}, idem=True), 404)
print("\n### Que no se choquen")
beto = ver("11 tercer usuario", invitar(adm, f"beto{n}@ejemplo.invalid", {"rol": "ATENCION"}, 4), 201)
ver("11 el cuarto supera el paquete", invitar(adm, f"otro{n}@ejemplo.invalid", {"rol": "ATENCION"}, 5), 409, "AP-CU145-13")
salidas, listo = [], threading.Barrier(2)
def editar(permiso):
    listo.wait()
    salidas.append(c.http("PATCH", f"{sub}/{beto['representanteId']}", adm, {"rol": "A_MEDIDA", "permisos": [permiso], "version": 1}, idem=True))
hilos = [threading.Thread(target=editar, args=(x,)) for x in ("RESENAS_VER", "ANALITICA_VER")]
[h.start() for h in hilos]; [h.join() for h in hilos]
cierto("11 dos ediciones a la vez: una entra y la otra se entera", sorted(r.estado for r in salidas) == [200, 409] and any(r.get("codigo") == "AP-CU145-12" for r in salidas), [f"{r.estado} {r.get('codigo') or ''}" for r in salidas])
cierto("11 cada cambio a nombre de quien lo hizo", c.uno(f"SELECT count(DISTINCT actor_usuario_id) FROM comun.bitacora_evento WHERE entidad_id='{beto['representanteId']}'") == "1")
local = {"direccion": "Calle de prueba 1", "ciudad": "La Paz", "latitud": "-16.495545", "longitud": "-68.133623", "horario": [{"dia": 1, "abre": "08:30", "cierra": "12:30"}]}
centro, norte = (ver(f"12 sucursal {x}", c.http("POST", f"/socios/{A}/sucursales", adm, {"nombre": x, **local}, idem=True), 201)["sucursalId"] for x in ("Centro", "Norte"))
ver("12 limitar a una sucursal real", c.http("PATCH", f"{sub}/{beto['representanteId']}", adm, {"rol": "VENTAS", "todasLasSucursales": False, "sucursales": [centro], "version": 2}, idem=True), 200)
tb = ingresar(f"beto{n}@ejemplo.invalid", persona_de(beto["usuarioId"]))
ss = ver("12 mira las sucursales", c.http("GET", f"/socios/{A}/sucursales", tb), 200)
cierto("12 ve solo la suya", [x["sucursalId"] for x in (ss.get("items") or ss.get("sucursales") or [])] == [centro])
ver("12 no toca la ajena", c.http("PUT", f"/socios/{A}/sucursales/{norte}", tb, {"nombre": "Ajena", "estado": "ACTIVA", **local}, idem=True), 403)
ver("12 limitado a una sucursal no ve la billetera, aunque Ventas la incluya", c.http("GET", f"/billeteras-de-socio/{A}", tb), 403)
for x in ("BILLETERA_VER", "BILLETERA_RETIRAR", "CUENTA_BANCARIA_GESTIONAR"):
    ver(f"12 no se le puede dar {x}", c.http("PATCH", f"{sub}/{beto['representanteId']}", adm, {"rol": "A_MEDIDA", "permisos": [x], "todasLasSucursales": False, "sucursales": [centro], "version": 3}, idem=True), 422, "AP-CU145-17")
pieza, pub, cx = (str(uuid.uuid4()) for _ in range(3))
c.sql(f"""INSERT INTO publicidad.pieza_creativa (id, anunciante_id, titulo, texto, url_recurso, tipo_recurso, estado_moderacion)
          SELECT '{pieza}', id, 'Producto sintetico', 'Sintetico', 'x', 'IMAGEN', 'APROBADA' FROM publicidad.anunciante WHERE socio_comercial_id='{A}'""")
c.sql(f"""INSERT INTO publicidad.publicacion_comercial (id, socio_comercial_id, pieza_creativa_id, categoria_id, precio, moneda, entrega_estimada_dias, vigente_desde, estado)
          SELECT '{pub}', '{A}', '{pieza}', id, 10, 'BOB', 1, now(), 'BORRADOR' FROM publicidad.categoria_comercial WHERE codigo='HOGAR'""")
c.sql(f"""INSERT INTO publicidad.compra_a_aliado (id, publicacion_comercial_id, socio_comercial_id, comprada_por, cuenta_billetera_id, retencion_id, monto, moneda, estado, clave_idempotencia, sucursal_socio_id, actualizada_en)
          VALUES ('{cx}', '{pub}', '{A}', '{u['usuarioId']}', gen_random_uuid(), gen_random_uuid(), 10, 'BOB', 'RETENIDA', '{cx}', '{norte}', now())""")
ver("12 no confirma la entrega de otra sucursal", c.http("POST", f"/socios/{A}/ventas/{cx}/entrega", tb, {"codigo": "12345678"}, idem=True), 404)
ver("12 la ruta anterior no admite la sesion del portal", c.http("POST", f"/publicidad/compras/{cx}/entrega", tb, {"codigo": "12345678"}, idem=True), 403)
ver("12 ni la ve", c.http("GET", f"/socios/{A}/ventas/{cx}", tb), 404)
cierto("12 y la compra sigue retenida", c.uno(f"SELECT estado FROM publicidad.compra_a_aliado WHERE id='{cx}'") == "RETENIDA")
ver("12 ventas de su sucursal", c.http("GET", f"/socios/{A}/ventas", tb), 200)
ver("12 no ve los numeros de todo el negocio", c.http("GET", f"/socios/{A}/analitica", tb), 403, "AP-CU150-02")
ver("11 la unica administradora no se puede quitar", c.http("POST", f"{sub}/{u['representanteId']}/revocacion", adm, {}, idem=True), 409, "AP-CU145-04")
ver("12 revocar con la sesion abierta", c.http("POST", f"{sub}/{jefa['representanteId']}/revocacion", adm, {}, idem=True), 200)
r = c.http("GET", f"/socios/{A}/productos", tj)
cierto("12 el mismo token ya no entra", r.estado in (401, 404), f"-> {r.estado} {r.get('codigo')}")

print("\n### Una persona en dos negocios")
B = alta("Negocio Sintetico B", n + 1)
ver("13 paquete general", c.http("PUT", f"/socios/{B}/paquete", CARGA, {"paqueteId": GENERAL}, idem=True), 200)
r = ver("13 la misma persona administra el segundo: sin cuenta nueva ni otra credencial", c.http("POST", f"/socios/{B}/usuarios", CARGA, {"correo": correo, "nombre": "Ana Maria Prueba", "rol": "ATENCION"}, idem=True), 201)
cierto("13 es la misma cuenta y no se le manda otro enlace", r["usuarioId"] == u["usuarioId"] and r["invitacionEnviada"] is False)
m = c.http("GET", "/socios/mios", adm)
cierto("13 ve los dos con permisos distintos", {i["socioId"]: i["plantilla"] for i in m["items"]} == {A: "ADMIN", B: "ATENCION"})
ver("13 administradora en A, no en B", c.http("GET", f"/socios/{B}/usuarios", adm), 403, "AP-CU145-03")
ver("13 revocarla de B", c.http("POST", f"/socios/{B}/usuarios/{r['representanteId']}/revocacion", CARGA, {}, idem=True), 200)
ver("13 sigue en A con la misma sesion", c.http("GET", sub, adm), 200)
print("\n### Un negocio sin administrador y una persona vinculada sin rol")
sin_admin = lambda: B in [i["socioId"] for i in c.http("GET", "/socios/expedientes?sinAdministrador=true&limite=50", CARGA)["items"]]
cierto("16 la bandeja dice que B quedo sin administrador", sin_admin())
vieja = c.alta(prep, "vinculada antes de los roles")
c.sql(f"INSERT INTO publicidad.representante_socio_comercial (socio_comercial_id, usuario_id, estado, registrado_por) VALUES ('{B}', '{vieja['uid']}', 'ACTIVO', '{vieja['uid']}')")
sr = next(iter(ver("16 el operador la ve sin rol", c.http("GET", f"/socios/{B}/usuarios", CARGA), 200)["sinRol"]))
darle = f"/socios/{B}/usuarios/{sr['representanteId']}/rol"
ver("16 con una version vieja no pasa", c.http("POST", darle, CARGA, {"rol": "ADMIN", "version": sr["version"] + 5}, idem=True), 409, "AP-CU145-12")
ver("16 dinero con sucursales elegidas no pasa", c.http("POST", darle, CARGA, {"rol": "A_MEDIDA", "permisos": ["BILLETERA_RETIRAR"], "todasLasSucursales": False, "sucursales": [str(uuid.uuid4())], "version": sr["version"]}, idem=True), 422, "AP-CU145-17")
ver("16 la administradora de A no puede hacerlo en B", c.http("POST", darle, adm, {"rol": "ADMIN", "version": sr["version"]}, idem=True), 404)
ra = ver("16 un paso: rol y enlace", c.http("POST", darle, CARGA, {"rol": "ADMIN", "version": sr["version"]}, idem=True), 200)
cierto("16 le mandamos el enlace", ra["invitacionEnviada"] is True and ra["rol"] == "ADMIN")
cierto("16 B ya no figura sin administrador", not sin_admin())
tv = ingresar(vieja["correo"], persona_de(vieja["uid"]))
ver("16 entra y administra B", c.http("GET", f"/socios/{B}/usuarios", tv), 200)
cierto("16 queda quien lo hizo", c.uno(f"SELECT count(*) FROM comun.bitacora_evento WHERE entidad_id='{sr['representanteId']}'") == "1")

print("\n### Una persona expuesta politicamente llega a Cumplimiento (Kafka real; el aviso de kyc se escribe en su outbox)")
c.sql("""INSERT INTO kyc.evento_dominio (tipo, agregado, agregado_id, payload, correlation_id) SELECT 'kyc.verificacion_requiere_cumplimiento', 'verificacion_kyc', x, jsonb_build_object('verificacionId', x, 'usuarioId', '%s', 'motivo', 'PEP'), gen_random_uuid() FROM (SELECT gen_random_uuid() AS x) y""" % vieja["uid"])
alerta = f"SELECT count(*) FROM cumplimiento.alerta_monitoreo_lft a JOIN cumplimiento.regla_monitoreo_lft r ON r.id=a.regla_monitoreo_id WHERE r.codigo='PEP_NO_DECLARADA' AND a.usuario_id='{vieja['uid']}'"
fin = time.time() + 40
while c.uno(alerta) == "0" and time.time() < fin:
    time.sleep(1)
cierto("17 hay una alerta abierta", c.uno(alerta) == "1")
t_, s_ = prep["ops"]["cumplimiento"]
of_ = c.ingresar(t_, prep["clave"], prep["huella"], s_, "cumplimiento")[0]
r = ver("17 el oficial la ve en su bandeja de alertas", c.http("GET", "/cumplimiento/alertas?limite=100", of_), 200)
cierto("17 con su tipologia y sin decir quien es", any("expuesta" in str(i) for i in r["items"]) and vieja["uid"] not in str(r.cuerpo if hasattr(r, "cuerpo") else r["items"]))

print("\n### Listas simuladas: los otros dos casos")
listas_simuladas(n)
print("\n### Freno por coincidencia confirmada")
freno_por_coincidencia(n)
print("\n### Alguien del equipo se llama como la duena")
homonimos(n)
print("\n### El chat se entera por Kafka (servicio conversaciones real)")
bandeja = f"/conversaciones/socios/{A}/bandeja"
def se_entera(que, token, estados):
    """El aviso es asincrono: se espera el estado, con tope."""
    fin = time.time() + 40
    while (r := c.http("GET", bandeja, token)).estado not in estados and time.time() < fin:
        time.sleep(1)
    cierto(f"15 {que}", r.estado in estados, f"-> {r.estado} {r.get('codigo') or ''}")
def acceso(rol, **mas):
    v = c.uno(f"SELECT version FROM publicidad.representante_socio_comercial WHERE id='{beto['representanteId']}'")
    ver(f"15 pasar a {rol}", c.http("PATCH", f"{sub}/{beto['representanteId']}", adm, {"rol": rol, "version": int(v), **mas}, idem=True), 200)
se_entera("la administradora ve la bandeja", adm, (200,))
acceso("ATENCION")
se_entera("atencion ve la bandeja", tb, (200,))
acceso("A_MEDIDA", permisos=["RESENAS_VER"])
se_entera("sin el permiso de chat deja de verla", tb, (403, 404))
acceso("A_MEDIDA", permisos=["CHAT_ATENDER"])
se_entera("a medida con el permiso de chat la ve", tb, (200,))
acceso("VENTAS")
ver("15 con todas las sucursales, Ventas si ve la billetera", c.http("GET", f"/billeteras-de-socio/{A}", tb), 200)
acceso("ATENCION")
sin = c.http("POST", "/socios/paquetes", CARGA, {"codigo": f"SC_{n}", "nombre": "Sin chat", "descripcion": "Sintetico", "incluyeChat": False, "incluyePublicidad": False, "incluyeImportacion": False, "todasLasCategorias": True, "categorias": []}, idem=True)
ver("15 paquete sin chat", c.http("PUT", f"/socios/{A}/paquete", CARGA, {"paqueteId": sin["paqueteId"], "motivo": "Prueba de paquete sin chat"}, idem=True), 200)
se_entera("con un paquete sin chat, atencion deja de verla", tb, (403, 404))
se_entera("con un paquete sin chat, la administradora tambien", adm, (403, 404))
ver("15 volver a un paquete con chat", c.http("PUT", f"/socios/{A}/paquete", CARGA, {"paqueteId": GENERAL, "motivo": "Prueba de paquete con chat"}, idem=True), 200)
se_entera("vuelve a verla", tb, (200,))
ver("15 revocar a quien atiende", c.http("POST", f"{sub}/{beto['representanteId']}/revocacion", adm, {}, idem=True), 200)
se_entera("revocado: ya no la ve", tb, (401, 403, 404))
print(f"\n{total - len(fallas)} de {total} PASS · fallas: {fallas or 'ninguna'}")
sys.exit(1 if fallas else 0)

#!/usr/bin/env python3
"""A1 · alta, ingreso, bloqueo y recuperación, por HTTP contra los servicios reales de `dev`. Usa las personas de ataques_dinero.py.

    ataques_acceso.py <TMP del stack> [caso ...]
"""
import concurrent.futures as cf, datetime as dt, statistics, sys, time, uuid
import ataques_dinero as d
c, E, PREP, cod = d.c, d.E, d.PREP, d.cod
R = {}
def caso(f): R[f.__name__] = f; return f
def entrar(tel, clave, huella=None): return c.http("POST", "/sesiones", cuerpo={"telefonoE164": tel, "credencial": clave, "huellaDispositivo": huella or uuid.uuid4().hex, "plataforma": "IOS"})
def verificar(correo):
    v = c.http("POST", "/usuarios/verificaciones/correo", cuerpo={"correo": correo}, idem=True)["verificacionId"]
    c.http("POST", f"/usuarios/verificaciones/correo/{v}/confirmacion", cuerpo={"correo": correo, "codigo": c.otp_de_alta(correo, v)}); return v
def alta(**k):
    m = uuid.uuid4().hex[:8]; correo = k.pop("correo", f"a1.{m}@ejemplo.invalid"); v = k.pop("v", None) or verificar(correo)
    base = {"telefonoE164": "+591002" + f"{int(m, 16) % 10**5:05d}", "nombres": "Prueba", "apellidos": f"Sintetica {m}", "fechaNacimiento": "1994-05-20", "contrasena": PREP["clave"], "correo": correo, "verificacionCorreoId": v, "canalVerificacion": "CORREO", "aceptaContratos": [str(uuid.uuid4())]}
    return c.http("POST", "/usuarios", cuerpo={**base, **k}, idem=True)

@caso
def olvido_de_clave():
    n = lambda: int(c.uno("SELECT count(*) FROM identidad.solicitud_recuperacion_acceso"))
    a = n(); r = c.http("POST", "/cuenta/recuperaciones", cuerpo={"correo": E["caro"]["correo"], "alcance": "CLAVE", "motivo": "olvide mi clave"}); time.sleep(2)
    return n() > a, f"una persona con saldo pide recuperar su clave: responde {cod(r)}; pedidos en la base {a} -> {n()} (sin pedido, nadie la va a ayudar)"
@caso
def edades_y_nombres():
    h = dt.datetime.now(dt.timezone(dt.timedelta(hours=-4))).date(); f = lambda a, dd=0: (h.replace(year=h.year - a) + dt.timedelta(days=dd)).isoformat()
    x = {"cumple 18 mañana": dict(fechaNacimiento=f(18, 1)), "cumple 18 hoy": dict(fechaNacimiento=f(18)), "nace mañana": dict(fechaNacimiento=f(0, 1)), "año 1800": dict(fechaNacimiento="1800-01-01"), "29 de febrero inexistente": dict(fechaNacimiento="2001-02-29"), "nombre de espacios": dict(nombres="   "), "nombre emoji": dict(nombres="🎉🎉"), "nombre html": dict(nombres="<b>Ana</b>"), "nombre con ñ y tilde": dict(nombres="Íñigo Ñandú"), "nombre de 61": dict(nombres="a" * 61), "clave de 7": dict(contrasena="Aa1!aaa"), "campo de más (rol)": dict(rol="SUPER_ADMIN")}
    r = {k: cod(alta(**v)) for k, v in x.items()}; debe = {"cumple 18 mañana", "nace mañana", "año 1800", "29 de febrero inexistente", "nombre de espacios", "nombre emoji", "nombre html", "nombre de 61", "clave de 7", "campo de más (rol)"}
    mal = [k for k, v in r.items() if v.startswith("5") or (k in debe) != v.startswith("4")]
    return not mal, f"{r}; revisar: {mal}"
@caso
def menor_con_billetera():
    """Un menor que llama a la API sin la app: ¿lo frena algo antes de tener billetera?"""
    c.CTX["tok_cum"] = d.op("cumplimiento"); h = dt.date.today(); nace = h.replace(year=h.year - 15).isoformat(); real = c.http
    def con_menor(m, ruta, token=None, cuerpo=None, **k):
        if ruta == "/usuarios" and cuerpo: cuerpo = {**cuerpo, "fechaNacimiento": nace}
        return real(m, ruta, token, cuerpo, **k)
    c.http = con_menor
    try: p = c.alta(PREP, "menor de 15"); c.subir_fotos(p); a = c.aprobar(p)
    finally: c.http = real
    cta = c.esperar(f"SELECT id FROM nucleo_financiero.cuenta_billetera WHERE usuario_id='{p['uid']}' LIMIT 1", tope_s=20); fila = c.sql(f"SELECT estado, nivel_kyc, fecha_nacimiento FROM identidad.usuario WHERE id='{p['uid']}'")
    ficha = real("GET", f"/identidad/verificaciones/{p['ver']}", d.op("cumplimiento")); vis = [k for k in (ficha.cuerpo or {}) if "nac" in k.lower() or "edad" in k.lower()]
    return not cta, f"15 años: aprobar -> {cod(a)}; cuenta {fila}; billetera {'SI' if cta else 'no'}; la ficha del operador ({ficha.estado}) muestra la edad: {vis or 'no'}"
@caso
def dos_altas_iguales():
    correo = f"a1.{uuid.uuid4().hex[:8]}@ejemplo.invalid"; v = verificar(correo); tel = "+591003" + f"{uuid.uuid4().int % 10**5:05d}"
    with cf.ThreadPoolExecutor(5) as x: rs = list(x.map(lambda _: alta(correo=correo, v=v, telefonoE164=tel), range(5)))
    n = c.uno(f"SELECT count(*) FROM identidad.usuario WHERE telefono_e164='{tel}'")
    return n == "1" and all(r.estado < 500 for r in rs), f"5 altas iguales a la vez: {sorted(cod(r) for r in rs)}; cuentas {n}"
@caso
def adivinar_codigo_de_correo():
    correo = f"a1.{uuid.uuid4().hex[:8]}@ejemplo.invalid"; v = c.http("POST", "/usuarios/verificaciones/correo", cuerpo={"correo": correo}, idem=True)["verificacionId"]; bueno = c.otp_de_alta(correo, v)
    rs = [cod(c.http("POST", f"/usuarios/verificaciones/correo/{v}/confirmacion", cuerpo={"correo": correo, "codigo": f"{(int(bueno) + i) % 10**6:06d}"})) for i in range(1, 9)]
    fin = c.http("POST", f"/usuarios/verificaciones/correo/{v}/confirmacion", cuerpo={"correo": correo, "codigo": bueno})
    return fin.estado >= 400, f"8 códigos malos: {rs}; el bueno después: {cod(fin)}"
@caso
def existe_o_no():
    def medir(tel):
        t = []; r = None
        for _ in range(4): i = time.time(); r = entrar(tel, "Clave-equivocada-1"); t.append((time.time() - i) * 1000)
        return cod(r), r.get("mensaje"), statistics.median(t)
    r = alta(); tel = c.uno(f"SELECT telefono_e164 FROM identidad.usuario WHERE id='{r['usuarioId']}'"); a, b = medir(tel), medir("+59100999999")
    return a[:2] == b[:2] and abs(a[2] - b[2]) < 60, f"cuenta real {a[0]} en {a[2]:.0f} ms; inexistente {b[0]} en {b[2]:.0f} ms; mismo mensaje {a[1] == b[1]}"
@caso
def bloquear_a_otra_persona():
    r = alta(); tel = c.uno(f"SELECT telefono_e164 FROM identidad.usuario WHERE id='{r['usuarioId']}'"); h = uuid.uuid4().hex; antes = entrar(tel, PREP["clave"], h)
    malos = [cod(entrar(tel, "Clave-equivocada-1")) for _ in range(6)]; duena = entrar(tel, PREP["clave"], h)
    return duena.estado == 200, f"la dueña entra ({cod(antes)}); un tercero falla 6 veces desde otro teléfono: {malos}; la dueña, con su clave y su teléfono de siempre: {cod(duena)} «{duena.get('mensaje') or ''}»"
@caso
def refresco_robado():
    r = entrar(E["beto"]["tel"], PREP["clave"], PREP["huella"]); k = next((x for x in r.cuerpo if "refresco" in x.lower()), None)
    if not k: return None, f"la respuesta no trae refresco: {sorted(r.cuerpo)}"
    f = r[k]; a = c.http("POST", "/sesion/refrescar", cuerpo={"refresco": f}); time.sleep(35)  # fuera de la ventana de gracia (RenovarSesion.GRACIA)
    b = c.http("POST", "/sesion/refrescar", cuerpo={"refresco": f}); time.sleep(2)
    nuevo = a.get("acceso") or a.get("tokenAcceso"); z = c.http("GET", f"/billetera/{E['beto']['cta']}/saldo", nuevo)
    hijo = a.get("refresco"); h = c.http("POST", "/sesion/refrescar", cuerpo={"refresco": hijo}) if hijo else None; time.sleep(8); z2 = c.http("GET", f"/billetera/{E['beto']['cta']}/saldo", nuevo)
    return a.estado == 200 and b.estado >= 400 and (h is None or h.estado == 401) and z2.estado == 401, f"primer uso {cod(a)}; el mismo refresco 35 s después {cod(b)}; el refresco hijo {cod(h) if h else 'no vino'}; el token de acceso a los 2 s {cod(z)} y a los 10 s {cod(z2)}"
if __name__ == "__main__":
    fallas = 0
    for n in d.PEDIDOS or list(R):
        t0 = time.time()
        try: ok, t = R[n]()
        except Exception as x: ok, t = None, f"{type(x).__name__}: {str(x)[:400]}"
        fallas += ok is not True; print(f"[{ {True: 'PASS', False: 'FAIL', None: 'ERROR'}[ok] }] {n} ({time.time() - t0:.0f}s) {t}", flush=True)
    sys.exit(fallas > 0)

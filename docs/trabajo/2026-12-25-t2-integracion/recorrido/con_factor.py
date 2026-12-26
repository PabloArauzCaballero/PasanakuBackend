#!/usr/bin/env python3
"""T2 · corre un recorrido con el segundo factor ENCENDIDO: cada persona enrola su TOTP la primera vez que paga una cuota o guarda
una cuenta, y confirma de verdad (desafio + verificacion). No apaga ningun control.   con_factor.py <guion.py> [args...]"""
import base64, hashlib, json, pathlib, runpy, sys, threading, time
AQUI = pathlib.Path(__file__).resolve().parent; sys.path[:0] = [str(AQUI.parents[3] / "scripts"), str(AQUI)]
import ciclo_central_recorrido as c  # noqa: E402
_http, _ing = c.http, c.ingresar; SEM, TEL, CUERPOS = {}, {}, {}; L = threading.RLock()
def paso_libre(sem):
    with L:
        m = c.SECRETOS / ("paso-" + hashlib.sha256(sem.encode()).hexdigest()[:12]); u = int(m.read_text()) if m.exists() else 0
        while int(time.time() // 30) <= u: time.sleep(.3)
        p = int(time.time() // 30); m.write_text(str(p)); return c.totp(sem, p)
def semilla(tk):
    uid = json.loads(base64.urlsafe_b64decode(tk.split(".")[1] + "=="))["sub"]
    with L:
        if uid not in SEM:
            f = _http("POST", "/sesion/factores/totp", token=tk, etiqueta="enrolar TOTP")
            z = _http("POST", f"/sesion/factores/totp/{f.get('factorId')}/confirmacion", token=tk, cuerpo={"codigo": paso_libre(f["semilla"])}, etiqueta="confirmar TOTP")
            if z.estado >= 300: raise RuntimeError(f"enrolar TOTP: {z.estado} {z.get('codigo')}")
            SEM[uid] = f["semilla"]
            TEL[c.CTX["personas"][uid]["tel"]] = f["semilla"]
    return SEM[uid]
def evidencia(tk, prop, lig):
    s = semilla(tk); d = _http("POST", "/sesiones/desafios", token=tk, idem=True, cuerpo={"proposito": prop, "ligadura": lig}, etiqueta="desafio")
    return _http("POST", f"/sesiones/desafios/{d.get('desafioId')}/verificacion", token=tk, cuerpo={"factor": {"tipo": "TOTP", "valor": paso_libre(s)}}, etiqueta="verificar desafio").get("evidencia")
PIDE = "PAGO_CUOTA" in (AQUI.parents[3] / "servicios/identidad/src/main/resources/openapi/identidad.yaml").read_text()   # sin #1149 la cuota no pide confirmacion
c.PIDE_CUOTA = PIDE
def armar(ruta, token, idem):
    if idem not in CUERPOS:
        o = ruta.split("/")[3]; cta = _http("GET", "/billetera/cuentas/propia?moneda=BOB", token=token)["cuentaId"]
        m = c.uno(f"SELECT saldo_pendiente FROM aportes.obligacion_aporte WHERE id = '{o}'")
        if m in (None, "0.00"): m = "100.00"
        CUERPOS[idem] = {"cuentaBilleteraId": cta, "evidenciaMfa": evidencia(token, "PAGO_CUOTA", {"cuentaBilleteraId": cta, "instrumentoDestinoId": o, "monto": m, "moneda": "BOB", "claveIdempotencia": idem})}
    return CUERPOS[idem]
def http(metodo, ruta, token=None, cuerpo=None, idem=None, **k):
    if PIDE and metodo == "POST" and ruta.endswith("/pago-con-saldo") and cuerpo == {} and isinstance(idem, (str, bool)) and idem:
        if idem is True: idem = str(c.uuid.uuid4())
        cuerpo = armar(ruta, token, idem)
    if metodo == "POST" and ruta == "/cuentas-bancarias" and cuerpo and "evidenciaMfa" not in cuerpo:
        p = _http("POST", "/cuentas-bancarias/confirmacion", token=token, cuerpo=cuerpo, etiqueta="que hay que confirmar")
        if p.estado == 200 and p.get("hayQueConfirmar"): cuerpo = {**cuerpo, "evidenciaMfa": evidencia(token, p["proposito"], p["ligadura"])}
    return _http(metodo, ruta, token=token, cuerpo=cuerpo, idem=idem, **k)
def ingresar(tel, clave, huella, semilla=None, etiqueta=""): return _ing(tel, clave, huella, semilla or TEL.get(tel), etiqueta)
c.http, c.ingresar, c.CUERPOS, c.cuerpo_confirmado = http, ingresar, CUERPOS, armar
sys.argv = sys.argv[1:]; runpy.run_path(sys.argv[0], run_name="__main__")

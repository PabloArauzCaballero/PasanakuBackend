#!/usr/bin/env python3
"""Recorrido del retiro de un negocio frenado contra la pila local desechable (datos sinteticos).

Requiere la pila de `despliegue/ensayos/ciclo_central_stack.sh` y nucleo arrancado aparte con las
dos banderas de retiros y sin enfriamiento, solo por linea de comandos. Nunca contra TEST.
"""
import base64, datetime, hashlib, json, pathlib, secrets, subprocess, sys, time, uuid

AQUI = pathlib.Path(__file__).resolve().parent
sys.path.insert(0, str(AQUI.parents[2] / "scripts"))
import ciclo_central_recorrido as c  # noqa: E402

SOCIO = "c47a0000-0000-4000-8000-0000000000a1"


def factor(codigo, clave, nombre):
    """Contrasena de desarrollo y TOTP real para un usuario sintetico que ya existe."""
    from argon2 import PasswordHasher
    from cryptography.hazmat.primitives.ciphers.aead import AESGCM
    env = lambda v: subprocess.run(["docker", "exec", "aportaya-identidad", "printenv", v], capture_output=True, text=True).stdout.strip()
    vigente = env("MFA_LLAVE_VIGENTE")
    llave = dict(x.split(":", 1) for x in env("MFA_LLAVES").split(","))[vigente]
    semilla = c.leer_o_crear(nombre, lambda: base64.b32encode(secrets.token_bytes(20)).decode().rstrip("="))
    hash_ = PasswordHasher(time_cost=3, memory_cost=65536, parallelism=2).hash(clave + c.PIMIENTA_LOCAL)
    iv = secrets.token_bytes(12)
    cifrado = "enc:v1:" + base64.urlsafe_b64encode(
        iv + AESGCM(hashlib.sha256(llave.encode()).digest()).encrypt(iv, semilla.encode(), None)).decode().rstrip("=")
    u = f"(SELECT id FROM identidad.usuario WHERE codigo_publico = '{codigo}')"
    c.sql(f"""BEGIN;
INSERT INTO identidad.credencial_acceso (usuario_id, hash_contrasena, algoritmo, parametros_kdf, requiere_cambio, cambiada_en)
VALUES ({u}, '{hash_}', 'argon2id', '{{"m": 65536, "t": 3, "p": 2}}'::jsonb, FALSE, now())
ON CONFLICT (usuario_id) DO UPDATE SET hash_contrasena = EXCLUDED.hash_contrasena;
UPDATE identidad.factor_mfa SET activo = FALSE, es_principal = FALSE WHERE usuario_id = {u};
INSERT INTO identidad.factor_mfa (usuario_id, tipo, secreto_cifrado, version_llave, activo, es_principal, confirmado_en)
VALUES ({u}, 'TOTP', '{cifrado}', {vigente}, TRUE, TRUE, now());
COMMIT;""")
    return semilla


def codigo_nuevo(semilla):
    marca = c.SECRETOS / ("paso-" + hashlib.sha256(semilla.encode()).hexdigest()[:12])
    ultimo = int(marca.read_text()) if marca.exists() else 0
    while int(time.time() // 30) <= ultimo:
        time.sleep(0.5)
    paso = int(time.time() // 30)
    marca.write_text(str(paso))
    return c.totp(semilla, paso)


def evidencia(tk, semilla, proposito, cuenta, destino, monto, clave):
    d = c.http("POST", "/sesiones/desafios", token=tk, idem=True, etiqueta=f"step-up {proposito}", cuerpo={
        "proposito": proposito, "ligadura": {"cuentaBilleteraId": cuenta, "instrumentoDestinoId": destino,
                                             "monto": monto, "moneda": "BOB", "claveIdempotencia": clave}})
    v = c.http("POST", f"/sesiones/desafios/{d['desafioId']}/verificacion", token=tk, idem=True,
               cuerpo={"factor": {"tipo": "TOTP", "valor": codigo_nuevo(semilla)}}, etiqueta="verificar step-up")
    return v["evidencia"]


def ordenes():
    return int(c.uno("SELECT count(*) FROM nucleo_financiero.orden_retiro"))


def retirar(tk, semilla, saldo, etiqueta):
    clave, monto = str(uuid.uuid4()), {"monto": "100.00", "moneda": "BOB"}
    ev = evidencia(tk, semilla, "RETIRO", saldo["cuentaBilleteraId"], saldo["cuentaBancaria"]["instrumentoId"], "100.00", clave)
    antes = ordenes()
    r = c.http("POST", f"/billeteras-de-socio/{SOCIO}/retiros", token=tk, idem=clave,
               cuerpo={"monto": monto, "evidenciaMfa": ev}, etiqueta=etiqueta)
    nuevas = ordenes() - antes
    c.B.linea(f"    ordenes de retiro nuevas: {nuevas}")
    return r, nuevas


def billetera(tk, etiqueta):
    cuerpo = c.http("GET", f"/billeteras-de-socio/{SOCIO}", token=tk, etiqueta=etiqueta).cuerpo
    return {k: v for k, v in cuerpo.items() if k != "calculadoEn"}  # la hora del calculo cambia en cada lectura


def veredicto(paso, ok, detalle):
    c.B.veredicto(paso, "PASS" if ok else "FAIL", detalle)


def liberar_marca():
    c.sql(f"UPDATE publicidad.coincidencia_por_aclarar SET estado = 'LIBERADA', aclarada_en = now(), aclarada_por = (SELECT id FROM identidad.usuario WHERE codigo_publico = 'SINT-E2E-0') "
          f"WHERE socio_comercial_id = '{SOCIO}' AND estado = 'ABIERTA'")


def main():
    c.B = c.Bitacora(AQUI / "evidencia" / "recorrido.txt")
    prep = c.preparar()
    liberar_marca()
    clave, huella = prep["clave"], prep["huella"]
    semilla_p = factor("USR000001", clave, "persona-totp")
    semilla_s = factor("SINT-E2E-SOC", clave, "socio-totp")
    persona, _ = c.ingresar("+59171000001", clave, huella, semilla_p, "ingreso persona")
    socio, _ = c.ingresar("+59170009104", clave, huella, semilla_s, "ingreso socio")
    ops = []
    for n in (1, 2):
        tel = f"+5910000920{n}"
        c.sql(f"""BEGIN;
INSERT INTO identidad.usuario (codigo_publico, nombres, apellidos, telefono_e164, fecha_nacimiento, estado, nivel_kyc, idioma, zona_horaria, fecha_registro)
VALUES ('OPRETIRO{n}', 'Operador', 'Sintetico retiro {n}', '{tel}', '1990-01-01', 'ACTIVO', 'COMPLETO', 'es', 'America/La_Paz', now()) ON CONFLICT (codigo_publico) DO NOTHING;
INSERT INTO identidad.asignacion_rol (usuario_id, rol_id, ambito, ambito_id, otorgada_por, otorgada_en)
SELECT u.id, r.id, 'GLOBAL', NULL, o.id, now() FROM identidad.usuario u, identidad.rol r, identidad.usuario o
 WHERE u.codigo_publico = 'OPRETIRO{n}' AND r.codigo = 'OPERADOR_PUBLICIDAD' AND o.codigo_publico = 'SVCAPROVISIO'
   AND NOT EXISTS (SELECT 1 FROM identidad.asignacion_rol a WHERE a.usuario_id = u.id AND a.rol_id = r.id);
COMMIT;""")
        semilla = factor(f"OPRETIRO{n}", clave, f"op{n}-totp")
        ops.append(c.ingresar(tel, clave, huella, semilla, f"ingreso operador {n}")[0])

    # --- el negocio junta saldo vendiendo (QR del local, pagado con billetera recargada por el doble de prueba)
    cuenta = c.http("GET", "/billetera/cuentas/propia?moneda=BOB", token=persona, etiqueta="billetera persona")["cuentaId"]
    k, m = str(uuid.uuid4()), {"monto": "500.00", "moneda": "BOB"}
    cot = c.http("POST", "/billetera/cotizaciones", token=persona, idem=k, cuerpo={"operacion": "RECARGA", "cuentaBilleteraId": cuenta, "monto": m}, etiqueta="cotizar")
    rec = c.http("POST", "/billetera/recargas", token=persona, idem=k, cuerpo={"cuentaBilleteraId": cuenta, "monto": m, "medio": "QR",
                 **({"cotizacionId": cot.get("cotizacionId")} if cot.get("cotizacionId") else {})}, etiqueta="recarga")
    c.http("POST", f"/recargas-de-prueba/{rec.get('ordenRecargaId')}/pago", token=persona, idem=True, etiqueta="pago de prueba (doble)")
    qr = c.http("POST", f"/billeteras-de-socio/{SOCIO}/qr", token=socio, idem=True, etiqueta="QR del local",
                cuerpo={"modalidad": "DINAMICO", "monto": {"monto": "300.00", "moneda": "BOB"}, "concepto": "venta sintetica"})
    leido = c.http("POST", "/billetera/qr/lecturas", token=persona, idem=True, cuerpo={"contenido": qr["contenido"]}, etiqueta="leer QR")
    k = str(uuid.uuid4())
    ev = evidencia(persona, semilla_p, "PAGO_QR", cuenta, leido["destinoDeConfirmacion"], "300.00", k)
    pago = c.http("POST", "/billetera/qr/pagos", token=persona, idem=k, etiqueta="pagar al negocio",
                  cuerpo={"contenido": qr["contenido"], "cuentaOrigenId": cuenta, "evidenciaMfa": ev,
                          "monto": {"monto": "300.00", "moneda": "BOB"}})
    veredicto("venta", pago.estado in (200, 201), f"HTTP {pago.estado}")

    # --- cuenta de cobro del negocio: la carga un operador y la verifica otro
    # el socio de demostracion trae un documento con letras y el NIT de la cuenta es solo digitos (precondicion sintetica)
    c.sql(f"UPDATE publicidad.socio_comercial SET numero_documento = '900000001' WHERE id = '{SOCIO}' AND numero_documento !~ '^[0-9]+$'")
    razon, doc = c.sql(f"SELECT razon_social, numero_documento FROM publicidad.socio_comercial WHERE id = '{SOCIO}'")[0]
    reg = c.http("PUT", f"/billeteras-de-socio/{SOCIO}/cuenta-bancaria", token=ops[0], idem=True, etiqueta="registrar cuenta", cuerpo={
        "entidadFinanciera": "BANCO SINTETICO", "numeroCuenta": "900000000001", "titularNombre": razon, "titularDocumento": doc})
    ver = c.http("POST", f"/billeteras-de-socio/{SOCIO}/cuenta-bancaria/verificacion", token=ops[1], idem=True,
                 cuerpo={"decision": "VERIFICAR"}, etiqueta="verificar cuenta")
    veredicto("cuenta", reg.estado == 200 and ver.estado == 200, f"HTTP {reg.estado} y {ver.estado}")
    saldo = billetera(socio, "saldo antes de frenar")

    # --- frenado (precondicion sembrada en la base desechable: la marca que deja cumplimiento)
    c.sql(f"INSERT INTO publicidad.coincidencia_por_aclarar (socio_comercial_id, cribado_id, estado, recibida_en) VALUES ('{SOCIO}', gen_random_uuid(), 'ABIERTA', now())")
    antes = billetera(socio, "billetera frenada")
    r, nuevas = retirar(socio, semilla_s, saldo, "retiro FRENADO")
    despues = billetera(socio, "billetera tras el rechazo")
    veredicto("frenado", r.estado == 409 and r.get("codigo") == "AP-CU149-06" and nuevas == 0 and antes == despues,
              f"HTTP {r.estado} {r.get('codigo')}, ordenes nuevas {nuevas}, billetera igual {antes == despues}")

    # --- liberado y publicidad apagada: sin respuesta no sale
    liberar_marca()
    subprocess.run(["docker", "stop", "aportaya-publicidad"], check=True, capture_output=True)
    try:
        r, nuevas = retirar(socio, semilla_s, saldo, "retiro con publicidad APAGADA")
        veredicto("publicidad apagada", r.estado >= 400 and nuevas == 0, f"HTTP {r.estado} {r.get('codigo')}, ordenes nuevas {nuevas}")
    finally:
        subprocess.run(["docker", "start", "aportaya-publicidad"], check=True, capture_output=True)
    for _ in range(60):
        e = subprocess.run(["docker", "inspect", "-f", "{{.State.Health.Status}}", "aportaya-publicidad"], capture_output=True, text=True).stdout.strip()
        if e == "healthy":
            break
        time.sleep(3)
    time.sleep(20)

    # --- control positivo: liberado y con publicidad arriba, el mismo retiro si se pide
    r, nuevas = retirar(socio, semilla_s, saldo, "retiro LIBRE")
    veredicto("libre", r.estado == 201 and nuevas == 1, f"HTTP {r.estado} {r.get('codigo')}, ordenes nuevas {nuevas}")
    fallos = [p for p, e, _ in c.B.resultados if e != "PASS"]
    c.B.linea(f"RESUMEN: {len(c.B.resultados) - len(fallos)} PASS, {len(fallos)} FAIL")
    return 1 if fallos else 0


if __name__ == "__main__":
    sys.exit(main())

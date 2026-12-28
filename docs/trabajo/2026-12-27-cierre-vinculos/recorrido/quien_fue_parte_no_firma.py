#!/usr/bin/env python3
"""Condición 190 con identidad, kyc, publicidad y núcleo reales: quien fue dueño o representante no firma un retiro del negocio.

    python3 quien_fue_parte_no_firma.py <directorio temporal del stack de despliegue/ensayos/ciclo_central_stack.sh>

Datos SINTÉTICOS. Por SQL entran solo las precondiciones que ninguna API del ensayo da: el nombre, el cargo y el TOTP de quienes
firman, y un retiro ya pedido, porque los retiros de negocio siguen apagados. El guion nunca los enciende.
"""
import pathlib
import subprocess
import sys
import uuid

RAIZ = pathlib.Path(__file__).resolve().parents[4]
sys.path.insert(0, str(RAIZ / "scripts"))
import ciclo_central_recorrido as c  # noqa: E402

TMP = pathlib.Path(sys.argv[1])
c.PYLIB, c.SECRETOS = TMP / "pylib", TMP / "secretos-vinculos"
c.OPERADORES = {"carga": ("SINT-VIN-CAR", "+59170009711", "OPERADOR_PUBLICIDAD"),
                "molde": ("SINT-VIN-TES", "+59170009712", "TESORERIA")}
fallas, total = [], 0


class Mudo:
    def linea(self, t=""):
        pass


c.B = Mudo()


def cierto(que, ok, dato=""):
    global total
    total += 1
    print(f"{'PASS ' if ok else 'FALLA'} {que} {dato}")
    if not ok:
        fallas.append(que)


def ver(que, r, estado, codigo=None):
    dado = (r.get("codigo") or "") if isinstance(r.cuerpo, dict) else ""
    ok = r.estado == estado and codigo in (None, dado)
    cierto(que, ok, f"-> {r.estado} {dado}" + ("" if ok else f" (se esperaba {estado} {codigo or ''}) {str(c.enmascarar(r.cuerpo))[:300]}"))
    return r


prep = c.preparar()
CARGA = c.ingresar(prep["ops"]["carga"][0], prep["clave"], prep["huella"], prep["ops"]["carga"][1], "carga")[0]


# Las altas del ensayo se llaman todas igual salvo unas cifras, y la comparación de nombres solo mira letras.
NOMBRES = {"dueño": ("Zulma", "Quirogatest"), "representante": ("Wilder", "Yampasitest"), "tocaya": ("Ximena", "Vargastest"),
           "ajena": ("Hortensia", "Lunatest"), "otra": ("Gumercindo", "Pradotest")}


def tesorera(quien):
    """Alta real (deja su documento en kyc); el cargo y el segundo factor, copiados de un operador del ensayo."""
    p = c.alta(prep, quien)
    c.esperar(f"SELECT count(*) FROM kyc.documento_identidad WHERE usuario_id = '{p['uid']}'")
    c.sql(f"""BEGIN;
UPDATE identidad.usuario SET estado = 'ACTIVO', nivel_kyc = 'COMPLETO', nombres = '{NOMBRES[quien][0]}', apellidos = '{NOMBRES[quien][1]}'
 WHERE id = '{p['uid']}';
INSERT INTO identidad.asignacion_rol (usuario_id, rol_id, ambito, ambito_id, otorgada_por, otorgada_en)
SELECT '{p['uid']}', a.rol_id, 'GLOBAL', NULL, a.otorgada_por, now() FROM identidad.asignacion_rol a JOIN identidad.usuario u ON u.id = a.usuario_id
 WHERE u.codigo_publico = 'SINT-VIN-TES' AND a.revocada_en IS NULL;
INSERT INTO identidad.factor_mfa (usuario_id, tipo, secreto_cifrado, version_llave, activo, es_principal, confirmado_en)
SELECT '{p['uid']}', f.tipo, f.secreto_cifrado, f.version_llave, TRUE, TRUE, now() FROM identidad.factor_mfa f JOIN identidad.usuario u ON u.id = f.usuario_id
 WHERE u.codigo_publico = 'SINT-VIN-TES' AND f.activo;
COMMIT;""")
    p["nombre"] = " ".join(NOMBRES[quien])
    p["token"] = c.ingresar(p["tel"], prep["clave"], prep["huella"], prep["ops"]["molde"][1], quien)[0]
    return p


dueno, representante, tocaya, ajena, otra = (tesorera(q) for q in ("dueño", "representante", "tocaya", "ajena", "otra"))
sin_huella = c.uno("SELECT count(*) FROM kyc.documento_identidad d JOIN identidad.usuario u ON u.id = d.usuario_id "
                   f"WHERE d.huella_numero IS NULL AND d.usuario_id IN ('{dueno['uid']}', '{representante['uid']}', '{tocaya['uid']}', '{ajena['uid']}', '{otra['uid']}')")
cierto("el alta real deja el documento comparable", sin_huella == "0", f"sin huella: {sin_huella}")

print("### el negocio, con un dueño y un representante ya reemplazados")
n = uuid.uuid4().int % 10**9
S = ver("alta del negocio", c.http("POST", "/socios/expedientes", CARGA, {"razonSocial": f"Ferreteria Sintetica {n} SRL", "nit": str(n + 10**9),
        "matriculaSeprec": f"SINT-{n}", "domicilioLegal": "Calle Sintetica 1", "emailContacto": f"n{n}@ejemplo.invalid"}, idem=True), 201)["socioId"]
EXP = f"/socios/expedientes/{S}"


def declarar(que, *duenos):
    v = c.http("GET", EXP, CARGA)["version"]
    ver(que, c.http("PUT", f"{EXP}/beneficiarios", CARGA, {"version": v, "beneficiarios": [
        {"nombre": nom, "documento": doc, "criterio": "CONTROL", "expuestoPoliticamente": False} for nom, doc in duenos]}, idem=True), 200)


con_guiones = f"{dueno['doc'][0]}-{dueno['doc'][1:4]}-{dueno['doc'][4:]}"
declarar("se declara al dueño, con el documento escrito con guiones y otro nombre", ("Persona Escrita Distinto", con_guiones), (tocaya["nombre"].upper(), "8000001"))
declarar("se lo reemplaza", ("Dueña Actual Inventada", "8000002"))
ver("se designa al representante", c.http("PUT", f"{EXP}/representante-legal", CARGA, {"usuarioId": representante["uid"]}, idem=True), 200)
quien_queda = c.uno("SELECT id FROM identidad.usuario WHERE nivel_kyc = 'COMPLETO' AND estado = 'ACTIVO' AND codigo_publico NOT LIKE 'S%' "
                    f"AND id NOT IN ('{dueno['uid']}', '{representante['uid']}', '{tocaya['uid']}', '{ajena['uid']}', '{otra['uid']}') ORDER BY id LIMIT 1")
ver("se lo reemplaza", c.http("PUT", f"{EXP}/representante-legal", CARGA, {"usuarioId": quien_queda}, idem=True), 200)

cuenta, destino, orden = (str(uuid.uuid4()) for _ in range(3))
c.sql(f"""BEGIN;
INSERT INTO nucleo_financiero.cuenta_billetera (id, numero_cuenta, tipo, socio_comercial_id, politica_billetera_id, moneda, estado, nivel_debida_diligencia,
  saldo_disponible, saldo_retenido, permite_saldo_negativo, fecha_apertura, version)
SELECT '{cuenta}', 'SOC-{cuenta[:12]}', 'SOCIO_COMERCIAL', '{S}', id, 'BOB', 'ACTIVA', 'ESTANDAR', 0, 0, false, now(), 0 FROM nucleo_financiero.politica_billetera LIMIT 1;
INSERT INTO nucleo_financiero.instrumento_fondeo (id, socio_comercial_id, tipo, entidad_financiera, hash_identificador, enmascarado, titular_nombre,
  titular_documento, titular_coincide, moneda, es_principal, estado_verificacion, verificado_en)
VALUES ('{destino}', '{S}', 'CUENTA_BANCARIA', 'Banco Sintetico', '{uuid.uuid4().hex * 2}', '****4321', 'Comercio de prueba', 'NIT-0', true, 'BOB', true, 'VERIFICADO', now());
INSERT INTO nucleo_financiero.orden_retiro (id, cuenta_billetera_id, instrumento_destino_id, solicitada_por, monto_solicitado, costo_retiro, monto_neto, moneda,
  estado, mfa_verificado, clave_idempotencia, solicitada_en)
VALUES ('{orden}', '{cuenta}', '{destino}', '{quien_queda}', 10.00, 1.00, 9.00, 'BOB', 'AUTORIZADA', true, 'recorrido-{orden}', now());
COMMIT;""")

RUTA = "/contabilidad/retiros-pendientes/liberaciones"


def firmar(p, segunda=False):
    return c.http("POST", RUTA + ("/autorizacion" if segunda else ""), p["token"], {"ordenIds": [orden], "declaroNoTenerParte": True}, idem=True)


def firmas():
    return c.uno(f"SELECT num_nonnulls(liberacion_propuesta_por, liberada_por) FROM nucleo_financiero.orden_retiro WHERE id = '{orden}'")


def contenedor(accion, nombre):
    subprocess.run(["docker", accion, nombre], check=True, capture_output=True)


print("### la primera firma")
ver("quien fue dueño no propone, aunque declare que no tiene parte", firmar(dueno), 422, "AP-CU11-24")
ver("quien fue representante tampoco", firmar(representante), 422, "AP-CU11-24")
ver("ni quien se llama igual que un dueño anterior", firmar(tocaya), 422, "AP-CU11-24")
for nombre in ("aportaya-kyc", "aportaya-identidad", "aportaya-publicidad"):
    contenedor("pause", nombre)
    try:
        ver(f"con {nombre[9:]} caído no se firma", firmar(ajena), 503, "AP-CU11-26")
    finally:
        contenedor("unpause", nombre)
cierto("nadie firmó hasta acá", firmas() == "0", firmas())
for _ in range(40):  # el cortacircuito de núcleo se cierra solo cuando el dependido vuelve
    r = firmar(ajena)
    if r.estado != 503:
        break
    c.time.sleep(2)
ver("quien no tuvo relación propone", r, 200)

print("### la segunda firma")
ver("quien fue dueño no autoriza", firmar(dueno, True), 422, "AP-CU11-24")
ver("quien fue representante no autoriza", firmar(representante, True), 422, "AP-CU11-24")
ver("otra persona sin relación autoriza", firmar(otra, True), 200)
cierto("quedaron las dos firmas", firmas() == "2", firmas())

rastro = c.uno(f"SELECT count(*) FROM comun.registro_acceso_datos WHERE usuario_afectado_id = '{dueno['uid']}' "
               f"AND justificacion = 'CU-145 vinculo con el negocio {S}: VINCULADO'")
cierto("cada consulta por quien fue dueño dejó rastro", rastro == "2", rastro)
cierto("los retiros de negocio siguen apagados", subprocess.run(["docker", "exec", "aportaya-nucleo-financiero", "printenv", "SOCIOS_RETIROS_HABILITADOS"],
       capture_output=True, text=True).stdout.strip() == "false")
print(f"\n{total - len(fallas)} de {total} PASS · fallas: {fallas or 'ninguna'}")
sys.exit(1 if fallas else 0)

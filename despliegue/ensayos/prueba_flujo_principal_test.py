#!/usr/bin/env python3
"""Prueba del flujo principal de AportaYa en TEST, SOLO por la API publica y con cuentas sinteticas.

Se corre EN el servidor de TEST despues de cada pase (las credenciales no salen de ahi):

    python3 prueba_flujo_principal_test.py              # todo
    python3 prueba_flujo_principal_test.py --solo-ingreso

Recorre: ingreso con segundo factor -> autenticador (rotacion sin confirmar) -> crear grupo -> invitacion -> enlace,
solicitud, aceptacion y firma -> iniciar -> recarga de prueba -> pago de la primera cuota (mas el duplicado con la misma
clave).

No lee ni escribe la base. Crea datos reales DE PRUEBA en TEST: un grupo «Prueba de pase …», tres recargas simuladas y tres
pagos; quedan como historial (un asiento no se borra, regla 91). Cuentas: A y B (sembrar_test.sh) y C
(sembrar_tercero_test.sh), en /opt/aportaya/cuentas-test.txt. Nunca imprime telefonos, claves, semillas ni tokens.

Sale con 0 si todos los pasos dan PASS, 1 si alguno da FAIL y 2 si no se pudo preparar.
"""

from __future__ import annotations

import argparse
import base64
import datetime as dt
import hashlib
import hmac
import json
import os
import re
import secrets
import ssl
import struct
import sys
import time
import urllib.error
import urllib.request
import uuid

URL = os.environ.get("API_BASE", "https://api.aportaya.161.97.85.216.sslip.io/api/v1")
CUENTAS = os.environ.get("CUENTAS_TEST", "/opt/aportaya/cuentas-test.txt")
MONTO = "100.00"
RECARGA = "120.00"
# TEST usa un certificado que el almacen del host no reconoce; se habla con el propio servidor, igual que sesion-sintetica.sh.
TLS = ssl._create_unverified_context()

resultados: list[tuple[str, bool]] = []


class Corte(Exception):
    """Un paso del que dependen los siguientes fallo: no se sigue."""


def veredicto(paso: str, bien: bool, detalle: str, corta: bool = True) -> None:
    resultados.append((paso, bien))
    print(f"{'PASS' if bien else 'FAIL'}  {paso}: {detalle}", flush=True)
    if not bien and corta:
        raise Corte(paso)


def http(metodo: str, ruta: str, token: str | None = None, cuerpo=None, idem=None) -> tuple[int, dict]:
    cab = {"Accept": "application/json", "X-Request-Id": str(uuid.uuid4())}
    if token:
        cab["Authorization"] = f"Bearer {token}"
    if idem:
        cab["Idempotency-Key"] = idem if isinstance(idem, str) else str(uuid.uuid4())
    datos = None
    if cuerpo is not None:
        datos = json.dumps(cuerpo).encode()
        cab["Content-Type"] = "application/json"
    for intento in range(4):
        pedido = urllib.request.Request(URL + ruta, data=datos, headers=cab, method=metodo)
        try:
            with urllib.request.urlopen(pedido, timeout=40, context=TLS) as r:
                estado, crudo, espera = r.status, r.read(), None
        except urllib.error.HTTPError as e:
            estado, crudo, espera = e.code, e.read(), e.headers.get("Retry-After")
        except OSError as e:
            return 0, {"codigo": type(e).__name__}
        if estado != 429 or intento == 3:   # 429 es el limitador del borde: se respeta su espera, no se tapa otro error
            break
        time.sleep(min(float(espera or 1), 10))
    try:
        salida = json.loads(crudo) if crudo else {}
    except ValueError:
        salida = {}
    return estado, salida if isinstance(salida, dict) else {"lista": salida}


def dice(r: tuple[int, dict]) -> str:
    """HTTP, codigo de error y traza: lo que alcanza para buscar en los logs, sin datos personales."""
    return f"{r[0]} {r[1].get('codigo') or ''} traza={r[1].get('trazaId') or '-'}" if r[0] >= 400 or r[0] == 0 else str(r[0])


def esperar(leer, listo, segundos: int = 60):
    fin = time.time() + segundos
    while True:
        valor = leer()
        if listo(valor) or time.time() > fin:
            return valor
        time.sleep(2)


def totp(semilla: str) -> str:
    llave = base64.b32decode(semilla + "=" * (-len(semilla) % 8))
    h = hmac.new(llave, struct.pack(">Q", int(time.time()) // 30), hashlib.sha1).digest()
    o = h[-1] & 15
    return "%06d" % ((struct.unpack(">I", h[o:o + 4])[0] & 0x7FFFFFFF) % 1000000)


def leer_cuentas() -> dict[str, str]:
    """Lee asignaciones CLAVE=valor; el archivo no se ejecuta."""
    datos = {}
    with open(CUENTAS, encoding="utf-8") as f:
        for linea in f:
            m = re.match(r"\s*(CUENTA_[A-Z]+_[A-Z]+)=(.*)$", linea.rstrip("\n"))
            if m:
                datos[m.group(1)] = m.group(2).strip().strip("'\"")
    faltan = [f"CUENTA_{c}_{k}" for c in "ABC" for k in ("TELEFONO", "CLAVE", "TOTP") if not datos.get(f"CUENTA_{c}_{k}")]
    if faltan:
        print("ERROR: faltan en el archivo de cuentas: " + ", ".join(faltan), file=sys.stderr)
        raise SystemExit(2)
    return datos


def ingresar(c: str, datos: dict[str, str]) -> str:
    def pedir():
        return http("POST", "/sesiones", cuerpo={
            "telefonoE164": "+591" + datos[f"CUENTA_{c}_TELEFONO"], "credencial": datos[f"CUENTA_{c}_CLAVE"],
            "huellaDispositivo": "prueba-flujo-principal", "plataforma": "ANDROID",
            "factor": {"tipo": "TOTP", "valor": totp(datos[f"CUENTA_{c}_TOTP"])}})
    r = pedir()
    if r[1].get("codigo") == "AP-CU04-04":   # el codigo de esta ventana ya se uso: vale recien el de la proxima
        time.sleep(31 - time.time() % 30)
        r = pedir()
    veredicto(f"ingreso {c}", bool(r[1].get("tokenAcceso")), dice(r))
    return r[1]["tokenAcceso"]


def autenticador(tok: str, semilla: str) -> None:
    estado = http("GET", "/sesion/factores/totp", tok)
    time.sleep(31 - time.time() % 30)   # el codigo del ingreso ya se consumio (sin reuso)
    r = http("POST", "/sesion/factores/totp/rotacion", tok, {"codigoActual": totp(semilla)})
    # No se confirma: el autenticador actual sigue valiendo, asi la cuenta de prueba no cambia.
    veredicto("activar autenticador", estado[0] == 200 and r[0] == 201 and bool(r[1].get("factorId")),
              f"estado {dice(estado)}, alta pendiente {dice(r)}", corta=False)


def firmar(gid: str, tok: str) -> tuple[int, dict]:
    _, d = http("GET", f"/grupos/{gid}/detalle", tok)
    return http("POST", f"/grupos/{gid}/reglamento/firma", tok,
                {"hashReglamento": (d.get("reglamento") or {}).get("hash"), "aceptaReglamento": True})


def armar_grupo(tok: dict[str, str], datos: dict[str, str]) -> tuple[str, dict[str, str]]:
    r = http("POST", "/grupos", tok["A"], {
        "nombre": "Prueba de pase " + secrets.token_hex(2), "montoAporte": {"monto": MONTO, "moneda": "BOB"},
        "periodicidad": "SEMANAL", "cupos": 3, "diaCobro": 5,
        "fechaDeInicio": (dt.date.today() + dt.timedelta(days=7)).isoformat()}, idem=True)
    gid = r[1].get("grupoId")
    veredicto("crear grupo", r[0] in (200, 201, 202) and bool(gid), dice(r))
    d = esperar(lambda: http("GET", f"/grupos/{gid}/detalle", tok["A"])[1], lambda x: x.get("estado") == "ABIERTO_A_INSCRIPCION")
    veredicto("grupo abierto (cola grupos->tarifas)", d.get("estado") == "ABIERTO_A_INSCRIPCION", f"estado {d.get('estado')}")

    r = http("POST", f"/grupos/{gid}/invitaciones", tok["A"],
             {"telefonoInvitado": "+591" + datos["CUENTA_B_TELEFONO"], "canal": "ENLACE"}, idem=True)
    veredicto("emitir invitacion", r[0] == 201 and bool(r[1].get("invitacionId")), dice(r), corta=False)
    if r[1].get("invitacionId"):   # se revoca: B entra por el enlace, y una invitacion viva le reservaria otro lugar
        v = http("POST", f"/grupos/{gid}/invitaciones/{r[1]['invitacionId']}/revocacion", tok["A"], idem=True)
        veredicto("revocar invitacion", v[0] in (200, 204), dice(v), corta=False)

    participantes: dict[str, str] = {}
    if d.get("debeFirmar"):
        f = firmar(gid, tok["A"])
        veredicto("firma de A", f[0] in (200, 201), dice(f))
        participantes["A"] = f[1].get("participanteId", "")
    en = http("POST", f"/grupos/{gid}/enlace-del-grupo", tok["A"])
    veredicto("enlace del grupo", en[0] in (200, 201) and bool(en[1].get("codigo")), dice(en))
    for c in "BC":
        s = http("POST", "/grupos/enlace-del-grupo/solicitudes", tok[c], {"codigo": en[1]["codigo"], "mensaje": "Prueba de pase"})
        veredicto(f"solicitud de {c}", s[0] in (200, 201) and bool(s[1].get("solicitudId")), dice(s))
        a = http("POST", f"/grupos/solicitudes/{s[1]['solicitudId']}/decision", tok["A"], {"decision": "ACEPTAR"}, idem=True)
        veredicto(f"aceptar a {c}", a[0] in (200, 201), dice(a))
        f = firmar(gid, tok[c])
        veredicto(f"firma de {c}", f[0] in (200, 201), dice(f))
        participantes[c] = f[1].get("participanteId") or a[1].get("participanteId", "")
    return gid, participantes


def iniciar(gid: str, tok: dict[str, str], participantes: dict[str, str]) -> None:
    r = http("POST", f"/grupos/{gid}/inicio", tok["A"], idem=True)
    veredicto("INICIAR GRUPO", r[0] == 200 and r[1].get("estado") == "CONFORMADO",
              f"{dice(r)} estado={r[1].get('estado')} cupos={r[1].get('cuposTotales')} periodos={r[1].get('numPeriodos')}")
    for c in "ABC":
        _, d = http("GET", f"/grupos/{gid}/detalle", tok[c])
        if d.get("reglamentoPendienteDeAceptar") or d.get("debeFirmar"):
            f = firmar(gid, tok[c])
            participantes[c] = participantes.get(c) or f[1].get("participanteId", "")
    _, d = http("GET", f"/grupos/{gid}/detalle", tok["A"])
    veredicto("orden de cobro", bool(d.get("ordenDeCobro")), f"{len(d.get('ordenDeCobro') or [])} turnos", corta=False)


def saldo(tok: str) -> tuple[str, str]:
    _, c = http("GET", "/billetera/cuentas/propia?moneda=BOB", tok)
    cuenta = c.get("cuentaId", "")
    return cuenta, json.dumps(http("GET", f"/billetera/{cuenta}/saldo", tok)[1].get("disponible"), sort_keys=True)


def aportar(c: str, tok: str, gid: str, participante: str) -> None:
    veredicto(f"participante {c}", bool(participante), "identificado" if participante else "la API no devolvio participanteId")
    ruta = f"/aportes/participantes/{participante}/obligaciones-abiertas"
    def de_este_grupo(cuerpo: dict) -> list[dict]:   # nunca pagar la cuota de otro grupo de la misma cuenta
        return [o for o in cuerpo.get("items", []) if o.get("grupoId") == gid]

    r = esperar(lambda: http("GET", ruta, tok), lambda x: x[0] == 200 and bool(de_este_grupo(x[1])))
    abiertas = de_este_grupo(r[1])
    veredicto(f"primera cuota de {c} (cola grupos->aportes)", bool(abiertas), f"{dice(r)}, abiertas {len(abiertas)}")
    oid = abiertas[0]["obligacionId"]

    cuenta, antes = saldo(tok)
    clave, monto = str(uuid.uuid4()), {"monto": RECARGA, "moneda": "BOB"}
    cot = http("POST", "/billetera/cotizaciones", tok, {"operacion": "RECARGA", "cuentaBilleteraId": cuenta, "monto": monto}, clave)
    cuerpo = {"cuentaBilleteraId": cuenta, "monto": monto, "medio": "QR"}
    if cot[1].get("cotizacionId"):
        cuerpo["cotizacionId"] = cot[1]["cotizacionId"]
    rec = http("POST", "/billetera/recargas", tok, cuerpo, clave)
    veredicto(f"recarga de {c}", bool(rec[1].get("ordenRecargaId")), f"cotizacion {dice(cot)}, recarga {dice(rec)}")
    pag = http("POST", f"/recargas-de-prueba/{rec[1]['ordenRecargaId']}/pago", tok, idem=True)
    _, ahora = esperar(lambda: saldo(tok), lambda x: x[1] != antes)
    veredicto(f"acreditacion de {c}", pag[0] in (200, 201, 202) and ahora != antes, f"pago simulado {dice(pag)}, saldo cambio={ahora != antes}")

    clave = str(uuid.uuid4())
    uno = http("POST", f"/aportes/obligaciones/{oid}/pago-con-saldo", tok, {}, clave)
    veredicto(f"APORTE de {c}", uno[0] in (200, 201) and uno[1].get("estadoObligacion") == "PAGADO",
              f"{dice(uno)} obligacion={uno[1].get('estadoObligacion')}")
    dos = http("POST", f"/aportes/obligaciones/{oid}/pago-con-saldo", tok, {}, clave)
    veredicto(f"aporte repetido de {c} no duplica", dos[1].get("pagoId") == uno[1].get("pagoId") and dos[1].get("esNuevo") is False,
              f"{dice(dos)} mismo pago={dos[1].get('pagoId') == uno[1].get('pagoId')} esNuevo={dos[1].get('esNuevo')}", corta=False)


def main() -> int:
    ap = argparse.ArgumentParser(description="Flujo principal de AportaYa en TEST, solo por API.")
    ap.add_argument("--solo-ingreso", action="store_true", help="comprueba las tres sesiones y termina")
    args = ap.parse_args()
    datos = leer_cuentas()
    print(f"inicio {dt.datetime.now().isoformat(timespec='seconds')} contra {URL}")
    gid = "-"
    try:
        tok = {c: ingresar(c, datos) for c in "ABC"}
        if not args.solo_ingreso:
            autenticador(tok["B"], datos["CUENTA_B_TOTP"])
            gid, participantes = armar_grupo(tok, datos)
            iniciar(gid, tok, participantes)
            for c in "ABC":
                aportar(c, tok[c], gid, participantes.get(c, ""))
    except Corte as e:
        print(f"CORTE en «{e}»: los pasos siguientes NO se probaron")
    mal = [p for p, bien in resultados if not bien]
    print(f"grupo {gid} · PASS {len(resultados) - len(mal)} · FAIL {len(mal)}" + (": " + ", ".join(mal) if mal else ""))
    print("No cubre: la entrega al beneficiario, las pantallas ni el correo.")
    return 1 if mal else 0


if __name__ == "__main__":
    sys.exit(main())

#!/usr/bin/env python3
"""Condicion 59, en el banco: transferir y comprar sin el codigo de confirmacion se rechaza y no mueve plata; con el codigo, si.

  D3_DIR=<carpeta>/d3 <carpeta>/venv/bin/python sin-codigo.py <arbol desplegado>
"""
import base64, os, secrets, sys, time, uuid
from decimal import Decimal

sys.path.insert(0, os.path.join(sys.argv[1], "despliegue/ensayos/integracion"))
import lib
import mundo
import ejercicio as e

mal = 0


def ver(nombre, bien, detalle=""):
    global mal
    mal += not bien
    print(f"{'BIEN' if bien else 'MAL '} {nombre} {detalle}")


def persona(nombre):
    n = secrets.token_hex(2).upper()
    c = lib.Cuenta("D1S" + n, "PARTICIPANTE", nombre, f"+5917{secrets.randbelow(10**7):07d}")
    lib.sembrar_usuarios([c])
    semilla = base64.b32encode(secrets.token_bytes(20)).decode()
    lib.psql("UPDATE identidad.factor_mfa SET activo = FALSE, es_principal = FALSE WHERE usuario_id = %s", c.id)
    lib.psql("INSERT INTO identidad.factor_mfa (usuario_id, tipo, secreto_cifrado, activo, es_principal, confirmado_en, version_llave) "
             "VALUES (%s, 'TOTP', %s, TRUE, TRUE, now(), %s)", c.id, e.cifrar(semilla), e.VERSION)
    return c, semilla, lib.abrir_billetera(c.id)


ana, semilla, origen = persona("Ana")
beto, _, destino = persona("Beto")
mundo.fondear_por_libro(origen, Decimal("500.00"))
alias = "Beto" + beto.codigo  # el alias es el de un integrante de un grupo: los dos entran al grupo sembrado
for c, al in ((ana, "Ana" + ana.codigo), (beto, alias)):
    lib.psql("INSERT INTO grupos.participante (grupo_id, usuario_id, alias, estado, reputacion_al_ingresar, aportes_realizados, aportes_en_mora) "
             "SELECT grupo_id, %s, %s, 'ACTIVO', 0, 0, 0 FROM grupos.participante LIMIT 1", c.id, al)
r = e.sesion(ana, semilla)
ver("ingreso", r.estado == 200, f"HTTP {r.estado}")
t = r.cuerpo["tokenAcceso"]
saldos = lambda: (lib.saldo_del_libro(origen), lib.saldo_del_libro(destino), lib.retenido_vigente(origen))
antes = saldos()

clave = lib.clave()
pedido = {"cuentaOrigenId": origen, "destino": {"tipo": "ALIAS", "valor": alias}, "monto": lib.dinero("25.00"), "concepto": "Ensayo"}
r = lib.http("POST", "/billetera/transferencias", pedido, token=t, clave=clave)
ver("transferir sin codigo se rechaza", (r.estado, r.codigo) == (422, "AP-CU12-15"), f"HTTP {r.estado} {r.codigo}")
r = lib.http("POST", "/billetera/transferencias", {**pedido, "evidenciaMfa": "x" * 40}, token=t, clave=clave)
ver("transferir con un codigo inventado se rechaza", (r.estado, r.codigo) == (422, "AP-CU12-16"), f"HTTP {r.estado} {r.codigo}")
compra = {"cuentaBilleteraId": origen, "monto": lib.dinero("30.00"), "motivo": "COMPRA_A_ALIADO"}
r = lib.http("POST", "/billetera/retenciones", compra, token=t, clave=lib.clave())
ver("comprar sin codigo se rechaza", r.estado in (403, 422) and r.codigo != "AP-CU13-01", f"HTTP {r.estado} {r.codigo}")
ver("no se movio nada", saldos() == antes, str([str(x) for x in saldos()]))

d = lib.http("POST", "/billetera/transferencias/destino", pedido["destino"], token=t)
ver("a quien va la plata", d.estado == 200, f"HTTP {d.estado} {d.codigo or ''}")
usado = int(time.time()) // 30  # el codigo del ingreso no vale dos veces
while int(time.time()) // 30 == usado:
    time.sleep(0.5)
lig = {"cuentaBilleteraId": origen, "instrumentoDestinoId": d.cuerpo["destinoDeConfirmacion"], "monto": "25.00", "moneda": "BOB", "claveIdempotencia": clave}
a = lib.http("POST", "/sesiones/desafios", {"proposito": "TRANSFERENCIA", "ligadura": lig}, token=t, clave=lib.clave())
v = lib.http("POST", f"/sesiones/desafios/{a.cuerpo.get('desafioId', uuid.uuid4())}/verificacion", {"factor": {"tipo": "OTP", "valor": e.totp(semilla)}}, token=t)
ver("confirmar con el codigo", v.estado == 200, f"HTTP {a.estado} {v.estado} {v.codigo or ''}")
con = {**pedido, "evidenciaMfa": v.cuerpo.get("evidencia", "")}
r = lib.http("POST", "/billetera/transferencias", {**con, "monto": lib.dinero("250.00")}, token=t, clave=clave)
ver("el mismo codigo no sirve para otro importe", (r.estado, r.codigo) == (422, "AP-CU12-16"), f"HTTP {r.estado} {r.codigo}")
r = lib.http("POST", "/billetera/transferencias", con, token=t, clave=clave)
ver("transferir con el codigo funciona", r.estado == 201, f"HTTP {r.estado} {r.codigo or ''}")
r = lib.http("POST", "/billetera/transferencias", con, token=t, clave=clave)
ver("repetirla no mueve plata otra vez", saldos()[:2] == (antes[0] - 25, antes[1] + 25), f"HTTP {r.estado}; {[str(x) for x in saldos()]}")
ver("libro cuadrado", lib.suma_global_del_libro() == 0 and not lib.transacciones_descuadradas())
print("operaciones mal:", mal)
sys.exit(1 if mal else 0)

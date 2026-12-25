#!/usr/bin/env python3
"""64-A contra los servicios reales: un grupo creado de verdad, alguien que no paga, y lo que se puede y no se puede hacer.

Uso: con el stack arriba (`despliegue/ensayos/ciclo_central_stack.sh`), `recorrido_grupos.py <carpeta del stack>`.
Reusa los pasos P1 a P4a del ciclo central (personas verificadas, grupo e inicio). Lo que se escribe a mano en la base local, y por
que: el paso del tiempo (vencer la cuota y el plazo de descargo) y la propuesta de reemplazo, porque hoy nadie tiene el permiso de proponer.
"""
import pathlib
import sys
import time
import uuid

RAIZ = pathlib.Path(__file__).resolve().parents[4]
sys.path.insert(0, str(RAIZ / "scripts"))
import ciclo_central_recorrido as c  # noqa: E402

TMP = pathlib.Path(sys.argv[1])
c.PYLIB, c.SECRETOS = TMP / "pylib", TMP / "secretos-e7g"
c.SECRETOS.mkdir(parents=True, exist_ok=True)
c.OPERADORES = {**c.OPERADORES, "soporte": ("OPCICLOSOP", "+59100009107", "SOPORTE")}
fallas, total = [], 0


class Bit:
    resultados = []
    firmas = {}

    def linea(self, t=""):
        if "-v" in sys.argv:
            print(t[:300])

    def veredicto(self, paso, estado, detalle, *a, **k):
        cierto(f"{paso} (ciclo central)", estado == "PASS", "" if estado == "PASS" else detalle)


def cierto(que, ok, dato=""):
    global total
    total += 1
    print(f"{'PASS ' if ok else 'FALLA'} {que} {dato}")
    if not ok:
        fallas.append(que)


def ver(que, r, estado, codigo=None):
    cod = r.get("codigo") if isinstance(r.cuerpo, dict) else None
    ok = r.estado == estado and codigo in (None, cod)
    cierto(f"{que} -> {r.estado} {cod or ''}", ok, "" if ok else f"(se esperaba {estado} {codigo or ''}) {str(c.enmascarar(r.cuerpo))[:300]}")
    return r


c.B = Bit()
prep = c.preparar()
print("### Un grupo de verdad")
for paso in (c.paso1_alta_y_kyc, c.paso2_organizador_y_grupo, c.paso3_participantes, c.paso4_inicio):
    paso(prep)
G, CREADOR = c.CTX["grupo"], c.CTX["tok_org"]
PARTICIPANTE, MOROSO = next(iter(c.CTX["participantes"].values()))
entrar = lambda alias: c.ingresar(prep["ops"][alias][0], prep["clave"], prep["huella"], prep["ops"][alias][1], alias)
(RIESGOS, id_riesgos), (RIESGOS2, _), (SOPORTE, _), (TESORERIA, _) = map(entrar, ("riesgos", "riesgos2", "soporte", "tesoreria"))
env = dict(l.split("=", 1) for l in (TMP / "secretos/garantia-cuenta-servicio-test.env").read_text().splitlines() if "=" in l and l[0] != "#")
SERVICIO, _ = c.ingresar(env["GARANTIA_SERVICIO_TELEFONO"], env["GARANTIA_SERVICIO_CLAVE"], prep["huella"], env.get("GARANTIA_SERVICIO_TOTP_SEMILLA"), "servicio")

trabados = lambda t: c.http("GET", "/garantia/grupos-trabados?limite=50", token=t)
este = lambda: next((g for g in trabados(RIESGOS)["items"] if g["grupoId"] == G), None)

print("\n### Ver el problema")
cierto("sin atrasos, el grupo no figura", este() is None)
obligacion = c.esperar(f"SELECT o.id || ',' || o.participante_id || ',' || o.cupo_id || ',' || o.periodo_id FROM aportes.obligacion_aporte o JOIN grupos.participante p ON p.id = o.participante_id WHERE o.grupo_id='{G}' AND p.usuario_id='{MOROSO}' LIMIT 1")
ob, par, cup, per = obligacion.split(",")
c.sql(f"UPDATE aportes.obligacion_aporte SET fecha_vencimiento=current_date - 40, fecha_fin_gracia=current_date - 38, dias_mora=38, estado='EN_MORA' WHERE id='{ob}'")
declarar = lambda: c.http("POST", "/incumplimientos", token=SERVICIO, idem=True, cuerpo={
    "codigoExpediente": "E7-" + uuid.uuid4().hex[:8], "usuarioId": MOROSO, "participanteId": par, "grupoId": G, "periodoId": per, "cupoId": cup,
    "obligacionId": ob, "tipo": "APORTE_IMPAGO", "severidad": "GRAVE", "origenDeteccion": "AUTOMATICO_VENCIMIENTO", "tipoDeEvidencia": "LOG_SISTEMA",
    "descripcionDeLaEvidencia": "Vencimiento sintetico", "afectoALaEntrega": True})
# Este guion y garantia usan la misma cuenta de servicio y un codigo TOTP sirve una vez: se espera a que garantia entre.
fin = time.time() + 90
while (e := declarar()).estado == 503 and time.time() < fin:
    time.sleep(5)
ver("garantia abre el expediente por falta de pago", e, 201)
EXP = e["expedienteId"]
g = este()
cierto("ahora figura, con el plazo de descargo abierto", bool(g) and g["atrasos"][0]["expedienteId"] == EXP, str({k: v for k, v in (g or {"atrasos": [{}]})["atrasos"][0].items() if k in ("situacion", "diasDeAtraso", "frenaLaEntrega")}))
cierto("la lista no dice quien es la persona", MOROSO not in str(g))
cierto("y avisa que reemplazar y disolver estan apagados", trabados(RIESGOS)["accionesHabilitadas"] is False)
cierto("queda rastro de quien miro", c.uno(f"SELECT count(*) > 0 FROM comun.registro_acceso_datos WHERE usuario_consultor_id='{id_riesgos}' AND usuario_afectado_id='{MOROSO}'") == "t")
ver("soporte tambien la ve", trabados(SOPORTE), 200)
for quien, t in (("un participante", PARTICIPANTE), ("quien creo el grupo", CREADOR), ("tesoreria", TESORERIA)):
    ver(f"{quien} no la ve", trabados(t), 403)
ver("sin sesion", trabados(None), 401)

print("\n### Cuanto recibiria cada uno")
previa = lambda t: c.http("GET", f"/garantia/grupos/{G}/disolucion/vista-previa", token=t)
r = ver("nadie aporto todavia: vacia, no un error", previa(RIESGOS), 200)
cierto("y en cero", r["liquidaciones"] == [] and r["masaARepartir"]["monto"] == "0.00")
for quien, t, uid in c.CTX["miembros"]:
    if uid == MOROSO:
        continue
    cta, bs = c.http("GET", "/billetera/cuentas/propia?moneda=BOB", token=t)["cuentaId"], {"monto": "150.00", "moneda": "BOB"}
    k = str(uuid.uuid4())
    cot = c.http("POST", "/billetera/cotizaciones", token=t, idem=k, cuerpo={"operacion": "RECARGA", "cuentaBilleteraId": cta, "monto": bs})
    rec = c.http("POST", "/billetera/recargas", token=t, idem=k, cuerpo={"cuentaBilleteraId": cta, "monto": bs, "medio": "QR", **({"cotizacionId": cot.get("cotizacionId")} if cot.get("cotizacionId") else {})})
    c.http("POST", f"/recargas-de-prueba/{rec.get('ordenRecargaId')}/pago", token=t, idem=True)
    suya = c.uno(f"SELECT o.id FROM aportes.obligacion_aporte o JOIN grupos.participante p ON p.id=o.participante_id WHERE o.grupo_id='{G}' AND p.usuario_id='{uid}' LIMIT 1")
    ver(f"{quien} paga su cuota", c.http("POST", f"/aportes/obligaciones/{suya}/pago-con-saldo", token=t, idem=True, cuerpo={}), 201)
pagado = c.esperar(f"SELECT count(*) FROM nucleo_financiero.asiento_contable a WHERE a.glosa IN (SELECT 'Aporte cobrado, pago ' || p.id FROM aportes.pago p JOIN aportes.obligacion_aporte o ON o.id=p.obligacion_id WHERE o.grupo_id='{G}')", lambda v: v == "2", 60)
cierto("los dos aportes estan en el mayor", pagado == "2")
marca = "SELECT count(*) FROM garantia.disolucion_anticipada WHERE grupo_id='%s'" % G
v = ver("vista previa con cifras de aportes, entregas y nucleo", previa(RIESGOS), 200)
print("     ", str(c.enmascarar(v.cuerpo))[:500])
from decimal import Decimal as D  # noqa: E402
suma = lambda campo: sum(D(x[campo]["monto"]) for x in v["liquidaciones"])
cierto("cuadra: lo de cada uno suma los totales", len(v["liquidaciones"]) >= 2 and v["masaARepartir"]["monto"] == "200.00" and suma("aDevolver") == D(v["totalADevolver"]["monto"]) and suma("aCobrarle") == D(v["totalACobrar"]["monto"]))
cierto("no guarda nada", c.uno(marca) == "0")
ver("un participante no la ve", previa(PARTICIPANTE), 403)

print("\n### Lo que no se puede")
ver("quien creo el grupo no propone un reemplazo", c.http("POST", f"/incumplimientos/{EXP}/reemplazo", token=CREADOR, idem=True, cuerpo={"cupoId": cup, "deudaQueAsumeElEntrante": {"monto": "0.00", "moneda": "BOB"}, "conservaOrdenDeTurno": True}), 403)
otra = c.uno(f"SELECT id FROM grupos.participante WHERE grupo_id='{G}' AND id<>'{par}' LIMIT 1")
entra = c.uno(f"SELECT usuario_id FROM grupos.participante WHERE id='{otra}'")
otro_cupo = c.uno(f"SELECT id FROM grupos.cupo WHERE grupo_id='{G}' AND id<>'{cup}' LIMIT 1")
RE = str(uuid.uuid4())
def insertar(cupo, propone, rid):
    return c.sql(f"INSERT INTO garantia.reemplazo_participante (id, grupo_id, cupo_id, registro_id, participante_saliente_id, participante_entrante_id, titular_entrante_id, deuda_asumida_por_entrante, deuda_retenida_por_saliente, estado, fecha, propuesto_por) VALUES ('{rid}','{G}','{cupo}','{EXP}','{par}','{otra}','{entra}',0,100,'PROPUESTO',now(),'{propone}')")
def la_base_rechaza(que, regla, *a):
    try:
        insertar(*a)
        cierto(que, False)
    except Exception as x:  # noqa: BLE001
        cierto(que, regla in (str(x) + str(getattr(x, "stderr", ""))), regla)
la_base_rechaza("la base no acepta otro cupo del grupo", "R-GAR-41", otro_cupo, id_riesgos, uuid.uuid4())
la_base_rechaza("ni que lo proponga quien entra", "R-GAR-40", cup, entra, uuid.uuid4())
insertar(cup, id_riesgos, RE)
la_base_rechaza("ni dos en curso para el mismo expediente", "uq_reemplazo_en_curso_por_expediente", cup, id_riesgos, uuid.uuid4())
aprobar = lambda t: c.http("POST", f"/garantia/reemplazos/{RE}/aprobacion", token=t, idem=True)
ejecutar = lambda t: c.http("POST", f"/garantia/reemplazos/{RE}/ejecucion", token=t, idem=True)
estado = lambda: c.uno(f"SELECT estado FROM garantia.reemplazo_participante WHERE id='{RE}'")
ver("aprobar mientras la persona puede defenderse", aprobar(RIESGOS2), 422, "AP-CU66-07")
# El expediente es append-only (R-AUD-01): solo en esta base local se salta el candado para simular que paso el tiempo.
c.sql(f"SET session_replication_role=replica; UPDATE garantia.registro_incumplimiento SET detectado_en=detectado_en - interval '90 days', notificado_en=notificado_en - interval '90 days', fecha_limite_subsanacion=fecha_limite_subsanacion - interval '90 days' WHERE id='{EXP}'")
cierto("vencido el plazo, la lista lo dice", este()["atrasos"][0]["situacion"] == "FIRME", este()["atrasos"][0]["situacion"])
ver("quien creo el grupo no aprueba", aprobar(CREADOR), 403)
ver("quien lo propuso no lo aprueba", aprobar(RIESGOS), 422, "AP-CU66-08")
ver("otra persona si", aprobar(RIESGOS2), 200)
r = ejecutar(RIESGOS)
cierto(f"ejecutarlo no pasa -> {r.estado} {r.get('codigo')}", r.estado in (403, 422), "")
cierto("sigue aprobado, sin aviso de que ocurrio", estado() == "APROBADO" and c.uno(f"SELECT count(*) FROM garantia.evento_dominio WHERE agregado_id='{RE}' AND tipo='garantia.reemplazo_ejecutado'") == "0")
descartar = lambda t, motivo="La persona ya no quiere entrar": c.http("POST", f"/garantia/reemplazos/{RE}/descarte", token=t, idem=True, cuerpo={"motivo": motivo})
ver("quien creo el grupo no lo descarta", descartar(CREADOR), 403)
ver("descartarlo pide un motivo", descartar(RIESGOS, "no"), 400)
r = ver("quien opera lo descarta", descartar(RIESGOS), 200)
cierto("y termina ahi", r["descartado"] is True and estado() == "FALLIDO" and descartar(RIESGOS)["descartado"] is False)
r = c.http("POST", f"/garantia/grupos/{G}/disolucion", token=CREADOR, idem=True, cuerpo={"causal": "ACUERDO", "motivo": "Prueba sintetica"})
cierto(f"disolver no pasa -> {r.estado} {r.get('codigo') or ''}", r.estado in (400, 403, 422))
cierto("y no queda ninguna disolucion", c.uno(marca) == "0")

print(f"\n{total - len(fallas)} de {total} PASS · fallas: {fallas or 'ninguna'}")
sys.exit(1 if fallas else 0)

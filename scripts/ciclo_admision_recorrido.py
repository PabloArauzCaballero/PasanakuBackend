#!/usr/bin/env python3
"""H14.S1.M1: admision (F06, F07, F08) y el pedido retirado de administrar (F03, D25) contra la pila local real.

    ADMISION_HUMANA_OBLIGATORIA=true en grupos (el valor de produccion; el compose local lo apaga).
    CICLO_SECRETOS=... CICLO_PYLIB=... python3 scripts/ciclo_admision_recorrido.py <salida.txt>

Solo dev y datos sinteticos. Reusa los ayudantes de ciclo_central_recorrido.py. Dobles: buzon y almacen S3.
El aviso del resultado no se exige: se mide y se escribe lo que hay (linea MEDIDO).
"""
import json
import pathlib
import sys
import uuid

import ciclo_central_recorrido as m

m.B = m.Bitacora(pathlib.Path(sys.argv[1]).resolve())
mal = []


def espera(que, ok, detalle):
    m.B.linea(f"{'BIEN' if ok else 'MAL '} {que}: {detalle}")
    if not ok:
        mal.append(que)


def rechazo(r):
    return 400 <= r.estado < 500


def aspirante(nombre):
    p = m.alta(prep, nombre)
    m.subir_fotos(p)
    m.aprobar(p)
    tok, uid = m.ingresar(p["tel"], prep["clave"], prep["huella"], etiqueta=f"sesion {nombre}")
    return p["tel"], tok, uid


def invitar(tel):
    return m.http("POST", f"/grupos/{gid}/invitaciones", token=org, idem=True,
                  cuerpo={"telefonoInvitado": tel, "canal": "ENLACE"}, etiqueta="F06 invitar")


def canjear(tok, inv, token_inv=None, clave=None):
    return m.http("POST", f"/grupos/{gid}/invitaciones/{inv.get('invitacionId')}/canje", token=tok, idem=clave or str(uuid.uuid4()),
                  cuerpo={"token": token_inv or inv.get("token"), "cuposSolicitados": 1}, etiqueta="F06 canjear")


def decidir(ruta, tok, sol, decision, revision, clave=None, propuesta=None):
    cuerpo = {"decision": decision, "motivo": "ensayo sintetico", "revisionEsperada": revision}
    if propuesta:
        cuerpo["propuestaId"] = propuesta
    return m.http("POST", f"/grupos/solicitudes/{sol}/{ruta}", token=tok, idem=clave or str(uuid.uuid4()), cuerpo=cuerpo,
                  etiqueta=f"{ruta} {decision}")


def miembro(uid):
    return m.uno(f"SELECT count(*) FROM grupos.participante WHERE grupo_id = '{gid}' AND usuario_id = '{uid}'")


def avisos(uid):
    return int(m.uno(f"SELECT count(*) FROM notificaciones.notificacion WHERE usuario_id = '{uid}'"))


prep = m.preparar()
m.paso1_alta_y_kyc(prep)
m.paso2_organizador_y_grupo(prep)
gid, org = m.CTX["grupo"], m.CTX["tok_org"]
creador = m.CTX["nuevo"]["uid"]
tel_adm, sem_adm = prep["ops"]["admin"]
back, _ = m.ingresar(tel_adm, prep["clave"], prep["huella"], sem_adm, etiqueta="sesion backoffice")

m.B.linea("\n## F03 · pedir ser administrador: retirado por D25; administra quien crea el grupo")
r = m.http("POST", "/organizadores/postulaciones", token=org, idem=True, cuerpo={}, etiqueta="F03 postular (retirado)")
espera("F03 retirado: 410 AP-CU90-08", r.estado == 410 and r.get("codigo") == "AP-CU90-08", f"{r.estado} {r.get('codigo')}")
fila = m.sql(f"SELECT es_organizador FROM grupos.participante WHERE grupo_id = '{gid}' AND usuario_id = '{creador}'")
nulo = m.uno(f"SELECT organizador_id IS NULL FROM grupos.grupo WHERE id = '{gid}'")
espera("F03 reemplazo: el creador con KYC queda administrador", fila == [["t"]] and nulo == "t", f"es_organizador={fila} sin_organizador={nulo}")

m.B.linea("\n## F06 · invitacion de un solo uso")
tel_a, a, uid_a = aspirante("aspirante A")
_, ajena, _ = aspirante("persona ajena")
inv = invitar(tel_a)
espera("correcto: la invitacion trae un token", inv.estado in (200, 201) and bool(inv.get("token")), f"{inv.estado}")
r = canjear(ajena, inv)
espera("invalido: otra persona no canjea la invitacion", rechazo(r), f"{r.estado} {r.get('codigo')}")
r = canjear(a, inv, token_inv="0" * 64)
espera("invalido: token equivocado", rechazo(r), f"{r.estado} {r.get('codigo')}")
clave = str(uuid.uuid4())
c1, c2 = canjear(a, inv, clave=clave), canjear(a, inv, clave=clave)
sol = c1.get("solicitudId")
espera("correcto: queda pendiente de backoffice", c1.estado == 200 and c1.get("estado") == "PENDIENTE_BACKOFFICE", f"{c1.estado} {c1.get('estado')}")
espera("limite: repetir el canje devuelve la misma solicitud", c2.get("solicitudId") == sol, f"{c2.estado}")
r = canjear(a, inv)
n = m.uno(f"SELECT count(*) FROM grupos.solicitud_ingreso WHERE grupo_id = '{gid}' AND usuario_id = '{uid_a}'")
espera("limite: el token no sirve dos veces", rechazo(r) and n == "1", f"{r.estado} {r.get('codigo')} solicitudes={n}")

m.B.linea("\n## F07 · el administrador propone, backoffice decide")
r = decidir("propuestas", ajena, sol, "ACEPTAR", 0)
espera("invalido: quien no administra no propone", rechazo(r), f"{r.estado} {r.get('codigo')}")
r = decidir("propuestas", a, sol, "ACEPTAR", 0)
espera("invalido: nadie propone su propia admision", rechazo(r), f"{r.estado} {r.get('codigo')}")
r = m.http(
    "POST", f"/grupos/solicitudes/{sol}/decision", token=org, idem=True, cuerpo={"decision": "ACEPTAR"}, etiqueta="decision directa")
espera("invalido: la decision directa del administrador esta cerrada", r.estado == 422 and r.get("codigo") == "AP-CU68-15",
       f"{r.estado} {r.get('codigo')}")
clave = str(uuid.uuid4())
p1, p2 = decidir("propuestas", org, sol, "ACEPTAR", 0, clave), decidir("propuestas", org, sol, "ACEPTAR", 0, clave)
espera("correcto: propuesta registrada sin activar la membresia", p1.estado == 200 and p1.get("fase") == "PROPUESTA" and miembro(uid_a) == "0",
       f"{p1.estado} {p1.get('fase')} miembro={miembro(uid_a)}")
espera("limite: repetir la propuesta no crea otra", p2.get("id") == p1.get("id"), f"{p2.estado}")
r = decidir("resoluciones", org, sol, "ACEPTAR", 1, propuesta=p1.get("id"))
espera("invalido: el administrador no resuelve", rechazo(r), f"{r.estado} {r.get('codigo')}")
r = decidir("resoluciones", back, sol, "ACEPTAR", 0, propuesta=p1.get("id"))
espera("invalido: resolver con una revision vieja", rechazo(r), f"{r.estado} {r.get('codigo')}")

m.B.linea("\n## F08 · recomendacion explicada, con version, sin dato y decision humana")
evidencia = p1.get("evidenciaAlgoritmo") or ""
motivos = json.loads(evidencia or "{}")
m.B.linea(f"  evidencia: {evidencia[:900]}")
espera("explicacion: trae motivos", bool(motivos.get("motivos")), f"{motivos.get('motivos')}")
espera("version del motor", bool(p1.get("versionMotor")) and p1.get("versionMotor") != "heredada", f"{p1.get('versionMotor')}")
espera("sin historial dice SIN_DATOS y pide revision humana", "SIN_DATOS" in evidencia and p1.get("recomendacionAlgoritmo") == "REVISION_HUMANA",
       f"{p1.get('recomendacionAlgoritmo')}")
antes = avisos(uid_a)
res = decidir("resoluciones", back, sol, "ACEPTAR", 1, propuesta=p1.get("id"))
espera("decide una persona y queda anotado que se aparto", res.estado == 200 and res.get("fase") == "RESOLUCION" and res.get("apartamiento") is True,
       f"{res.estado} {res.get('fase')} apartamiento={res.get('apartamiento')}")
espera("aceptar reserva la participacion una sola vez", miembro(uid_a) == "1", f"participante={miembro(uid_a)}")
part = m.http("GET", "/grupos/participaciones", token=a, etiqueta="F06 el aspirante ve el resultado")
espera("la persona aceptada ve su participacion", part.estado == 200 and gid in json.dumps(part.cuerpo), f"{part.estado}")

m.B.linea("\n## F06 · rechazo")
tel_b, b, uid_b = aspirante("aspirante B")
inv_b = invitar(tel_b)
sol_b = canjear(b, inv_b).get("solicitudId")
pb = decidir("propuestas", org, sol_b, "RECHAZAR", 0)
antes_b = avisos(uid_b)
rb = decidir("resoluciones", back, sol_b, "RECHAZAR", 1, propuesta=pb.get("id"))
estado_b = m.uno(f"SELECT estado FROM grupos.solicitud_ingreso WHERE id = '{sol_b}'")
espera("rechazo: queda rechazada y sin participacion", rb.estado == 200 and estado_b == "RECHAZADA" and miembro(uid_b) == "0",
       f"{rb.estado} estado={estado_b} participante={miembro(uid_b)}")

m.B.linea("\n## aviso del resultado")
m.esperar("SELECT count(*) FROM grupos.evento_dominio WHERE tipo = 'grupos.admision_resuelta' AND estado = 'PUBLICADO'", lambda v: v == "2", 60, 1)
publicados = m.uno("SELECT count(*) FROM grupos.evento_dominio WHERE tipo = 'grupos.admision_resuelta' AND estado = 'PUBLICADO'")
m.esperar(f"SELECT count(*) FROM notificaciones.notificacion WHERE usuario_id = '{uid_a}'", lambda v: int(v) > antes, 30, 2)
m.B.linea(f"MEDIDO eventos admision_resuelta publicados={publicados}; avisos nuevos: aceptada={avisos(uid_a) - antes} rechazada={avisos(uid_b) - antes_b}")
m.esperar(f"SELECT count(*) FROM notificaciones.notificacion WHERE usuario_id = '{uid_b}'", lambda v: int(v) > antes_b, 30, 2)
espera("aviso: la aceptada y la rechazada reciben uno cada una", avisos(uid_a) - antes == 1 and avisos(uid_b) - antes_b == 1,
       f"aceptada={avisos(uid_a) - antes} rechazada={avisos(uid_b) - antes_b}")
for rotulo, uid in (("aceptada", uid_a), ("rechazada", uid_b)):
    m.B.linea(f"CAMPANA {rotulo}: " + str(m.uno(f"SELECT string_agg(titulo || ' | ' || resumen, ' // ') FROM notificaciones.bandeja_entrada WHERE usuario_id = '{uid}' AND (titulo LIKE '%grupo%')")))
motivos = m.uno("SELECT string_agg(DISTINCT payload->>'motivos', ' // ') FROM grupos.evento_dominio WHERE tipo = 'grupos.ingreso_solicitado'")
m.B.linea(f"MOTIVOS anotados: {motivos}")
espera("motivos: nada de zona, grupos compartidos, monto ni riesgo parecido",
       not any(x in str(motivos) for x in ("zona", "compartiste", "monto del aporte", "se parece", "mas cercano")), str(motivos)[:200])

m.B.linea(f"\nMAL: {len(mal)} {mal}")
sys.exit(1 if mal else 0)

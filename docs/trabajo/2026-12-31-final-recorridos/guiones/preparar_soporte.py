#!/usr/bin/env python3
"""Precondicion por API (datos sinteticos): una persona sembrada abre dos casos de soporte y dos reclamos.
Ademas, por SQL en la base desechable, una solicitud de ingreso ya escalada (el escalamiento real espera su plazo)."""
import uuid
from comun import c, ver, preparar, clave_para, fin

prep = preparar({})
clave_para(prep, "USR000004")
tk, _ = c.ingresar("+59171000004", prep["clave"], prep["huella"], etiqueta="persona")
for n in (1, 2):
    ver(f"caso de soporte {n}", c.http("POST", "/conversaciones/soporte/tickets", tk, {"idCliente": str(uuid.uuid4()), "categoria": "OTRO",
        "asunto": f"Consulta sintetica {n}", "descripcion": "Mensaje de ejemplo del recorrido por cargo, sin datos reales."}, idem=True), 201)
    ver(f"reclamo {n}", c.http("POST", "/reclamos/propios", tk, {"categoria": "SERVICIO", "producto": "Aplicacion",
        "descripcion": f"Reclamo sintetico {n} del recorrido por cargo, sin datos reales.", "canalIngreso": "APP"}, idem=True), 201)
c.sql("""INSERT INTO grupos.solicitud_ingreso (grupo_id, usuario_id, cupos_solicitados, mensaje, estado, fecha_solicitud, escalada_en)
SELECT g.id, u.id, 1, 'Solicitud sintetica del recorrido', 'PENDIENTE', now() - interval '3 days', now()
  FROM grupos.grupo g, identidad.usuario u WHERE g.codigo_publico='GRP-DEMO-02' AND u.codigo_publico='USR000004'""")
fin()

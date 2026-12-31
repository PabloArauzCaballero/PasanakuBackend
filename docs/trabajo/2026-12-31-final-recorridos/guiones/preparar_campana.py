#!/usr/bin/env python3
"""Precondicion por API: el operador de publicidad crea una campaña (la aprueba despues OTRA persona, desde la pantalla)."""
import datetime, json
from comun import c, ver, fin

o = json.loads((c.SECRETOS / "cargos.json").read_text())["OPERADOR_PUBLICIDAD"]
tk = c.ingresar(o["telefono"], o["clave"], "huella-recorrido-publicidad", semilla=o["semilla"], etiqueta="operador")[0]
cuenta = c.uno("""SELECT c.id FROM publicidad.cuenta_publicitaria c JOIN publicidad.anunciante a ON a.id=c.anunciante_id
 WHERE a.razon_social_facturacion LIKE 'Anunciante sintetico %' LIMIT 1""")
seg = c.uno("SELECT id FROM publicidad.segmento_audiencia LIMIT 1")
esp = c.uno("SELECT id FROM publicidad.espacio_publicitario LIMIT 1")
bs = str
ver("campaña creada", c.http("POST", "/publicidad/campanas", tk, {"cuentaPublicitariaId": cuenta, "nombre": "Campana sintetica del recorrido",
    "objetivo": "VISIBILIDAD_MARCA", "presupuestoTotal": bs("500.00"), "moneda": "BOB", "fechaInicio": datetime.datetime.now(datetime.timezone.utc).isoformat(),
    "conjuntos": [{"segmentoAudienciaId": seg, "espacioPublicitarioId": esp, "nombre": "Conjunto sintetico",
                   "presupuestoDiario": bs("50.00"), "pujaMaxima": bs("5.00"), "modeloPuja": "CPM"}]}, idem=True), 201)
fin()

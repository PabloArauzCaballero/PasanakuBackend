#!/usr/bin/env python3
"""
Modelo compartido: parsea los diagramas PlantUML de docs/entidades/ y resuelve
las claves foráneas.

Lo usan `generar_boveda.py` (notas de Obsidian) y `generar_ddl.py` (esquema SQL),
de modo que ambos vean exactamente el mismo modelo. No edite las tablas de
overrides en un solo lado: viven acá.
"""

import re
import pathlib
from collections import defaultdict

SRC = pathlib.Path("docs") / "entidades"

MODULOS = {
    "01": ("Identidad, Usuarios y Seguridad", "01_identidad_usuarios"),
    "02": ("Grupos, Cupos, Turnos y Gobernanza", "02_grupos_turnos"),
    "03": ("Aportes, Pagos QR y Conciliación", "03_aportes_pagos_qr"),
    "04": ("Entregas de Fondo", "04_entregas_fondo"),
    "05": ("Notificaciones y Comunicaciones", "05_notificaciones"),
    "06": ("Transparencia y Reputación", "06_transparencia_reputacion"),
    "07": ("Organizador y Automatización", "07_organizador_automatizacion"),
    "08": ("Garantía, Incumplimiento, Cobranza y Sanciones", "08_garantia_incumplimiento"),
    "09": ("Auditoría, Reportes y Cumplimiento", "09_auditoria_reportes"),
    "10": ("Billetera, Custodia y Dinero Electrónico", "10_billetera_custodia"),
    "11": ("Tarifas, Comisiones, Impuestos y Facturación", "11_tarifas_comisiones"),
    "12": ("Cumplimiento Regulatorio y Consumidor Financiero", "12_cumplimiento_asfi"),
    "13": ("Contabilidad Financiera y ERP", "13_contabilidad_erp"),
    "14": ("Publicidad y Campañas", "14_publicidad_campanas"),
    "15": ("Inversiones voluntarias", "15_inversiones"),
    "16": ("KYC y expediente de identidad", "16_kyc"),
    # MKT Ola 3 (ADR-070): el 16 lo reserva `kyc` (PR #596); conversaciones es el 17.
    "17": ("Conversaciones del marketplace", "17_conversaciones"),
}

FOCO = {
    "01": "Saber con certeza a quién le estás confiando plata ajena",
    "02": "Reglas del juego, orden de cobro y decisiones colectivas",
    "03": 'Que "pagué" signifique "el banco lo confirmó"',
    "04": "Que la bolsa llegue completa, a la persona correcta, una sola vez",
    "05": "WhatsApp como canal real de cobro, sin spam ni doble aviso",
    "06": 'Que nadie tenga que "creerle" al organizador',
    "07": "Administrar es un rol, no un negocio: el organizador no cobra ni custodia",
    "08": "El grupo no se detiene, pero la deuda no se perdona sola",
    "09": "Poder demostrar todo lo anterior ante un reclamo o un regulador",
    "10": "El saldo no se guarda: se deriva, y todos los días cuadra contra el banco",
    "11": "La política de cobro es dato, no código: se cambia con un seeder",
    "12": "Que una inspección se responda con consultas, no armando carpetas",
    "13": "Que cerrar un mes no dependa de un Excel armado a mano",
    "14": "Que un partner se anuncie dentro de la app sin inventar un segundo cobro",
    "15": "Que una inversion voluntaria nunca prometa rentabilidad ni duplique el saldo",
    "16": "Que el expediente de identidad lo revise una persona y que el login no dependa de el",
    "17": "Que cliente y socio conversen en tiempo real sin perder ni duplicar un mensaje",
}

# --- esquema de base por servicio (ADR-017) --------------------------------
# Un esquema y un rol por servicio. El nombre sale del modulo, sin decision
# humana: docs/entidades/01_identidad_usuarios.puml -> esquema "identidad".
ESQUEMA = {
    "01": "identidad",
    "02": "grupos",
    "03": "aportes",
    "04": "entregas",
    "05": "notificaciones",
    "06": "transparencia",
    "07": "organizador",
    "08": "garantia",
    "09": "auditoria",
    "10": "nucleo_financiero",
    "11": "tarifas",
    "12": "cumplimiento",
    "13": "erp",
    "14": "publicidad",
    "15": "inversiones",
    # H4.S3 (docs/trabajo/2026-12-02-kong-capturas-microservicios): `kyc` sale de identidad. Desde H4.S3.M3
    # tiene el expediente (documento_identidad, verificacion_kyc y borrador_onboarding; MUDANZA_H4S3M3).
    "16": "kyc",
    # MKT Ola 3 (ADR-070): chat cliente <-> socio. Servicio `conversaciones`, esquema propio.
    "17": "conversaciones",
}

# La UNICA excepcion, y esta enumerada a proposito (ADR-014, ADR-017): el libro
# contable vive con la billetera para que el debito y su asiento confirmen en la
# misma transaccion ACID. Si estas cuatro tablas quedaran en "aportes", el cuadre
# de la partida doble pasaria a depender de una saga.
LIBRO_CONTABLE = {
    "cuenta_contable", "asiento_contable", "movimiento_contable", "cierre_diario", "control_saldo_contable",
    "hecho_contable_recibido",
    "control_contable", "resultado_control_contable", "caso_contable", "paso_caso_contable",
}

# ADR-029 · catalogo: parametros que TODO servicio LEE para denegar por omision
# (limite, licencia, tarifario, umbral, calendario, impuesto) y que administra un
# proceso de gobierno, no una operacion. Sin esto, cada operacion de dinero
# necesitaria una llamada HTTP a tarifas/cumplimiento DENTRO de la transaccion
# —prohibida por ADR-022—. Todos los svc_* reciben SELECT; la escritura la tiene
# solo el servicio dueño del ciclo administrativo (CATALOGO_ESCRITOR).
#
# Las politica_* quedan FUERA a proposito: o son de alcance de grupo
# (politica_mora) o internas de un servicio (token, redondeo, retencion, interna),
# no parametros globales de operacion.
CATALOGO = {
    "tipo_cambio", "dia_no_habil",
    "umbral_reporte_uif", "umbral_operativo", "limite_operativo_billetera",
    "licencia_regulatoria", "tarifario", "impuesto",
}

# Tabla de catalogo -> esquema del servicio que la ESCRIBE en caliente (ADR-029).
# El resto de svc solo lee. Lo no listado lo escribe unicamente rol_migracion al
# sembrar (dia_no_habil se carga asi; tipo_cambio, ademas, lo escribe tarifas: D29).
CATALOGO_ESCRITOR = {
    "umbral_reporte_uif":         "cumplimiento",
    "umbral_operativo":           "cumplimiento",
    "limite_operativo_billetera": "cumplimiento",
    "licencia_regulatoria":       "cumplimiento",
    "tarifario":                  "tarifas",
    # D29 (Pablo, 2026-12-09): `tarifas` descarga cada dia la cotizacion oficial del BCB (con URL, fecha y hora).
    "tipo_cambio":                "tarifas",
    "impuesto":                   "tarifas",
}

# Esquema para lo que no pertenece a ningun servicio y todos consultan.
ESQUEMA_CATALOGO = "catalogo"

# Tablas transversales de AUDITORIA en las que TODO servicio INSERTA, y nadie
# edita. Son las bitacoras: no son datos de negocio de un servicio, son el
# rastro que deja cualquiera. Viven en un esquema propio con INSERT para todos.
#
# Es una excepcion al invariante 11 y esta enumerada a proposito. Se sostiene
# porque ambas son APPEND-ONLY: un servicio puede agregar su rastro, y NO
# puede leer ni modificar el de otro (el SELECT se otorga a rol_auditor y, por
# COMPARTIDAS_LECTURA, al unico servicio que consulta la bitacora).
# Sin esto, cada servicio escribiria en el esquema de "auditoria" —que es el
# acceso cruzado que el invariante prohibe.
#
# El outbox NO esta aca: ADR-027 lo bajo a infraestructura POR ESQUEMA para que
# el relevo (SELECT ... FOR UPDATE SKIP LOCKED + UPDATE de estado) sea posible
# con el permiso del propio svc_*. Ver INFRA_MENSAJERIA abajo.
COMPARTIDAS_ESCRITURA = {
    "bitacora_evento",         # rastro de auditoria de toda operacion
    "registro_acceso_datos",   # quien leyo que dato personal
}

# Lectura de esas bitacoras: el SELECT es de `rol_auditor` y, ademas, del UNICO servicio
# que existe para consultarlas. `auditoria` sirve GET /auditoria/bitacora (CU-130 y la
# pantalla Bitacora del backoffice) con su propio `svc_auditoria`: sin este SELECT la base
# responde 42501 y la ruta devuelve 500 en todo entorno. Es una segunda excepcion al
# invariante 11, enumerada a proposito y de UNA tabla; cualquier otro svc_* sigue sin leer
# el rastro ajeno. Pendiente de confirmacion de Seguridad (regla 90.5).
COMPARTIDAS_LECTURA = {
    "bitacora_evento": "auditoria",
}

# R-UIF-26 · Otra excepcion al invariante 11 que no es un GRANT: `cumplimiento.fn_uif_con_parte`
# (SECURITY DEFINER, docs/Restricciones.md) mira `grupos.participante` y
# `publicidad.representante_socio_comercial` y contesta solo si o no sobre un par de personas.
# Solo la ejecuta svc_cumplimiento. Deuda declarada: a futuro, replica por evento (regla 98.1.1).

# L13 (2026-12-12) · Lectura para los reportes de CU-58. `auditoria` corre las
# `consulta_base` sembradas (infra/seeders/minimos/19-reportes-y-retencion.json) con
# su propio `svc_auditoria` y la sesion del solicitante; sin estos GRANT la base
# respondia 42P01/42501 y 9 de 10 reportes no corrian. Tercera excepcion al
# invariante 11, autorizada por el dueño para L13 («permisos minimos de solo
# lectura por migracion») y acotada a proposito:
#   * SOLO SELECT, y POR COLUMNA: exactamente las columnas que leen las consultas
#     y las politicas de fila que se evaluan sobre ellas. Un reporte nuevo que
#     necesite otra columna la agrega aca, con su motivo.
#   * El RLS sigue rigiendo: svc_auditoria hereda rol_aplicacion y las politicas
#     son de rol_aplicacion. Un reporte no es una puerta trasera al RLS.
#   * Deuda declarada: lo correcto a futuro es que cada servicio dueño exponga su
#     lectura (endpoint o evento) y este mapa desaparezca (regla 98.1.1).
# Clave: "esquema.tabla" -> columnas legibles.
LECTURA_DE_REPORTES = {
    "aportes.conciliacion": ("pago_id", "estado", "diferencia_monto"),
    "aportes.obligacion_aporte": ("id", "grupo_id", "periodo_id", "participante_id", "estado", "monto_esperado",
                                  "saldo_pendiente", "moneda", "fecha_vencimiento", "dias_mora"),
    "aportes.pago": ("id", "obligacion_id", "fecha_hora_pago", "monto", "moneda", "canal", "estado",
                     "referencia_proveedor"),
    "cumplimiento.registro_operacion_relevante": ("registrada_en", "formulario", "concepto_operacion",
                                                  "monto_equivalente_usd", "usuario_id", "reporte_regulatorio_id"),
    "garantia.fondo_garantia": ("id", "grupo_id", "moneda"),
    "garantia.movimiento_fondo": ("fondo_id", "fecha", "tipo", "monto", "saldo_resultante", "descripcion"),
    "garantia.registro_incumplimiento": ("id", "grupo_id", "codigo_expediente", "tipo", "severidad", "estado",
                                         "monto_involucrado", "monto_recuperado", "detectado_en", "notificado_en",
                                         "cerrado_en"),
    # Only for the row policy of grupos.participante (pol_participante_titular_sel), which
    # PostgreSQL checks at plan time even when an earlier OR branch already allows the row.
    "grupos.alta_grupo": ("grupo_id", "creador_id"),
    "grupos.cupo": ("id", "participante_id"),
    "grupos.grupo": ("id", "organizador_id", "estado"),
    "grupos.participante": ("id", "grupo_id", "usuario_id"),
    "grupos.turno": ("cupo_id", "orden_asignado"),
    "identidad.usuario": ("id", "codigo_publico"),
    "nucleo_financiero.cuenta_billetera": ("id", "usuario_id", "moneda"),
    "nucleo_financiero.cuenta_custodia": ("id", "estado", "moneda", "saldo_segun_libro", "saldo_segun_banco",
                                          "fecha_saldo"),
    "nucleo_financiero.movimiento_billetera": ("transaccion_id", "cuenta_billetera_id", "orden", "sentido", "monto",
                                               "glosa", "saldo_disponible_posterior", "registrado_en"),
    "nucleo_financiero.transaccion_billetera": ("id", "tipo"),
    "organizador.organizador": ("id", "usuario_id", "estado"),
}

# E6 (2026-12-25) · Lo que lee el evaluador de alarmas (despliegue/alertas/reglas.yml), columna por columna y nada mas.
# Rol propio, NOLOGIN hasta que el entorno le da clave (despliegue/aplicar-esquema.sh, ALARMAS_BD_CLAVE). No es un svc_*:
# no es dueño de ningun esquema y no escribe en ningun lado. El outbox de cada servicio se agrega en generar_ddl.py.
LECTOR_DE_ALARMAS = "rol_alarmas"
LECTURA_DE_ALARMAS = {
    "aportes.obligacion_aporte": ("saldo_pendiente", "estado", "fecha_fin_gracia", "grupo_id", "moneda"),
    "nucleo_financiero.conciliacion_custodia": ("cuenta_custodia_id", "fecha", "ejecutada_en", "saldo_custodia",
                                                "saldo_dinero_electronico", "diferencia"),
    "nucleo_financiero.cuenta_custodia": ("id", "estado", "tipo", "moneda"),
}
# ALR-54 mira que un aviso no retenga a los posteriores de su caso: identificadores e intentos, nunca el contenido ni el error.
LECTURA_DEL_OUTBOX_PARA_ALARMAS = ("id", "agregado_id", "estado", "ocurrido_en", "tomado_en", "intentos", "proximo_intento_en")

LECTOR_DE_REPORTES = "auditoria"

ESQUEMA_COMUN = "comun"

# --- H4.S5.M6 · mudanza auditoria -> cumplimiento (expand -> migrate -> contract) ---
# Las tablas AML, de listas y el ROS nacieron en el modulo 09 (esquema `auditoria`), pero su unico
# dueno de negocio es cumplimiento (la FK de caso_investigacion_lft al ROS cruzaba esquemas). Desde
# H4.S5.M6 el modelo las declara en el 12 y el generador las crea en `cumplimiento`. Sobre una base
# que ya tenia las de `auditoria`, `15_infra/migracion_h4s5m6_aml_a_cumplimiento.sql` copia sus filas
# (idempotente, por `id`). El orden es el de las claves foraneas: padres antes que hijas.
# El CONTRACT (DROP de las de `auditoria`) NO lo emite el generador: se corre una vez, a mano del
# orquestador, despues del conteo en TEST. Al contraer, esta constante y la migracion se retiran.
MUDANZA_H4S5M6_ORIGEN = "auditoria"
MUDANZA_H4S5M6 = (
    "regla_cumplimiento",
    "lista_restrictiva_externa",
    "reporte_operacion_sospechosa",
    "alerta_cumplimiento",        # -> regla_cumplimiento, reporte_operacion_sospechosa
    "coincidencia_lista",         # -> lista_restrictiva_externa
)
# CONTRACT de la mudanza. Apagado a proposito: solo se enciende DESPUES del conteo en TEST
# (origen = destino y 0 faltantes en las cinco tablas; consulta en la entrega I6 de H4.S5.M6).
# Encendido, generar_ddl.py emite 15_infra/contract_h4s5m6_aml_auditoria.sql: por cada tabla,
# en orden inverso de FK, vuelve a contar faltantes y aborta aplicar.sql si hay uno; si no,
# DROP TABLE auditoria.<tabla> SIN CASCADE (si algo todavia depende de ella, falla).
CONTRAER_H4S5M6 = True

# --- H4.S3.M3 · mudanza identidad -> kyc (expand -> migrate -> contract, regla 97.3.5) ---
# El expediente sale de identidad (docs/trabajo/2026-12-02-kong-capturas-microservicios, AMB-F6: solo estas
# tres tablas). documento_identidad y verificacion_kyc se declaran en el modulo 16 (docs/entidades/16_kyc.puml);
# borrador_onboarding no es entidad del modelo y la emite generar_ddl.py (BORRADOR_ESQUEMA). Sobre una base que
# ya las tenia en `identidad`, `15_infra/migracion_h4s3m3_expediente_a_kyc.sql` copia sus filas (idempotente por
# clave primaria) y quita las dos FK que entraban desde otros esquemas (98.1.1: pasan a referencia logica).
# Orden de copia: padres antes que hijas. Cada entrada: (tabla, columnas de la clave primaria).
MUDANZA_H4S3M3_ORIGEN = "identidad"
MUDANZA_H4S3M3 = (
    ("documento_identidad", ("id",)),
    ("verificacion_kyc", ("id",)),             # -> documento_identidad
    ("borrador_onboarding", ("correo",)),
)
# FK que entraban a las tablas mudadas desde otro esquema. En una base nueva el generador ya no las emite; en una
# base existente siguen apuntando a la copia de `identidad` y rechazarian toda verificacion nueva de kyc: la
# migracion las quita por nombre. (esquema.tabla, nombre de la restriccion).
FK_CORTADAS_H4S3M3 = (
    ("organizador.solicitud_organizador", "fk_solicitud_organizador_kyc_reforzado_id"),
    ("cumplimiento.debida_diligencia", "fk_debida_diligencia_verificacion_kyc_id"),
)
# CONTRACT de la mudanza. Apagado a proposito, como CONTRAER_H4S5M6: se enciende recien con el conteo en TEST
# (origen = destino, 0 faltantes en las tres) y con el codigo de identidad ya sin lecturas de estas tablas.
CONTRAER_H4S3M3 = False

# --- tanda2-l2 H1.S1.M2 · retiro de las tablas de subastas y cesion de turno (D12, D27; expand -> contract) ---
# La subasta de cupos y el mercado de turnos se retiraron (D-L2-1): el contrato de entregas ya no tiene las
# operaciones y el codigo ya no lee ni escribe estas cuatro tablas (la ultima lectura, CesionRepositorio, salio en
# H1.S1.M3). Pablo autorizo el DROP (D27) con respaldo restaurado y conteo previo. El .puml ya no las declara, asi que
# una base nueva no las crea; sobre una base que las tiene, el CONTRACT las quita SOLO si estan vacias.
# Orden de borrado: hijas antes que padres (puja -> subasta; cesion -> oferta). Esquema: `entregas`.
RETIRO_L2S1M2_ESQUEMA = "entregas"
RETIRO_L2S1M2 = ("puja_subasta", "subasta_cupo", "cesion_derecho", "oferta_turno")
# Encendido: generar_ddl.py emite 15_infra/contract_l2s1m2_subastas.sql, que toma LOCK EXCLUSIVE, cuenta las filas de
# las cuatro, ABORTA todo aplicar.sql si hay una sola y, si no, hace DROP TABLE sin CASCADE. REVERSA: restaurar desde
# el pg_dump previo (docs/trabajo/2026-11-21-tanda2-l2/REPORTE.md, procedimiento para TEST) y apagar la bandera.
CONTRAER_L2S1M2 = True

# --- F1.L1.M16 · `webhook_pasarela` pasa a particionada (expand -> migrate -> contract, regla 97.3.5) ---
# EXPAND+MIGRATE: sql/10_tablas/03_aportes_pagos_qr/webhook_pasarela.sql renombra la tabla vieja a
# `webhook_pasarela_previa` (en la transaccion unica de aplicar.sql, con lock_timeout), crea la particionada, copia y
# verifica conteos. La vieja NO se borra: queda sellada (su trigger append-only y sus permisos viajan con ella).
# CONTRACT: el DROP de `webhook_pasarela_previa` lo enciende esta bandera, SOLO tras el conteo y un respaldo restaurado
# en TEST. REVERSA: apagar la bandera; mientras exista la previa, renombrar de vuelta (ver el REPORTE de dec11-lote7).
CONTRAER_WEBHOOK_M16 = False

# --- F2.L4.M01 · retiro de la doble aprobacion humana de retiros (ADR-055/P-09, D5; expand -> contract, regla 97.3.5) ---
# El codigo ya no lee ni escribe `orden_retiro.requiere_doble_aprobacion` y el .puml ya no la declara: una base nueva
# no la crea. Sobre una base que la tiene, el CONTRACT quita el CHECK y la columna SOLO si no queda ninguna orden
# EN_REVISION (esperaria una segunda firma que ya no existe). Tupla: (esquema, tabla, columna, restriccion).
RETIRO_F2L4M01 = ("nucleo_financiero", "orden_retiro", "requiere_doble_aprobacion", "ck_retiro_doble_aprobacion")
CONTRAER_F2L4M01 = True

# --- H5.S1.M3 · retiro de las tablas del organizador profesional (D25, ADR-072; expand -> contract, regla 97.3.5) ---
# D25 (Pablo, 2026-12-09) retiro la postulacion, la habilitacion, el contrato y la capacitacion del organizador; el
# codigo y el contrato `organizador` ya no las usan (2.0.0/2.1.0) y el .puml ya no las declara: una base nueva no las
# crea. Pablo autorizo la contraccion el 2026-12-10; el respaldo restaurado, el conteo y la aplicacion en TEST los hace
# el orquestador (regla 97.3.6), NO este cambio. Sobre una base que las tiene, el CONTRACT hace DROP TABLE sin CASCADE.
# Orden de borrado: hijas antes que padres (decision_habilitacion -> solicitud_organizador -> diligencia_reforzada_comprobada).
#
# Quedan A PROPOSITO (todavia las usa algo que Pablo no retiro): `organizador` (la referencian CU-93 sancion_organizador,
# `consultarEstadoDeOrganizador` y grupos.grupo.organizador_id), `evaluacion_desempeno` y `metrica_organizador`
# (sancion_organizador.evaluacion_id), `sancion_organizador` y `apelacion_sancion_org` (CU-93, regla 91.4.3),
# `regla_automatizacion`, `tarea_automatizada` y `ejecucion_tarea` (CU-95/96).
RETIRO_H5S1M3_ESQUEMA = "organizador"
RETIRO_H5S1M3 = (
    "decision_habilitacion",
    "solicitud_organizador",
    "diligencia_reforzada_comprobada",
    "requisito_habilitacion",
    "capacitacion_organizador",
    "contrato_organizador",
)
# R-ORG-02 vivia en un trigger de `grupos.grupo` que consultaba contrato_organizador: se quita antes que la tabla.
# (esquema, tabla, trigger, funcion calificada)
RETIRO_H5S1M3_TRIGGER = ("grupos", "grupo", "tg_grupo_contrato_organizador", "grupos.fn_org_validar_contrato_grupo()")
# Funciones sueltas (sin esquema propio) que solo servian a esas tablas: R-ORG-03 (contrato firmado inmutable).
RETIRO_H5S1M3_FUNCIONES = ("fn_org_contrato_inmutable",)
# Encendida: generar_ddl.py emite 15_infra/contract_h5s1m3_organizador_profesional.sql. REVERSA: restaurar las seis tablas
# desde el pg_dump previo (docs/trabajo/2026-12-10-dec8-decB/REPORTE.md) y apagar la bandera.
CONTRAER_H5S1M3 = True

# --- H3.S8.M3 · retiro de la exencion de comision (D21, Pablo: «sin descuentos ni exenciones»; expand -> contract, 97.3.5) ---
# La comision de Pasanaku es un porcentaje unico sobre la cuota (RN-18, D21): CU-30 y CU-31 ya rechazan descuento y
# exencion total antes de escribir, el codigo ya no lee ni escribe `tarifas.exencion_comision` y el .puml ya no la declara,
# asi que una base nueva no la crea. El estado de devengo EXONERADO sale del CHECK (CK_ESTRECHADOS, `devengo_comision`).
# Sobre una base que la tiene, el CONTRACT toma LOCK EXCLUSIVE, cuenta sus filas y ABORTA todo aplicar.sql si hay UNA
# sola; si no, DROP TABLE sin CASCADE. Con filas (una exencion que alguien cargo a mano) la decision de borrarlas es de
# Pablo, con respaldo restaurado (97.3.6): este cambio nunca las borra. REVERSA: restaurar desde el pg_dump previo y
# apagar la bandera.
RETIRO_H3S8M3_ESQUEMA = "tarifas"
RETIRO_H3S8M3 = ("exencion_comision",)
CONTRAER_H3S8M3 = True

# --- ADR-027 · infraestructura de mensajeria POR ESQUEMA -------------------
# Cuatro tablas de infraestructura que el generador inyecta en cada esquema de
# servicio (mismo mecanismo de plantilla que APPEND_ONLY): no viven en ningun
# .puml y no son entidades de dominio. El svc_* propio las lee, inserta y —solo
# en las columnas de estado de publicacion del outbox— actualiza. Ningun otro
# rol ve el outbox ajeno: la frontera de ADR-017 vale tambien para la mensajeria.
#
# `estado_saga` solo se inyecta en los esquemas que ORQUESTAN una saga
# (ADR-028, inventario del saneamiento §2). El resto recibe las otras tres.
ESQUEMAS_ORQUESTADORES = {"aportes", "entregas", "garantia", "tarifas"}

# Tablas de infraestructura -> lista de columnas de estado sobre las que el
# svc_* propio recibe UPDATE (vacia = sin UPDATE, solo SELECT/INSERT).
INFRA_MENSAJERIA = {
    # H2.S3.M1: tomado_en/tomado_por/ultimo_error/proximo_intento_en son las
    # columnas del tomar-publicar-marcar en transacciones cortas (ADR-018).
    "evento_dominio":   [
        "publicado_en", "estado", "intentos",
        "tomado_en", "tomado_por", "ultimo_error", "proximo_intento_en",
    ],
    "evento_consumido": [],
    # 166: quien aparto un aviso que no sale nunca. Lo propuesto no se reescribe: solo se confirma o se deshace.
    "evento_apartado":  ["confirmado_por", "confirmado_en", "vuelto_por", "vuelto_en", "motivo_vuelta"],
    "shedlock":         ["lock_until", "locked_at", "locked_by"],
}
INFRA_ORQUESTADOR = {
    "estado_saga":      ["paso", "estado", "datos", "actualizado_en"],
}


def esquemas_de_servicio():
    """Los 14 esquemas de servicio (sin catalogo ni comun), orden estable."""
    return sorted(set(ESQUEMA.values()))


# F1.L5.M09 · `Idempotency-Key` persistida en los servicios de apoyo. Misma tabla que `nucleo_financiero.respuesta_idempotente`
# (esa es una entidad del modelo y por eso NO se repite alli), inyectada como plantilla en cada esquema cuyo servicio
# reserva la clave, guarda la respuesta y la repite (`bo.aportaya.plataforma.web.idempotencia`). El svc_* propio la
# lee, inserta y actualiza: guardar la respuesta es un UPDATE de la fila reservada. RLS: la aplica `fn_seg_aplicar_rls`
# por tener `usuario_id` (esta en la lista de visibles por titular).
ESQUEMAS_CON_IDEMPOTENCIA = {
    "transparencia", "notificaciones", "auditoria", "cumplimiento", "tarifas", "erp", "publicidad", "garantia", "entregas",
}
INFRA_IDEMPOTENCIA = {"respuesta_idempotente": ["codigo_http", "cuerpo_respuesta", "hash_solicitud",
                                                 "registrada_en", "expira_en"]}


# Los servicios cuyos hechos asienta nucleo-financiero: pueden volver a mandarlos cuando Kafka ya no los guarda
# (`ReenvioDeAtrasados`). Quien lo hizo y por que no se reescribe: solo avanza hasta donde llego.
ESQUEMAS_CON_ATRASADOS = {"aportes", "entregas", "garantia", "tarifas"}
INFRA_ATRASADOS = {"corrida_de_atrasados": ["publicados", "ultimo_ocurrido_en", "ultimo_evento", "terminada_en"]}


def tablas_infra_de(esquema):
    """Tablas de infraestructura de mensajeria que recibe un esquema de servicio."""
    infra = dict(INFRA_MENSAJERIA)
    if esquema in ESQUEMAS_ORQUESTADORES:
        infra.update(INFRA_ORQUESTADOR)
    if esquema in ESQUEMAS_CON_IDEMPOTENCIA:
        infra.update(INFRA_IDEMPOTENCIA)
    if esquema in ESQUEMAS_CON_ATRASADOS:
        infra.update(INFRA_ATRASADOS)
    return infra


def esquema_de(tabla, modulo):
    """Esquema de una tabla. El modulo manda, salvo las excepciones de arriba."""
    if tabla in COMPARTIDAS_ESCRITURA:
        return ESQUEMA_COMUN
    if tabla in CATALOGO:
        return ESQUEMA_CATALOGO
    if tabla in LIBRO_CONTABLE:
        return ESQUEMA["10"]          # nucleo_financiero
    return ESQUEMA[modulo]


# Prefijos de ruta HTTP reservados por servicio. Se fijan una vez y no se
# negocian: una ruta fuera del prefijo de su servicio es un rechazo automatico,
# no una discusion de diseno. El barrido 13 comprueba que ninguno tenga dos duenos.
PREFIJOS = {
    # CU-191: cada servicio publica SUS envios fallidos en `/envios-fallidos/<servicio>`.
    # `/sesion` y `/sesiones` son los dos de identidad, y los dos estan en la boveda:
    # ADR-030 y el flujo de pantallas usan `/sesion/...` para MFA, dispositivos y
    # validez; CU-04 y el flujo del backoffice usan `POST /sesiones` para abrirla.
    # La reserva listaba solo el primero, y por eso el contrato de identidad no
    # pasaba su propia prueba de prefijos.
    # MKT Ola 2 (ADR-065): un prefijo propio por servicio para lo de los socios, asi el generador de OpenAPI
    # arma una interfaz aparte (UsuariosDeSocioApi, BilleterasDeSocioApi, CribadosApi, SociosApi) y los lotes de
    # la Ola 2 no comparten controladores con los de la Ola 1.
    "identidad":         ["/envios-fallidos/identidad", "/identidad", "/usuarios", "/usuarios-internos", "/sesion", "/sesiones", "/roles", "/permisos", "/cuentas-servicio", "/recuperaciones-asistidas", "/cuenta", "/usuarios-de-socio"],
    "grupos":            ["/envios-fallidos/grupos", "/grupos", "/turnos", "/acuerdos"],
    "nucleo_financiero": ["/envios-fallidos/nucleo-financiero", "/billetera", "/custodia", "/puntos-atencion", "/contabilidad", "/recargas-de-prueba", "/billeteras-de-socio", "/pagos-de-prueba", "/extractos"],
    "aportes":           ["/envios-fallidos/aportes", "/aportes", "/pagos", "/qr", "/conciliacion"],
    "entregas":          ["/envios-fallidos/entregas", "/entregas", "/desembolsos", "/cuentas-bancarias"],
    "notificaciones":    ["/envios-fallidos/notificaciones", "/notificaciones", "/campanas-push", "/bandeja"],
    "transparencia":     ["/envios-fallidos/transparencia", "/reputacion", "/publico", "/verificar"],
    "organizador":       ["/envios-fallidos/organizador", "/organizadores", "/automatizacion"],
    "garantia":          ["/envios-fallidos/garantia", "/garantia", "/incumplimientos", "/cobranza"],
    # L6 (2026-12-12): /plataforma agrupa despliegues, respaldos e incidentes en su propia interfaz generada.
    "auditoria":         ["/envios-fallidos/auditoria", "/auditoria", "/reportes", "/indicadores", "/plataforma"],
    "tarifas":           ["/envios-fallidos/tarifas", "/tarifas", "/comisiones", "/facturas"],
    "cumplimiento":      ["/envios-fallidos/cumplimiento", "/cumplimiento", "/uif", "/reclamos", "/licencia", "/cribados"],
    "erp":               ["/envios-fallidos/erp", "/erp"],
    "publicidad":        ["/envios-fallidos/publicidad", "/publicidad", "/campanas", "/anunciantes", "/socios", "/anuncios", "/enlaces", "/paginas-de-enlaces"],
    "inversiones":       ["/envios-fallidos/inversiones", "/inversiones"],
    # H4.S3.M4: el expediente y su revision del backoffice salen de identidad con las MISMAS rutas publicas
    # (98.1.3: ningun cliente cambia). Por eso kyc es dueno de sub-rutas que viven debajo de `/identidad` y de
    # `/usuarios`; los nombres de parametro son los de kyc.yaml. En Kong gana la mas especifica
    # (generar_gateway.py, PRIORIDAD_ANIDADA). `/kyc` son sus rutas internas (identidad -> kyc durante el alta).
    "kyc":               ["/envios-fallidos/kyc", "/kyc", "/identidad/verificaciones", "/usuarios/{usuarioId}/documentos",
                          "/usuarios/{usuarioId}/documento/fecha-expiracion", "/usuarios/{usuarioId}/verificacion",
                          "/usuarios/{usuarioId}/titularidad/verificacion",
                          "/usuarios/verificaciones/correo/{verificacionId}/borrador"],
    # MKT Ola 3 (ADR-070/071): REST y el WebSocket /conversaciones/tiempo-real.
    "conversaciones":    ["/envios-fallidos/conversaciones", "/conversaciones"],
}

# Las UNICAS rutas sin sesion de todo el sistema. Que tengan un solo dueno es lo
# que permite que el barrido 1 tenga exactamente una excepcion declarada en vez
# de una lista que crece sola.
#
# `/conversaciones/tiempo-real` (ADR-071 §3, R0 de #642 hallazgo 1): el handshake del WebSocket. No es un
# controlador, asi que `@Publico` no lo alcanza; se abre en la guardia central y la credencial es el boleto de un uso
# del primer marco (sin boleto valido el socket cierra 4401/4408 sin entregar nada).
RUTAS_PUBLICAS = ["/publico", "/verificar", "/conversaciones/tiempo-real"]

# H3.S1 (AMB-6): las rutas de dinero e identidad que se cortan por tasa en el
# gateway (RequestRateLimiter + Redis), ademas de lo que ya autoriza cada
# servicio. Un solo intento fallido de login no rompe nada; mil por segundo
# contra la misma cuenta si.
#
# El encargo original pide ocho: login, refresh, reset, MFA/desafios, retiro,
# transferencia, registro, OTP. Solo CUATRO existen hoy en un contrato OpenAPI
# real (verificado contra servicios/identidad/.../openapi/identidad.yaml y
# servicios/nucleo-financiero/.../openapi/nucleo-financiero.yaml el
# 2026-09-21): refresh, reset, el desafio de MFA y OTP todavia no tienen
# endpoint — los esta escribiendo el carril de identidad (PR1, Richard) esta
# misma noche. Agregar las cuatro que faltan a esta lista cuando existan es
# una linea; inventarles una ruta ahora violaria la regla 00 (anti-invencion).
RUTAS_SENSIBLES = {
    "identidad":         ["/sesiones", "/sesion", "/usuarios", "/cuenta"],  # login, MFA, refresh, registro, invitacion y recuperacion de acceso (GU-C)
    # MKT Ola 2 (CU-149): el retiro del socio corta por tasa igual que el de la persona.
    # CU-15: `/extractos` porque generar un PDF cuesta, y porque `/extractos/comprobacion` no tiene sesion: el tope frena a
    # quien quiera adivinar codigos.
    "nucleo_financiero": ["/billetera/retiros", "/billetera/transferencias", "/billeteras-de-socio", "/extractos"],
    # H4.S3.M4: las rutas de kyc que estaban bajo `/usuarios` de identidad (sensible) conservan el mismo corte
    # por tasa; las de `/identidad/verificaciones` (backoffice) y `/kyc` (internas) no lo tenian y no lo ganan.
    "kyc":               ["/usuarios/{usuarioId}/documentos", "/usuarios/{usuarioId}/documento/fecha-expiracion",
                          "/usuarios/{usuarioId}/verificacion", "/usuarios/{usuarioId}/titularidad/verificacion",
                          "/usuarios/verificaciones/correo/{verificacionId}/borrador"],
    # Condicion 146: la simulacion publica de costos no tiene sesion; la corta la tasa.
    "tarifas":           ["/comisiones/costo"],
    # L6 (2026-12-12): los dos receptores firmados de /plataforma no tienen sesion; los corta la tasa ademas de la firma.
    "auditoria":         ["/plataforma/despliegues/registros", "/plataforma/respaldos/registros",
                          "/plataforma/errores-de-cliente"],  # CU-189: recepcion publica
    # CU-185 y CU-186: sin sesion, y cada apertura se cuenta: la tasa evita que una sola IP infle las cifras.
    "publicidad":        ["/enlaces/ir", "/paginas-de-enlaces/publicas"],
}

# Tope propio por IP de una operacion publica, ademas del de RUTAS_SENSIBLES. CU-189: con 10 por segundo una sola IP
# agotaba el total de la replica (600 por minuto) y los grupos nuevos (200 por hora), y el registro quedaba ciego para
# todos. Con estos hacen falta 15 IP a la vez para lo primero y dos para lo segundo.
LIMITES_POR_IP = {
    "registrarErrorDeCliente": {"minute": 40, "hour": 120},
}

# Los avisos firmados de la pasarela: sin sesion, los autentica la firma. El tope por IP y el tamano cortan antes de que el
# servicio calcule nada. Son propios y no los de RUTAS_SENSIBLES por dos motivos: la pasarela llama siempre desde pocas IP y
# en rafaga (10 por segundo la frenaria), y el conteo es del propio Kong, no de Redis: sin Redis los pagos tienen que seguir
# entrando. Que la pasarela reintente tras un 429 NO esta confirmado: es condicion antes de contratarla; si no reintenta,
# ese aviso se pierde y el pago se ve recien al consultar al banco. Tamano: los dos contratos admiten 16384 letras, que en
# UTF-8 son 64 KB como mucho; el tope general del borde es 12 MB.
AVISOS_DE_PASARELA = {"recibirWebhookPasarela", "recibirAvisoDeRecarga"}
LIMITE_DE_AVISOS = {"second": 30, "minute": 900}
TOPE_DE_AVISO_KB = 64

# H3.S3 (ADR-060): cuantas replicas de cada servicio ve Kong como `targets` de su
# `upstream` en la maquina de desarrollo. El que no esta, tiene una. La replica 1 es el
# contenedor del servicio (`aportes:8080`); la N es `aportes-N:8080`, que declara
# despliegue/kong/replicas.yml. En el stack desplegado cada servicio tiene una sola
# replica hasta que generar_compose.py declare mas (pedido en sesiones/pedidos/B.md).
REPLICAS_GATEWAY = {
    "aportes": 2,
}


def escenarios_gherkin(texto_cu):
    """Escenarios del bloque gherkin de un caso de uso.

    UNA sola definicion, compartida por el generador de pruebas y por el
    verificador: si cada uno parseara a su manera, el gate compararia contra algo
    distinto de lo que genero, y el desacuerdo seria invisible.

    Un escenario es un grupo de lineas consecutivas Dado/Cuando/Entonces separado
    por una linea en blanco. El nombre de la prueba son esas lineas unidas por
    " · ": es deterministico, es unico y se rastrea hasta la boveda leyendolo.
    """
    import re as _re
    m = _re.search(r"```gherkin(.*?)```", texto_cu, _re.S)
    if not m:
        return []
    escenarios, actual = [], []
    for linea in m.group(1).splitlines():
        s = linea.strip()
        if not s:
            if actual:
                escenarios.append(" · ".join(actual))
                actual = []
            continue
        if _re.match(r"^(Dado|Dada|Dados|Dadas|Cuando|Entonces|Y|Pero)\b", s):
            actual.append(s)
    if actual:
        escenarios.append(" · ".join(actual))
    return escenarios


def servicio_de(esquema):
    """Nombre del servicio (kebab-case) a partir del esquema (snake_case)."""
    return esquema.replace("_", "-")


def paquete_de(servicio):
    """Paquete Java raiz. Sin guiones: Java no los admite en un identificador."""
    return "bo.aportaya." + servicio.replace("-", "")


def rol_de(esquema):
    """Rol de base que posee un esquema de servicio."""
    return f"svc_{esquema}"


# evento_dominio NO esta aca: ADR-027 le da UPDATE de columnas de estado al
# svc_* dueño para que el relevo del outbox pueda marcar publicado. El payload
# es inmutable de facto (solo se otorga UPDATE sobre publicado_en/estado/intentos).
APPEND_ONLY = {
    # E13 · la constancia de que alguien revisó los accesos: lo revisado no se reescribe.
    "revision_de_acceso",
    # ADR-086 · la politica de avisos comerciales se cambia con una fila nueva: la anterior explica los envios de su momento.
    "politica_marketing",
    # E7 · quien cargo que del expediente KYB: decide quien NO puede aprobarlo (R-PUB-30), asi que no se reescribe.
    "actuacion_expediente_kyb",
    "representante_legal_anterior",
    # Condicion 190 · quien declaro no tener relacion con un negocio: es la constancia de por que se le dejo firmar.
    "declaracion_sin_vinculo",
    # F1.L4.M20 · la evidencia de un expediente (cada foto) se agrega, nunca se reemplaza: una recaptura es una fila nueva
    # de una verificacion nueva, y la decision anterior conserva la foto sobre la que se tomo.
    "foto_expediente",
    # H3.S7.M3 · el logro «Grupo perfecto» se otorga una vez por ciclo y no se reescribe; se corrige con otro hecho.
    "logro_de_grupo",
    # CU-134 · el expediente de una medida sobre la cuenta se prueba con filas que no se tocan.
    "evidencia_medida_cuenta",
    "historial_estado_medida_cuenta",
    "hecho_del_aviso_de_medida",
    # F3.S8.M6 · el congelamiento de parámetros de un grupo no se corrige: rige el ciclo entero.
    "parametro_congelado_grupo",
    "decision_ingreso",
    "alta_grupo",
    "snapshot_sorteo",
    # ADR-059 · la calificación con la que se asignó el orden de cobro no se reescribe (R-GRP-21).
    "calificacion_turno",
    "sustitucion_administrador",
    # Un indicador corregido entra como fila nueva, con la version de definicion
    # con que se recalculo: pisarlo con UPDATE borraria la serie que CU-98 promete
    # mantener disponible.
    "indicador_kpi",
    # ADR-098 · lo publicado a las areas no cambia: la diferencia delataria la operacion.
    "indicador_publicado",
    # ADR-098 · el aviso de umbral ya enviado es un hecho: su unicidad por dia es el tope.
    "aviso_emitido",
    # L6 (2026-12-12) · un despliegue o un respaldo registrado es un hecho de plataforma: se corrige con otra fila.
    "despliegue_registrado", "respaldo_registrado",
    "evento_reputacion", "registro_sellado", "bitacora_evento",
    "registro_acceso_datos", "movimiento_fondo", "abono_recuperacion",
    # R-GAR-19 · el reverso que llego antes que su recargo es un hecho recibido: borrarlo o editarlo reabre el error.
    "reverso_sin_recargo",
    # R-GAR-21 · la constancia fija desde cuando corre el plazo de una persona: moverla se lo acorta o se lo borra.
    "constancia_aviso_expediente",
    # R-GAR-32 · quien pidio anular un expediente, por que, y quien confirmo o rechazo: es la prueba de que fueron dos.
    "propuesta_de_anulacion", "decision_de_anulacion",
    # R-GAR-22 · cuando no pudo entrar la persona: borrarlo haria correr un plazo que estuvo frenado.
    "acceso_de_persona",
    # R-GRP-26 · mientras la cuenta esta suspendida no se suma recargo: borrar el periodo lo haria aparecer.
    "acceso_para_recargo",
    # R-GAR-20 · lo que el fondo debe descontar y no pudo es un hecho: se resuelve con un movimiento, no editandolo.
    "devolucion_sin_saldo",
    # R-GAR-34 · de quien era una partida y las dos firmas para devolverla: se agrega, no se edita.
    "paso_de_partida",
    "historial_estado_incumplimiento", "registro_incumplimiento",
    "asiento_contable", "movimiento_contable",
    # R-CTB-23 · lo que el ERP aviso, como llego: su estado se deduce del libro, no se escribe.
    "hecho_contable_recibido",
    # R-CTB-22 · la constancia de cada control: retocarla esconderia una diferencia.
    "control_saldo_contable",
    # ALR-62 · la constancia de cada corrida del pago automatico: retocarla esconderia cuotas sin pedir.
    "corrida_pago_automatico",
    # R-CTB-25 y 26 · que se comparo, que dio y quien miro cada caso.
    "control_contable", "resultado_control_contable", "paso_caso_contable",
    # R-GRP-25 · quien freno una votacion y por que: retocarlo taparia al responsable.
    "freno_acuerdo",
    "transaccion_billetera", "movimiento_billetera", "movimiento_custodia",
    "saldo_diario_billetera", "devengo_comision", "discrepancia_proveedor",
    # R-CTB-21 (ADR-097) · cada extracto entregado prueba que se entrego: corregirlo es emitir otro.
    "estado_cuenta_billetera",
    # R-BIL-51 · por donde volvio cada movimiento: borrarla o editarla permite devolverlo otra vez.
    "devolucion_de_movimiento",
    # R-BIL-60 · «no se hizo y ya no se va a hacer»: borrarla o editarla dejaria entrar el pedido que se dijo que no.
    "clave_cerrada",
    # R-BIL-61 · lo mismo para el pago de una cuota.
    "clave_de_pago_cerrada",
    # H2.S2.M2 (carril PR2): el jti de la evidencia step-up se consume una sola vez
    # (INSERT ... ON CONFLICT DO NOTHING); un UPDATE la convertiria en reusable.
    "evidencia_mfa_consumida",
    # R9-04 (B-08): la foto congelada del puntaje respalda un certificado (hash_contenido). El codigo solo la
    # INSERTA (SnapshotRepositorio.tomarSnapshot); retocarla con UPDATE la volveria una foto que miente.
    "snapshot_reputacion",
    # R9-08: el desglose de cada puntaje es la unica copia de las mediciones con que se calculo (vienen del cuerpo
    # HTTP de CU-71). El codigo solo lo INSERTA (ReputacionRepositorio.guardarPuntaje); retocarlo reescribe la
    # explicacion del orden de cobro de su momento.
    "componente_score",
    # GU-11 (lote B): el jti de la evidencia step-up de los actos de gobierno de accesos, una sola vez
    # entre replicas y reinicios (decision de Pablo 2026-11-24); un UPDATE o DELETE lo volveria reusable.
    "evidencia_step_up_consumida",
    # EJEC10 (B-20): el jti de la evidencia step-up de autorizar una entrega o emitir su orden de desembolso.
    "evidencia_step_up_entrega",
    # E6 (2026-12-25): el jti de la evidencia step-up de proponer o aprobar un cambio de proveedor de mensajeria.
    "evidencia_step_up_mensajeria",
    # EJEC10 (R10-05): cada pedido de refondeo con su Idempotency-Key; un reintento no vuelve a escribir.
    "pedido_refondeo",
    # EJEC10 (P-25): la decision del operador sobre la titularidad de una cuenta destino; se corrige con otra cuenta.
    "verificacion_cuenta_destino",
    # EJEC10 (B-12, B3): cada transicion de una entrega es un hecho; se corrige con otra fila, nunca con UPDATE.
    "historial_estado_entrega",
    "registro_operacion_relevante", "evento_riesgo_operativo",
    # 2026-12-25 · R-UIF-24: que registros entraron en cada reporte; se escribe al generarlo y no cambia.
    "registro_en_reporte",
    # 2026-12-25 (R-UIF-23): la medida vieja y la nueva de una cotizacion corregida.
    "medicion_corregida_uif", "formulario_medido_de_nuevo_uif",
    "acta_comite",
    # --- M13: contabilidad financiera y ERP ---
    "factura_proveedor", "pago_a_proveedor", "cuenta_por_cobrar",
    "enlace_asiento_documento", "aprobacion_factura_proveedor", "reconfirmacion_de_autor",
    "anulacion_de_documento", "resolucion_de_anulacion", "ejecucion_presupuestaria",
    "segunda_aprobacion_factura", "tope_de_compra", "resolucion_de_tope", "archivo_de_factura", "nota_de_credito", "correccion_de_publicidad",
    "cuenta_de_proveedor", "resolucion_de_cuenta_de_proveedor",
    "extracto_de_empresa", "linea_de_extracto_de_empresa", "rendicion_de_gastos", "gasto_de_rendicion",
    "resolucion_de_rendicion", "contrato_con_proveedor",
    "cobro_cuenta_por_cobrar", "depreciacion_activo", "estado_financiero_generado",
    "cierre_periodo_contable",
    # --- M14: publicidad y campañas ---
    "impresion_anuncio", "clic_anuncio", "conversion_anuncio", "factura_publicidad",
    "linea_factura_publicidad",
    # Quien cambio que en un enlace (CU-185): se corrige con otra fila, nunca reescribiendo.
    "historial_enlace",
    # --- M17: conversaciones (ADR-071) ---
    # El feed de cambios de una conversacion es lo que se reanuda tras un corte: reescribirlo
    # haria que dos clientes reanuden historias distintas (R-CON-03).
    "evento_conversacion",
    # ADR-075: lo que se dijeron la persona y soporte, las notas internas y el historial del ticket son
    # evidencia de atencion. No se editan ni se borran: se agrega (R-TKT-01).
    "mensaje_ticket", "nota_ticket", "evento_ticket", "encuesta_ticket",
    "version_respuesta_guardada",
    # --- M15: inversiones voluntarias ---
    # Lo que la persona acepto, lo que se devengo, lo que se publico y lo que se
    # documento no se corrige: se agrega una fila nueva (contra-movimiento).
    "version_condiciones", "consentimiento_inversion", "devengo_dpf", "valor_cuota",
    "comprobante_inversion", "comision_exito", "conciliacion_interes",
    "distribucion_interes",
    # F1.L1.M08 (R-BIL-30): el pago y el reembolso son hechos de dinero; su estado
    # cambia agregando una fila a su historial, nunca con UPDATE sobre el hecho.
    "pago", "reembolso", "historial_estado_pago", "historial_estado_reembolso",
    # F1.L1.M08 (parte webhook): el aviso de la pasarela es el respaldo de una conciliacion; su resultado se agrega al
    # historial, nunca con UPDATE sobre el aviso.
    "webhook_pasarela", "historial_estado_webhook",
    # F1.L4.M24 (IDCU-DATOS-047): el codigo solo INSERTA estas tres (TextoDeVerificacion/ConsumirInvitacion,
    # AceptacionRepositorio, ReporteRegulatorioRepositorio.registrarEnvio): un intento de validacion, la aceptacion de un
    # contrato y un envio al organismo son hechos; se corrigen con otra fila. Las que cambian de estado por diseno
    # (consentimiento, reporte_regulatorio, caso_investigacion_lft) se sellan en su estado terminal: R-AUD-16.
    "intento_validacion_token", "aceptacion_contrato", "envio_regulatorio",
}

# --- tablas particionadas por rango de fecha -----------------------------
# Crecen sin techo y su retención es de años: la bitácora es el problema
# operativo dominante de un sistema financiero maduro. Particionar por mes
# permite desprender el período vencido con DETACH + DROP de la partición, que
# es la única forma de purgar una tabla append-only sin violar R-AUD-01: nunca
# se ejecuta un DELETE sobre las filas.
#
# La clave de partición tiene que formar parte de la clave primaria, así que la
# PK de estas tablas pasa a ser compuesta (id + columna de rango). Eso tiene un
# costo: una tabla particionada ya no puede ser destino de una clave foránea por
# `id` a secas. Por eso sólo se particiona lo que NADIE referencia.
#
# `notificacion` y `transaccion_billetera` quedan fuera a propósito: reciben 5 y
# 14 claves foráneas respectivamente, y perder esa integridad referencial es un
# precio mucho más alto que el tamaño de la tabla. Si algún día hace falta,
# primero se migran esas FK a la clave compuesta.
PARTICIONADAS = {
    "bitacora_evento": "fecha_hora",
    "registro_acceso_datos": "fecha_hora",
    # 2026-12-10: F1.L1.M16 (Opcion A de M08-propuesta-particion-webhook.md). Retencion de 24 meses (P-15) sin DELETE.
    # La idempotencia GLOBAL del aviso (proveedor + clave) ya no la ampara un UNIQUE de la tabla (tendria que incluir
    # recibido_en y el mismo aviso reenviado en otro mes entraria) sino `webhook_clave`, sin particionar. La unica FK
    # que apuntaba a `webhook_pasarela(id)` (historial_estado_webhook.webhook_id) pasa a referencia logica con trigger
    # (supuesto a confirmar con Pablo, D-M16).
    "webhook_pasarela": "recibido_en",
}

# CHECK de enumerado que se AMPLIO despues de que existieran bases. El CREATE TABLE
# IF NOT EXISTS saltea una tabla que ya esta, asi que su CHECK viejo quedaria vivo
# en TEST para siempre. Para estas columnas el generador emite ademas el DROP/ADD
# idempotente, igual que la evolucion del outbox (ADR-027). Solo se AMPLIA: ninguna
# fila existente queda invalida.
CK_AMPLIADOS = {
    # 2026-12-31 · R-INV-11: PEDIDA y RECHAZADA, un trabajo pedido a mano espera a una segunda persona.
    "corrida_trabajo": ["estado"],
    # 2026-12-27 · CU-241: se comparte con cualquiera de las areas por cargo; la base ya aplicada solo tenia tres.
    "area_de_tablero": ["area"],
    # 2026-12-25 · CU-25 (condicion 261): el recargo de un descargo aceptado se devuelve. Sin esta entrada la base ya aplicada lo
    # rechaza.
    "reembolso": ["monto", "motivo"],
    # 2026-12-25: ADR-095 (E13) — ASIGNAR: dar un rol de riesgo ALTO o CRITICO espera a una segunda persona.
    # 2026-12-25 · E14 (R-CTB-50): un presupuesto de antes, sin autor, tambien se reconfirma.
    # R-CTB-52: y una cuenta por cobrar.
    "reconfirmacion_de_autor": ["documento_tipo"],
    # 2026-12-25 · E14 (R-CTB-18): un cobro tambien se anula. Sin esta entrada la base ya aplicada lo rechaza.
    "anulacion_de_documento": ["documento_tipo", "caso"],
    # 2026-12-25 · R-CTB-23: los documentos del ERP que faltaban como origen de un asiento: PAGO_PROVEEDOR, CUENTA_POR_COBRAR y
    # COBRO_ERP (COBRO_CXC es de garantia, el pago de una deuda). Sin esta entrada la base ya aplicada los rechaza.
    # 2026-12-27 · R-CTB-59: y la nota de credito, con su hecho.
    "asiento_contable": ["origen_tipo"],
    "hecho_contable_recibido": ["hecho", "origen_tipo"],
    # 2026-12-25 · E14 (R-CTB-17): EN_CIERRE, el mes ya no recibe asientos mientras se leen sus totales. Sin esta
    # entrada la base ya aplicada no lo acepta.
    "periodo_contable": ["estado"],
    # 2026-12-25: condicion 185 — lo iniciado antes de apagar CU-66 y CU-67 se puede cancelar: CANCELADA y CANCELADO.
    "disolucion_anticipada": ["estado"],
    "acuerdo": ["estado"],
    # 2026-12-25 · condicion 125: tambien se criba al beneficiario final (tipo BENEFICIARIO_FINAL), y una coincidencia ya
    # descartada que no cambio queda como DESCARTE_VIGENTE.
    "cribado_contraparte": ["tipo_contraparte", "resultado"],
    # 2026-12-25: E7 — A_MEDIDA, el usuario del socio con permisos elegidos uno por uno (CU-145).
    "representante_socio_comercial": ["rol"],
    # 2026-12-25 · ADR-094: RENDIR acredita la ganancia que el aliado entrego. Sin esta entrada la base ya aplicada la rechaza.
    "instruccion_libro": ["tipo"],
    # VENCIDA: nadie la resolvio a tiempo y un pedido nuevo la reemplazo.
    "solicitud_cambio_rol": ["tipo", "estado"],
    # 2026-12-25: el usuario confirma con segundo factor cada pago por QR, transferencia y compra: propositos PAGO_QR,
    # TRANSFERENCIA y COMPRA. Los tres valores anteriores siguen valiendo. Sin estas entradas la base ya aplicada los rechaza.
    "desafio_step_up": ["proposito"],
    "evidencia_mfa_consumida": ["proposito"],
    # 2026-12-10: dec6 L4 H1.S3.M2 — la diligencia de un PEP espera su segunda revision (cuatro ojos reales,
    # R-UIF-10): estado PENDIENTE_2DA. Sin esta entrada la base ya aplicada no lo acepta.
    "debida_diligencia": ["estado"],
    # 2026-11-24: GU-14 (lote B, decision de Pablo) — BAJA_LABORAL, la baja del personal interno,
    # distinta de la baja voluntaria del participante. Sin esta entrada la base ya aplicada no la acepta.
    "usuario": ["estado"],
    # 2026-10-16: segundo factor por correo para participantes.
    "factor_mfa": ["tipo"],
    # 2026-10-16: el recargo por mora cobrado va al fondo de garantia (tableros-por-rol, H1.S2.M0d).
    # 2026-12-04: CORR-C H5 — compra a un aliado (tipo y origen del pago), su retencion y la
    # obligacion con aliados. Sin estas entradas la base ya aplicada no acepta los valores nuevos.
    "transaccion_billetera": ["tipo", "origen_tipo"],
    "retencion_saldo": ["motivo"],
    "cuenta_billetera": ["tipo"],
    "movimiento_fondo": ["tipo"],
    # 2026-11-21: F1.S1.M3 (ANF-DINERO-001). CHECK de importe no negativo agregado a
    # tablas que ya existen: sin esta entrada, CREATE TABLE IF NOT EXISTS no lo lleva a
    # una base ya aplicada (TEST) y la invariante 91.2.2 quedaria solo en las bases nuevas.
    "obligacion_aporte": ["monto_pagado", "monto_recargo", "monto_condonado",
                          "monto_cubierto_garantia"],
    "orden_cobro": ["monto_exacto"],
    "pago": ["monto_comision_proveedor", "monto_neto_acreditado"],
    "disputa_pago": ["monto_disputado"],
    # 2026-12-08: F1.S1.M6 (ANF-DINERO-001, regla 91.2.2) — CHECK de importe no negativo en los importes de grupos
    # (rehecho desde el modelo tras el PR #770 rechazado). Sin esta entrada una base ya aplicada (TEST) no los recibe.
    "traspaso_cupo": ["deuda_transferida"],
    "periodo": ["monto_objetivo"],
    "turno": ["monto_estimado_cobro"],
    "postulacion_emparejamiento": ["monto_deseado", "rango_monto_min", "rango_monto_max"],
    "propuesta_grupo": ["monto_aporte"],
    # 2026-11-24: CU-134 (D-14, D-15) — cuenta comprometida como motivo de bloqueo, y la
    # ficha del participante y el correo como datos cuya lectura deja rastro.
    "bloqueo_cuenta": ["motivo"],
    "registro_acceso_datos": ["tipo_dato"],
    # 2026-12-02: EJEC10 (R10-18) — RETENIDA, la orden en vuelo cuya cuenta destino dejo de estar apta, y la
    # incidencia que la acompana. Sin estas entradas la base ya aplicada no acepta los valores nuevos.
    "orden_desembolso": ["estado"],
    "incidencia_entrega": ["tipo"],
    # 2026-12-02: EJEC10 (R10-21) — el acto ANULAR_DESEMBOLSO tambien consume su evidencia step-up; sin esta entrada la
    # base ya aplicada rechazaba el jti con un 500.
    "evidencia_step_up_entrega": ["acto"],
    # 2026-12-02: EJEC10 (R10-27, P-25b) — EN_REVISION, la cuenta RECHAZADA cuyo titular pidio revision. Sin esta entrada
    # la base ya aplicada no acepta el estado nuevo.
    "cuenta_bancaria_beneficiario": ["estado_verificacion"],
}

# CHECK de enumerado que se ESTRECHO despues de que existieran bases: un valor sale del
# modelo por decision de negocio. Mismo DROP/ADD idempotente que CK_AMPLIADOS, con una
# diferencia que no se puede esconder: el ADD revalida las filas que ya estan, asi que
# aplicar el DDL FALLA si queda alguna con el valor retirado. Eso es lo buscado (la base no
# acepta en silencio lo que el modelo prohibe), y por eso cada entrada lleva su consulta
# previa: se corre en TEST antes de promover y tiene que dar 0.
CK_ESTRECHADOS = {
    # 2026-11-21: F1.L2.M09 — el organizador no es caja (RN-18, regla 91.5): sale
    # EFECTIVO_ORGANIZADOR. Consulta previa:
    #   SELECT count(*) FROM entregas.entrega_fondo WHERE metodo_desembolso = 'EFECTIVO_ORGANIZADOR';
    "entrega_fondo": ["metodo_desembolso"],
    # 2026-11-21: F1.L2.M02 — la cobertura no se pide a mano ni espera a un aprobador:
    # sale SOLICITADA. Consulta previa:
    #   SELECT count(*) FROM garantia.cobertura_incumplimiento WHERE estado = 'SOLICITADA';
    "cobertura_incumplimiento": ["estado"],
    # 2026-12-10: H3.S4.M5/M6 — el grupo solo vota el reemplazo por invitacion y la disolucion: salen
    # CAMBIO_FECHA_COBRO, CAMBIO_MONTO, CAMBIO_REGLAMENTO, CONDONACION_MORA y EXPULSION_PARTICIPANTE.
    # Consulta previa (en TEST antes de promover; tiene que dar 0):
    #   SELECT count(*) FROM grupos.acuerdo WHERE tipo NOT IN ('ADMISION_REEMPLAZO','DISOLUCION_ANTICIPADA');
    "acuerdo": ["tipo"],
    # 2026-12-10: F2.L4.M01 — el retiro no tiene doble aprobacion humana: sale EN_REVISION. Consulta previa:
    #   SELECT count(*) FROM nucleo_financiero.orden_retiro WHERE estado = 'EN_REVISION';
    "orden_retiro": ["estado"],
    # 2026-12-10: H3.S8.M3 (D21) — la comision no admite exenciones: sale el estado EXONERADO del devengo. Consulta previa:
    #   SELECT count(*) FROM tarifas.devengo_comision WHERE estado = 'EXONERADO';
    "devengo_comision": ["estado"],
    # 2026-12-10: D34 (arts. 409, 410, 412 y 413 del Codigo Civil) — el recargo no se capitaliza: sale DIARIO_COMPUESTO de
    # la politica de mora. Consulta previa (en TEST antes de promover; tiene que dar 0):
    #   SELECT count(*) FROM aportes.politica_mora WHERE tipo_recargo = 'DIARIO_COMPUESTO';
    "politica_mora": ["tipo_recargo"],
}

# --- FK -> tabla destino: overrides donde el nombre de columna no coincide ---
OVERRIDES = {
    "verificacion_id": "verificacion_kyc",
    "permiso_a_id": "permiso", "permiso_b_id": "permiso",
    "webhook_id": "webhook_pasarela",
    "obligacion_id": "obligacion_aporte", "obligacion_origen_id": "obligacion_aporte",
    "registro_id": "registro_incumplimiento", "registro_origen_id": "registro_incumplimiento",
    "reemplaza_a_id": "registro_incumplimiento",
    "fondo_id": "fondo_garantia", "deuda_id": "deuda_participante",
    "cobertura_id": "cobertura_incumplimiento",
    "gestion_id": "gestion_cobranza", "estrategia_id": "estrategia_cobranza",
    "matriz_id": "matriz_sancion",
    "politica_mora_id": "politica_mora", "politica_sancion_id": "politica_sancion",
    "acuerdo_grupo_id": "acuerdo", "entrega_id": "entrega_fondo",
    "entrega_afectada_id": "entrega_fondo", "asiento_id": "asiento_contable",
    "asiento_contable_id": "asiento_contable", "asiento_reversa_id": "asiento_contable",
    "cuenta_id": "cuenta_contable", "cuenta_contable_id": "cuenta_contable", "cuenta_gasto_id": "cuenta_contable",
    "cuenta_destino_id": "cuenta_bancaria_beneficiario",
    "revisa_a_id": "verificacion_cuenta_destino",
    "decision_previa_id": "cribado_contraparte",
    "registro_operacion_id": "registro_operacion_relevante",
    "extracto_id": "extracto_bancario", "documento_id": "documento_identidad",
    "kyc_reforzado_id": "verificacion_kyc", "rotado_de_id": "token_verificacion",
    "token_id": "token_verificacion", "token_firma_id": "token_verificacion",
    "token_aceptacion_id": "token_verificacion", "token_confirmacion_id": "token_verificacion",
    "politica_id": "politica_sancion", "plantilla_id": "plantilla_mensaje",
    "version_plantilla_id": "version_plantilla", "envio_id": "envio_notificacion",
    "notificacion_id": "notificacion", "notificacion_relacionada_id": "notificacion",
    "modelo_id": "modelo_scoring", "puntaje_id": "puntaje_reputacion",
    "snapshot_id": "snapshot_reputacion", "insignia_id": "insignia_logro",
    "bloque_id": "bloque_transparencia", "revertido_por_id": "evento_reputacion",
    "evaluacion_id": "evaluacion_desempeno", "tarea_id": "tarea_automatizada",
    "definicion_id": "definicion_reporte", "ejecucion_id": "ejecucion_reporte",
    "lista_id": "lista_restrictiva_externa", "solicitud_id": "solicitud_datos_personales",
    "reporte_sospechoso_id": "reporte_operacion_sospechosa",
    "sancion_organizador_id": "sancion_organizador", "sancion_id": "sancion",
    "reemplazo_id": "reemplazo_participante", "disolucion_id": "disolucion_anticipada",
    "postulacion_id": "postulacion_emparejamiento", "propuesta_id": "propuesta_grupo",
    "criterio_id": "criterio_emparejamiento", "reglamento_id": "reglamento_grupo",
    "orden_desembolso_id": "orden_desembolso", "orden_cobro_id": "orden_cobro",
    "pago_sin_aplicar_id": "pago_sin_aplicar", "recarga_sin_acreditar_id": "recarga_sin_acreditar",
    "intento_pago_id": "intento_pago", "movimiento_bancario_id": "movimiento_bancario",
    "movimiento_fondo_id": "movimiento_fondo", "conciliacion_id": "conciliacion",
    "canal_vinculado_id": "canal_vinculado", "grupo_materializado_id": "grupo",
    "permutado_con_turno_id": "turno", "turno_origen_id": "turno", "turno_destino_id": "turno",
    "invitado_por_id": "participante",
    "plan_regularizacion_id": "plan_regularizacion",
    "actor_usuario_id": "usuario", "suplantando_a_usuario_id": "usuario",
    "aprobado_por_acuerdo_id": "acuerdo",
    # --- M10: billetera y custodia ---
    "transaccion_id": "transaccion_billetera",
    "transaccion_origen_id": "transaccion_billetera",
    "transaccion_original_id": "transaccion_billetera",
    "acto_id": "acto_de_restitucion",
    "transaccion_reverso_id": "transaccion_billetera",
    "cuenta_billetera_origen_id": "cuenta_billetera",
    "cuenta_billetera_destino_id": "cuenta_billetera",
    "instrumento_destino_id": "instrumento_fondeo",
    "retencion_id": "retencion_saldo",
    "limite_id": "limite_operativo_billetera",
    # --- M11: tarifas y comisiones ---
    "hecho_generador_id": "catalogo_hecho_generador",
    "tarifario_anterior_id": "tarifario", "tarifario_nuevo_id": "tarifario", "tarifario_base_id": "tarifario",
    "segmento_id": "segmento_comercial",
    "cotizacion_id": "cotizacion_comision",
    "devengo_id": "devengo_comision",
    "campana_id": "campana_promocional",
    "cuenta_ingreso_id": "cuenta_contable",
    "factura_id": "factura_electronica",
    "evento_significativo_id": "evento_significativo_sin",
    # --- M12: cumplimiento ---
    "matriz_riesgo_id": "matriz_riesgo_lft",
    "calificacion_riesgo_id": "calificacion_riesgo_cliente",
    "regla_monitoreo_id": "regla_monitoreo_lft",
    "alerta_monitoreo_id": "alerta_monitoreo_lft",
    "caso_id": "caso_investigacion_lft",
    "catalogo_reporte_id": "catalogo_reporte_regulatorio",
    "reclamo_id": "reclamo_cliente",
    "evento_riesgo_id": "evento_riesgo_operativo",
    "hallazgo_id": "hallazgo_auditoria",
    "control_id": "control_interno",
    "umbral_reporte_id": "umbral_reporte_uif",
    "operacion_inicio_ventana_id": "registro_operacion_relevante",
    "registro_operacion_id": "registro_operacion_relevante",
    "declaracion_origen_fondos_id": "declaracion_origen_fondos",
    "propietario_id": "usuario", "custodio_id": "usuario",
    "responsable_id": "usuario", "analista_id": "usuario",
    "usuario_obligado_id": "usuario", "responsable_usuario_id": "usuario",
    # --- M13: contabilidad financiera y ERP ---
    "cuenta_padre_id": "cuenta_contable",
    "inicio_id": "corrida_pago_automatico",
    "cuenta_activo_id": "cuenta_contable",
    "cuenta_depreciacion_id": "cuenta_contable",
    "cuenta_gasto_depreciacion_id": "cuenta_contable",
    # --- M14: publicidad y campañas ---
    "impresion_id": "impresion_anuncio",
    "clic_id": "clic_anuncio",
}

# FK por modulo cuando el nombre es ambiguo
POR_MODULO = {
    ("10", "corrige_id"): "acto_de_restitucion", ("11", "corrige_id"): "cotizacion_manual",
    # MKT Ola 3 (ADR-070): el cliente y el autor de un mensaje son usuarios de identidad.
    ("17", "cliente_id"): "usuario", ("17", "autor_id"): "usuario",
    ("17", "persona_id"): "usuario", ("17", "operador_id"): "usuario", ("17", "actor_id"): "usuario",
    ("08", "actor_id"): "usuario",
    ("17", "asignado_a"): "usuario",
    ("03", "proveedor_id"): "proveedor_pago", ("04", "proveedor_id"): "proveedor_pago",
    ("05", "proveedor_id"): "proveedor_mensajeria", ("05", "cambio_id"): "cambio_proveedor",
    ("10", "proveedor_id"): "proveedor_pago", ("11", "proveedor_id"): "proveedor_pago",
    # F3.S8.M2 · el registro de parámetros financieros vive en tarifas (módulo 11).
    ("11", "parametro_id"): "parametro_financiero",
    ("04", "regla_id"): "regla_entrega", ("07", "regla_id"): "regla_automatizacion",
    # (H5.S1.M3: el override de `kyc_reforzado_id` -> diligencia_reforzada_comprobada se fue con la tabla.)
    # H4.S5.M6: alerta_cumplimiento se mudo del modulo 09 al 12 (esquema `cumplimiento`).
    ("12", "regla_id"): "regla_cumplimiento",
    ("05", "evento_id"): "evento_notificable",
    ("05", "campana_id"): "campana_push",
    ("05", "propuesta_id"): "propuesta_politica_marketing",
    ("08", "politica_id"): "politica_sancion",
    # token_verificacion.politica_id apunta a la política de tokens del propio
    # módulo 01, no a la política de sanciones del módulo 08.
    ("01", "politica_id"): "politica_token",
    # linea_plantilla_asiento.plantilla_id apunta a asiento_plantilla (M13), no
    # a plantilla_mensaje (M05): el override global de "plantilla_id" es para
    # notificaciones.
    ("13", "plantilla_id"): "asiento_plantilla",
    # MKT Ola 1 (H1.S1.M2): publicacion_comercial.categoria_id apunta al catalogo de
    # categorias de la tienda (M14), no a una categoria de activo fijo (M13).
    ("14", "categoria_id"): "categoria_comercial",
    # MKT Ola 2 (CU-143): el representante legal del socio es un usuario con KYC (M1).
    ("14", "representante_legal_id"): "usuario",
    ("14", "representante_id"): "usuario",
    ("14", "declarante_id"): "usuario",
}

ACTOR_A_USUARIO = re.compile(
    r"^(.*_por|.*_por_id|asignad[ao]_a|asignada_a|gestor_asignado_id|responsable_gestion|"
    r"analista_id|apelante_id|reclamante_id|emisor_id|usuario_consultor_id|usuario_afectado_id|"
    r"evaluado_usuario_id|avalista_usuario_id|suplantando_a_usuario_id|liberada_por|levantada_por|"
    r"revisada_por|revisado_por|segunda_revision_por|moderada_por|resuelta_por|resuelto_por)$")

PARTICIPANTE = re.compile(
    r"^(participante_origen_id|participante_destino_id|participante_avalado_id|"
    r"participante_saliente_id|participante_entrante_id|beneficiario_participante_id|"
    r"reportado_por_participante_id|autor_participante_id|solicitante_id|contraparte_id)$")


def parse_puml(path):
    """Devuelve entidades, relaciones, notas, clases y enumeraciones del módulo."""
    txt = path.read_text(encoding="utf-8")
    i = txt.index("@enduml")
    rel_block = txt[txt.index("@startuml", i):]
    cls_block = txt[:i]

    clases = {}
    for m in re.finditer(r"^\s*(?:abstract\s+)?class\s+(\w+)\s*(<<(\w+)>>)?", cls_block, re.M):
        clases[m.group(1)] = m.group(3) or ""

    # enumeraciones declaradas:  enum Nombre { VALOR ... }
    enums = {}
    for m in re.finditer(r"^\s*enum\s+(\w+)\s*\{(.*?)^\s*\}", cls_block, re.M | re.S):
        valores = [v.strip() for v in m.group(2).splitlines()
                   if v.strip() and re.fullmatch(r"[A-Z0-9_]+", v.strip())]
        if valores:
            enums[m.group(1)] = valores

    # atributos de clase:  Clase -> {atributo: (tipo, anotacion)}
    atributos = defaultdict(dict)
    for m in re.finditer(r"^\s*(?:abstract\s+)?class\s+(\w+)[^\{]*\{(.*?)^\s*\}",
                         cls_block, re.M | re.S):
        clase, cuerpo = m.group(1), m.group(2)
        for linea in cuerpo.splitlines():
            a = re.match(r"^\s*[-#+]\s*(\w+)\s*:\s*([\w<>\[\]]+)\s*(?:<<(.+?)>>)?\s*$", linea)
            if a:
                atributos[clase][a.group(1)] = (a.group(2), a.group(3) or "")

    entidades, orden = {}, []
    for m in re.finditer(r'^entity\s+"([^"]+)"\s+as\s+(\w+)\s*\{(.*?)^\}', rel_block, re.M | re.S):
        tabla, alias, body = m.group(1), m.group(2), m.group(3)
        cols = []
        for line in body.splitlines():
            line = line.strip()
            if not line or line == "--":
                continue
            pk = line.startswith("*")
            line_s = line.lstrip("* ").strip()
            fk = line_s.startswith("#")
            line_s = line_s.lstrip("# ").strip()
            if " : " not in line_s:
                continue
            nombre, resto = line_s.split(" : ", 1)
            anot = re.findall(r"<<(.*?)>>", resto)
            tipo = re.sub(r"<<.*?>>", "", resto).strip()
            flat = ", ".join(anot)
            cols.append({
                "nombre": nombre.strip(), "tipo": tipo, "pk": pk or "PK" in flat,
                "fk": fk or re.search(r"\bFK\b", flat) is not None,
                "uq": "UQ" in flat, "idx": "IDX" in flat,
                "nulo": "NULL" in flat, "ck": "CK" in flat, "anot": flat,
                "generated": "GENERATED" in flat,
            })
        entidades[alias] = {"tabla": tabla, "cols": cols}
        orden.append(alias)

    relaciones = []
    for line in rel_block.splitlines():
        m = re.match(r'^(\w+)\s+(\S*--\S*)\s+(\w+)\s*:\s*"([^"]*)"\s*$', line.strip())
        if m:
            relaciones.append({"a": m.group(1), "card": m.group(2),
                               "b": m.group(3), "label": m.group(4)})

    notas = defaultdict(list)
    for m in re.finditer(r"^note\s+(?:top|bottom|left|right)\s+of\s+(\w+)\s*\n(.*?)^end note",
                         rel_block, re.M | re.S):
        notas[m.group(1)].append(m.group(2).rstrip())

    return {"entidades": entidades, "orden": orden, "relaciones": relaciones,
            "notas": notas, "clases": clases, "enums": enums, "atributos": atributos}


def cargar():
    """Carga los 12 módulos y devuelve (mods, registro, alias_de)."""
    mods = {}
    for k, (nombre, fichero) in MODULOS.items():
        mods[k] = parse_puml(SRC / f"{fichero}.puml")
        mods[k]["nombre"], mods[k]["fichero"] = nombre, fichero

    registro, alias_de = {}, {}
    for k, d in mods.items():
        for alias, e in d["entidades"].items():
            registro[e["tabla"]] = k
            alias_de[(k, alias)] = e["tabla"]
    return mods, registro, alias_de


def resolver_fk(col, modulo, registro):
    n = col["nombre"]
    if (modulo, n) in POR_MODULO:
        return POR_MODULO[(modulo, n)]
    if n in OVERRIDES:
        return OVERRIDES[n]
    if PARTICIPANTE.match(n):
        return "participante"
    if n.endswith("_id"):
        base = n[:-3]
        if base in registro:
            return base
    if ACTOR_A_USUARIO.match(n):
        return "usuario"
    if n in registro:
        return n
    return None


def clase_de(tabla, mods, modulo=None):
    """Clase de dominio de una tabla. Prefiere el módulo propio: hay clases y
    enumeraciones homónimas entre módulos y tomar la primera es un error."""
    cand = "".join(p.capitalize() for p in tabla.split("_"))
    orden = ([modulo] if modulo else []) + [k for k in mods if k != modulo]
    for k in orden:
        for c, st in mods[k]["clases"].items():
            if c.lower() == cand.lower():
                return c, st
    return None, ""


def a_camel(snake):
    partes = snake.split("_")
    return partes[0] + "".join(p.capitalize() for p in partes[1:])

# --- F2.M3 / F2.M5 / F2.M9 · retiro del respaldo empresarial, del aval y de la politica de cobertura vieja (D5/F2, D13; Pablo, 2026-12-08) ---
# Las diez tablas y las seis columnas ya no estan en el modelo ni en el DDL base (docs/trabajo/2026-11-21-plan-correcciones,
# H2.S1.M3 y H2.S1.M5): una base nueva no las crea. Sobre una base que las TIENE (TEST/produccion) el CONTRACT hace
# DROP COLUMN y DROP TABLE sin CASCADE, hijas antes que padres, en UNA transaccion: si algo todavia depende de una tabla,
# falla y no se borra nada. DESTRUCTIVO: antes deja en el log cuantas filas tenia cada tabla (RAISE NOTICE). NO se aplica
# sin el respaldo restaurado y el conteo previo (regla 97.3.6): lo hace el orquestador, no este cambio. Los asientos
# contables que esas operaciones generaron NO se tocan (el mayor es append-only, regla 91.1.3). REVERSA: restaurar las
# tablas y columnas desde el pg_dump previo y apagar la bandera.
RETIRO_F2M3_TABLAS = (
    ("garantia", "recuperacion_respaldo"),
    ("garantia", "movimiento_reserva"),
    ("garantia", "cobertura_respaldo_linea"),
    ("garantia", "cobertura_respaldo"),
    ("garantia", "reserva_respaldo"),
    ("garantia", "capacidad_respaldo"),
    ("garantia", "plan_contingencia"),
    ("garantia", "ejecucion_aval"),
    ("garantia", "aval_participante"),
    ("garantia", "politica_cobertura"),
)
RETIRO_F2M3_COLUMNAS = (
    ("entregas", "fondeo_entrega", "monto_cubierto_empresa"),
    ("entregas", "fondeo_entrega", "cobertura_respaldo_id"),
    ("grupos", "configuracion_grupo", "requiere_avalista"),
    ("garantia", "politica_cobertura", "exige_aval_previo"),
    ("identidad", "referencia_personal", "acepta_ser_avalista"),
    ("garantia", "fondo_garantia", "politica_cobertura_id"),
)
CONTRAER_F2M3 = True

# --- tanda2-l3l5 H1.S1.M17 / cierre-tanda2 H1.S1.M4 · baja de `grupos.periodo.monto_recaudado` (F1.L3.M08; contraer, 97.3.5) ---
# Era una segunda fuente del recaudado (regla 91.1.5): nadie la lee ni la expone (el recaudado sale del mayor) y solo un
# INSERT de 0 y fixtures la escribian. El .puml ya no la declara: una base nueva no la tiene. Sobre una base que la tiene
# (TEST/produccion) el CONTRACT cuenta y deja en el log cuantas filas tenian un valor distinto de cero, y despues quita el
# CHECK y la columna (sin CASCADE). Pablo delego «lo mas recomendado» el 2026-12-10 (supuesto a confirmar con Pablo); el
# respaldo restaurado previo (97.3.6) lo hace el orquestador. REVERSA: restaurar la columna desde el pg_dump previo y apagar la bandera.
# Tupla: (esquema, tabla, columna, restriccion).
RETIRO_L3M08 = ("grupos", "periodo", "monto_recaudado", "ck_periodo_monto_recaudado")
CONTRAER_L3M08 = True

# --- F1.L5.M14 · D21: la comision es un porcentaje unico, sin descuentos (Pablo, 2026-12-10; supuesto a confirmar) ---
# EXPANDIR (hecho): `devengo_comision.monto_descuento` ya no se escribe (queda en su DEFAULT 0; el codigo de `tarifas` 5.0.0 no la
# nombra). CONTRAER (declarado, NO aplicado): `devengo_comision` es append-only, asi que la columna se quita recreando el rastro
# con respaldo (97.3.6), no con UPDATE. La bandera queda apagada: encenderla exige quitar la columna del modelo
# (docs/Modelos/Entidades/11 - Tarifas y Comisiones/devengo_comision.md) y escribir el contract en generar_ddl.py.
# TEST: psql -h <TEST> -c "SELECT count(*) FROM tarifas.devengo_comision WHERE monto_descuento <> 0"   -- debe dar 0 antes de contraer
# REVERSA: restaurar la columna desde el pg_dump previo (valor siempre 0 desde tarifas 5.0.0).
RETIRO_L5M14_COLUMNAS = (
    ("tarifas", "devengo_comision", "monto_descuento"),
)
CONTRAER_L5M14 = False

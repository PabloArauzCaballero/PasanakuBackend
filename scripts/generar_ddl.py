#!/usr/bin/env python3
"""
Genera el esquema SQL completo a partir de los diagramas PlantUML.

    python3 scripts/generar_ddl.py        (desde la raíz del repositorio)

Salida (todo generado, nada escrito a mano):

    sql/00_base/…                extensiones, roles, esquemas por servicio y permisos
    sql/10_tablas/<modulo>/<tabla>.sql    un archivo por tabla
    sql/20_claves/<modulo>.sql            claves foráneas del módulo
    sql/30_indices/<modulo>.sql           índices y únicos del módulo
    sql/aplicar.sql                       orquestador en orden

Las claves foráneas van en una pasada aparte porque el modelo tiene referencias
circulares entre módulos: primero existen todas las tablas, después las
relaciones. Ese orden es ademas el que necesita la introspeccion de jOOQ.

Los enumerados de cada columna `<<CK>>` se derivan de los diagramas de clases
(bloques `enum` y anotaciones `<<A | B | C>>`). Si alguna columna queda sin
valores, el script la reporta como PENDIENTE y termina con código 1: el objetivo
es que no queden pendientes a nivel de datos.
"""

import hashlib
import re
import pathlib
import shutil
import sys

# Estos informes se imprimen con acentos y flechas. En Windows la consola entrega
# stdout en cp1252 y el generador muere con UnicodeEncodeError despues de haber
# escrito los archivos — en tres de las cinco maquinas del parque.
if hasattr(sys.stdout, "reconfigure"):
    sys.stdout.reconfigure(encoding="utf-8")
from collections import defaultdict

sys.path.insert(0, str(pathlib.Path(__file__).parent))
from modelo import (MODULOS, FOCO, APPEND_ONLY, PARTICIONADAS, CK_AMPLIADOS, CK_ESTRECHADOS,  # noqa: E402

                    ESQUEMA, ESQUEMA_CATALOGO, CATALOGO, CATALOGO_ESCRITOR,
                    LIBRO_CONTABLE,
                    ESQUEMA_COMUN, COMPARTIDAS_ESCRITURA, COMPARTIDAS_LECTURA,
                    LECTURA_DE_REPORTES, LECTOR_DE_REPORTES,
                    LECTURA_DE_ALARMAS, LECTURA_DEL_OUTBOX_PARA_ALARMAS, LECTOR_DE_ALARMAS,
                    INFRA_MENSAJERIA, INFRA_ORQUESTADOR, ESQUEMAS_ORQUESTADORES,
                    ESQUEMAS_CON_ATRASADOS, INFRA_ATRASADOS,
                    esquemas_de_servicio, tablas_infra_de,
                    esquema_de, rol_de,
                    MUDANZA_H4S5M6, MUDANZA_H4S5M6_ORIGEN, CONTRAER_H4S5M6,
                    MUDANZA_H4S3M3, MUDANZA_H4S3M3_ORIGEN, FK_CORTADAS_H4S3M3, CONTRAER_H4S3M3,
                    RETIRO_L2S1M2, RETIRO_L2S1M2_ESQUEMA, CONTRAER_L2S1M2,
                    RETIRO_F2L4M01, CONTRAER_F2L4M01, CONTRAER_WEBHOOK_M16,
                    RETIRO_H3S8M3, RETIRO_H3S8M3_ESQUEMA, CONTRAER_H3S8M3,
                    RETIRO_H5S1M3, RETIRO_H5S1M3_ESQUEMA, RETIRO_H5S1M3_TRIGGER, RETIRO_H5S1M3_FUNCIONES, CONTRAER_H5S1M3,
                    RETIRO_F2M3_TABLAS, RETIRO_F2M3_COLUMNAS, CONTRAER_F2M3,
                    RETIRO_L3M08, CONTRAER_L3M08,
                    cargar, resolver_fk, clase_de, a_camel)
from catalogo_de_datos import CONVENCIONES, fichas  # noqa: E402

OUT = pathlib.Path("sql")
MAX_IDENT = 63

# Cuanto espera el contract de H4.S5.M6 por el LOCK de cada tabla vieja (F-2 de REV-I9) antes de
# abortar aplicar.sql sin borrar nada. Acota la espera detras de una transaccion larga.
LOCK_TIMEOUT_H4S5M6 = "20s"

# Tabla -> esquema. Se llena en generar(), antes de escribir nada, y lo usa todo
# el que emita SQL: una tabla sin esquema conocido es un error del generador, no
# algo que se resuelva con search_path.
TABLA_ESQUEMA = {}

# Tabla -> columnas opcionales. Lo llena generar() al recorrer el modelo, y lo lee
# el emisor de índices únicos: un UNIQUE que incluye una columna opcional necesita
# NULLS NOT DISTINCT o no impide el duplicado.
OPCIONALES = {}

# Columnas que se agregaron al modelo DESPUES de que existiera una base: el
# `CREATE TABLE IF NOT EXISTS` no las crea sobre una base ya hecha, asi que se
# emiten tambien como `ADD COLUMN IF NOT EXISTS` (15_infra/columnas_agregadas.sql).
# Solo columnas opcionales: agregar una columna NULL no reescribe la tabla ni puede
# fallar por datos existentes. Una columna obligatoria nueva es un trabajo aparte,
# SALVO que su DEFAULT sea una constante (COLUMNAS_AGREGADAS_CON_DEFECTO): desde
# PostgreSQL 11 eso solo toca el catalogo, no reescribe la tabla ni falla por filas viejas.
COLUMNAS_AGREGADAS_CON_DEFECTO = {
    # 2026-12-25 · ADR-098: las veces que se corrigio un indicador. 0 en las filas de antes: nunca se corrigieron.
    ("indicador_kpi", "cantidad_correcciones"),
    # 2026-12-25 · ADR-098: FALSE en las filas de antes; ninguna se publica a las areas, porque no contaban personas.
    ("indicador_kpi", "es_saldo"),
    ("indicador_kpi", "solo_libro"),
    # 2026-12-26 · R-AUD-18: que filas de la bitacora piden otro permiso. FALSE en las de antes: la lectura las reconoce aparte.
    ("bitacora_evento", "reservada"),
    # 2026-12-25 · R-GAR-21: como se entero la persona. Las constancias de antes nacieron todas de un aviso guardado.
    ("constancia_aviso_expediente", "origen"),
    # 2026-12-04 · CORR-C H5: la marca que impide que el vencimiento libere una retencion
    # cuya entrega ya se confirmo (FALSE en las de antes: ninguna tenia entrega pendiente).
    ("retencion_saldo", "ejecucion_pendiente"),
    # 2026-12-04 · CORR-C H5: lo reservado por compras (0 en las ofertas de antes: sin compras).
    ("publicacion_comercial", "stock_reservado"),
    # 2026-12-10 · H3.S8.M3 (D21): la linea de comision de Pasanaku dentro del mismo QR. 0 en las ordenes de antes: ninguna
    # llevaba comision, y su cuota al pozo es todo `monto_exacto`.
    ("orden_cobro", "monto_comision"),
    # 2026-12-25 · CU-160: la persona paso por su caso con la cuenta suspendida. FALSE en los de antes: no se podia.
    ("ticket_atencion", "cuenta_suspendida"),
    # 2026-12-27 · E13 (H1.S2.M4): si el par admite excepcion temporal. FALSE en los de antes: nunca, hasta que la semilla diga.
    ("par_incompatible", "admite_excepcion"),
    # 2026-12-25 · R-UIF-28: quien ya tenia una identidad aprobada al encender el control. FALSE en las de antes: eran altas.
    ("persona_por_cribar", "ya_operaba"),
}

COLUMNAS_AGREGADAS = {
    # 2026-12-31 · R-INV-11: con que se pidio correr un trabajo a mano, quien lo pidio y quien lo decidio. NULL en las
    # corridas del reloj y en las de antes.
    ("corrida_trabajo", "parametro"),
    ("corrida_trabajo", "pedida_por"),
    ("corrida_trabajo", "aprobada_por"),
    ("corrida_trabajo", "aprobada_en"),
    ("corrida_trabajo", "motivo"),
    ("corrida_trabajo", "rechazada_por"),
    ("corrida_trabajo", "motivo_rechazo"),
    # 2026-12-31 · R-TAR-34: quien dio de alta un proveedor de pago, quien lo activo o lo rechazo y por que. NULL en los de
    # antes: nadie lo sabe, y uno apagado de antes no se activa; se da de alta de nuevo.
    ("proveedor_pago", "creado_por"),
    ("proveedor_pago", "creado_en"),
    ("proveedor_pago", "motivo"),
    ("proveedor_pago", "activado_por"),
    ("proveedor_pago", "activado_en"),
    ("proveedor_pago", "rechazado_por"),
    ("proveedor_pago", "rechazado_en"),
    ("proveedor_pago", "motivo_rechazo"),
    # 2026-12-30 · CU-245: por que negocios se le aviso a esa persona como representante. NULL en las de antes: ninguno.
    ("aviso_de_restitucion", "socios_representados"),
    # 2026-12-30 · CU-29: la parte de la devolucion que viene de recargos sobrantes. NULL en las de antes: ninguna la tenia.
    ("devolucion_fondo", "monto_por_recargos"),
    # 2026-12-29 · condicion 155: si esa version del impuesto se calcula por su tipo_calculo. NULL en las de antes: la cuenta de siempre.
    ("impuesto", "segun_tipo_calculo"),
    # 2026-12-28 · CU-33: el IVA de la nota de credito, proporcional al de su factura. NULL en las de antes.
    ("nota_credito_debito", "monto_iva"),
    # 2026-12-27 · CU-114: erp confirmo que la nota de credito entro. NULL en las de antes: ninguna se aprobo (nace apagado).
    ("cobro_de_factura_publicidad", "acreditada_en"),
    # 2026-12-27 · R-BIL-40: el reclamo de entrega de una compra. NULL en las de antes: ninguna tenia uno.
    ("retencion_saldo", "reclamo_id"),
    ("retencion_saldo", "reclamo_resuelto_en"),
    # 2026-12-27 · CU-11/CU-149: leer la cuenta de cobro de un negocio deja rastro con el negocio como afectado.
    ("registro_acceso_datos", "socio_afectado_id"),
    # 2026-12-27 · CU-193: a quien corresponde cada linea del mayor. NULL en las de antes: el mayor no se reescribe.
    ("movimiento_contable", "auxiliar_id"),
    # 2026-12-27 · CU-162: el reclamo de entrega de una compra. NULL en las que no tienen.
    ("compra_a_aliado", "reclamo_id"),
    ("compra_a_aliado", "reclamo_motivo"),
    ("compra_a_aliado", "reclamo_abierto_por"),
    ("compra_a_aliado", "reclamo_abierto_en"),
    ("compra_a_aliado", "reclamo_responder_hasta"),
    ("compra_a_aliado", "reclamo_decision"),
    ("compra_a_aliado", "reclamo_terminado_en"),
    # 2026-12-30 · CU-162: lo que contesta quien compro, una sola vez. NULL si no contesto desde su compra.
    ("compra_a_aliado", "reclamo_respuesta"),
    ("compra_a_aliado", "reclamo_respondido_en"),
    # 2026-12-27 · CU-162: quien propone la resolucion de un reclamo de entrega no la confirma. NULL sin propuesta.
    ("reclamo_entrega", "propuesta_resolucion"),
    ("reclamo_entrega", "propuesta_motivo"),
    ("reclamo_entrega", "propuesta_por"),
    ("reclamo_entrega", "propuesta_en"),
    # 2026-12-27 · E13 (H1.S1.M3, H4.S1.M3): si el rol es raiz de la matriz o un duplicado. NULL en las especialidades,
    # en los roles creados por la empresa y en las filas de antes hasta que corre la semilla.
    ("rol", "clase_catalogo"),
    # 2026-12-27 · CU-19: el caso desde el que se pidio el reembolso (R-BIL-58). NULL en los de antes: no se sabe.
    ("reembolso", "origen_clase"),
    ("reembolso", "origen_id"),
    # 2026-12-27 · CU-145: la version de un cambio de acceso que no se pudo aplicar. NULL en las filas de antes: no hay ninguna.
    ("miembro_socio_chat", "version_sin_aplicar"),
    # 2026-12-27 · R-GRP-24: el tope del recargo que fijo el grupo, en su moneda. NULL en los de antes y en los que no lo
    # fijaron: rige el de la politica general.
    ("grupo", "tope_recargo_mora"),
    # 2026-12-26 · R-GAR-30: a que expediente anulado reemplaza, y por que se anulo. NULL en todos los de antes.
    ("registro_incumplimiento", "reemplaza_a_id"),
    # 2026-12-27 · regla 91.1.2: la moneda de lo que se debia. NULL en los de antes, que se leen en BOB como hasta ahora.
    ("registro_incumplimiento", "moneda"),
    ("historial_estado_incumplimiento", "motivo_anulacion"),
    # 2026-12-25 · E7 (CU-143): si el cribado se hizo contra listas inventadas. NULL en los de antes, que se leen como
    # simulados: hasta hoy nunca hubo una fuente real.
    ("cribado_contraparte", "listas_simuladas"),
    ("expediente_kyb_socio", "listas_simuladas"),
    ("beneficiario_final_socio", "listas_simuladas"),
    # 2026-12-27 · CU-143: la liberacion de una coincidencia confirmada. NULL en los de antes: no habia como liberar.
    ("cribado_contraparte", "liberado_por"),
    ("cribado_contraparte", "liberado_en"),
    ("cribado_contraparte", "motivo_liberacion"),
    # 2026-12-25 · condicion 84: lo ultimo que publicidad dijo de la billetera de un negocio. Version NULL = todavia no se sabe, y
    # entonces se pregunta; frenada_en NULL = puede sacar plata.
    ("cuenta_billetera", "freno_version"),
    ("cuenta_billetera", "frenada_en"),
    # 2026-12-25 · condicion 133: el retiro de un negocio pedido antes de encender el despacho sale solo con dos firmas de
    # Tesoreria. NULL = nadie lo libero.
    ("orden_retiro", "liberacion_propuesta_por"),
    ("orden_retiro", "liberacion_propuesta_en"),
    ("orden_retiro", "liberada_por"),
    ("orden_retiro", "liberada_en"),
    # 2026-12-25 · CU-11: cuando se puso en camino al banco. NULL = no se mando, o se mando antes de guardar la hora.
    ("orden_retiro", "enviada_en"),
    # 2026-12-25 · ADR-098: de quien es la cuota, para contar personas sin esperar una orden de cobro. NULL en las de antes.
    # No se llama usuario_id a proposito: ese nombre enciende la seguridad por fila de R-SEG y aportes dejaria de ver las cuotas.
    ("obligacion_aporte", "titular_usuario_id"),
    # 2026-12-25 · ADR-098: personas distintas detras de un indicador. NULL en las filas de antes: no se contaban.
    ("indicador_kpi", "personas"),
    # 2026-12-25 · ADR-098, regla del p %. NULL en las filas de antes y en lo que no es un importe: no se midio.
    ("indicador_kpi", "margen"),
    # 2026-12-25 · CU-189 (P2 de R3): las versiones que ya mandaron el error, para no marcarlo «reaparecido» de mas. NULL en
    # las filas de antes: ahi cuenta la ultima version conocida.
    ("grupo_error_cliente", "versiones_vistas"),
    # 2026-12-25 · CU-19 y CU-33 (R-BIL-56, R-TAR-25): quien rechazo una devolucion pedida y por que. NULL en las demas.
    # 2026-12-25 · R-TAR-28: cuando dejo de regir una cotizacion corregida. NULL en las vigentes y en las de antes.
    ("tipo_cambio", "reemplazado_en"),
    # 2026-12-25 · R-UIF-22: con que cotizacion se midio una operacion en bolivianos. NULL en lo medido antes.
    ("operacion_evaluada_uif", "cotizacion_id"),
    ("registro_operacion_relevante", "cotizacion_id"),
    ("operacion_evaluada_uif", "cotizacion_fecha"),
    ("operacion_evaluada_uif", "cotizacion_fuente"),
    # 2026-12-25 · CU-41: a que se destinan los fondos (art. 52, origen y destino). NULL en las declaraciones de antes, que
    # solo traian el origen.
    ("declaracion_origen_fondos", "destino"),
    # 2026-12-25 · CU-07: el pedido de la persona y las dos firmas de un borrado. NULL en las solicitudes de antes.
    ("solicitud_datos_personales", "clave_idempotencia"),
    ("solicitud_datos_personales", "ultima_actividad"),
    ("solicitud_datos_personales", "borrado_propuesto_por"),
    ("solicitud_datos_personales", "borrado_propuesto_en"),
    ("solicitud_datos_personales", "borrado_motivo"),
    ("solicitud_datos_personales", "borrado_confirmado_por"),
    ("solicitud_datos_personales", "borrado_confirmado_en"),
    ("solicitud_datos_personales", "respuesta_fija"),
    ("solicitud_datos_personales", "nota_interna"),
    # 2026-12-25 · CU-19: por que se cerro un reembolso sin devolver nada. NULL en las demas.
    ("historial_estado_reembolso", "motivo"),
    ("devolucion_comision", "rechazada_por"),
    ("devolucion_comision", "motivo_rechazo"),
    ("devolucion_comision", "rechazada_en"),
    # 2026-12-27 · CU-34 (R-TAR-08): los precios que se avisaron, para compararlos con los que entran. NULL en los avisos de antes.
    ("cambio_tarifario", "precios_avisados"),
    # 2026-12-25 · CU-14 (R-BIL-27): quien rechazo una solicitud de reverso y por que. NULL en las que no se rechazaron.
    ("solicitud_reverso", "rechazada_por"),
    ("solicitud_reverso", "motivo_rechazo"),
    # 2026-12-25 · CU-65: lo que debia al irse. NULL en los retiros de antes.
    ("solicitud_retiro", "deuda_al_irse"),
    # 2026-12-27 · CU-65: si ya habia cobrado su turno al irse. NULL en los retiros de antes hasta que un aviso de ese turno lo
    # completa, y si no se puede saber.
    ("solicitud_retiro", "ya_habia_cobrado"),
    # 2026-12-25 · CU-65: la clave con que se pidio, para devolver el mismo retiro al reintento. NULL en los de antes.
    ("solicitud_retiro", "clave_idempotencia"),
    # 2026-12-25 · CU-215: con que entrega se cobro el turno y que participante la cobro. NULL en los que no se cobraron y en los
    # cobrados antes.
    ("turno", "entrega_id"),
    ("turno", "cobrado_por"),
    # ADR-086 · el permiso de avisos comerciales es por canal; lo ya guardado no tiene canal y queda NULL.
    ("consentimiento", "canal"),
    # 2026-12-25 · E14 (condicion 104): de que mes es lo que cobra la linea. NULL en las de antes: el de su factura.
    ("linea_factura_publicidad", "periodo_consumo"),
    # R-PUB-02 · de que mes es saldo_consumido_mes: con otro mes, lo consumido es cero. NULL en las cuentas de antes.
    ("cuenta_publicitaria", "mes_consumido"),
    # R-PUB-44 · la vista que ese toque cobro. NULL en los toques sin costo y en los de antes, que podian repetirse.
    ("clic_anuncio", "vista_cobrada"),
    # 2026-12-25 · E14 (R-CTB-14): quien pide la compra, para que no sea quien la aprueba. NULL en las ordenes de antes: una
    # vieja en BORRADOR no se puede aprobar (no se sabe quien la pidio), se carga de nuevo.
    ("orden_compra", "creada_por"),
    # 2026-12-25 · E14 (R-CTB-52): quien abre una cuenta por cobrar y quien registra su cobro.
    ("cuenta_por_cobrar", "abierta_por"),
    ("factura_proveedor", "cuenta_gasto_id"),
    # 2026-12-25 · E14 (condicion 155): el IVA que dice la factura, cargado y no calculado. NULL si no se cargo.
    ("factura_proveedor", "iva_declarado"),
    # 2026-12-25 · E14 (R-CTB-55): si al aprobarla hizo falta otra firma. NULL en las de antes: no hizo falta.
    ("aprobacion_factura_proveedor", "exige_segunda"),
    ("cobro_cuenta_por_cobrar", "registrado_por"),
    # 2026-12-25 · E14 (R-CTB-54): la clave con que llego el cobro. NULL en los de antes.
    ("cobro_cuenta_por_cobrar", "clave_idempotencia"),
    ("presupuesto", "creado_por"),
    ("partida_presupuestaria", "agregada_por"),
    # 2026-12-25 · E14 (R-CTB-15 y 16): quien dio de alta al proveedor, quien cargo la factura y el comprobante del pago.
    # NULL en las filas de antes: esas facturas, si no estaban aprobadas, no se aprueban; se cargan de nuevo.
    ("tercero_comercial", "creado_por"),
    ("factura_proveedor", "registrada_por"),
    # 2026-12-25 · E14 (R-CTB-18): la factura anulada a la que esta corrige. NULL si no corrige ninguna.
    ("factura_proveedor", "correccion_de"),
    ("pago_a_proveedor", "numero_comprobante"),
    # 2026-12-25 · condicion 125: para comparar el documento sin tener el numero. NULL en los de antes: quedan sin comparar.
    ("documento_identidad", "huella_numero"),
    ("documento_identidad", "huella_completa"),
    ("documento_identidad", "huella_clave"),
    # 2026-12-25 · CU-41: a que se destinan los fondos (art. 52, origen y destino). NULL en las declaraciones de antes, que
    # solo traian el origen.
    ("declaracion_origen_fondos", "destino"),
    # 2026-12-25 · condicion 199 (CU-134): que aviso hizo correr el plazo. NULL en las medidas de antes y en las que esperan.
    ("expediente_medida_cuenta", "avisada_por"),
    # 2026-12-25 · de que hecho nacio el incidente (alarmas de E6): el mismo hecho no abre dos. NULL en los de antes y en los
    # que abre una persona.
    ("incidente_operativo", "origen_evento"),
    ("incidente_operativo", "origen_id"),
    # 2026-12-25 · condicion 173: quien vio el aviso de la campana. NULL en los de antes y en los que nadie marco.
    ("aviso_interno", "leido_por"),
    # 2026-12-25 · ADR-075 (motor de soporte): para que canal vale el boleto del WebSocket. NULL en los de antes y en
    # los del chat del marketplace, que siguen valiendo solo para el chat.
    ("boleto_tiempo_real", "ambito"),
    # 2026-12-25 · E14 (R-CTB-57): el pago cargado con un dato equivocado que este corrige, y si quien pidio corregirlo dijo que
    # no habia otra persona. NULL en lo demas y en los de antes.
    ("pago_a_proveedor", "reemplaza_a"),
    # 2026-12-27 · a que cuenta del proveedor salio cada transferencia. NULL en efectivo, cheque y en los pagos de antes: no
    # se guardaba, y no se inventa.
    ("pago_a_proveedor", "cuenta_de_proveedor_id"),
    # 2026-12-27 · cuando se cargo la factura (R-CTB-55): la pone la base. NULL en las de antes.
    ("factura_proveedor", "cargada_en"),
    # 2026-12-30 · el dia de apertura, para el libro de ventas. NULL en las de antes: no se guardaba, y no se inventa.
    ("cuenta_por_cobrar", "abierta_en"),
    # 2026-12-30 · quien emitio el comprobante rendido (R-CTB-65). NULL en los de antes.
    ("gasto_de_rendicion", "emisor"),
    ("anulacion_de_documento", "sin_otra_persona"),
    # 2026-12-25 · E14 (R-CTB-17): el intento de cierre que tiene tomado el mes. NULL salvo mientras se cierra.
    ("periodo_contable", "cierre_en_curso"),
    # ADR-087 · cuantas veces por dia ve el anuncio la misma persona. NULL en los conjuntos de antes: no tenian tope.
    ("conjunto_anuncios", "tope_por_persona_dia"),
    # R-PUB-43 y R-PUB-05 · quien creo la campana y quien subio la imagen, para que no apruebe lo suyo. NULL en las de
    # antes: no se guardaba, y no se inventa.
    ("campana_publicitaria", "creada_por"),
    # CU-183 · quien la puso en pausa: lo que pauso la plataforma no lo reanuda el anunciante. NULL si no esta en pausa.
    ("campana_publicitaria", "pausada_por"),
    ("pieza_creativa", "subida_por"),
    # 2026-12-25 · condicion 125: cuanto coincide (FUERTE o A_REVISAR). NULL en los cribados limpios y en los de antes.
    ("cribado_contraparte", "fuerza"),
    # 2026-12-25 · condicion 125: si se pudo comparar el documento de la persona. NULL en lo que no es una persona.
    ("cribado_contraparte", "documento_comparado"),
    # 2026-12-25 · R-UIF-24: que formulario cubre el reporte. NULL en los de antes: lo dice el codigo de su catalogo.
    ("reporte_regulatorio", "formulario"),
    # 2026-12-25 · R-UIF-27: con que coincidio (resumen con clave) y que decision anterior se aplico. NULL en los de antes.
    ("cribado_contraparte", "huella_coincidencias"),
    ("cribado_contraparte", "decision_previa_id"),
    ("cribado_contraparte", "fundamento"),
    # 2026-12-25 · CU-41: a que se destinan los fondos (art. 52, origen y destino). NULL en las declaraciones de antes, que
    # solo traian el origen.
    ("declaracion_origen_fondos", "destino"),
    # 2026-12-25 · E3 (CU-139, CU-167): donde se retira la compra y quien confirmo la entrega. NULL en las de antes: no habia
    # sucursales, y ninguna se confirmo con codigo.
    ("compra_a_aliado", "sucursal_socio_id"),
    ("compra_a_aliado", "entregada_en"),
    ("compra_a_aliado", "entregada_por"),
    # 2026-12-25 · E3 (CU-139): la cancelacion pedida y los reintentos de una compra a medias. NULL en las de antes: ninguna
    # tenia una cancelacion en curso ni intentos contados.
    ("compra_a_aliado", "cancelacion_pedida_en"),
    ("compra_a_aliado", "intentos_de_cierre"),
    ("compra_a_aliado", "proximo_intento_en"),
    # 2026-12-25 · ADR-097 (CU-15): quien pidio cada extracto, en que formato, la huella de su codigo de comprobacion y,
    # si lo bajo un operador, el motivo. NULL en las filas de antes (sembradas); R-CTB-21
    # los exige todos juntos.
    ("estado_cuenta_billetera", "solicitado_por"),
    ("estado_cuenta_billetera", "moneda"),
    ("estado_cuenta_billetera", "formato"),
    ("estado_cuenta_billetera", "huella_codigo"),
    ("estado_cuenta_billetera", "motivo_tercero"),
    # 2026-12-25 · E3 (CU-14, CU-139): cuando se reverso el pago. NULL en las de antes: no se registraba.
    ("compra_a_aliado", "pago_revertido_en"),
    # 2026-12-25 · E3 (CU-139): con que codigo fallo el ultimo intento de terminarla. NULL en las de antes: no se guardaba.
    ("compra_a_aliado", "ultimo_error"),
    # 2026-12-25 · R-BIL-39 (ADR-094): de que inversion es un rescate, para que salga de su propio capital. NULL en todo lo que
    # no es un rescate y en los rescates de antes.
    ("transaccion_billetera", "orden_inversion_id"),
    # 2026-12-25 · condicion 106: cuando decidio cumplimiento el nivel vigente de la billetera. Ordena dos decisiones que llegan
    # cruzadas. NULL en las de antes: siguen en el nivel con que se abrieron.
    ("cuenta_billetera", "nivel_desde"),
    # 2026-12-25 · condicion 126: el titulo y la imagen que tenia el producto al comprarlo. NULL en las compras de antes: se
    # fija con la pieza vigente cuando el socio corrige el producto (CU-147).
    ("compra_a_aliado", "pieza_creativa_id"),
    # 2026-12-25 · R-BIL-39 (ADR-094): de que inversion es un rescate, para que salga de su propio capital. NULL en todo lo que
    # no es un rescate y en los rescates de antes.
    ("transaccion_billetera", "orden_inversion_id"),
    # 2026-12-25 · R-TAR-30 y R-ORG-09 (E13): quien puso en vigencia un tarifario, y quien definio y quien encendio una
    # regla automatica. NULL en los de antes: nadie lo sabe. Una regla apagada de antes se vuelve a definir.
    ("tarifario", "puesto_vigente_por"),
    ("regla_automatizacion", "definida_por"),
    ("regla_automatizacion", "activada_por"),
    ("regla_automatizacion", "activada_en"),
    # 2026-12-25 · R-UIF-15 (E13): quien registro un oficio y quien preparo su respuesta. NULL en los de antes: nadie lo sabe.
    ("requerimiento_autoridad", "registrado_por"),
    ("requerimiento_autoridad", "preparada_por"),
    ("requerimiento_autoridad", "preparada_en"),
    # 2026-12-30 · R-UIF-15: la huella SHA-256 de la respuesta que se preparo. NULL en las preparadas de antes: se vuelven a
    # preparar antes de aprobarlas.
    ("requerimiento_autoridad", "hash_respuesta"),
    # 2026-12-25 · CU-215: con que participacion se puso ese aporte. Quien se va y vuelve al mismo grupo tiene dos. NULL en todo lo
    # que no es un aporte y en los de antes.
    ("transaccion_billetera", "participante_id"),
    # 2026-12-25 · cuando se le pregunto al banco por ultima vez por una recarga vencida. NULL: nunca.
    ("orden_recarga", "ultima_consulta_en"),
    # 2026-12-27 · quien encendio el pago automatico: si la participacion cambia de manos, a la persona nueva no se le cobra.
    # NULL en las de antes (que nunca cobraron): no se cobran hasta que alguien lo encienda de nuevo.
    ("preferencia_pago_automatico", "encendido_por"),
    # 2026-12-27 · la constancia que cierra una corrida apunta a la que la abrio. NULL en la que abre.
    ("corrida_pago_automatico", "inicio_id"),
    # 2026-12-27 · cuando devolvio el banco el ultimo pago del turno. NULL en los que nunca se devolvieron.
    ("turno", "devuelto_en"),
    # 2026-12-25 · CU-18: desde cuando la cuenta espera que alguien la verifique (registro o pedido de revision). Ordena la
    # cola del operador. NULL en las de antes: no se guardaba y no se inventa una fecha; salen primero (regla 97.4.1).
    ("cuenta_bancaria_beneficiario", "en_espera_desde"),
    # 2026-12-25 · quien pidio la cotizacion y que pidio (R-TAR-23): la misma clave solo devuelve la cotizacion a la misma
    # cuenta y por el mismo pedido. NULL en las de antes, que vencen a los 15 minutos y ya no se devuelven a nadie.
    ("cotizacion_comision", "cotizada_por"),
    ("cotizacion_comision", "huella_pedido"),
    # Si el dueno de la operacion confirmo que es de quien abrio el ticket. NULL sin operacion y en los de antes.
    ("ticket_atencion", "referencia_verificada"),
    # El vencimiento que ya se le aviso al equipo; NULL si ninguno. Los vencidos de antes se avisan una vez.
    ("ticket_atencion", "vencimiento_avisado"),
    # 2026-12-12 · L10 (cuatro ojos visibles): quien rechaza una version de parametro, cuando y por que. NULL en las
    # filas de antes: no existia flujo de rechazo, ninguna quedo RECHAZADA.
    ("version_parametro", "rechazado_por"),
    ("version_parametro", "rechazado_en"),
    ("version_parametro", "motivo_rechazo"),
    # 2026-12-12 · L11 (cuatro ojos sobre plantillas): crear o editar una plantilla deja una version PENDIENTE que OTRO
    # operador aprueba o rechaza. NULL en las versiones de antes (sembradas, que rigen como aprobadas) y en toda fila
    # sembrada. `clave_idempotencia` es la de la peticion que la propuso: un reintento no crea otra version.
    ("version_plantilla", "estado_revision"),
    ("version_plantilla", "propuesta_por"),
    ("version_plantilla", "revisada_por"),
    ("version_plantilla", "revisada_en"),
    ("version_plantilla", "motivo_rechazo"),
    ("version_plantilla", "clave_idempotencia"),
    # 2026-12-10 · dec8 decB H1.S2.M12 (D8-B, Pablo): el usuario con rol ANUNCIANTE duenio del anunciante; opera SOLO sus
    # campanas y piezas. NULL en los anunciantes de antes (sin duenio: solo backoffice, falla cerrado). No se llama
    # `usuario_id` a proposito: fn_seg_aplicar_rls() le pondria «denegar por omision» a toda tabla con esa columna.
    ("anunciante", "usuario_dueno_id"),
    # 2026-12-10 · dec7 H1.S1.M3 (cuatro ojos, P-13): quien SOLICITA la devolucion de una comision. La autoriza OTRA
    # persona en otra peticion (`autorizada_por`, que pasa a NULL mientras la devolucion esta SOLICITADA). NULL en las
    # filas de antes, que se pedian y autorizaban en un solo acto.
    ("devolucion_comision", "solicitada_por"),
    # 2026-12-10 · dec7 H1.S1.M4 (regla 91.1.4, supuesto a confirmar con Pablo): la clave de la peticion que emite un
    # aviso interno y la que publica una version de tarifario. Un reintento con la misma clave devuelve la fila
    # original y no crea otra. NULL en las filas de antes y en quien no manda la cabecera (contrato 1.1.0, aditivo).
    ("aviso_interno", "clave_idempotencia"),
    ("tarifario", "clave_idempotencia"),
    # 2026-12-10 · tanda2-l3l5 H1.S1.M8 (regla 91.1.2): la moneda al lado de cada importe de `grupos`. NULL solo en
    # las filas de antes; un disparador la completa desde `grupo.moneda` en toda fila nueva (docs/Restricciones.md).
    ("periodo", "moneda"),
    ("turno", "moneda"),
    ("solicitud_retiro", "moneda"),
    ("traspaso_cupo", "moneda"),
    # 2026-12-09 · F1.L5.M29 (regla 91.1.4): la clave que hace unica cada impresion y cada clic cobrados. Un reintento
    # con la misma clave no cobra dos veces (R-PUB-15, R-PUB-16). NULL en las filas de antes.
    ("impresion_anuncio", "clave_idempotencia"),
    ("clic_anuncio", "clave_idempotencia"),
    # 2026-12-09 · H3.S1.M3: a nombre de quien se acredita lo que cobra el webhook (la orden no lo cambia despues).
    # NULL en las de antes: ninguna orden se emitia todavia.
    ("orden_cobro", "usuario_pagador_id"),
    # 2026-12-10 · H3.S8.M3 (D21): la cotizacion de `tarifas` que fijo la comision de la orden (referencia logica, sin FK:
    # es de otro servicio, regla 98.1.1). NULL en las de antes y en toda orden sin comision.
    ("orden_cobro", "cotizacion_comision_id"),
    # 2026-12-09 · D29 (Pablo): la URL de la que se descargo la cotizacion oficial del BCB (con `fecha` y
    # `cargado_en` forman su procedencia, regla 97.4.2). NULL en las cargadas a mano y en las de antes.
    ("tipo_cambio", "fuente_url"),
    # 2026-12-08 · D7 (decisiones de Pablo): cuando la solicitud de ingreso sin respuesta del organizador
    # escaló al backoffice (48 h). NULL en las de antes y mientras no escale (expandir, regla 97.3.5).
    ("solicitud_ingreso", "escalada_en"),
    # 2026-12-08 · D3 (Pablo): la vigencia del permiso de un rol. NULL = vigente (todas las filas de antes);
    # quitar un permiso la cierra, nunca borra la fila (expandir, regla 97.3.5).
    ("rol_permiso", "vigente_hasta"),
    # 2026-10-30 · CU-64: la votacion del traspaso dice a quien entra.
    ("acuerdo", "entrante_participante_id"),
    # 2026-11-21 · F1.L1.M09: la clave del reembolso. NULL solo en las filas de antes;
    # toda solicitud nueva la escribe (CU-19) y R-BIL-28 la hace unica por pago.
    ("reembolso", "clave_idempotencia"),
    # 2026-11-21 · F1.L1.M12: la moneda al lado del importe (regla 91.1.2). NULL solo en
    # las filas de antes; CU-19 la copia del pago en toda fila nueva.
    ("reembolso", "moneda"),
    ("disputa_pago", "moneda"),
    ("conciliacion", "moneda"),
    ("excepcion_conciliacion", "moneda"),
    ("extracto_bancario", "moneda"),
    # 2026-12-01 · EJEC-7 (UX-P-02, cierra A-7 para cierres): la moneda del recaudo del dia
    # (regla 91.1.2). NULL en los cierres de antes y en un dia sin recaudo; CU-51 la copia
    # del recaudo que informa aportes en todo cierre nuevo. No se supone BOB.
    ("cierre_diario", "moneda"),
    # 2026-12-02 · EJEC-7b (B-10): la moneda del mes liquidado (regla 91.1.2). NULL en las
    # liquidaciones de antes y en un mes sin movimientos; CU-35 guarda la UNICA moneda del
    # consolidado y rechaza el mes que trae mas de una (AP-CU35-06). No se supone BOB.
    ("liquidacion_ingresos", "moneda"),
    # 2026-12-02 · EJEC-7b (B-10, cumplimiento): el limite de monto del sandbox regulado
    # (regla 91.1.2). NULL hasta que cumplimiento la cargue con procedencia: es dato del
    # catalogo regulatorio (regla 97.5.4, DECISION_REQUIRED); no se siembra ni se supone BOB.
    ("entorno_prueba_regulado", "moneda"),
    # 2026-12-02 · EJEC-7b (B-10, A-7): la moneda del monto reclamado. CU-52 la guarda si llega
    # con el monto; NULL en los reclamos de antes y en un monto declarado sin moneda.
    ("reclamo_cliente", "moneda"),
    # 2026-12-02 · EJEC-7b (B-10): la moneda de monto_total. CU-43 la escribe con la de lo que
    # suma (registro_operacion_relevante.monto_equivalente_usd: USD); NULL en los de antes.
    ("reporte_regulatorio", "moneda"),
    # 2026-12-02 · EJEC-7b (B-10, organizador): la moneda de limite_monto_administrado.
    # NULL hasta que una evaluacion (CU-92) la declare junto al limite del
    # nivel: el limite inicial de CU-90 es un parametro sin moneda con procedencia (regla 97.5.4,
    # DECISION_REQUIRED); no se siembra ni se supone BOB.
    ("organizador", "moneda"),
    # 2026-12-04 · CORR-C H5: el stock de la oferta (NULL = sin tope) y la compra.
    ("publicacion_comercial", "stock_total"),
    # 2026-12-05 · MKT Ola 1 (H1.S1.M2): la categoria de la tienda. NULL en las ofertas de
    # antes (expandir, regla 97.3.5); obligatoria recien cuando todas tengan una (contraer).
    ("publicacion_comercial", "categoria_id"),
    # 2026-12-05 · MKT Ola 1 (H1.S3.M1): el perfil publico del socio. NULL hasta que el
    # socio o un operador los cargue: la pagina del socio orienta sin logo ni descripcion.
    ("socio_comercial", "logo_url"),
    ("socio_comercial", "descripcion"),
    # 2026-12-05 · MKT Ola 2 (CU-143/145/148/149): expediente KYB del socio, rol del usuario del
    # socio en el portal, y el socio en la billetera (cuenta, retencion de la compra y cuenta del
    # negocio). Todas NULL: las filas de antes no las tienen (expandir, regla 97.3.5).
    ("socio_comercial", "matricula_seprec"),
    ("socio_comercial", "domicilio_legal"),
    ("socio_comercial", "representante_legal_id"),
    ("representante_socio_comercial", "rol"),
    # 2026-12-25 · E7 (CU-143/145): version de la fila (NULL = 0) contra la edicion simultanea, y el alcance por
    # sucursal del usuario (NULL = TODAS, lo que tenian los de antes).
    ("representante_socio_comercial", "alcance_sucursales"),
    ("representante_socio_comercial", "version"),
    # 2026-12-25 · E3 (condicion 188): cuando se le quito el acceso. NULL en las bajas de antes: no se guardaba.
    ("representante_socio_comercial", "revocado_en"),
    # 2026-12-26 · CU-145 (R-PUB-22): hasta que version se aviso. NULL en las de antes: el primer barrido las avisa a todas.
    ("representante_socio_comercial", "version_difundida"),
    ("expediente_kyb_socio", "version"),
    ("cuenta_billetera", "socio_comercial_id"),
    ("retencion_saldo", "socio_comercial_id"),
    ("instrumento_fondeo", "socio_comercial_id"),
    # 2026-11-21 · F1.L1.M09: la clave del alta de proveedor (CU-99). NULL solo en las
    # filas de antes; R-BIL-31 la hace unica.
    ("proveedor_pago", "clave_idempotencia"),
    # 2026-11-21 · F1.L1.M10: quien registro el bloqueo por autoridad. NULL solo en las
    # filas de antes; R-BIL-32 impide que levante el bloqueo la misma persona.
    ("bloqueo_saldo", "registrado_por"),
    # 2026-11-21 · F3.L2.M01: quien abrio la incidencia, PERSONA o SISTEMA. NULL solo en las
    # filas de antes (todas de persona); R-DES-06 exige autor salvo que la abra el sistema.
    ("incidencia_entrega", "origen"),
    # 2026-12-02 · EJEC10 (B-20): quien fondeo el pozo de la entrega. NULL en las filas de antes y cuando
    # fondea el sistema (entrega automatica); la lectura de la entrega lo muestra como «quien fondeo».
    ("fondeo_entrega", "fondeada_por"),
    # 2026-12-02 · EJEC10 (R10-01): el usuario del titular del turno segun grupos (pacto turnos-asignados v2).
    # NULL mientras grupos no lo publique: sin el, la orden de desembolso se rechaza (R-DES-02, falla cerrado).
    ("turno_del_grupo", "titular_usuario_id"),
    # 2026-12-02 · EJEC10 (R10-14): la referencia del resultado del verificador de titularidad. NULL en las filas de
    # antes: toda VERIFICADA sin ella era autodeclarada y la correccion R10-14 la devuelve a PENDIENTE.
    ("cuenta_bancaria_beneficiario", "verificacion_ref"),
    # 2026-12-02 · EJEC10 (R10-18): quien anulo una orden RETENIDA, cuando y por que (cuatro ojos: no quien la
    # emitio). NULL en todas las filas de antes: ninguna orden se anulaba.
    ("orden_desembolso", "anulada_por"),
    ("orden_desembolso", "anulada_en"),
    ("orden_desembolso", "motivo_anulacion"),
    # 2026-12-02 · EJEC10 (R10-23): la referencia con que el proveedor CONFIRMO la cancelacion de una orden que le habia
    # llegado. Sin ella la base no deja pasar a CANCELADA una orden con intento abierto (nunca dos pagos).
    ("orden_desembolso", "cancelacion_proveedor_ref"),
    # 2026-12-25 · el banco devolvio la plata de la orden: cuando, con que referencia y por que codigo. NULL en las demas.
    ("orden_desembolso", "devuelta_en"),
    ("orden_desembolso", "devolucion_ref"),
    ("orden_desembolso", "motivo_devolucion"),
    # 2027-01-01 · volver a enviar una orden rechazada: la constancia del banco y los dos que lo deciden. NULL en las demas.
    ("orden_desembolso", "constancia_referencia"),
    ("orden_desembolso", "constancia_fecha"),
    ("orden_desembolso", "constancia_cargada_por"),
    ("orden_desembolso", "constancia_cargada_en"),
    ("orden_desembolso", "reenvio_pedido"),
    ("orden_desembolso", "reenvio_pedido_por"),
    ("orden_desembolso", "reenvio_pedido_en"),
    ("orden_desembolso", "reenvio_aprobado_por"),
    ("orden_desembolso", "reenvio_aprobado_en"),
    ("orden_desembolso", "reenvio_orden"),
    # 2026-12-02 · EJEC10 (R10-27, P-25b): la decision RECHAZADA que una revision vuelve a decidir. NULL en todas las filas
    # de antes (decisiones de primera mano) y en toda decision de primera mano.
    ("verificacion_cuenta_destino", "revisa_a_id"),
    # 2026-12-27 · CU-18: sobre que banco, tipo y moneda se decidio. Una rechazada se corrige sobre la misma fila, y quien la
    # revisa tiene que ver que cambio. NULL en las decisiones de antes: no se guardaba y no se inventa.
    ("verificacion_cuenta_destino", "entidad_decidida"),
    ("verificacion_cuenta_destino", "tipo_decidido"),
    ("verificacion_cuenta_destino", "moneda_decidida"),
    # 2026-12-02 · B-27 (EJEC-6): la estructura de control declarada no se borra (R-AUD-08, Ley 393, 10 anios):
    # re-declarar marca las filas anteriores como sustituidas. NULL = vigente; las filas de antes nacen vigentes.
    ("beneficiario_final", "sustituido_en"),
    # 2026-12-01 · B-02 (EJEC1): la clave de idempotencia de las tablas de dinero que no la tenian
    # (regla 91.1.4). NULL solo en las filas de antes y en las semillas de dev/volumen; los escritores
    # actuales la escriben (CU-33, IngresoAlFondo, CU-29) y R-TAR-18, R-GAR-14/15 y R-DES-09 la hacen unica
    # (era R-DES-07 en EJEC1; renumerado al integrar con EJEC10, que ya usaba R-DES-07 para otra regla).
    ("devolucion_comision", "clave_idempotencia"),
    ("movimiento_fondo", "clave_idempotencia"),
    ("abono_recuperacion", "clave_idempotencia"),
    ("deduccion_entrega", "clave_idempotencia"),
    # 2026-12-02 · R8-21 (EJEC8): la marca de la reconciliacion de cuotas de grupos. Cuantos cupos ocupados tenian
    # su cuota en aportes la ultima vez que se confirmo, y cuando. NULL = sin confirmar (toda fila de antes): la
    # reconciliacion solo pregunta por esos o por los que cambiaron de cupos, no por todo ABIERTO cada hora.
    ("periodo", "cuotas_confirmadas"),
    ("periodo", "cuotas_confirmadas_en"),
    # 2026-12-27 · CU-04: para que operacion salio un codigo de segundo factor. NULL en los de antes: no confirman ninguna y se
    # pide otro. Siguen NULL en los demas tokens.
    ("token_verificacion", "proposito_operacion"),
    ("token_verificacion", "huella_operacion"),
}
# Importes que ganan decimales: (tabla, columna) -> tipo nuevo. Se cambia solo si la base todavia tiene el de antes, y ampliar
# no pierde nada. Una vista cuesta 4 decimales; guardada con 2, tres vistas de 0,0040 sumaban cero.
TIPOS_AMPLIADOS = {
    ("campana_publicitaria", "presupuesto_consumido"): (16, 4),
    ("cuenta_publicitaria", "saldo_consumido_mes"): (16, 4),
}
# Textos que se alargan: (tabla, columna) -> largo nuevo. Alargar un VARCHAR no reescribe la tabla ni pierde nada.
LARGOS_AMPLIADOS = {
    ("hecho_contable_recibido", "hecho"): 30,
    # El NIT del negocio admite 30 (socio_comercial.numero_documento) y el control lo copia.
    ("cribado_de_socio", "documento"): 30,
}
COMENTARIO_AGREGADA = {}
# (tabla, columna) -> (nombre, expresion) del CHECK de una columna de COLUMNAS_AGREGADAS.
CK_AGREGADA = {}

# search_path para la sesion que APLICA el esquema y siembra: ve todos los
# esquemas. Los roles de servicio tienen el suyo, mucho mas estrecho (02_esquemas).
SEARCH_PATH_SQL = ("SET search_path TO "
                   + ", ".join(sorted(set(ESQUEMA.values()))
                               + [ESQUEMA_CATALOGO, ESQUEMA_COMUN])
                   + ", public;")


def q(tabla):
    """Nombre calificado: esquema.tabla. Falla ruidosamente si no esta mapeada."""
    esq = TABLA_ESQUEMA.get(tabla)
    if esq is None:
        raise KeyError(f"tabla sin esquema asignado: {tabla}")
    return f"{esq}.{tabla}"

# --- columnas derivadas: expresión real de la columna generada ------------
GENERADAS = {
    ("cuenta_billetera", "saldo_total"): "saldo_disponible + saldo_retenido",
    ("evento_riesgo_operativo", "perdida_neta"): "perdida_bruta - recuperacion",
    ("arqueo_punto_atencion", "diferencia"): "saldo_contado - saldo_teorico",
    ("conciliacion_custodia", "diferencia"): "saldo_custodia - saldo_dinero_electronico",
    ("conciliacion_custodia", "ratio_cobertura"):
        "CASE WHEN saldo_dinero_electronico = 0 THEN 1 "
        "ELSE round(saldo_custodia / saldo_dinero_electronico, 6) END",
    ("liquidacion_ingresos", "ingreso_neto"):
        "total_cobrado - total_devuelto - total_impuestos - total_costo_proveedores",
    ("obligacion_aporte", "saldo_pendiente"):
        "monto_esperado + monto_recargo - monto_pagado - monto_condonado "
        "- monto_cubierto_garantia",
}

# --- enumerados que no se pueden derivar del diagrama de clases -----------
SEVERIDAD = ["BAJA", "MEDIA", "ALTA", "CRITICA"]
NIVEL = ["BAJO", "MEDIO", "ALTO"]
PRIORIDAD = ["BAJA", "MEDIA", "ALTA", "URGENTE"]
ORGANISMO = ["ASFI", "UIF", "SIN", "BCB"]
NIVEL_DDD = ["SIMPLIFICADA", "ESTANDAR", "AMPLIADA", "REFORZADA"]
NIVEL_KYC = ["NINGUNO", "BASICO", "INTERMEDIO", "COMPLETO"]
FORMULARIOS_UIF = ["PCC-01", "ROG-01", "ROG-02", "ROG-03", "ROG-04"]
CONCEPTOS_UIF = ["EFECTIVO", "CAMBIO_MONEDA", "GIRO", "REMESA", "CARGA_BILLETERA",
                 "RETIRO_BILLETERA", "TRANSFERENCIA_BILLETERA", "ELECTRONICA",
                 "ACTIVO_VIRTUAL"]
FRECUENCIA = ["CONTINUA", "DIARIA", "SEMANAL", "QUINCENAL", "MENSUAL",
              "BIMESTRAL", "TRIMESTRAL", "SEMESTRAL", "ANUAL"]
ESTADO_FISCAL = ["PENDIENTE", "VALIDADA", "RECHAZADA", "ANULADA", "EMITIDA_OFFLINE"]

VALORES = {
    # --- extracto de la billetera (CU-15, ADR-097) ---
    ("estado_cuenta_billetera", "formato"): ["PDF", "CSV"],
    ("estado_cuenta_billetera", "motivo_tercero"):
        ["RECLAMO", "REQUERIMIENTO_AUTORIDAD", "PEDIDO_DEL_TITULAR", "CONTROL_INTERNO"],

    # R-GAR-20 · por donde volvio la plata: es la referencia_tipo del movimiento_fondo que lo resuelve.
    ("devolucion_sin_saldo", "camino"): ["REEMBOLSO", "REVERSO_TRANSACCION"],
    # R-GAR-34 · la historia de una partida a aclarar y de que cobro salio.
    ("paso_de_partida", "paso"): ["ANOTADA", "PROPUESTA", "AUTORIZADA"],
    ("paso_de_partida", "origen"): ["APORTE", "REPOSICION", "SOBRANTE"],
    ("decision_de_anulacion", "decision"): ["CONFIRMADA", "RECHAZADA"],
    # --- severidades, niveles y prioridades ---
    ("activo_informacion", "criticidad"): SEVERIDAD,
    ("alerta_cumplimiento", "severidad"): SEVERIDAD,
    ("alerta_monitoreo_lft", "severidad"): SEVERIDAD,
    ("alerta_riesgo", "severidad"): SEVERIDAD,
    ("alerta_temprana", "severidad"): SEVERIDAD,
    ("descuadre_custodia", "severidad"): SEVERIDAD,
    # quien decide si de una persona puede salir dinero (condicion 125): el servicio, nunca la causa
    ("salidas_de_persona", "origen"): ["CUMPLIMIENTO", "IDENTIDAD"],
    ("pagos_a_persona", "origen"): ["CUMPLIMIENTO", "IDENTIDAD"],
    ("desvio_perfil", "severidad"): SEVERIDAD,
    ("hallazgo_auditoria", "severidad"): SEVERIDAD,
    ("incidente_seguridad", "severidad"): SEVERIDAD,
    ("regla_cumplimiento", "severidad"): SEVERIDAD,
    ("regla_monitoreo_lft", "severidad"): SEVERIDAD,
    ("contrato_tercero", "nivel_riesgo"): NIVEL + ["CRITICO"],
    ("evaluacion_riesgo_producto", "nivel_riesgo_lft"): NIVEL,
    ("caso_investigacion_lft", "prioridad"): PRIORIDAD,
    ("ticket_soporte", "prioridad"): PRIORIDAD,

    # --- niveles de conocimiento del cliente ---
    ("limite_operativo_billetera", "nivel_debida_diligencia"): NIVEL_DDD,
    ("cuenta_billetera", "nivel_debida_diligencia"): NIVEL_DDD,
    ("usuario", "nivel_kyc"): NIVEL_KYC,
    ("umbral_operativo", "nivel_kyc_requerido"): NIVEL_KYC,

    # --- reportes a la unidad de inteligencia financiera ---
    ("umbral_reporte_uif", "formulario"): FORMULARIOS_UIF,
    # Las mismas de RespuestaFija (auditoria): lo unico que se le contesta a quien pide algo sobre sus datos.
    ("solicitud_datos_personales", "respuesta_fija"): [
        "CUMPLIDO", "EN_PARTE_POR_LEY", "EN_PARTE_SIN_RESPALDO", "SIN_RESPALDO", "YA_ESTABA_ASI", "POR_LEY",
        "CUENTA_CON_PENDIENTES", "NO_ES_SOBRE_DATOS",
    ],
    ("registro_operacion_relevante", "formulario"): FORMULARIOS_UIF,
    ("registro_operacion_relevante", "concepto_operacion"): CONCEPTOS_UIF,
    ("operacion_evaluada_uif", "concepto_operacion"): CONCEPTOS_UIF,
    ("regla_monitoreo_lft", "accion_automatica"):
        ["SOLO_ALERTAR", "RETENER_OPERACION", "BLOQUEAR_CUENTA"],
    ("caso_investigacion_lft", "estado"):
        ["ABIERTO", "EN_ANALISIS", "EN_REVISION", "CERRADO"],

    # --- organismos y envíos regulatorios ---
    ("envio_regulatorio", "organismo"): ORGANISMO,
    ("observacion_regulatoria", "organismo"): ORGANISMO,
    ("consentimiento", "canal"): ["CORREO", "IN_APP", "LLAMADA_VOZ", "PUSH", "SMS", "WHATSAPP"],
    ("envio_regulatorio", "canal"):
        ["PORTAL_WEB", "SERVICIO_WEB", "CORREO", "MEDIO_FISICO"],
    ("envio_regulatorio", "estado"):
        ["PENDIENTE", "ENVIADO", "ACEPTADO", "OBSERVADO", "RECHAZADO"],
    ("observacion_regulatoria", "estado"):
        ["RECIBIDA", "EN_RESPUESTA", "RESPONDIDA", "SUBSANADA", "FIRME"],
    ("requerimiento_autoridad", "estado"):
        ["RECIBIDO", "EN_PROCESO", "RESPONDIDO", "VENCIDO", "ARCHIVADO"],
    ("tipo_cambio", "fuente"): ["BCB", "PROVEEDOR", "MANUAL"],
    ("cotizacion_manual", "estado"): ["PEDIDA", "AUTORIZADA", "RECHAZADA", "REEMPLAZADA"],
    ("pedido_anulacion_factura", "estado"): ["PEDIDA", "APROBADA", "RECHAZADA"],

    # --- la extension del carnet boliviano -------------------------------------
    # El numero de CI NO es unico por si solo: se repite entre departamentos, y lo
    # que lo desambigua es el lugar de expedicion. Sin esta columna, la segunda
    # persona con el mismo numero —de otro departamento— chocaba contra el UNIQUE
    # de `hash_numero` y no podia abrir cuenta.
    ("documento_identidad", "lugar_expedicion"):
        ["LP", "SC", "CB", "OR", "PT", "TJ", "CH", "BE", "PD"],

    # --- gobernanza, reputación y notificaciones (CU-60..82) ---
    ("sorteo_turnos", "estado"): ["COMPROMETIDO", "REVELADO", "ANULADO"],
    ("solicitud_retiro", "posicion"): ["ACREEDORA", "DEUDORA", "NEUTRA"],
    ("disolucion_anticipada", "causal"):
        ["ACUERDO", "SIN_REEMPLAZO", "MORA_GENERALIZADA", "CAUSA_GRAVE"],
    ("evento_reputacion", "referencia_tipo"):
        ["OBLIGACION_APORTE", "ENTREGA_FONDO", "REGISTRO_INCUMPLIMIENTO",
         "COBERTURA_INCUMPLIMIENTO", "RESENA_PARTICIPANTE", "TRASPASO_CUPO",
         "PARTICIPANTE", "GRUPO"],
    ("verificacion_publica", "resultado"): ["COINCIDE", "NO_COINCIDE", "SIN_DATOS"],
    ("evento_notificable", "categoria"):
        ["TRANSACCIONAL", "COBRANZA", "REGULATORIA", "SEGURIDAD", "COMERCIAL", "SOPORTE"],
    ("lista_supresion", "categoria"):
        ["TRANSACCIONAL", "COBRANZA", "REGULATORIA", "SEGURIDAD", "COMERCIAL", "SOPORTE", "TODAS"],
    ("catalogo_reporte_regulatorio", "formato"):
        ["CSV", "TXT", "XML", "JSON", "XLSX", "WEB"],
    ("programacion_reporte", "canal_entrega"):
        ["CORREO", "PORTAL", "ALMACENAMIENTO", "API"],

    # --- billetera y custodia ---
    ("bloqueo_saldo", "estado"): ["VIGENTE", "LEVANTADO", "VENCIDO"],
    ("bloqueo_saldo", "tipo_orden"):
        ["EMBARGO", "RETENCION", "CONGELAMIENTO", "INMOVILIZACION", "INFORMATIVO"],
    ("cuenta_custodia", "estado"): ["ACTIVA", "INACTIVA", "BLOQUEADA", "CERRADA"],
    ("movimiento_custodia", "sentido"): ["DEBITO", "CREDITO"],
    ("descuadre_custodia", "estado"):
        ["ABIERTO", "EN_ANALISIS", "RESUELTO", "ESCALADO"],
    ("arqueo_punto_atencion", "estado"):
        ["ABIERTO", "CUADRADO", "DESCUADRADO", "CERRADO"],
    ("punto_atencion", "estado"): ["HABILITADO", "SUSPENDIDO", "CERRADO"],
    ("instrumento_fondeo", "estado_verificacion"):
        ["PENDIENTE", "VERIFICADO", "RECHAZADO", "VENCIDO"],
    ("cierre_de_grupo", "estado"): ["ESPERA_ENTREGAS", "REPARTIDO"],
    ("clave_cerrada", "recurso"): ["orden_retiro", "transaccion_billetera"],
    ("devolucion_de_movimiento", "via"): ["CIERRE", "REEMBOLSO", "REVERSO"],
    ("reparto_del_cierre", "tipo"): ["COMPLETA_BOLSA", "DEVOLUCION"],
    ("reparto_del_cierre", "estado"): ["PENDIENTE", "PAGADO", "ANULADO"],
    ("orden_retiro", "estado"):
        ["BORRADOR", "PENDIENTE", "AUTORIZADA", "EN_PROCESO",
         "PAGADA", "RECHAZADA", "REVERSADA"],
    ("transferencia_p2p", "estado"):
        ["PENDIENTE", "EJECUTADA", "RECHAZADA", "REVERSADA"],
    ("reverso_transaccion", "estado"):
        ["SOLICITADO", "AUTORIZADO", "EJECUTADO", "RECHAZADO"],
    ("solicitud_cierre_billetera", "estado"):
        ["SOLICITADA", "EN_VALIDACION", "APROBADA", "EJECUTADA", "RECHAZADA"],
    ("evaluacion_antifraude", "decision"):
        ["PERMITIR", "DESAFIAR_MFA", "REVISAR", "RECHAZAR"],
    ("transaccion_billetera", "origen_tipo"):
        ["OBLIGACION_APORTE", "ENTREGA_FONDO", "DEVENGO_COMISION",
         "COBERTURA_INCUMPLIMIENTO", "ORDEN_RECARGA", "ORDEN_RETIRO",
         "TRANSFERENCIA_P2P", "AJUSTE",
         # H2.S1 (nucleo, segunda vuelta): inversion voluntaria, rescate y compra en el mercado
         "ORDEN_INVERSION", "RESCATE_INVERSION", "OFERTA_MERCADO",
         # CORR-C H5: el pago al aliado nace de la compra (su retencion COMPRA_A_ALIADO)
         "COMPRA_A_ALIADO"],
    ("intento_desembolso", "resultado"):
        ["EXITOSO", "FALLIDO", "PENDIENTE", "TIMEOUT"],

    # --- tarifas, comisiones y facturación ---
    ("cargo_comision", "estado"): ["PENDIENTE", "COBRADO", "FALLIDO", "ANULADO"],
    ("cotizacion_comision", "referencia_tipo"):
        ["ENTREGA_FONDO", "PAGO", "ORDEN_RETIRO", "ORDEN_RECARGA", "PERIODO",
         "TRANSACCION_BILLETERA"],
    ("cuenta_por_cobrar_comision", "estado"):
        ["VIGENTE", "VENCIDA", "EN_COBRANZA", "PAGADA", "CASTIGADA"],
    ("version_plantilla", "estado_revision"): ["PENDIENTE", "APROBADA", "RECHAZADA"],
    ("devolucion_comision", "estado"):
        ["SOLICITADA", "AUTORIZADA", "EJECUTADA", "RECHAZADA"],
    ("campana_promocional", "estado"):
        ["BORRADOR", "ACTIVA", "PAUSADA", "AGOTADA", "FINALIZADA"],
    ("liquidacion_ingresos", "estado"):
        ["ABIERTA", "EN_CIERRE", "CERRADA", "REABIERTA"],
    ("costo_proveedor_operacion", "tipo_operacion"):
        ["RECARGA", "RETIRO", "TRANSFERENCIA", "COBRO_QR", "DESEMBOLSO", "MENSAJERIA"],
    ("politica_redondeo", "aplica_a"): ["COMISION", "IMPUESTO", "TOTAL", "APORTE"],
    ("nota_credito_debito", "estado_fiscal"): ESTADO_FISCAL,
    ("lote_envio_sin", "estado"):
        ["PENDIENTE", "ENVIADO", "ACEPTADO", "RECHAZADO", "PARCIAL"],
    ("lote_envio_sin", "tipo_envio"):
        ["FACTURAS", "NOTAS", "EVENTOS", "ANULACIONES", "MASIVO"],
    ("evento_significativo_sin", "estado"):
        ["ABIERTO", "CERRADO", "REGISTRADO", "VENCIDO"],

    # --- cumplimiento, gobierno y control ---
    ("contrato_adhesion", "estado"):
        ["BORRADOR", "EN_REGISTRO", "VIGENTE", "SUSTITUIDO", "ARCHIVADO"],
    ("contrato_tercero", "estado"):
        ["EN_NEGOCIACION", "VIGENTE", "SUSPENDIDO", "TERMINADO"],
    ("evaluacion_tercero", "resultado"):
        ["SATISFACTORIO", "CON_OBSERVACIONES", "INSATISFACTORIO"],
    ("politica_interna", "estado"):
        ["BORRADOR", "EN_APROBACION", "VIGENTE", "SUSTITUIDA", "DEROGADA"],
    ("comite_gobierno", "periodicidad_minima"): FRECUENCIA,
    ("control_interno", "frecuencia"): FRECUENCIA,
    ("entorno_prueba_regulado", "estado"):
        ["SOLICITADO", "ACTIVO", "SUSPENDIDO", "FINALIZADO"],
    ("evaluacion_riesgo_producto", "estado"):
        ["BORRADOR", "EN_EVALUACION", "APROBADA", "RECHAZADA"],
    ("expediente_cliente", "estado"):
        ["INCOMPLETO", "COMPLETO", "OBSERVADO", "DEPURADO"],
    ("hallazgo_auditoria", "estado"):
        ["ABIERTO", "EN_REMEDIACION", "SUBSANADO", "VENCIDO", "ACEPTADO_RIESGO"],
    ("plan_accion_riesgo", "estado"):
        ["PENDIENTE", "EN_CURSO", "CUMPLIDO", "VENCIDO", "CANCELADO"],
    ("evento_riesgo_operativo", "estado"):
        ["REGISTRADO", "EN_ANALISIS", "EN_REMEDIACION", "CERRADO"],
    ("incidente_seguridad", "estado"):
        ["DETECTADO", "EN_CONTENCION", "CONTENIDO", "ERRADICADO", "CERRADO"],
    ("revision_periodica_kyc", "estado"):
        ["PROGRAMADA", "EN_CURSO", "EJECUTADA", "VENCIDA"],
    ("declaracion_origen_fondos", "estado"):
        ["DECLARADA", "VERIFICADA", "OBSERVADA", "RECHAZADA"],
    ("desvio_perfil", "estado"):
        ["DETECTADO", "EN_ANALISIS", "JUSTIFICADO", "ESCALADO"],
    ("beneficiario_final", "tipo_control"):
        ["PARTICIPACION_ACCIONARIA", "CONTROL_EFECTIVO", "REPRESENTACION_LEGAL", "OTRO"],
    ("capacitacion_cumplimiento", "modalidad"):
        ["PRESENCIAL", "VIRTUAL", "MIXTA", "AUTOESTUDIO"],
    ("reembolso", "origen_clase"):
        ["RECLAMO", "TICKET"],
    ("tarea_de_reclamo", "origen_clase"):
        ["COMISION", "REEMBOLSO"],
    ("tarea_de_reclamo", "estado"):
        ["PENDIENTE", "TOMADA", "RESUELTA"],
    ("tarea_de_reclamo", "decision"):
        ["SE_PIDIO_OTRA", "SE_VOLVIO_A_RESPONDER", "NO_CORRESPONDE"],
    ("instancia_reclamo", "estado"):
        ["PRESENTADA", "EN_TRAMITE", "RESUELTA", "DESISTIDA"],
    ("reclamo_cliente", "canal_ingreso"):
        ["APP", "WEB", "TELEFONO", "PRESENCIAL", "CORREO"],
    ("apelacion_sancion_org", "estado"):
        ["PRESENTADA", "EN_REVISION", "ACEPTADA", "RECHAZADA", "DESISTIDA"],
    ("evento_entrega_mensaje", "tipo_evento"):
        ["ENVIADO", "ENTREGADO", "LEIDO", "FALLIDO", "RECHAZADO", "EXPIRADO"],

    # --- M13: contabilidad financiera y ERP ---
    # Único valor legal hoy; sin "|" en la anotación no hay lista que derivar
    # del diagrama de clases (valores_enum exige al menos un separador).
    ("categoria_activo_fijo", "metodo_depreciacion"): ["LINEA_RECTA"],
}

# --- columnas validadas por patrón, no por enumeración --------------------
PATRONES = {
    ("evento_significativo_sin", "codigo_evento"): r"^[0-9]{1,10}$",
}

# --- columnas validadas por rango numérico --------------------------------
RANGOS = {
    ("resena_participante", "calificacion"): (1, 5),
}

# --- valores por defecto --------------------------------------------------
DEF_TIEMPO = {"creado_en", "creada_en", "registrado_en", "registrada_en",
              "recibido_en", "abierta_en", "solicitada_en", "detectada_en",
              "detectado_en", "emitido_en", "evaluada_en", "declarada_en",
              "aplicada_en", "ejecutada_en", "congelada_en", "ocurrida_en",
              "abierto_en", "fecha_ingreso", "fecha_recepcion", "fecha_emision"}
DEF_CERO_PREFIJOS = ("saldo_", "stock_reservado", "monto_", "total_", "costo_", "cantidad_",
                     "presupuesto_consumido", "monto_acumulado", "perdida_",
                     "recuperacion", "avance_", "escaneos", "clicks",
                     "intentos", "reintentos", "usuarios_notificados",
                     "informes_remitidos", "excepciones", "impacto_")


def ident(*partes):
    """Identificador acotado a 63 caracteres, estable entre corridas.

    La firma se calcula con md5 y no con hash(): el hash de cadenas de Python se
    aleatoriza por proceso, así que el nombre del índice cambiaba en cada
    regeneración y un despliegue posterior creaba un índice duplicado en vez de
    reconocer el que ya existía.
    """
    nombre = "_".join(partes)
    if len(nombre) <= MAX_IDENT:
        return nombre
    corte = MAX_IDENT - 9
    firma = hashlib.md5(nombre.encode("utf-8")).hexdigest()[:6]
    return f"{nombre[:corte]}_{firma}"


def tipo_sql(tipo):
    t = tipo.strip()
    t = re.sub(r"^DECIMAL", "NUMERIC", t, flags=re.I)
    return t


def anot_unica(flat):
    """Devuelve la lista de columnas del UNIQUE compuesto, si lo hay."""
    m = re.search(r"UQ\+([A-Za-z0-9_+]+)", flat)
    return m.group(1).split("+") if m else []


def check_desde_anotacion(col):
    """CHECK derivado de <<CK: expresión>>."""
    m = re.search(r"CK:\s*([^,]+)", col["anot"])
    if not m:
        return None
    expr = m.group(1).strip()
    c = col["nombre"]
    comparacion = r"(>=|<=|<>|>|<|=)\s*-?\d+(\.\d+)?"
    if re.fullmatch(comparacion, expr):
        return f"{c} {expr}"
    # expresiones compuestas: "> 0 AND <= 1"
    piezas = re.split(r"\s+(AND|OR)\s+", expr)
    if len(piezas) > 1 and all(re.fullmatch(comparacion, p) or p in ("AND", "OR")
                               for p in piezas):
        return " ".join(p if p in ("AND", "OR") else f"{c} {p}" for p in piezas)
    if re.fullmatch(r"\d+\s*-\s*\d+", expr):
        a, b = [x.strip() for x in expr.split("-")]
        return f"{c} BETWEEN {a} AND {b}"
    if "|" in expr:
        vals = [v.strip() for v in expr.split("|") if v.strip()]
        lista = ", ".join(f"'{v}'" for v in vals)
        return f"{c} IN ({lista})"
    return None


def valores_enum(tabla, col, mods, modulo=None):
    """Valores admitidos de una columna <<CK>>, derivados del diagrama de clases.

    Busca siempre primero en el módulo de la tabla: hay enumeraciones homónimas
    entre módulos (por ejemplo EstadoTransaccion en 03 y en 10) y resolverlas por
    orden de aparición produce CHECK con los valores del módulo equivocado.
    """
    clave = (tabla, col["nombre"])
    if clave in VALORES:
        return VALORES[clave]

    clase, _ = clase_de(tabla, mods, modulo)
    if not clase:
        return None
    attr = a_camel(col["nombre"])
    orden = ([modulo] if modulo else []) + [k for k in mods if k != modulo]
    for k in orden:
        atributos = mods[k]["atributos"].get(clase, {})
        if attr not in atributos:
            continue
        tipo, anot = atributos[attr]
        # 1) el atributo referencia un enum del diagrama (mismo módulo primero)
        for kk in orden:
            if tipo in mods[kk]["enums"]:
                return mods[kk]["enums"][tipo]
        # 2) el atributo trae la enumeración en línea: <<A | B | C>>
        if "|" in anot:
            vals = [v.strip() for v in anot.split("|")]
            if all(re.fullmatch(r"[A-Z][A-Z0-9_]*", v) for v in vals):
                return vals
    return None


# (tabla, columna) -> texto constante. Solo para una obligatoria que se agrega sobre filas que ya existen.
DEF_TEXTO = {("constancia_aviso_expediente", "origen"): "'AVISO'"}


def defecto(col, tipo):
    if col["generated"] or col["pk"]:
        return None
    n = col["nombre"]
    if col["nulo"]:
        return None
    if tipo.upper().startswith("BOOLEAN"):
        return "FALSE"
    if n in DEF_TIEMPO and tipo.upper().startswith("TIMESTAMP"):
        return "now()"
    if tipo.upper().startswith(("NUMERIC", "SMALLINT", "INTEGER", "BIGINT")) \
            and n.startswith(DEF_CERO_PREFIJOS):
        return "0"
    if n == "version" and tipo.upper().startswith(("SMALLINT", "INTEGER")):
        return "0"
    return None


def comentario(texto):
    """Narrativa de una ficha como literal SQL: sin marcas de Markdown y con las comillas escapadas."""
    plano = re.sub(r"\*\*|`", "", texto).strip()
    return plano.replace("'", "''")


def generar():
    mods, registro, _ = cargar()
    # COMMENT ON lleva la narrativa de negocio de las fichas de docs/entidades/*.md (H7, D13): quien
    # consulta la base con \d+ lee por qué existe la tabla, no solo «PK, FK».
    narrativas = fichas()

    # El esquema de cada tabla se resuelve UNA vez, antes de emitir nada.
    TABLA_ESQUEMA.clear()
    for k, d in mods.items():
        for alias in d["orden"]:
            tabla = d["entidades"][alias]["tabla"]
            TABLA_ESQUEMA[tabla] = esquema_de(tabla, k)
    # Solo se borra lo que este script genera: 50_verificacion/prueba_humo.sql
    # está escrito a mano y no debe perderse.
    for sub in ("00_base", "10_tablas", "15_infra", "20_claves", "30_indices",
                "35_append_only", "60_semillas", "61_dev"):
        if (OUT / sub).exists():
            shutil.rmtree(OUT / sub)

    pendientes = []
    opcionales = []          # (esquema.tabla, columna) que el modelo declara NULL
    agregadas = []           # (esquema.tabla, columna, tipo) de COLUMNAS_AGREGADAS
    total_tablas = total_fks = total_indices = total_checks = 0

    for k, d in sorted(mods.items()):
        carpeta = f"{k}_{MODULOS[k][1].split('_', 1)[1]}"
        dir_tablas = OUT / "10_tablas" / carpeta
        dir_tablas.mkdir(parents=True, exist_ok=True)

        fks_mod, idx_mod = [], []

        for alias in d["orden"]:
            e = d["entidades"][alias]
            tabla = e["tabla"]
            total_tablas += 1
            clase, _ = clase_de(tabla, mods, k)

            lineas, checks, comentarios = [], [], []
            pk = [c["nombre"] for c in e["cols"] if c["pk"]]

            for col in e["cols"]:
                n, tipo = col["nombre"], tipo_sql(col["tipo"])
                partes = [f"  {n:<34} {tipo}"]

                if col["generated"] and (tabla, n) in GENERADAS:
                    partes.append(f"GENERATED ALWAYS AS ({GENERADAS[(tabla, n)]}) STORED")
                else:
                    dflt = DEF_TEXTO.get((tabla, n)) or defecto(col, tipo)
                    if dflt:
                        partes.append(f"DEFAULT {dflt}")
                    elif col["pk"] and tipo.upper() == "UUID":
                        partes.append("DEFAULT gen_random_uuid()")
                    if not col["nulo"] and not col["generated"]:
                        partes.append("NOT NULL")
                    elif col["nulo"] and not col["generated"] and not col["pk"]:
                        opcionales.append((f'{TABLA_ESQUEMA[tabla]}.{tabla}', n))
                if (tabla, n) in COLUMNAS_AGREGADAS:
                    if not col["nulo"] or col["generated"] or col["pk"]:
                        raise SystemExit(f"{tabla}.{n}: solo se agregan columnas opcionales")
                    agregadas.append((f'{TABLA_ESQUEMA[tabla]}.{tabla}', n, tipo))
                if (tabla, n) in COLUMNAS_AGREGADAS_CON_DEFECTO:
                    dflt_cte = DEF_TEXTO.get((tabla, n)) or defecto(col, tipo)
                    if col["nulo"] or col["generated"] or col["pk"] or dflt_cte not in ("FALSE", "0", *DEF_TEXTO.values()):
                        raise SystemExit(f"{tabla}.{n}: solo columnas obligatorias con DEFAULT constante")
                    agregadas.append((f'{TABLA_ESQUEMA[tabla]}.{tabla}', n, f"{tipo} DEFAULT {dflt_cte} NOT NULL"))

                lineas.append(" ".join(partes))

                expr = check_desde_anotacion(col)
                if expr:
                    checks.append((ident("ck", tabla, n), expr))
                elif (tabla, n) in PATRONES:
                    checks.append((ident("ck", tabla, n),
                                   f"{n} ~ '{PATRONES[(tabla, n)]}'"))
                elif (tabla, n) in RANGOS:
                    lo, hi = RANGOS[(tabla, n)]
                    checks.append((ident("ck", tabla, n), f"{n} BETWEEN {lo} AND {hi}"))
                elif col["ck"]:
                    vals = valores_enum(tabla, col, mods, k)
                    if vals:
                        lista = ", ".join(f"'{v}'" for v in sorted(set(vals)))
                        checks.append((ident("ck", tabla, n), f"{n} IN ({lista})"))
                    else:
                        pendientes.append(f"{tabla}.{n}")
                if (checks and checks[-1][0] == ident("ck", tabla, n)
                        and ((tabla, n) in COLUMNAS_AGREGADAS or (tabla, n) in COLUMNAS_AGREGADAS_CON_DEFECTO)):
                    # Sobre una base ya hecha el CHECK de la tabla no se vuelve a crear (CREATE TABLE IF
                    # NOT EXISTS): va despues del ADD COLUMN (hallazgo H2 de R0 #620).
                    CK_AGREGADA[(tabla, n)] = checks[-1]

                # Qué columnas son opcionales: lo necesita el emisor de índices
                # únicos para decidir si el compuesto lleva NULLS NOT DISTINCT.
                OPCIONALES.setdefault(tabla, set())
                if col["nulo"]:
                    OPCIONALES[tabla].add(n)

                ficha = narrativas.get(tabla, {}).get("columnas", {})
                nota = ficha.get(a_camel(n)) or ficha.get(n) or CONVENCIONES.get(n)
                if (nota or col["anot"]) and ((tabla, n) in COLUMNAS_AGREGADAS or (tabla, n) in COLUMNAS_AGREGADAS_CON_DEFECTO):
                    # Sobre una base ya hecha la columna todavia no existe cuando corre
                    # el archivo de la tabla: el comentario va despues del ADD COLUMN.
                    COMENTARIO_AGREGADA[(tabla, n)] = comentario(nota) if nota else col["anot"]
                elif nota or col["anot"]:
                    comentarios.append((n, comentario(nota) if nota else col["anot"]))

                if col["fk"]:
                    destino = resolver_fk(col, k, registro)
                    if destino:
                        fks_mod.append((tabla, n, destino, col["nulo"]))
                    else:
                        pendientes.append(f"FK sin resolver: {tabla}.{n}")

                nombres_tabla = {c["nombre"] for c in e["cols"]}
                extras = anot_unica(col["anot"])
                if extras:
                    faltan = [x for x in extras if x not in nombres_tabla]
                    if faltan:
                        pendientes.append(
                            f"UNIQUE compuesto inválido en {tabla}.{n}: "
                            f"columna(s) inexistente(s) {', '.join(faltan)}")
                    else:
                        idx_mod.append(("UQ", tabla, extras + [n]))
                if col["uq"] and not extras and not col["pk"]:
                    idx_mod.append(("UQ", tabla, [n]))
                if col["idx"]:
                    idx_mod.append(("IX", tabla, [n]))

            particion = PARTICIONADAS.get(tabla)

            cuerpo = ",\n".join(lineas)
            if pk:
                # La clave de partición debe formar parte de la PK: PostgreSQL
                # no admite un índice único que no la incluya.
                cols_pk = pk + [particion] if particion and particion not in pk else pk
                cuerpo += (f",\n  CONSTRAINT {ident('pk', tabla)} "
                           f"PRIMARY KEY ({', '.join(cols_pk)})")
            for nombre_ck, expr in checks:
                cuerpo += f",\n  CONSTRAINT {nombre_ck} CHECK ({expr})"
            total_checks += len(checks)

            enc = [f"-- {tabla} · módulo {k} — {MODULOS[k][0]}"]
            if clase:
                enc.append(f"-- clase de dominio: {clase}")
            if tabla in APPEND_ONLY:
                enc.append("-- APPEND-ONLY: sin UPDATE ni DELETE (ver sql/40_reglas)")
            if particion:
                enc.append(f"-- PARTICIONADA por rango de {particion} (mensual)")
            enc.append("-- Generado por scripts/generar_ddl.py — no editar a mano.")

            cierre = f") PARTITION BY RANGE ({particion});" if particion else ");"
            sql = ["\n".join(enc), "",
                   f"CREATE TABLE IF NOT EXISTS {q(tabla)} (", cuerpo, cierre, ""]

            if particion:
                # Una partición por mes del año en curso y del siguiente, más la
                # de desborde: sin ella, un INSERT fuera de rango falla. El
                # mantenimiento posterior lo hace CU-58 con la misma plantilla.
                sql += [
                    f"CREATE TABLE IF NOT EXISTS {q(tabla)}_desborde",
                    f"  PARTITION OF {q(tabla)} DEFAULT;", ""]
                # Cada mes empieza donde termina el anterior si ya existe: las bases viejas cortan a la
                # medianoche de La Paz y no en UTC, y el primer mes nuevo se solaparia con el ultimo viejo.
                sql += [
                    "DO $$",
                    "DECLARE",
                    "  d DATE := date_trunc('year', current_date)::date;",
                    "  desde TIMESTAMPTZ;",
                    "BEGIN",
                    "  FOR i IN 0..23 LOOP",
                    "    SELECT (regexp_match(pg_get_expr(c.relpartbound, c.oid), 'TO \\(''([^'']+)''\\)'))[1]::timestamptz",
                    "      INTO desde FROM pg_class c",
                    f"     WHERE c.oid = to_regclass('{q(tabla)}_' || to_char(d + ((i - 1) || ' month')::interval, 'YYYYMM'));",
                    "    EXECUTE format(",
                    f"      'CREATE TABLE IF NOT EXISTS {q(tabla)}_%s PARTITION OF {q(tabla)} "
                    "FOR VALUES FROM (%L) TO (%L)',",
                    "      to_char(d + (i || ' month')::interval, 'YYYYMM'),",
                    "      coalesce(desde, (d + (i || ' month')::interval) AT TIME ZONE 'UTC'),",
                    "      (d + ((i + 1) || ' month')::interval) AT TIME ZONE 'UTC');",
                    "  END LOOP;",
                    "END $$;", ""]
            if tabla == "webhook_pasarela":
                # Expand antes del CREATE (renombra la tabla vieja) y migrate despues de las particiones.
                antes = sql.index(f"CREATE TABLE IF NOT EXISTS {q(tabla)} (")
                sql[antes:antes] = sql_expandir_webhook() + [""]
                sql += sql_copiar_webhook([c["nombre"] for c in e["cols"]]) + [""]
            if tabla == "webhook_clave":
                sql += sql_poblar_webhook_clave() + [""]
            for (t_amp, col_amp), (prec, esc) in TIPOS_AMPLIADOS.items():
                if t_amp == tabla:
                    sql += [f"-- Evolucion: importe con mas decimales (ver TIPOS_AMPLIADOS en generar_ddl.py).",
                            "DO $$ BEGIN",
                            "  IF EXISTS (SELECT 1 FROM information_schema.columns",
                            f"              WHERE table_schema = '{TABLA_ESQUEMA[tabla]}' AND table_name = '{tabla}'",
                            f"                AND column_name = '{col_amp}' AND numeric_scale < {esc}) THEN",
                            f"    ALTER TABLE {q(tabla)} ALTER COLUMN {col_amp} TYPE NUMERIC({prec},{esc});",
                            "  END IF;",
                            "END $$;", ""]
            for (t_amp, col_amp), largo in LARGOS_AMPLIADOS.items():
                if t_amp == tabla:
                    sql += [f"-- Evolucion: texto mas largo (ver LARGOS_AMPLIADOS en generar_ddl.py).",
                            "DO $$ BEGIN",
                            "  IF EXISTS (SELECT 1 FROM information_schema.columns",
                            f"              WHERE table_schema = '{TABLA_ESQUEMA[tabla]}' AND table_name = '{tabla}'",
                            f"                AND column_name = '{col_amp}' AND character_maximum_length < {largo}) THEN",
                            f"    ALTER TABLE {q(tabla)} ALTER COLUMN {col_amp} TYPE VARCHAR({largo});",
                            "  END IF;",
                            "END $$;", ""]
            ampliadas = {ident("ck", tabla, c) for c in CK_AMPLIADOS.get(tabla, [])}
            estrechadas = {ident("ck", tabla, c) for c in CK_ESTRECHADOS.get(tabla, [])}
            for nombre_ck, expr in checks:
                if nombre_ck in ampliadas:
                    sql += [f"-- Evolucion: CHECK ampliado (ver CK_AMPLIADOS en modelo.py).",
                            f"ALTER TABLE {q(tabla)} DROP CONSTRAINT IF EXISTS {nombre_ck};",
                            f"ALTER TABLE {q(tabla)} ADD CONSTRAINT {nombre_ck} CHECK ({expr});", ""]
                elif nombre_ck in estrechadas:
                    # Un solo ALTER: si el ADD falla por una fila vieja, el DROP se deshace con el y la tabla
                    # conserva su CHECK anterior. Dos sentencias la dejarian sin CHECK hasta la proxima corrida.
                    sql += [f"-- Evolucion: CHECK ESTRECHADO (ver CK_ESTRECHADOS en modelo.py). El ADD revalida",
                            f"-- las filas existentes: falla si queda alguna con un valor retirado, sin tocar el CHECK viejo.",
                            f"ALTER TABLE {q(tabla)} DROP CONSTRAINT IF EXISTS {nombre_ck},",
                            f"  ADD CONSTRAINT {nombre_ck} CHECK ({expr});", ""]
            que_es = narrativas.get(tabla, {}).get("queEs")
            desc = comentario(que_es) if que_es else FOCO[k].replace("'", "''")
            marca = " [append-only]" if tabla in APPEND_ONLY else ""
            sql.append(f"COMMENT ON TABLE {q(tabla)} IS "
                       f"'Módulo {k} — {MODULOS[k][0]}.{marca} {desc}';")
            for n, anot in comentarios:
                sql.append(f"COMMENT ON COLUMN {q(tabla)}.{n} IS '{anot}';")
            sql.append("")

            (dir_tablas / f"{tabla}.sql").write_text("\n".join(sql), encoding="utf-8")

        # --- claves foráneas del módulo ---
        L = [f"-- Claves foráneas del módulo {k} — {MODULOS[k][0]}",
             "-- Generado por scripts/generar_ddl.py — no editar a mano.",
             "-- Se aplican después de crear todas las tablas: el modelo tiene",
             "-- referencias circulares entre módulos.",
             "--",
             "-- Cada una se borra si existe antes de crearse: PostgreSQL no tiene",
             "-- ADD CONSTRAINT IF NOT EXISTS, y sql/aplicar.sql se aplica también",
             "-- sobre una base que ya lo tiene. Borrar y volver a crear —en vez de",
             "-- saltear si ya está— es lo que hace que un ON DELETE cambiado en el",
             "-- modelo quede corregido al reaplicar.", ""]
        for tabla, col, destino, nulo in sorted(set(fks_mod)):
            # El rastro de lectura es append-only: aunque el afectado pueda ser un negocio, borrar a la persona sigue prohibido.
            fija = (tabla, col) == ("registro_acceso_datos", "usuario_afectado_id")
            accion = "ON DELETE SET NULL" if nulo and not fija else "ON DELETE RESTRICT"
            L.append(f"ALTER TABLE {q(tabla)} "
                     f"DROP CONSTRAINT IF EXISTS {ident('fk', tabla, col)};")
            L.append(f"ALTER TABLE {q(tabla)}")
            L.append(f"  ADD CONSTRAINT {ident('fk', tabla, col)}")
            L.append(f"  FOREIGN KEY ({col}) REFERENCES {q(destino)} (id) "
                     f"{accion} ON UPDATE CASCADE;")
            L.append("")
        total_fks += len(set(fks_mod))
        (OUT / "20_claves").mkdir(parents=True, exist_ok=True)
        (OUT / "20_claves" / f"{carpeta}.sql").write_text("\n".join(L), encoding="utf-8")

        # --- índices y únicos del módulo ---
        L = [f"-- Índices y restricciones de unicidad del módulo {k} — {MODULOS[k][0]}",
             "-- Generado por scripts/generar_ddl.py — no editar a mano.", ""]
        vistos = set()
        for tipo, tabla, cols in idx_mod:
            # PostgreSQL rechaza un índice único sobre una tabla particionada que
            # no incluya la clave de partición: no puede garantizar unicidad
            # global sin recorrer todas las particiones. Se agrega al final, de
            # modo que el índice siga sirviendo para buscar por las columnas
            # originales. La unicidad pasa a ser por partición; para las columnas
            # afectadas (secuencia BIGSERIAL, hash SHA-256) eso no la debilita en
            # la práctica, porque el generador ya garantiza valores irrepetibles.
            part = PARTICIONADAS.get(tabla)
            if tipo == "UQ" and part and part not in cols:
                cols = cols + [part]
            clave = (tipo, tabla, tuple(cols))
            if clave in vistos:
                continue
            vistos.add(clave)
            lista = ", ".join(cols)
            if tipo == "UQ":
                # `NULLS NOT DISTINCT` cuando alguna columna del compuesto es
                # opcional. Por omision PostgreSQL considera distintos dos nulos, asi
                # que un UNIQUE con una columna nula no impide el duplicado: es
                # exactamente el caso de `documento_identidad`, donde el lugar de
                # expedicion existe para el CI y no para un pasaporte — sin esto, dos
                # pasaportes con el mismo numero entraban los dos.
                # Solo en claves COMPUESTAS. En un unico de UNA columna opcional,
                # `NULLS NOT DISTINCT` significa «a lo sumo una fila sin ese dato», que
                # no es una regla de negocio de ningun caso: `pago.intento_pago_id` es
                # nulo en todo pago manual, y con el sufijo el segundo pago manual de la
                # historia era rechazado por duplicado. Con una sola columna opcional lo
                # correcto es el comportamiento por omision: a lo sumo uno por valor, y
                # los nulos no compiten entre si.
                opcional = len(cols) > 1 and any(c in OPCIONALES.get(tabla, set()) for c in cols)
                sufijo = " NULLS NOT DISTINCT" if opcional else ""
                if not opcional and len(cols) == 1 and cols[0] in OPCIONALES.get(tabla, set()):
                    # La deriva inversa (TEST, 2026-12-08): una version anterior de este generador le ponia
                    # `NULLS NOT DISTINCT` tambien al unico de UNA columna opcional, y `CREATE ... IF NOT
                    # EXISTS` nunca lo rehizo. En TEST 18 indices quedaron asi: `uq_usuario_correo` rechazaba la
                    # segunda cuenta sin correo (las cuentas de servicio) y `uq_pago_intento_pago_id` el segundo
                    # pago manual. Si el indice existe CON la marca, se borra y el CREATE de abajo lo rehace sin
                    # ella. Quitarla solo relaja la regla: el CREATE no puede fallar por los datos.
                    esquema = q(tabla).split(".", 1)[0]
                    nombre = ident("uq", tabla, *cols)
                    L.append("DO $nnd$ BEGIN")
                    L.append("  IF EXISTS (SELECT 1 FROM pg_index i JOIN pg_class c ON c.oid = i.indexrelid")
                    L.append("              JOIN pg_namespace n ON n.oid = c.relnamespace")
                    L.append(f"             WHERE n.nspname = '{esquema}' AND c.relname = '{nombre}'")
                    L.append("               AND i.indnullsnotdistinct) THEN")
                    L.append(f"    DROP INDEX {esquema}.{nombre};")
                    L.append("  END IF;")
                    L.append("END $nnd$;")
                if opcional:
                    # Base que ya existe (hallazgo H1 de R0 #620): `CREATE ... IF NOT EXISTS` no
                    # recrea un indice que nacio SIN `NULLS NOT DISTINCT` cuando una columna del
                    # compuesto paso despues a opcional (`instrumento_fondeo.usuario_id`, Ola 2), y
                    # la unicidad que el modelo declara no regia. Si el indice existe sin la marca,
                    # se borra para que el CREATE de abajo lo rehaga con ella. Si los datos ya
                    # violan la regla, el CREATE falla y la aplicacion se detiene: es lo correcto.
                    esquema = q(tabla).split(".", 1)[0]
                    nombre = ident("uq", tabla, *cols)
                    L.append("DO $nnd$ BEGIN")
                    L.append("  IF EXISTS (SELECT 1 FROM pg_index i JOIN pg_class c ON c.oid = i.indexrelid")
                    L.append("              JOIN pg_namespace n ON n.oid = c.relnamespace")
                    L.append(f"             WHERE n.nspname = '{esquema}' AND c.relname = '{nombre}'")
                    L.append("               AND NOT i.indnullsnotdistinct) THEN")
                    L.append(f"    DROP INDEX {esquema}.{nombre};")
                    L.append("  END IF;")
                    L.append("END $nnd$;")
                L.append(f"CREATE UNIQUE INDEX IF NOT EXISTS {ident('uq', tabla, *cols)}")
                L.append(f"  ON {q(tabla)} ({lista}){sufijo};")
            else:
                L.append(f"CREATE INDEX IF NOT EXISTS {ident('ix', tabla, *cols)}")
                L.append(f"  ON {q(tabla)} ({lista});")
            L.append("")
        total_indices += len(vistos)
        (OUT / "30_indices").mkdir(parents=True, exist_ok=True)
        (OUT / "30_indices" / f"{carpeta}.sql").write_text("\n".join(L), encoding="utf-8")

    escribir_base()
    escribir_esquemas()
    escribir_infra_mensajeria()
    escribir_indices_en_linea()
    escribir_infra_borradores()
    escribir_permisos_finales()
    escribir_append_only()
    if {(t.split('.', 1)[1], c) for t, c, _ in agregadas} != COLUMNAS_AGREGADAS | COLUMNAS_AGREGADAS_CON_DEFECTO:
        raise SystemExit("COLUMNAS_AGREGADAS nombra columnas que el modelo no tiene")
    escribir_columnas_agregadas(agregadas)
    escribir_convergencia(opcionales)
    escribir_correccion_gu17()
    escribir_correccion_r1014()
    escribir_correccion_topes_de_publicidad()
    escribir_correccion_compra_pieza()
    escribir_correccion_semillas_repetidas()
    escribir_correccion_entrega_pagada()
    escribir_correccion_ordenes_de_cobro_vivas()
    escribir_migracion_h4s5m6()
    escribir_migracion_h4s3m3()
    escribir_contract_l2s1m2()
    escribir_contract_webhook_m16()
    escribir_contract_f2l4m01()
    escribir_contract_h3s8m3()
    escribir_contract_h5s1m3()
    escribir_contract_f2m3()
    escribir_contract_l3m08()
    escribir_orquestador(mods)

    # El catálogo de restricciones se extrae de docs/Restricciones.md: se
    # regenera acá para que una sola corrida deje sql/ completo y aplicable.
    import extraer_sql
    if extraer_sql.main() != 0:
        return 1

    # Las semillas viven en infra/seeders/*.json y se emiten como SQL aplicable.
    import generar_semillas
    generar_semillas.main()

    print(f"sql/ generado: {total_tablas} tablas · {total_fks} claves foráneas · "
          f"{total_indices} índices · {total_checks} CHECK")
    if pendientes:
        print(f"\nPENDIENTES ({len(pendientes)}):")
        for p in sorted(set(pendientes)):
            print(f"  - {p}")
        return 1
    print("Sin pendientes a nivel de datos.")
    return 0


def escribir_base():
    base = OUT / "00_base"
    base.mkdir(parents=True, exist_ok=True)

    (base / "00_extensiones.sql").write_text("""-- Extensiones requeridas por el esquema
-- pgcrypto  : gen_random_uuid() y digest() para las cadenas de hash
-- btree_gist: restricciones EXCLUDE que combinan igualdad y rangos (vigencias)
CREATE EXTENSION IF NOT EXISTS pgcrypto;
CREATE EXTENSION IF NOT EXISTS btree_gist;
""", encoding="utf-8")

    (base / "01_roles.sql").write_text("""-- Roles de base de datos
-- La segregación de privilegios es parte del cumplimiento: el rol de la
-- aplicación no puede editar tablas append-only ni catálogos regulatorios.
DO $$
BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'rol_aplicacion') THEN
    CREATE ROLE rol_aplicacion NOLOGIN;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'rol_backoffice') THEN
    CREATE ROLE rol_backoffice NOLOGIN;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'rol_cumplimiento') THEN
    CREATE ROLE rol_cumplimiento NOLOGIN;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'rol_auditor') THEN
    CREATE ROLE rol_auditor NOLOGIN;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'rol_migracion') THEN
    CREATE ROLE rol_migracion NOLOGIN;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'rol_alarmas') THEN
    CREATE ROLE rol_alarmas NOLOGIN;
  END IF;
END $$;
""", encoding="utf-8")


def escribir_esquemas():
    """Un esquema y un rol por servicio (ADR-017).

    La frontera entre servicios NO es una convencion de nombres: es el GRANT.
    Un servicio no puede leer las tablas de otro porque no tiene permiso, y
    ademas jOOQ no le genero las clases. El aislamiento no depende de que nadie
    escriba el JOIN: depende de que el JOIN falle.
    """
    esquemas = sorted(set(ESQUEMA.values())) + [ESQUEMA_CATALOGO, ESQUEMA_COMUN]

    L = ["-- Esquemas y roles de servicio — un esquema y un rol por servicio.",
         "-- Generado por scripts/generar_ddl.py — no editar a mano.",
         "--",
         "-- ADR-017: se parte el DESPLIEGUE, no el modelo. Las claves foraneas",
         "-- entre esquemas se conservan porque todo vive en el mismo cluster.",
         ""]

    L.append("-- 1) Esquemas")
    for e in esquemas:
        L.append(f"CREATE SCHEMA IF NOT EXISTS {e};")
    L.append("")

    L.append("-- 2) Un rol por servicio, sin login por defecto (lo da el despliegue)")
    L.append("DO $$")
    L.append("BEGIN")
    for e in sorted(set(ESQUEMA.values())):
        r = rol_de(e)
        L.append(f"  IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = '{r}') THEN")
        L.append(f"    CREATE ROLE {r} NOLOGIN;")
        L.append("  END IF;")
    L.append("END $$;")
    L.append("")

    L.append("-- 3) Cada rol ve SU esquema y el catalogo. Nada mas.")
    L.append("--    Un SELECT cruzado entre servicios devuelve permiso denegado,")
    L.append("--    y hay una prueba por par que lo comprueba (barrido 15).")
    for e in sorted(set(ESQUEMA.values())):
        r = rol_de(e)
        L += [f"GRANT USAGE ON SCHEMA {e} TO {r};",
              f"ALTER DEFAULT PRIVILEGES IN SCHEMA {e}",
              f"  GRANT SELECT, INSERT, UPDATE ON TABLES TO {r};",
              f"-- Una columna con DEFAULT nextval() falla con 'permission denied for sequence'",
              f"-- si el rol no puede usar la secuencia: sin esto no se registra un movimiento.",
              f"ALTER DEFAULT PRIVILEGES IN SCHEMA {e}",
              f"  GRANT USAGE ON SEQUENCES TO {r};",
              f"GRANT USAGE ON SCHEMA {ESQUEMA_CATALOGO} TO {r};",
              f"ALTER DEFAULT PRIVILEGES IN SCHEMA {ESQUEMA_CATALOGO}",
              f"  GRANT SELECT ON TABLES TO {r};",
              f"-- outbox y bitacoras: INSERTA, y nada mas. No lee el rastro ajeno.",
              f"GRANT USAGE ON SCHEMA {ESQUEMA_COMUN} TO {r};",
              f"ALTER DEFAULT PRIVILEGES IN SCHEMA {ESQUEMA_COMUN}",
              f"  GRANT INSERT ON TABLES TO {r};",
              f"ALTER DEFAULT PRIVILEGES IN SCHEMA {ESQUEMA_COMUN}",
              f"  GRANT USAGE ON SEQUENCES TO {r};",
              f"-- Las politicas de fila se escriben FOR ALL TO rol_aplicacion",
              f"-- (sql/40_reglas). Sin esta membresia no le aplican a {r}, y una",
              f"-- politica que no aplica no protege: la tabla queda abierta o",
              f"-- cerrada por accidente, nunca por diseno. rol_aplicacion no otorga",
              f"-- ningun privilegio propio; es la marca que hace aplicar RLS.",
              f"GRANT rol_aplicacion TO {r};",
              f"-- Las funciones de regla viven en `aportes`: sin USAGE sobre ese esquema un trigger no",
              f"-- puede llamar a sus funciones hermanas ni a digest(). USAGE no da acceso a ninguna",
              f"-- tabla: los privilegios de tabla de arriba siguen siendo solo del esquema propio.",
              f"GRANT USAGE ON SCHEMA aportes TO {r};", ""]

    L.append("-- 4) search_path por rol: cada servicio ve SU esquema y el catalogo.")
    L.append("--    Refuerza el GRANT: una consulta a una tabla ajena no solo es")
    L.append("--    denegada, es que el nombre ni siquiera resuelve.")
    for e in sorted(set(ESQUEMA.values())):
        L.append(f"ALTER ROLE {rol_de(e)} SET search_path TO {e}, {ESQUEMA_CATALOGO}, {ESQUEMA_COMUN};")
    L.append("")
    L.append("--    La migracion y la auditoria ven todo: aplican el esquema y")
    L.append("--    reportan sobre el sistema entero.")
    todos = ", ".join(esquemas)
    L.append(f"ALTER ROLE rol_migracion SET search_path TO {todos}, public;")
    L.append(f"ALTER ROLE rol_auditor   SET search_path TO {todos}, public;")
    L.append("")

    L.append("-- 5) Migracion y auditoria")
    L.append("--    rol_migracion crea; rol_auditor lee todo pero NO escribe nada.")
    for e in esquemas:
        L.append(f"GRANT ALL ON SCHEMA {e} TO rol_migracion;")
    for e in esquemas:
        L += [f"GRANT USAGE ON SCHEMA {e} TO rol_auditor;",
              f"ALTER DEFAULT PRIVILEGES IN SCHEMA {e} GRANT SELECT ON TABLES TO rol_auditor;"]
    L.append("")

    L.append("-- 6) El catalogo solo lo escribe la migracion, al sembrar.")
    L.append(f"ALTER DEFAULT PRIVILEGES IN SCHEMA {ESQUEMA_CATALOGO}")
    L.append("  GRANT INSERT, UPDATE ON TABLES TO rol_migracion;")
    L.append("")
    L.append(LOGIN_DE_DESARROLLO)

    (OUT / "00_base" / "02_esquemas.sql").write_text("\n".join(L), encoding="utf-8")


LOGIN_DE_DESARROLLO = """-- 7) SOLO EN DESARROLLO: que los roles de servicio puedan conectarse.
--
-- Los catorce `svc_*` nacen NOLOGIN, que es lo correcto: en un despliegue real la
-- credencial la entrega el gestor de secretos y nunca vive en un archivo del
-- repositorio. Pero en la maquina de desarrollo eso dejaba a los catorce servicios
-- sin poder abrir una sola conexion —PgBouncer respondia «no such user» y cada
-- peticion moria en 500—, asi que el stack local no servia para nada.
--
-- Solo corre sobre una base marcada `app.entorno = 'dev'`, la misma guarda que
-- protege las semillas de prueba, y solo si `app.clave_dev` esta puesta: la pone
-- despliegue/compose/init/00-arranque.sql, que en produccion no existe.
DO $desarrollo$
DECLARE
  rol   text;
  clave text := nullif(current_setting('app.clave_dev', true), '');
BEGIN
  IF current_setting('app.entorno', true) IS DISTINCT FROM 'dev' THEN
    RETURN;
  END IF;
  IF clave IS NULL THEN
    -- Sin clave NO se toca nada: un `PASSWORD NULL` deja al rol conectandose sin
    -- credencial, que es peor que dejarlo NOLOGIN.
    RAISE NOTICE 'Entorno dev sin app.clave_dev: los roles svc_* siguen NOLOGIN.';
    RETURN;
  END IF;
  FOR rol IN SELECT rolname FROM pg_roles WHERE rolname LIKE 'svc\\_%' LOOP
    EXECUTE format('ALTER ROLE %I LOGIN PASSWORD %L', rol, clave);
  END LOOP;
  RAISE NOTICE 'Entorno dev: los roles svc_* pueden iniciar sesion.';
END $desarrollo$;
"""

# B-08 · DELETE por tabla, con dueño y motivo. Por defecto un svc_* NO borra (SELECT/INSERT/UPDATE de
# arriba): el DELETE se da tabla por tabla y solo cuando la fila no es un registro que haya que conservar.
#   - cola técnica o tabla de enlace sin datos propios -> entra acá;
#   - append-only, auditoría (regla 91.1.3), documento con plazo de conservación (R-AUD-08) o historia que explica
#     una decisión (puntaje) -> NUNCA: se rediseña con vigencia o contra-asiento. El generador aborta si una tabla
#     de acá está en APPEND_ONLY o en NO_BORRABLES.
# kyc.borrador_onboarding ya recibe su DELETE junto a su DDL (escribir_infra_borradores).
#
# NO_BORRABLES: lo que NUNCA entra en BORRABLES aunque no sea append-only, porque hay que conservarlo o porque su
# borrado destruye una explicación (R9-03). El guardia lo verifica junto con APPEND_ONLY. Cada una con su motivo
# (docs/trabajo/2026-12-01-ejec9-grant-delete/REPORTE.md).
NO_BORRABLES = {
    "beneficiario_final": "declaración de debida diligencia: R-AUD-08 (Ley 393, 10 años); se rediseña con vigencia",
    "declaracion_pep": "declaración de debida diligencia: R-AUD-08",
    "factor_mfa": "factor de autenticación: se desactiva, no se borra (el DELETE de CU-04 se quita por código)",
    "puntaje_reputacion": "R-REP-02/CU-71: el recálculo cierra la vigencia; el anterior explica el orden de cobro",
    "rol_permiso": "D3 (Pablo, 2026-12-08): revocar un permiso cierra su vigencia (`vigente_hasta`), nunca se borra la fila",
}
BORRABLES = {
    # tabla: (esquema, quién la borra, por qué no hay nada que conservar)
    "cola_envio": ("notificaciones", "EnvioRepositorio.sacarDeLaCola/aColaMuerta (CU-83)",
                   "cola técnica: el envío queda en envio_notificacion y el agotado en cola_muerta"),
    "sesion_error_cliente": ("auditoria", "ErroresDeClienteRepositorio.olvidarSesiones (CU-189)",
                             "detalle técnico con plazo de conservación; el total queda en grupo_error_cliente"),
    "tablero": ("auditoria", "TableroRepositorio.borrar (CU-240)",
                "preferencia de pantalla: sin valores ni permisos; lo compartido queda en bitacora_evento"),
    "tarjeta_de_tablero": ("auditoria", "TableroRepositorio.cambiar/borrar (CU-240)",
                           "que indicadores muestra un tablero: se reemplazan enteros al guardarlo"),
    "area_de_tablero": ("auditoria", "TableroRepositorio.compartir/borrar (CU-241)",
                        "cada cambio de areas queda en bitacora_evento"),
    "reaccion_chat": ("conversaciones", "ReaccionRepositorio.quitar (CU-154)",
                      "quien reaccionó quita la suya; que la puso y la quitó queda en evento_conversacion"),
}


# Catálogos que el servicio lee y solo cambia la siembra: quien tiene que cumplir la regla no puede apagarla.
SOLO_LECTURA = {
    "par_incompatible": "ADR-095: el servicio no puede apagar la segregación de funciones que lo controla (R-SEG-21)",
}


def _revocaciones_de_escritura():
    """REVOKE INSERT, UPDATE de SOLO_LECTURA. Aborta si la tabla no está en el modelo."""
    L = ["-- ADR-095 · SOLO_LECTURA: el servicio los lee; los cambia la siembra."]
    for tabla, motivo in sorted(SOLO_LECTURA.items()):
        if tabla not in TABLA_ESQUEMA:
            raise SystemExit(f"SOLO_LECTURA: {tabla} no existe en el modelo")
        e = TABLA_ESQUEMA[tabla]
        L.append(f"REVOKE INSERT, UPDATE ON {e}.{tabla} FROM {rol_de(e)};  -- {motivo}")
    return L


def _grants_de_borrado():
    """GRANT DELETE de BORRABLES. Aborta si una tabla es append-only o no está en el modelo."""
    L = ["-- B-08 · DELETE tabla por tabla (BORRABLES en scripts/generar_ddl.py). Ninguna es append-only:",
         "--   el generador lo verifica. RLS sigue mandando donde la tabla la tiene."]
    for tabla in sorted(NO_BORRABLES):
        if tabla not in TABLA_ESQUEMA:
            raise SystemExit(f"NO_BORRABLES: {tabla} no existe en el modelo")
    # Explícito y no solo «por omisión»: una base que alguna vez recibió el DELETE lo pierde al reaplicar.
    L.append("-- NO_BORRABLES: el DELETE se revoca de forma explícita (converge una base que lo tuvo).")
    for tabla, motivo in sorted(NO_BORRABLES.items()):
        e = TABLA_ESQUEMA[tabla]
        L.append(f"REVOKE DELETE ON {e}.{tabla} FROM {rol_de(e)};  -- {motivo}")
    for tabla, (esquema, quien, motivo) in sorted(BORRABLES.items()):
        if tabla in APPEND_ONLY:
            raise SystemExit(f"BORRABLES: {tabla} es append-only (regla 91.1.3): no se le da DELETE")
        if tabla in NO_BORRABLES:
            raise SystemExit(f"BORRABLES: {tabla} no se borra nunca ({NO_BORRABLES[tabla]})")
        if TABLA_ESQUEMA.get(tabla) != esquema:
            raise SystemExit(f"BORRABLES: {esquema}.{tabla} no existe en el modelo "
                             f"(esquema real: {TABLA_ESQUEMA.get(tabla)})")
        L.append(f"-- {quien}: {motivo}.")
        L.append(f"GRANT DELETE ON {esquema}.{tabla} TO {rol_de(esquema)};")
    L.append("")
    return L


def escribir_permisos_finales():
    """GRANT sobre las tablas YA creadas.

    ALTER DEFAULT PRIVILEGES solo alcanza a lo que se cree despues, asi que hace
    falta un pase explicito al final. Se aplica tras las tablas, y es el que hace
    cumplir el invariante 11.
    """
    esquemas = sorted(set(ESQUEMA.values())) + [ESQUEMA_CATALOGO, ESQUEMA_COMUN]
    L = ["-- Permisos sobre las tablas ya creadas (invariante 11).",
         "-- Generado por scripts/generar_ddl.py — no editar a mano.",
         "--",
         "-- Se aplica DESPUES de crear las tablas: ALTER DEFAULT PRIVILEGES solo",
         "-- cubre lo que se cree a partir de entonces.",
         ""]
    for e in sorted(set(ESQUEMA.values())):
        r = rol_de(e)
        L += [f"GRANT SELECT, INSERT, UPDATE ON ALL TABLES IN SCHEMA {e} TO {r};",
              f"GRANT SELECT ON ALL TABLES IN SCHEMA {ESQUEMA_CATALOGO} TO {r};",
              f"GRANT INSERT ON ALL TABLES IN SCHEMA {ESQUEMA_COMUN} TO {r};",
              f"GRANT USAGE ON ALL SEQUENCES IN SCHEMA {e} TO {r};",
              f"GRANT USAGE ON ALL SEQUENCES IN SCHEMA {ESQUEMA_COMUN} TO {r};"]
    L.append("")
    L.append("-- Lectura de las bitacoras compartidas: ademas de rol_auditor, solo el servicio que existe para")
    L.append("-- consultarlas (modelo.py -> COMPARTIDAS_LECTURA). Los demas svc_* siguen sin leer el rastro ajeno.")
    for tabla, duenio in sorted(COMPARTIDAS_LECTURA.items()):
        L.append(f"GRANT SELECT ON {ESQUEMA_COMUN}.{tabla} TO {rol_de(duenio)};")
    L.append("")
    L += _grants_de_reportes()
    L += _grants_de_alarmas()
    for e in esquemas:
        L.append(f"GRANT SELECT ON ALL TABLES IN SCHEMA {e} TO rol_auditor;")
    L.append("")
    L.append("-- Append-only: ni el rol dueño puede editar. La base rechaza; el")
    L.append("-- analisis estatico solo adelanta el fallo (invariante 5).")
    for tabla in sorted(APPEND_ONLY):
        if tabla not in TABLA_ESQUEMA:
            continue
        e = TABLA_ESQUEMA[tabla]
        if e == ESQUEMA_COMUN:
            # el outbox y las bitacoras no tienen un unico dueño: se revoca a todos
            for otro in sorted(set(ESQUEMA.values())):
                L.append(f"REVOKE UPDATE, DELETE ON {e}.{tabla} FROM {rol_de(otro)};")
        else:
            L.append(f"REVOKE UPDATE, DELETE ON {e}.{tabla} FROM {rol_de(e)};")
    L.append("")
    L += ["-- R-CTB-22 · ningun servicio escribe el plan de cuentas: el saldo lo suma el trigger, con el dueño. Queda UPDATE sobre",
          "--   el nombre porque sin permiso sobre alguna columna no se puede bloquear la fila, y CU-24 la bloquea.",
          "REVOKE INSERT, UPDATE ON nucleo_financiero.cuenta_contable FROM svc_nucleo_financiero;",
          "GRANT UPDATE (nombre) ON nucleo_financiero.cuenta_contable TO svc_nucleo_financiero;",
          "-- R-CTB-26 · los pasos de un caso los escribe la base (tg_caso_contable_paso); el servicio no puede inventar uno.",
          "REVOKE INSERT ON nucleo_financiero.paso_caso_contable FROM svc_nucleo_financiero;",
          ""]
    L += _grants_de_borrado()
    L += _revocaciones_de_escritura()
    L.append("-- ADR-029 · catalogo: lo lee todo el mundo (SELECT ya otorgado), pero")
    L.append("--   la escritura en caliente la tiene solo el servicio dueño del ciclo")
    L.append("--   administrativo. El resto de svc_* no puede cambiar un parametro.")
    for tabla, dueño in sorted(CATALOGO_ESCRITOR.items()):
        L.append(f"GRANT INSERT, UPDATE ON {ESQUEMA_CATALOGO}.{tabla} TO {rol_de(dueño)};")
    L.append("")
    L.append("-- ADR-027 · outbox por esquema: el svc_* dueño publica su propio")
    L.append("--   outbox, pero el payload es inmutable. UPDATE SOLO sobre las")
    L.append("--   columnas de estado; evento_consumido no se edita nunca.")
    cols_estado = ", ".join(INFRA_MENSAJERIA["evento_dominio"])
    for e in esquemas_de_servicio():
        r = rol_de(e)
        L += [f"REVOKE UPDATE ON {e}.evento_dominio FROM {r};",
              f"GRANT UPDATE ({cols_estado}) ON {e}.evento_dominio TO {r};",
              f"REVOKE UPDATE ON {e}.evento_consumido FROM {r};",
              f"REVOKE UPDATE ON {e}.evento_apartado FROM {r};",
              f"GRANT UPDATE ({', '.join(INFRA_MENSAJERIA['evento_apartado'])}) ON {e}.evento_apartado TO {r};"]
        if e in ESQUEMAS_CON_ATRASADOS:
            L += [f"REVOKE UPDATE ON {e}.corrida_de_atrasados FROM {r};",
                  f"GRANT UPDATE ({', '.join(INFRA_ATRASADOS['corrida_de_atrasados'])}) ON {e}.corrida_de_atrasados TO {r};"]
    L.append("")
    L += ["-- H4.S5.M6 · mientras las tablas AML viejas sigan en `auditoria` (entre el migrate y el contract), su",
          "--   rol dueño ya no las escribe: el dato vive en `cumplimiento`, y una escritura en la vieja se perderia",
          "--   en el contract (F-1 de REV-I7). Solo lectura. Sobre una base nueva o ya contraida no hace nada.",
          "DO $h4s5m6r$",
          "DECLARE t TEXT;",
          "BEGIN",
          f"  FOREACH t IN ARRAY ARRAY[{', '.join(repr(x) for x in MUDANZA_H4S5M6)}] LOOP",
          f"    IF to_regclass(format('{MUDANZA_H4S5M6_ORIGEN}.%I', t)) IS NOT NULL THEN",
          f"      EXECUTE format('REVOKE INSERT, UPDATE, DELETE ON {MUDANZA_H4S5M6_ORIGEN}.%I FROM {rol_de(MUDANZA_H4S5M6_ORIGEN)}', t);",
          "    END IF;",
          "  END LOOP;",
          "END $h4s5m6r$;",
          ""]
    L.append("-- rol_auditor no escribe en ningun lado, nunca.")
    for e in esquemas:
        L.append(f"REVOKE INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA {e} FROM rol_auditor;")
    L.append("")
    L += ["-- Las funciones de regla fijan su propio search_path. Viven todas en `aportes`, y una",
          "-- funcion sin `SET search_path` resuelve los nombres con el de QUIEN LA DISPARA: con el",
          "-- de un svc_* (su esquema, catalogo y comun) no encontraba ni las funciones hermanas ni",
          "-- digest() de pgcrypto, y ningun movimiento del libro se podia registrar. Fijarlo es",
          "-- ademas la defensa estandar contra el secuestro de search_path.",
          "DO $busqueda$",
          "DECLARE f RECORD; v_ruta TEXT;",
          "BEGIN",
          "  -- pg_temp va escrito y al final: el orden de busqueda queda completo y a la vista.",
          "  SELECT string_agg(quote_ident(nspname), ', ' ORDER BY nspname) || ', pg_temp' INTO v_ruta",
          "    FROM pg_namespace WHERE nspname !~ '^pg_' AND nspname <> 'information_schema';",
          "  FOR f IN SELECT p.oid::regprocedure AS fn, p.proname AS nombre FROM pg_proc p",
          "             JOIN pg_namespace n ON n.oid = p.pronamespace",
          "            WHERE n.nspname = 'aportes' AND p.prokind = 'f' LOOP",
          "    EXECUTE format('ALTER FUNCTION %s SET search_path = %s', f.fn, v_ruta);",
          "    -- Las reglas cruzan esquemas a proposito (un movimiento de billetera dispara el registro",
          "    -- UIF; crear un grupo valida el contrato del organizador) y el rol que las dispara no",
          "    -- tiene acceso a esas tablas por diseño (invariante 11). Corren con los privilegios del",
          "    -- dueño, con el search_path de arriba fijo. Las fn_seg_* de las politicas de fila NO:",
          "    -- esas leen el contexto de quien consulta.",
          "    IF f.nombre !~ '^fn_seg_' THEN",
          "      EXECUTE format('ALTER FUNCTION %s SECURITY DEFINER', f.fn);",
          "    END IF;",
          "  END LOOP;",
          "  -- Lo mismo para toda otra funcion que sea SECURITY DEFINER o traiga su propio orden. Las de una extension no se tocan.",
          "  FOR f IN SELECT p.oid::regprocedure AS fn, (SELECT substr(c, 13) FROM unnest(p.proconfig) c WHERE c LIKE 'search_path=%') AS propia",
          "             FROM pg_proc p JOIN pg_namespace n ON n.oid = p.pronamespace",
          "            WHERE (p.prosecdef OR EXISTS (SELECT 1 FROM unnest(p.proconfig) c WHERE c LIKE 'search_path=%')) AND n.nspname !~ '^pg_' AND n.nspname NOT IN ('aportes', 'information_schema')",
          "              AND NOT EXISTS (SELECT 1 FROM pg_depend d WHERE d.objid = p.oid AND d.deptype = 'e') LOOP",
          "    CONTINUE WHEN f.propia ~ '(^|, )pg_temp$';",
          "    EXECUTE format('ALTER FUNCTION %s SET search_path = %s', f.fn,",
          "                   coalesce((SELECT string_agg(parte, ', ' ORDER BY n) FROM unnest(string_to_array(f.propia, ', ')) WITH ORDINALITY u(parte, n)",
          "                              WHERE parte <> 'pg_temp') || ', pg_temp', v_ruta));",
          "  END LOOP;",
          "END $busqueda$;",
          "",
          "-- Los roles de servicio no crean objetos propios en la base, tampoco temporales. Quien aplica el esquema si.",
          "DO $crear$",
          "BEGIN",
          "  EXECUTE format('GRANT TEMPORARY ON DATABASE %I TO %I', current_database(), current_user);",
          "  EXECUTE format('REVOKE TEMPORARY ON DATABASE %I FROM PUBLIC', current_database());",
          "  REVOKE CREATE ON SCHEMA public FROM PUBLIC;",
          "END $crear$;",
          ""]
    (OUT / "00_base" / "03_permisos.sql").write_text("\n".join(L), encoding="utf-8")


def _grants_de_reportes():
    """L13 · SELECT por columna para los reportes de CU-58 (modelo.py -> LECTURA_DE_REPORTES).

    Solo lectura y solo las columnas enumeradas: el lector no ve el resto de la tabla, y el RLS
    de rol_aplicacion sigue rigiendo sobre las filas.
    """
    r = rol_de(LECTOR_DE_REPORTES)
    L = ["-- L13 · Lectura para los reportes de CU-58: SELECT por columna, enumerado en",
         "--   modelo.py -> LECTURA_DE_REPORTES. El RLS de rol_aplicacion sigue rigiendo."]
    for e in sorted({clave.split(".")[0] for clave in LECTURA_DE_REPORTES}):
        L.append(f"GRANT USAGE ON SCHEMA {e} TO {r};")
    for clave, columnas in sorted(LECTURA_DE_REPORTES.items()):
        L.append(f"GRANT SELECT ({', '.join(columnas)}) ON {clave} TO {r};")
    L.append("")
    return L


def _grants_de_alarmas():
    """E6 · SELECT por columna para el evaluador de alarmas (modelo.py -> LECTURA_DE_ALARMAS y el outbox)."""
    L = ["-- E6 · Lectura del evaluador de alarmas: SELECT por columna, enumerado en",
         "--   modelo.py -> LECTURA_DE_ALARMAS, y el estado del outbox de cada servicio. No escribe nada."]
    columnas = {**LECTURA_DE_ALARMAS,
                **{f"{e}.evento_dominio": LECTURA_DEL_OUTBOX_PARA_ALARMAS for e in esquemas_de_servicio()}}
    for e in sorted({clave.split(".")[0] for clave in columnas}):
        L.append(f"GRANT USAGE ON SCHEMA {e} TO {LECTOR_DE_ALARMAS};")
    for clave, cols in sorted(columnas.items()):
        L.append(f"GRANT SELECT ({', '.join(cols)}) ON {clave} TO {LECTOR_DE_ALARMAS};")
    L.append("")
    return L


def _indice_por_agregado(esquema, en_linea):
    """El indice de los avisos sin salir de cada caso. Una sola definicion para la base nueva y para la que ya tiene datos."""
    return (f"CREATE INDEX {en_linea}IF NOT EXISTS {ident('ix', esquema, 'evtdom', 'agregado')}"
            f" ON {esquema}.evento_dominio (agregado_id, ocurrido_en, id)"
            " WHERE estado IN ('PENDIENTE', 'TOMADO', 'FALLIDO');")


def escribir_indices_en_linea():
    """Indices nuevos sobre tablas con trafico: CONCURRENTLY no puede ir en la transaccion de aplicar.sql.

    Lo corre `despliegue/aplicar-esquema.sh` ANTES de aplicar.sql. En una base nueva no hace nada (las tablas no
    existen todavia) y el mismo indice lo crea mensajeria.sql sobre la tabla vacia.
    """
    L = ["-- Indices que se crean SIN bloquear las escrituras, sobre una base que ya tiene datos.",
         "-- Generado por scripts/generar_ddl.py — no editar a mano.",
         "-- Va fuera de cualquier transaccion (psql sin -1): CREATE INDEX CONCURRENTLY no la admite.",
         "-- Un intento cortado deja el indice invalido, que ocupa el nombre y no sirve: se borra y se rehace.",
         "\\set ON_ERROR_STOP on",
         ""]
    for e in esquemas_de_servicio():
        nombre = ident('ix', e, 'evtdom', 'agregado')
        L += [f"SELECT 'DROP INDEX CONCURRENTLY {e}.{nombre}' FROM pg_index",
              f" WHERE indexrelid = to_regclass('{e}.{nombre}') AND NOT indisvalid \\gexec",
              f"SELECT $crear${_indice_por_agregado(e, 'CONCURRENTLY ').rstrip(';')}$crear$",
              f" WHERE to_regclass('{e}.evento_dominio') IS NOT NULL AND to_regclass('{e}.{nombre}') IS NULL \\gexec",
              ""]
    (OUT / "15_infra" / "indices_en_linea.sql").write_text("\n".join(L), encoding="utf-8")


def _ddl_infra(esquema, tabla):
    """DDL de una tabla de infraestructura de mensajeria en un esquema (ADR-027).

    No viven en ningun .puml: son plantilla, iguales en todo servicio. El cuerpo
    es literal a proposito — no hay decision de modelado que parsear.
    """
    q = f"{esquema}.{tabla}"
    if tabla == "evento_dominio":
        return [
            f"-- Outbox del servicio: se escribe en la MISMA transaccion del caso",
            f"-- de uso; el relevo lo publica (UPDATE de estado, ADR-027/018).",
            f"CREATE TABLE IF NOT EXISTS {q} (",
            "  id                  UUID        PRIMARY KEY DEFAULT gen_random_uuid(),",
            "  tipo                VARCHAR(60) NOT NULL,",
            "  version             VARCHAR(10) NOT NULL DEFAULT '1',",
            "  agregado            VARCHAR(40) NOT NULL,",
            "  agregado_id         UUID        NOT NULL,",
            "  payload             JSONB       NOT NULL,",
            "  metadatos           JSONB       NOT NULL DEFAULT '{}'::jsonb,",
            "  correlation_id      UUID        NOT NULL,",
            "  causation_id        UUID,",
            "  ocurrido_en         TIMESTAMPTZ NOT NULL DEFAULT now(),",
            "  publicado_en        TIMESTAMPTZ,",
            "  estado              VARCHAR(15) NOT NULL DEFAULT 'PENDIENTE'",
            f"    CONSTRAINT {ident('ck', esquema, 'evtdom', 'estado')}",
            "    CHECK (estado IN ('PENDIENTE', 'TOMADO', 'PUBLICADO', 'FALLIDO', 'APARTADO')),",
            "  intentos            SMALLINT    NOT NULL DEFAULT 0,",
            "  -- H2.S3.M1: tomar-publicar-marcar en transacciones cortas, sin la red",
            "  -- adentro (ADR-018). tomado_en/tomado_por identifican QUE relevo tomo la",
            "  -- fila (recuperacion de un TOMADO huerfano si el proceso muere entre las",
            "  -- dos transacciones cortas); ultimo_error y proximo_intento_en son el",
            "  -- backoff exponencial con jitter (Q-02: base PT1S, tope PT5M, +-20 por",
            "  -- ciento), config en aportaya.outbox.*, nunca literal en el codigo.",
            "  tomado_en           TIMESTAMPTZ,",
            "  tomado_por          VARCHAR(100),",
            "  ultimo_error        TEXT,",
            "  proximo_intento_en  TIMESTAMPTZ",
            ");",
            f"-- Evolucion (#20): una base creada antes de tomar-publicar-marcar tiene la",
            f"-- tabla sin estas columnas y con el CHECK sin 'TOMADO', y el CREATE de",
            f"-- arriba la saltea. Aditivo e idempotente: columnas nulables y un CHECK",
            f"-- que solo se amplia, asi que ninguna fila existente queda invalida.",
            f"ALTER TABLE {q}",
            "  ADD COLUMN IF NOT EXISTS tomado_en           TIMESTAMPTZ,",
            "  ADD COLUMN IF NOT EXISTS tomado_por          VARCHAR(100),",
            "  ADD COLUMN IF NOT EXISTS ultimo_error        TEXT,",
            "  ADD COLUMN IF NOT EXISTS proximo_intento_en  TIMESTAMPTZ,",
            f"  DROP CONSTRAINT IF EXISTS {ident('ck', esquema, 'evtdom', 'estado')},",
            f"  ADD CONSTRAINT {ident('ck', esquema, 'evtdom', 'estado')}",
            "    CHECK (estado IN ('PENDIENTE', 'TOMADO', 'PUBLICADO', 'FALLIDO', 'APARTADO'));",
            f"-- Indice parcial de despacho: el relevo solo mira lo PENDIENTE listo para",
            f"-- reintentar (proximo_intento_en nulo o ya paso).",
            f"CREATE INDEX IF NOT EXISTS {ident('ix', esquema, 'evtdom', 'despacho')}",
            f"  ON {q} (ocurrido_en) WHERE estado = 'PENDIENTE';",
            f"-- Recuperacion de un TOMADO huerfano (el relevo que lo tomo murio antes",
            f"-- de marcar PUBLICADO/backoff): el siguiente relevo lo vuelve a tomar.",
            f"CREATE INDEX IF NOT EXISTS {ident('ix', esquema, 'evtdom', 'tomado')}",
            f"  ON {q} (tomado_en) WHERE estado = 'TOMADO';",
            f"-- Lo que un caso tiene sin salir (166): el relevo no publica un aviso si otro anterior",
            f"-- del mismo agregado espera. En una base con datos ya lo creo, sin bloquear,",
            f"-- 15_infra/indices_en_linea.sql (corre antes, fuera de la transaccion).",
            _indice_por_agregado(esquema, ""),
            f"COMMENT ON TABLE {q} IS 'Outbox transaccional del servicio (ADR-027).';",
            "",
        ]
    if tabla == "evento_apartado":
        return [
            f"-- 166 · aviso que no se podia publicar y se aparto a mano: motivo y DOS personas distintas.",
            f"CREATE TABLE IF NOT EXISTS {q} (",
            "  id             UUID         NOT NULL DEFAULT gen_random_uuid(),",
            "  evento_id      UUID         NOT NULL,",
            "  motivo         VARCHAR(500) NOT NULL,",
            "  propuesto_por  VARCHAR(100) NOT NULL,",
            "  propuesto_en   TIMESTAMPTZ  NOT NULL DEFAULT now(),",
            "  confirmado_por VARCHAR(100),",
            "  confirmado_en  TIMESTAMPTZ,",
            "  vuelto_por     VARCHAR(100),",
            "  vuelto_en      TIMESTAMPTZ,",
            "  motivo_vuelta  VARCHAR(500),",
            f"  CONSTRAINT {ident('pk', esquema, 'evtapart')} PRIMARY KEY (id),",
            f"  CONSTRAINT {ident('fk', esquema, 'evtapart', 'evento')} FOREIGN KEY (evento_id) REFERENCES {esquema}.evento_dominio (id),",
            f"  CONSTRAINT {ident('ck', esquema, 'evtapart', 'motivo')} CHECK (length(btrim(motivo)) >= 10),",
            f"  CONSTRAINT {ident('ck', esquema, 'evtapart', 'propone')} CHECK (btrim(propuesto_por) <> ''),",
            f"  CONSTRAINT {ident('ck', esquema, 'evtapart', 'dos')} CHECK (lower(btrim(confirmado_por)) <> lower(btrim(propuesto_por))),",
            f"  CONSTRAINT {ident('ck', esquema, 'evtapart', 'confirma')} CHECK ((confirmado_por IS NULL) = (confirmado_en IS NULL)),",
            f"  CONSTRAINT {ident('ck', esquema, 'evtapart', 'vuelta')} CHECK ((vuelto_en IS NULL) = (vuelto_por IS NULL)",
            "    AND (vuelto_en IS NULL) = (motivo_vuelta IS NULL))",
            ");",
            f"CREATE UNIQUE INDEX IF NOT EXISTS {ident('uq', esquema, 'evtapart', 'abierto')}",
            f"  ON {q} (evento_id) WHERE vuelto_en IS NULL;",
            f"COMMENT ON TABLE {q} IS 'Avisos apartados a mano: quien propuso, quien confirmo, por que y si se deshizo (166).';",
            "",
        ]
    if tabla == "evento_consumido":
        return [
            f"-- Idempotencia de consumo: (id_evento, consumidor). Append-only de facto.",
            f"CREATE TABLE IF NOT EXISTS {q} (",
            "  id_evento    UUID        NOT NULL,",
            "  consumidor   VARCHAR(60) NOT NULL,",
            "  consumido_en TIMESTAMPTZ NOT NULL DEFAULT now(),",
            f"  CONSTRAINT {ident('pk', esquema, 'evtcons')} PRIMARY KEY (id_evento, consumidor)",
            ");",
            f"COMMENT ON TABLE {q} IS 'Marca de evento ya consumido, por consumidor (ADR-027).';",
            "",
        ]
    if tabla == "corrida_de_atrasados":
        return [
            f"-- Reenvio al mayor de hechos viejos que Kafka ya no guarda: quien, por que, cuantos y hasta donde llego.",
            f"CREATE TABLE IF NOT EXISTS {q} (",
            "  id                 UUID          NOT NULL DEFAULT gen_random_uuid(),",
            "  persona            VARCHAR(100)  NOT NULL,",
            "  motivo             VARCHAR(500)  NOT NULL,",
            "  tipos              VARCHAR(500)  NOT NULL,",
            "  desde              TIMESTAMPTZ   NOT NULL,",
            "  hasta              TIMESTAMPTZ   NOT NULL,",
            "  cantidad           INTEGER       NOT NULL,",
            "  publicados         INTEGER       NOT NULL DEFAULT 0,",
            "  ultimo_ocurrido_en TIMESTAMPTZ,",
            "  ultimo_evento      UUID,",
            "  iniciada_en        TIMESTAMPTZ   NOT NULL DEFAULT now(),",
            "  terminada_en       TIMESTAMPTZ,",
            f"  CONSTRAINT {ident('pk', esquema, 'corratr')} PRIMARY KEY (id),",
            f"  CONSTRAINT {ident('ck', esquema, 'corratr', 'persona')} CHECK (btrim(persona) <> ''),",
            f"  CONSTRAINT {ident('ck', esquema, 'corratr', 'motivo')} CHECK (length(btrim(motivo)) >= 10),",
            f"  CONSTRAINT {ident('ck', esquema, 'corratr', 'rango')} CHECK (desde < hasta),",
            f"  CONSTRAINT {ident('ck', esquema, 'corratr', 'cantidad')} CHECK (cantidad > 0 AND publicados BETWEEN 0 AND cantidad),",
            f"  CONSTRAINT {ident('ck', esquema, 'corratr', 'corte')} CHECK ((ultimo_evento IS NULL) = (ultimo_ocurrido_en IS NULL))",
            ");",
            f"COMMENT ON TABLE {q} IS 'Reenvios al mayor de hechos viejos que Kafka ya no guardaba.';",
            "",
        ]
    if tabla == "respuesta_idempotente":
        return [
            f"-- F1.L5.M09 · `Idempotency-Key` persistida: reserva, respuesta guardada y repeticion (plataforma/comun-web).",
            f"-- Misma forma que nucleo_financiero.respuesta_idempotente; sin FK a usuario (referencia logica, regla 98.1).",
            f"CREATE TABLE IF NOT EXISTS {q} (",
            "  id                 UUID         NOT NULL DEFAULT gen_random_uuid(),",
            "  usuario_id         UUID         NOT NULL,",
            "  operacion          VARCHAR(40)  NOT NULL,",
            "  clave_idempotencia VARCHAR(100) NOT NULL,",
            "  hash_solicitud     VARCHAR(64)  NOT NULL,",
            "  codigo_http        SMALLINT     NOT NULL,",
            "  cuerpo_respuesta   JSONB        NOT NULL,",
            "  registrada_en      TIMESTAMPTZ  NOT NULL DEFAULT now(),",
            "  expira_en          TIMESTAMPTZ  NOT NULL,",
            f"  CONSTRAINT {ident('pk', esquema, 'respidem')} PRIMARY KEY (id),",
            f"  CONSTRAINT {ident('ck', esquema, 'respidem', 'hash')} CHECK (length(hash_solicitud) = 64),",
            f"  CONSTRAINT {ident('ck', esquema, 'respidem', 'expira')} CHECK (expira_en > registrada_en),",
            f"  CONSTRAINT {ident('ck', esquema, 'respidem', 'http')} CHECK (codigo_http BETWEEN 100 AND 599)",
            ");",
            f"CREATE UNIQUE INDEX IF NOT EXISTS {ident('uq', esquema, 'respidem', 'identidad')}",
            f"  ON {q} (usuario_id, clave_idempotencia, operacion);",
            f"CREATE INDEX IF NOT EXISTS {ident('ix', esquema, 'respidem', 'expira')} ON {q} (expira_en);",
            f"COMMENT ON TABLE {q} IS 'Respuesta guardada de una mutacion con Idempotency-Key, por usuario, operacion y clave (regla 91.1.4).';",
            "",
        ]
    if tabla == "estado_saga":
        return [
            f"-- Estado de saga orquestada: se persiste el paso en la MISMA",
            f"-- transaccion que el efecto local; un @Scheduled barre las atascadas (ADR-028).",
            f"CREATE TABLE IF NOT EXISTS {q} (",
            "  id             UUID        PRIMARY KEY DEFAULT gen_random_uuid(),",
            "  tipo_saga      VARCHAR(60) NOT NULL,",
            "  clave_negocio  VARCHAR(120) NOT NULL,",
            "  paso           SMALLINT    NOT NULL DEFAULT 0,",
            "  estado         VARCHAR(15) NOT NULL DEFAULT 'INICIADA'",
            f"    CONSTRAINT {ident('ck', esquema, 'saga', 'estado')}",
            "    CHECK (estado IN ('INICIADA','EN_CURSO','COMPLETADA','COMPENSANDO','COMPENSADA','FALLIDA')),",
            "  datos          JSONB       NOT NULL DEFAULT '{}'::jsonb,",
            "  creado_en      TIMESTAMPTZ NOT NULL DEFAULT now(),",
            "  actualizado_en TIMESTAMPTZ NOT NULL DEFAULT now(),",
            f"  CONSTRAINT {ident('uq', esquema, 'saga', 'clave')} UNIQUE (tipo_saga, clave_negocio)",
            ");",
            f"CREATE INDEX IF NOT EXISTS {ident('ix', esquema, 'saga', 'pendiente')}",
            f"  ON {q} (actualizado_en) WHERE estado IN ('INICIADA','EN_CURSO','COMPENSANDO');",
            f"COMMENT ON TABLE {q} IS 'Estado de saga orquestada por este servicio (ADR-028).';",
            "",
        ]
    if tabla == "shedlock":
        return [
            f"-- ShedLock: un solo relevo/planificador activo entre replicas (ADR-018).",
            f"CREATE TABLE IF NOT EXISTS {q} (",
            "  name       VARCHAR(64)  PRIMARY KEY,",
            "  lock_until TIMESTAMPTZ  NOT NULL,",
            "  locked_at  TIMESTAMPTZ  NOT NULL,",
            "  locked_by  VARCHAR(255) NOT NULL",
            ");",
            f"COMMENT ON TABLE {q} IS 'Bloqueo de trabajos programados entre replicas (ADR-018).';",
            "",
        ]
    raise KeyError(f"tabla de infraestructura desconocida: {tabla}")


def escribir_infra_mensajeria():
    """ADR-027 · las cuatro tablas de infraestructura, por esquema de servicio.

    Plantilla, no entidad: no estan en ningun .puml. El outbox baja a cada
    esquema para que el relevo (SELECT ... FOR UPDATE SKIP LOCKED + UPDATE de
    estado) lo pueda correr el propio svc_*, imposible cuando vivia en `comun`.
    Los GRANT afinados (UPDATE solo de columnas de estado) van en 03_permisos.
    """
    d = OUT / "15_infra"
    d.mkdir(parents=True, exist_ok=True)
    L = ["-- ADR-027 · infraestructura de mensajeria por esquema de servicio.",
         "-- Generado por scripts/generar_ddl.py — no editar a mano.",
         "-- estado_saga solo en los esquemas que orquestan una saga (ADR-028).",
         ""]
    for e in esquemas_de_servicio():
        L.append(f"-- ── {e} ──")
        for tabla in tablas_infra_de(e):
            L += _ddl_infra(e, tabla)
    (d / "mensajeria.sql").write_text("\n".join(L), encoding="utf-8")


def escribir_append_only():
    """R-AUD-01 · un disparador por cada tabla append-only, sin excepciones."""
    d = OUT / "35_append_only"
    d.mkdir(parents=True, exist_ok=True)
    L = ["-- R-AUD-01 · tablas append-only: sin UPDATE ni DELETE.",
         "-- Generado por scripts/generar_ddl.py desde la lista APPEND_ONLY del modelo:",
         "-- agregar una tabla a esa lista alcanza para que quede sellada.",
         "",
         "CREATE OR REPLACE FUNCTION fn_aud_bloquear_mutacion() RETURNS trigger AS $$",
         "BEGIN",
         "  RAISE EXCEPTION 'R-AUD-01: % es append-only; corrija con el movimiento inverso',",
         "        TG_TABLE_NAME;",
         "END $$ LANGUAGE plpgsql;",
         ""]
    for tabla in sorted(APPEND_ONLY):
        L += [f"DROP TRIGGER IF EXISTS {ident('tg', tabla, 'append_only')} ON {q(tabla)};",
              f"CREATE TRIGGER {ident('tg', tabla, 'append_only')}",
              f"  BEFORE UPDATE OR DELETE ON {q(tabla)}",
              "  FOR EACH ROW EXECUTE FUNCTION fn_aud_bloquear_mutacion();",
              ""]
    (d / "append_only.sql").write_text("\n".join(L), encoding="utf-8")


def escribir_columnas_agregadas(agregadas):
    """Crea, sobre una base que YA existe, las columnas opcionales nuevas del modelo.

    Igual que la nulabilidad, no es un sistema de migraciones: solo agrega columnas
    NULL listadas en COLUMNAS_AGREGADAS. Sobre una base recien creada no hace nada.
    """
    L = ["-- Columnas opcionales agregadas al modelo, sobre una base que ya existe.",
         "-- Generado por scripts/generar_ddl.py — no editar a mano.",
         "--",
         "-- Solo agrega columnas NULL (COLUMNAS_AGREGADAS del generador): no reescribe",
         "-- la tabla ni puede fallar por datos existentes. Sobre una base recien creada",
         "-- no hace nada: la columna ya nace con la tabla.",
         ""]
    for tabla, columna, tipo in sorted(agregadas):
        L.append(f"ALTER TABLE {tabla} ADD COLUMN IF NOT EXISTS {columna} {tipo};")
        ck = CK_AGREGADA.get((tabla.split('.', 1)[1], columna))
        if ck:
            # Mismo patron que ck_cuenta_billetera_tipo: DROP + ADD con nombre explicito, para que la
            # base que ya existia termine con la misma regla que una recien creada. La columna nace
            # NULL, asi que el CHECK no puede fallar por filas viejas.
            L.append(f"ALTER TABLE {tabla} DROP CONSTRAINT IF EXISTS {ck[0]};")
            L.append(f"ALTER TABLE {tabla} ADD CONSTRAINT {ck[0]} CHECK ({ck[1]});")
        nota = COMENTARIO_AGREGADA.get((tabla.split('.', 1)[1], columna))
        if nota:
            L.append(f"COMMENT ON COLUMN {tabla}.{columna} IS '{nota}';")
    L.append("")
    d = OUT / "15_infra"
    d.mkdir(parents=True, exist_ok=True)
    (d / "columnas_agregadas.sql").write_text("\n".join(L), encoding="utf-8")


# GU-17 (decision de Pablo, A8): hasta el cambio de contrato del alta, `GestionarUsuariosInternos` guardaba a todo
# operador con la fecha ficticia 1990-01-01. Se marca «sin dato» (NULL) solo a quien tiene exactamente esa fecha, es
# personal interno y se registro antes del corte: el instante en que #538 (el alta que pide la fecha real) entro a dev.
# El corte hace que la correccion sea de una sola vez aunque `aplicar.sql` se corra en cada despliegue: un operador
# dado de alta despues, que de verdad naciera el 1990-01-01, no se toca.
CORTE_GU17 = "2026-11-26 03:17:43+00"


def escribir_correccion_gu17():
    L = ["-- GU-17 · operadores con la fecha de nacimiento ficticia pasan a «sin dato».",
         "-- Generado por scripts/generar_ddl.py — no editar a mano.",
         "--",
         "-- No hay migraciones versionadas en este repositorio (docs/operacion/schema-changes.md): esta es la",
         "-- correccion de datos con nombre explicito, idempotente y acotada por el corte de abajo.",
         "-- Solo toca a quien cumple LAS TRES: fecha exactamente 1990-01-01, es personal interno y se",
         f"-- registro antes de {CORTE_GU17}. Segunda corrida: 0 filas.",
         "--",
         "-- REVERSA (a mano, solo si hubiera que deshacerla; restituye lo que sigue «sin dato»):",
         "--   UPDATE identidad.usuario u SET fecha_nacimiento = DATE '1990-01-01'",
         f"--    WHERE u.fecha_nacimiento IS NULL AND u.fecha_registro < TIMESTAMPTZ '{CORTE_GU17}'",
         "--      AND EXISTS (SELECT 1 FROM identidad.usuario_interno ui WHERE ui.usuario_id = u.id);",
         "",
         "-- aplicar.sql corre en una transaccion: sin esto, las filas corregidas dejan eventos diferidos del",
         "-- trigger de R-SEG-18 y el siguiente ALTER TABLE falla («pending trigger events»). Los operadores",
         "-- cumplen la regla, asi que se comprueba ya.",
         "SET CONSTRAINTS ALL IMMEDIATE;",
         "UPDATE identidad.usuario u",
         "   SET fecha_nacimiento = NULL",
         " WHERE u.fecha_nacimiento = DATE '1990-01-01'",
         f"   AND u.fecha_registro < TIMESTAMPTZ '{CORTE_GU17}'",
         "   AND EXISTS (SELECT 1 FROM identidad.usuario_interno ui WHERE ui.usuario_id = u.id);",
         "SET CONSTRAINTS ALL DEFERRED;",
         ""]
    d = OUT / "15_infra"
    d.mkdir(parents=True, exist_ok=True)
    (d / "correccion_gu17_fecha_ficticia.sql").write_text("\n".join(L), encoding="utf-8")


def escribir_correccion_topes_de_publicidad():
    """R-PUB-02 y R-PUB-03 en una base que ya existe: 4 decimales y lo gastado contado de verdad."""
    sql = """-- R-PUB-02 / R-PUB-03 · lo gastado por quien anuncia, con 4 decimales y contado desde los cargos.
-- Generado por scripts/generar_ddl.py — no editar a mano.
--
-- Una vista cuesta 4 decimales y se guardaba con 2; y nada escribia lo gastado del mes, asi que el limite mensual no regia.
-- Se corrige UNA vez: la marca es que la columna todavia tenga 2 decimales. En una base nueva no hace nada.
--
-- Quien ya paso un tope queda EN el tope (LEAST): no gasta mas, y no se le perdona ni se le agrega nada. Los cargos
-- (impresion_anuncio, clic_anuncio) no se tocan: de ahi sale la factura. Los que estaban pasados salen por NOTICE, contados.
-- REVERSA: volver a NUMERIC(14,2) pierde decimales; se recalcula igual desde los cargos.

DO $topes$
DECLARE
  v_mes TEXT := to_char(now() AT TIME ZONE 'America/La_Paz', 'YYYY-MM');
  v_campanas INT;
  v_cuentas INT;
BEGIN
  IF NOT EXISTS (SELECT 1 FROM information_schema.columns
                  WHERE table_schema = 'publicidad' AND table_name = 'campana_publicitaria'
                    AND column_name = 'presupuesto_consumido' AND numeric_scale < 4) THEN
    RETURN;
  END IF;
  -- Los cargos llevan politica de fila. Si quien aplica el esquema no los ve todos, esto da ERROR: sin el, la suma daria
  -- de menos y se borraria lo gastado.
  PERFORM set_config('row_security', 'off', true);
  LOCK TABLE publicidad.cuenta_publicitaria, publicidad.campana_publicitaria IN ACCESS EXCLUSIVE MODE;
  ALTER TABLE publicidad.campana_publicitaria ALTER COLUMN presupuesto_consumido TYPE NUMERIC(16,4);
  ALTER TABLE publicidad.cuenta_publicitaria ALTER COLUMN saldo_consumido_mes TYPE NUMERIC(16,4);

  CREATE TEMP TABLE cargo_de_publicidad ON COMMIT DROP AS
    SELECT cj.campana_publicitaria_id AS campana_id, x.costo, x.cuando
      FROM (SELECT anuncio_id, costo, mostrada_en AS cuando FROM publicidad.impresion_anuncio WHERE costo > 0
            UNION ALL
            SELECT i.anuncio_id, cl.costo, cl.clic_en
              FROM publicidad.clic_anuncio cl
              JOIN publicidad.impresion_anuncio i ON i.id = cl.impresion_id
             WHERE cl.costo > 0) x
      JOIN publicidad.anuncio a ON a.id = x.anuncio_id
      JOIN publicidad.conjunto_anuncios cj ON cj.id = a.conjunto_anuncios_id;

  SELECT count(*) INTO v_campanas
    FROM publicidad.campana_publicitaria c
   WHERE c.presupuesto_total < (SELECT COALESCE(SUM(g.costo), 0) FROM cargo_de_publicidad g WHERE g.campana_id = c.id);
  UPDATE publicidad.campana_publicitaria c
     SET presupuesto_consumido = LEAST(c.presupuesto_total,
           (SELECT COALESCE(SUM(g.costo), 0) FROM cargo_de_publicidad g WHERE g.campana_id = c.id));

  WITH gastado AS (
    SELECT c.cuenta_publicitaria_id AS cuenta_id, SUM(g.costo) AS monto
      FROM cargo_de_publicidad g
      JOIN publicidad.campana_publicitaria c ON c.id = g.campana_id
     WHERE to_char(g.cuando AT TIME ZONE 'America/La_Paz', 'YYYY-MM') = v_mes
     GROUP BY 1
  ), corregidas AS (
    UPDATE publicidad.cuenta_publicitaria cta
       SET mes_consumido = v_mes, saldo_consumido_mes = LEAST(g.monto, cta.limite_gasto_mensual)
      FROM gastado g
     WHERE g.cuenta_id = cta.id
    RETURNING g.monto > cta.limite_gasto_mensual AS pasada
  )
  SELECT count(*) FILTER (WHERE pasada) INTO v_cuentas FROM corregidas;

  RAISE NOTICE 'R-PUB-02/03: % campanas habian pasado su presupuesto y % cuentas su limite de este mes; quedan en el tope',
    v_campanas, v_cuentas;
END $topes$;
"""
    (OUT / "15_infra" / "correccion_topes_de_publicidad.sql").write_text(sql, encoding="utf-8")


def escribir_correccion_compra_pieza():
    """Condicion 126: las compras de antes de que se guardara la pieza se quedan con la que hoy tiene su producto.

    Se hace una vez al aplicar el esquema y no cuando el negocio corrige el producto: ahi bloqueaba el producto y despues
    sus compras, al reves que una cancelacion, y las dos se trababan.
    """
    L = ["-- Condicion 126 · que se compro: las compras sin pieza toman la que tiene hoy su producto.",
         "-- Generado por scripts/generar_ddl.py — no editar a mano.",
         "--",
         "-- No hay migraciones versionadas (docs/operacion/schema-changes.md): correccion con nombre explicito e",
         "-- idempotente. Solo completa lo que falta; las compras nuevas ya guardan su pieza. Segunda corrida: 0 filas.",
         "-- Lo que se corrigio ANTES de este cambio no quedo guardado en ningun lado: esa compra muestra lo corregido.",
         "-- REVERSA: no hace falta. Sin la pieza, las consultas usan la del producto, como antes.",
         "",
         "SET CONSTRAINTS ALL IMMEDIATE;",
         "UPDATE publicidad.compra_a_aliado c",
         "   SET pieza_creativa_id = p.pieza_creativa_id",
         "  FROM publicidad.publicacion_comercial p",
         " WHERE p.id = c.publicacion_comercial_id AND c.pieza_creativa_id IS NULL;",
         "SET CONSTRAINTS ALL DEFERRED;",
         ""]
    d = OUT / "15_infra"
    d.mkdir(parents=True, exist_ok=True)
    (d / "correccion_126_pieza_de_la_compra.sql").write_text("\n".join(L), encoding="utf-8")


def escribir_correccion_semillas_repetidas():
    """Condicion 303: la siembra corrida en dias distintos dejaba dos filas vigentes de un catalogo.

    Va antes de `ex_impuesto_vigencia` (R-TAR-32), que con repetidos no se puede crear.
    """
    L = ["-- 303, semillas de tarifas sin repetidos: cada fila repetida termina el dia anterior a la siguiente.",
         "-- Generado por scripts/generar_ddl.py — no editar a mano.",
         "--",
         "-- No hay migraciones versionadas (docs/operacion/schema-changes.md): correccion con nombre explicito e",
         "-- idempotente. No borra filas ni toca calculos ni asientos: solo pone `vigente_hasta`. Segunda corrida: 0 filas.",
         "-- Si las repetidas no dicen lo mismo, no elige: se detiene y nombra el codigo, para que lo decida una persona.",
         "-- REVERSA: volver a NULL el `vigente_hasta` de las filas que cerro.",
         "",
         "DO $correccion_303$",
         "DECLARE",
         "  v_distintos TEXT;",
         "BEGIN",
         "  SELECT string_agg(DISTINCT a.codigo, ', ') INTO v_distintos",
         "    FROM catalogo.impuesto a",
         "    JOIN catalogo.impuesto b ON b.codigo = a.codigo AND b.vigente_desde > a.vigente_desde",
         "     AND (a.vigente_hasta IS NULL OR a.vigente_hasta >= b.vigente_desde)",
         "   WHERE a.alicuota <> b.alicuota OR a.tipo_calculo <> b.tipo_calculo",
         "      OR (b.vigente_hasta IS NOT NULL AND (a.vigente_hasta IS NULL OR a.vigente_hasta > b.vigente_hasta));",
         "  IF v_distintos IS NOT NULL THEN",
         "    RAISE EXCEPTION 'R-TAR-32: hay filas vigentes a la vez y distintas en catalogo.impuesto (%). Cerrar a mano la que ya no rige y volver a aplicar', v_distintos;",
         "  END IF;",
         "",
         "  UPDATE catalogo.impuesto i SET vigente_hasta = s.desde - 1",
         "    FROM (SELECT id, lead(vigente_desde) OVER (PARTITION BY codigo ORDER BY vigente_desde) AS desde",
         "            FROM catalogo.impuesto) s",
         "   WHERE s.id = i.id AND s.desde IS NOT NULL AND (i.vigente_hasta IS NULL OR i.vigente_hasta >= s.desde);",
         "",
         "  -- Los umbrales inactivos no los mira ex_umbral_vigencia. Solo se cierran los que dicen lo mismo.",
         "  UPDATE catalogo.umbral_reporte_uif i SET vigente_hasta = s.desde - 1",
         "    FROM (SELECT id, lead(vigente_desde) OVER (PARTITION BY formulario, concepto_operacion, es_acumulado,",
         "                   umbral_usd, ventana_dias_calendario ORDER BY vigente_desde) AS desde",
         "            FROM catalogo.umbral_reporte_uif WHERE NOT activo) s",
         "   WHERE s.id = i.id AND s.desde IS NOT NULL AND (i.vigente_hasta IS NULL OR i.vigente_hasta >= s.desde);",
         "END $correccion_303$;",
         ""]
    d = OUT / "15_infra"
    d.mkdir(parents=True, exist_ok=True)
    (d / "correccion_303_semillas_sin_repetidos.sql").write_text("\n".join(L), encoding="utf-8")


def escribir_correccion_entrega_pagada():
    """Condicion 304: las entregas pagadas de antes toman la fecha y el monto de su orden acreditada."""
    sql = """-- Condicion 304 · las entregas pagadas de antes toman la fecha y el monto de su orden ACREDITADA.
-- Generado por scripts/generar_ddl.py — no editar a mano.
--
-- No hay migraciones versionadas (docs/operacion/schema-changes.md): correccion con nombre explicito e idempotente.
-- Copia lo que el proveedor confirmo, el mismo importe que fue al asiento; no calcula nada. Solo toca la que no tiene
-- ninguno de los dos datos. La que no tiene un pago confirmado queda como estaba y sale contada. Segunda corrida: 0 filas.
-- REVERSA: no hace falta; la orden acreditada conserva los dos datos.

DO $correccion_304$
DECLARE
  v_completadas INT;
  v_sin_dato INT;
BEGIN
  UPDATE entregas.entrega_fondo e
     SET fecha_entrega = o.acreditada_en, monto_efectivamente_entregado = o.monto
    FROM entregas.orden_desembolso o
   WHERE o.entrega_id = e.id AND o.estado = 'ACREDITADA' AND o.acreditada_en IS NOT NULL AND o.moneda = e.moneda
     AND e.estado IN ('ENTREGADA', 'CONFIRMADA')
     AND e.fecha_entrega IS NULL AND e.monto_efectivamente_entregado = 0;
  GET DIAGNOSTICS v_completadas = ROW_COUNT;

  SELECT count(*) INTO v_sin_dato
    FROM entregas.entrega_fondo e
   WHERE e.estado IN ('ENTREGADA', 'CONFIRMADA')
     AND (e.fecha_entrega IS NULL OR e.monto_efectivamente_entregado = 0);

  RAISE NOTICE 'Condicion 304: % entregas pagadas completadas y % sin un pago confirmado que copiar', v_completadas, v_sin_dato;
END $correccion_304$;
"""
    (OUT / "15_infra" / "correccion_304_entrega_pagada.sql").write_text(sql, encoding="utf-8")


def escribir_correccion_ordenes_de_cobro_vivas():
    """CU-21: antes de `uq_orden_cobro_viva` (R-BIL-66) una cuota podia quedar con varias ordenes de cobro vivas, o con una
    viva sobre una cuota que ya no se paga. Se cierran (nunca se borran): vencida → EXPIRADA, el resto → ANULADA; queda viva
    la mas nueva de cada cuota que todavia se debe. Idempotente: la segunda corrida toca 0 filas. Un aviso de pago sobre
    una orden cerrada aca sigue el camino de siempre (se acredita o queda sin aplicar): no se pierde plata.
    """
    sql = """-- CU-21 · una sola orden de cobro viva por cuota (antes del indice uq_orden_cobro_viva, R-BIL-66).
-- Generado por scripts/generar_ddl.py — no editar a mano. Idempotente: la segunda corrida toca 0 filas.
UPDATE aportes.orden_cobro o
   SET estado = CASE WHEN o.expira_en <= now() THEN 'EXPIRADA' ELSE 'ANULADA' END
 WHERE o.estado IN ('GENERADA', 'ENTREGADA', 'ESCANEADA')
   AND (o.expira_en <= now()
        OR EXISTS (SELECT 1 FROM aportes.obligacion_aporte c
                    WHERE c.id = o.obligacion_id
                      AND c.estado IN ('PAGADO', 'ANULADO', 'CONDONADO', 'EXONERADO', 'CUBIERTO_POR_GARANTIA'))
        OR EXISTS (SELECT 1 FROM aportes.pago q
                    WHERE q.obligacion_id = o.obligacion_id AND q.estado = 'EN_PROCESO'
                      AND NOT EXISTS (SELECT 1 FROM aportes.historial_estado_pago h WHERE h.pago_id = q.id))
        OR EXISTS (SELECT 1 FROM aportes.orden_cobro n
                    WHERE n.obligacion_id = o.obligacion_id AND n.estado IN ('GENERADA', 'ENTREGADA', 'ESCANEADA')
                      AND n.expira_en > now() AND (n.emitida_en, n.id) > (o.emitida_en, o.id)));
"""
    (OUT / "15_infra" / "correccion_ordenes_de_cobro_vivas.sql").write_text(sql, encoding="utf-8")


def escribir_correccion_r1014():
    """R10-14 (REV-10, EJEC10): las cuentas destino VERIFICADA sin referencia de verificador vuelven a PENDIENTE, y
    (R10-18) las ordenes de desembolso en vuelo hacia una cuenta que ya no esta apta quedan RETENIDA.

    Hasta el arreglo de R10-02, CU-18 dejaba que el PROPIO titular marcara su cuenta VERIFICADA con cualquier texto, y
    nunca existio un verificador: toda VERIFICADA sin `verificacion_ref` es autodeclarada. Idempotente sin corte: una
    vez corrida no queda ninguna (el CHECK ck_cuenta_benef_verificada_ref impide que aparezcan nuevas), asi que la
    segunda corrida toca 0 filas. Cada fila corregida deja su rastro en comun.bitacora_evento (motivo y fecha).
    """
    L = ["-- R10-14 · cuentas destino autodeclaradas (VERIFICADA sin referencia de verificador) vuelven a PENDIENTE.",
         "-- Generado por scripts/generar_ddl.py — no editar a mano.",
         "--",
         "-- No hay migraciones versionadas (docs/operacion/schema-changes.md): correccion con nombre explicito e",
         "-- idempotente. Nunca existio un verificador de titularidad, asi que TODA cuenta VERIFICADA sin",
         "-- verificacion_ref la marco su propio titular (CU-18 antes de R10-02). Segunda corrida: 0 filas.",
         "-- Rastro: una fila por cuenta en comun.bitacora_evento (CAMBIO_ESTADO, origen MIGRACION, motivo, fecha).",
         "--",
         "-- REVERSA: no se restituye VERIFICADA a mano. La cuenta vuelve a VERIFICADA solo con el resultado del",
         "-- verificador (P-25); los valores anteriores quedan en bitacora_evento.valor_anterior.",
         "",
         "SET CONSTRAINTS ALL IMMEDIATE;",
         "WITH corregidas AS (",
         "  UPDATE entregas.cuenta_bancaria_beneficiario c",
         "     SET estado_verificacion = 'PENDIENTE', verificada_en = NULL",
         "   WHERE c.estado_verificacion = 'VERIFICADA' AND c.verificacion_ref IS NULL",
         "  RETURNING c.id, c.metodo_verificacion",
         ")",
         "INSERT INTO comun.bitacora_evento",
         "    (entidad, entidad_id, accion, origen, correlation_id, valor_anterior, valor_nuevo, campos_modificados,",
         "     motivo, fecha_hora)",
         "SELECT 'cuenta_bancaria_beneficiario', k.id, 'CAMBIO_ESTADO', 'MIGRACION', gen_random_uuid(),",
         "       jsonb_build_object('estado_verificacion', 'VERIFICADA', 'metodo_verificacion', k.metodo_verificacion),",
         "       jsonb_build_object('estado_verificacion', 'PENDIENTE'),",
         "       'estado_verificacion,verificada_en',",
         "       'R10-14: verificacion autodeclarada por el titular, sin resultado de verificador; vuelve a PENDIENTE',",
         "       now()",
         "  FROM corregidas k;",
         "",
         "-- R10-18 · las ordenes de desembolso VIVAS (CREADA, ENVIADA_A_PROVEEDOR, EN_PROCESO) hacia una cuenta que ya",
         "-- no esta VERIFICADA con referencia del verificador quedan RETENIDA: ni se acreditan ni se reintentan (el",
         "-- trigger de R-DES-02 tambien lo impide). Por orden: una fila de rastro en comun.bitacora_evento y una",
         "-- incidencia del sistema para que una persona la resuelva (anulacion con cuatro ojos o recupero). El conteo",
         "-- sale por NOTICE. Segunda corrida: 0 (ya no quedan vivas hacia esas cuentas).",
         "-- REVERSA: no se reactiva a mano; se anula (POST /desembolsos/{ordenId}/anulacion) y se emite otra orden",
         "-- hacia una cuenta apta.",
         "DO $r1018$",
         "DECLARE v_retenidas INT;",
         "BEGIN",
         "  WITH afectadas AS (",
         "    SELECT o.id, o.entrega_id, o.estado AS anterior",
         "      FROM entregas.orden_desembolso o",
         "      JOIN entregas.cuenta_bancaria_beneficiario c ON c.id = o.cuenta_destino_id",
         "     WHERE o.estado IN ('CREADA', 'ENVIADA_A_PROVEEDOR', 'EN_PROCESO')",
         "       AND (c.estado_verificacion IS DISTINCT FROM 'VERIFICADA' OR c.verificacion_ref IS NULL)",
         "       FOR UPDATE OF o",
         "  ), retenidas AS (",
         "    UPDATE entregas.orden_desembolso o SET estado = 'RETENIDA'",
         "      FROM afectadas a WHERE o.id = a.id",
         "    RETURNING o.id",
         "  ), rastro AS (",
         "    INSERT INTO comun.bitacora_evento",
         "        (entidad, entidad_id, accion, origen, correlation_id, valor_anterior, valor_nuevo, campos_modificados,",
         "         motivo, fecha_hora)",
         "    SELECT 'orden_desembolso', a.id, 'CAMBIO_ESTADO', 'MIGRACION', gen_random_uuid(),",
         "           jsonb_build_object('estado', a.anterior), jsonb_build_object('estado', 'RETENIDA'), 'estado',",
         "           'R10-18: orden en vuelo hacia una cuenta destino que ya no esta verificada; queda RETENIDA', now()",
         "      FROM afectadas a JOIN retenidas r ON r.id = a.id",
         "    RETURNING 1",
         "  ), incidencias AS (",
         "    -- SLA SINTETICO (24 h): el mismo valor que aportaya.incidencia-cuenta-destino.sla; lo fija operaciones.",
         "    INSERT INTO entregas.incidencia_entrega",
         "        (entrega_id, tipo, severidad, descripcion, reportada_por, origen, estado, sla_horas, fecha_limite_sla,",
         "         evidencias, abierta_en)",
         "    SELECT a.entrega_id, 'CUENTA_DESTINO_NO_VERIFICADA', 'ALTA',",
         "           'R10-18: la orden de desembolso ' || a.id || ' quedo RETENIDA porque su cuenta destino ya no esta'",
         "           || ' verificada. Anularla (cuatro ojos) y emitir otra hacia una cuenta apta.',",
         "           NULL, 'SISTEMA', 'ABIERTA', 24, now() + interval '24 hours',",
         "           jsonb_build_array(jsonb_build_object('ordenId', a.id)), now()",
         "      FROM afectadas a JOIN retenidas r ON r.id = a.id",
         "    RETURNING 1",
         "  )",
         "  SELECT count(*) INTO v_retenidas FROM retenidas;",
         "  RAISE NOTICE 'R10-18: ordenes de desembolso en vuelo retenidas: %', v_retenidas;",
         "END $r1018$;",
         "SET CONSTRAINTS ALL DEFERRED;",
         ""]
    d = OUT / "15_infra"
    d.mkdir(parents=True, exist_ok=True)
    (d / "correccion_r1014_cuentas_autodeclaradas.sql").write_text("\n".join(L), encoding="utf-8")


def escribir_migracion_h4s5m6():
    """H4.S5.M6 · MIGRATE de la mudanza auditoria -> cumplimiento (expand -> migrate -> contract, regla 97.3.5).

    El expand ya ocurrio en el modelo: las tablas de MUDANZA_H4S5M6 se declaran en el modulo 12 y nacen en
    `cumplimiento`. Sobre una base que todavia tiene las de `auditoria` (TEST, produccion), esto copia sus filas a
    las nuevas antes de las claves foraneas (20_claves), en orden de dependencias. Es idempotente por `id`: la segunda
    corrida copia 0. Sobre una base nueva, o ya contraida, no hay origen y no hace nada.

    Las columnas se toman de la tabla NUEVA (interseccion con la vieja): ninguna lista se escribe a mano. Con
    `row_security = off`, una politica de fila que ocultara filas al rol que aplica hace FALLAR la lectura en vez de
    devolver menos filas en silencio. Al final se comprueba que no falte ninguna: si falta, aborta todo aplicar.sql.
    """
    for t in MUDANZA_H4S5M6:
        if TABLA_ESQUEMA.get(t) != ESQUEMA["12"]:
            raise SystemExit(f"MUDANZA_H4S5M6: {t} no esta en el esquema {ESQUEMA['12']} del modelo "
                             f"(esta en {TABLA_ESQUEMA.get(t)}): el expand no ocurrio")
    origen, destino = MUDANZA_H4S5M6_ORIGEN, ESQUEMA["12"]
    lista = ", ".join(f"'{t}'" for t in MUDANZA_H4S5M6)
    L = ["-- H4.S5.M6 · migrate: tablas AML, listas y ROS de `auditoria` a `cumplimiento`.",
         "-- Generado por scripts/generar_ddl.py — no editar a mano.",
         "--",
         "-- No hay migraciones versionadas (docs/operacion/schema-changes.md): copia con nombre explicito e",
         "-- idempotente. Expand: el modelo ya crea las tablas en `cumplimiento`. Migrate: esto. Contract: el DROP",
         "-- de las de `auditoria` NO esta aca; lo corre el orquestador una vez, tras el conteo en TEST.",
         "-- Conteos por NOTICE (origen, destino antes, copiadas, destino despues). Segunda corrida: 0 copiadas.",
         "--",
         "-- REVERSA: las filas de `auditoria` no se tocan (se copia, no se mueve), asi que no hay nada que restituir",
         "-- mientras no se contraiga. Para volver al modelo anterior basta revertir el commit: `auditoria` sigue",
         "-- intacta y lo copiado en `cumplimiento` es un duplicado exacto por `id`.",
         "",
         "DO $h4s5m6$",
         "DECLARE",
         "  t TEXT;",
         "  cols TEXT;",
         "  n_origen BIGINT;",
         "  n_antes BIGINT;",
         "  n_copiadas BIGINT;",
         "  n_despues BIGINT;",
         "  n_faltan BIGINT;",
         "  rls_previo TEXT := current_setting('row_security');",
         "BEGIN",
         "  PERFORM set_config('row_security', 'off', true);",
         f"  FOREACH t IN ARRAY ARRAY[{lista}] LOOP",
         f"    IF to_regclass(format('{origen}.%I', t)) IS NULL THEN",
         f"      RAISE NOTICE 'H4.S5.M6 %: no existe {origen}.% (base nueva o ya contraida); nada que copiar', t, t;",
         "      CONTINUE;",
         "    END IF;",
         "    SELECT string_agg(quote_ident(c.column_name), ', ' ORDER BY c.ordinal_position) INTO cols",
         "      FROM information_schema.columns c",
         f"     WHERE c.table_schema = '{destino}' AND c.table_name = t",
         "       AND EXISTS (SELECT 1 FROM information_schema.columns o",
         f"                    WHERE o.table_schema = '{origen}' AND o.table_name = t",
         "                      AND o.column_name = c.column_name);",
         f"    EXECUTE format('SELECT count(*) FROM {origen}.%I', t) INTO n_origen;",
         f"    EXECUTE format('SELECT count(*) FROM {destino}.%I', t) INTO n_antes;",
         f"    EXECUTE format('INSERT INTO {destino}.%1$I (%2$s) SELECT %2$s FROM {origen}.%1$I '",
         "                   'ON CONFLICT (id) DO NOTHING', t, cols);",
         "    GET DIAGNOSTICS n_copiadas = ROW_COUNT;",
         f"    EXECUTE format('SELECT count(*) FROM {destino}.%I', t) INTO n_despues;",
         f"    EXECUTE format('SELECT count(*) FROM {origen}.%1$I o '",
         f"                   'WHERE NOT EXISTS (SELECT 1 FROM {destino}.%1$I d WHERE d.id = o.id)', t) INTO n_faltan;",
         "    RAISE NOTICE 'H4.S5.M6 %: origen=% destino_antes=% copiadas=% destino_despues=% faltan=%',",
         "      t, n_origen, n_antes, n_copiadas, n_despues, n_faltan;",
         "    IF n_faltan > 0 THEN",
         f"      RAISE EXCEPTION 'H4.S5.M6 %: % filas de {origen}.% no quedaron en {destino}.%', t, n_faltan, t, t;",
         "    END IF;",
         "  END LOOP;",
         "  PERFORM set_config('row_security', rls_previo, true);",
         "END $h4s5m6$;",
         ""]
    d = OUT / "15_infra"
    d.mkdir(parents=True, exist_ok=True)
    (d / "migracion_h4s5m6_aml_a_cumplimiento.sql").write_text("\n".join(L), encoding="utf-8")
    contract = d / "contract_h4s5m6_aml_auditoria.sql"
    if not CONTRAER_H4S5M6:
        if contract.exists():
            contract.unlink()
        return
    lista_inv = ", ".join(f"'{t}'" for t in reversed(MUDANZA_H4S5M6))
    C = ["-- H4.S5.M6 · CONTRACT: quita las tablas AML, listas y ROS del esquema `auditoria`.",
         "-- Generado por scripts/generar_ddl.py — no editar a mano. Lo enciende CONTRAER_H4S5M6 (scripts/modelo.py),",
         "-- y solo despues del conteo en TEST. Corre DESPUES de la migracion: compara cada fila de origen POR CONTENIDO",
         "-- (EXCEPT) y, si una falta o difiere, aborta todo aplicar.sql sin borrar nada. DROP sin CASCADE, hijas antes",
         "-- que padres. Antes de comparar toma LOCK EXCLUSIVE de las cinco (F-2 de REV-I9) y lo mantiene hasta el DROP:",
         f"-- todo corre en la transaccion unica de aplicar.sql. Si no obtiene un lock en {LOCK_TIMEOUT_H4S5M6} aborta sin borrar nada.",
         "-- Exige READ COMMITTED (F-3 de REV-I11): con otro nivel aborta antes del LOCK, sin borrar nada.",
         "-- REVERSA: restaurar las tablas desde el respaldo previo (pg_dump -t auditoria.<tabla>) y apagar la bandera.",
         "",
         "DO $h4s5m6c$",
         "DECLARE",
         "  t TEXT;",
         "  r RECORD;",
         "  cols TEXT;",
         "  n_sin_par BIGINT;",
         "  n_distintas BIGINT;",
         "  rls_previo TEXT := current_setting('row_security');",
         "  lock_previo TEXT := current_setting('lock_timeout');",
         "BEGIN",
         "  -- Guarda (F-3 de REV-I11): el LOCK de la 0.a pasada solo protege si la comparacion toma snapshot",
         "  -- DESPUES del lock, y eso pasa solo en READ COMMITTED. En REPEATABLE READ o SERIALIZABLE el snapshot",
         "  -- es el de la primera sentencia de la transaccion (anterior al LOCK): el EXCEPT veria datos viejos y",
         "  -- el DROP se llevaria un UPDATE confirmado mientras se esperaba el lock. aplicar.sql ya abre con",
         "  -- BEGIN ISOLATION LEVEL READ COMMITTED; esto cubre correr el contract por cualquier otro camino.",
         "  IF current_setting('transaction_isolation') <> 'read committed' THEN",
         "    RAISE EXCEPTION 'H4.S5.M6 contract: requiere READ COMMITTED y la transaccion es %; no se borra nada',",
         "      current_setting('transaction_isolation');",
         "  END IF;",
         "  PERFORM set_config('row_security', 'off', true);",
         "  -- 0.a pasada (F-2 de REV-I9): LOCK EXCLUSIVE de las cinco, en el orden de borrado (hijas antes que",
         "  -- padres) para que dos despliegues no se crucen. Espera a quien tenga una escritura sin confirmar, asi",
         "  -- la comparacion ve lo confirmado, y nadie mas escribe hasta el DROP: el lock dura hasta el COMMIT de",
         "  -- aplicar.sql (transaccion unica). Las lecturas siguen. lock_timeout acotado: detras de una transaccion",
         "  -- larga el despliegue aborta (exit != 0, ROLLBACK, nada borrado) en lugar de quedar colgado.",
         f"  PERFORM set_config('lock_timeout', '{LOCK_TIMEOUT_H4S5M6}', true);",
         f"  FOREACH t IN ARRAY ARRAY[{lista_inv}] LOOP",
         f"    CONTINUE WHEN to_regclass(format('{origen}.%I', t)) IS NULL;",
         "    BEGIN",
         f"      EXECUTE format('LOCK TABLE {origen}.%I IN EXCLUSIVE MODE', t);",
         "    EXCEPTION WHEN lock_not_available THEN",
         f"      RAISE EXCEPTION 'H4.S5.M6 contract %: sin lock sobre {origen}.% en % (hay una transaccion abierta sobre ella); '",
         f"        'no se borra nada', t, t, current_setting('lock_timeout');",
         "    END;",
         "  END LOOP;",
         "  -- 1.a pasada: se comparan las cinco ANTES de borrar ninguna, POR CONTENIDO y no solo por `id`",
         "  -- (F-1 de REV-I7): un UPDATE sobre la tabla vieja despues del migrate no llega a la nueva, y",
         "  -- comparar por `id` lo daba por copiado. Una sola fila de origen sin su gemela exacta aborta todo.",
         "  -- Si la nueva cambio legitimamente despues del migrate tambien aborta: lo decide una persona.",
         f"  FOREACH t IN ARRAY ARRAY[{lista_inv}] LOOP",
         f"    CONTINUE WHEN to_regclass(format('{origen}.%I', t)) IS NULL;",
         "    -- Todas las columnas del ORIGEN, en su orden. Una que no exista en el destino es un dato que se",
         "    -- perderia con el DROP: se cuenta y aborta.",
         "    SELECT string_agg(quote_ident(o.column_name), ', ' ORDER BY o.ordinal_position),",
         "           count(*) FILTER (WHERE NOT EXISTS (SELECT 1 FROM information_schema.columns c",
         f"                                              WHERE c.table_schema = '{destino}' AND c.table_name = t",
         "                                                AND c.column_name = o.column_name))",
         "      INTO cols, n_sin_par",
         "      FROM information_schema.columns o",
         f"     WHERE o.table_schema = '{origen}' AND o.table_name = t;",
         "    IF n_sin_par > 0 THEN",
         f"      RAISE EXCEPTION 'H4.S5.M6 contract %: % columnas de {origen}.% no existen en {destino}.%; no se borra nada',",
         "        t, n_sin_par, t, t;",
         "    END IF;",
         f"    EXECUTE format('SELECT count(*) FROM (SELECT %2$s FROM {origen}.%1$I '",
         f"                   'EXCEPT SELECT %2$s FROM {destino}.%1$I) x', t, cols) INTO n_distintas;",
         "    IF n_distintas > 0 THEN",
         f"      RAISE EXCEPTION 'H4.S5.M6 contract %: % filas de {origen}.% no estan iguales en {destino}.% '",
         "        '(faltan o cambiaron despues del migrate); no se borra nada', t, n_distintas, t, t;",
         "    END IF;",
         "  END LOOP;",
         f"  -- Una base que viene de antes de la mudanza tiene claves foraneas de {destino} que todavia apuntan a la tabla vieja, y",
         "  -- con ellas el DROP falla. Se sueltan aca; 20_claves las vuelve a crear hacia la tabla nueva, en esta misma transaccion.",
         "  FOR r IN SELECT k.conrelid::regclass AS hija, k.conname FROM pg_constraint k",
         "            JOIN pg_class p ON p.oid = k.confrelid JOIN pg_namespace np ON np.oid = p.relnamespace",
         "            JOIN pg_class c ON c.oid = k.conrelid JOIN pg_namespace nc ON nc.oid = c.relnamespace",
         f"           WHERE k.contype = 'f' AND np.nspname = '{origen}' AND nc.nspname = '{destino}' AND p.relname = ANY (ARRAY[{lista_inv}]) LOOP",
         "    EXECUTE format('ALTER TABLE %s DROP CONSTRAINT %I', r.hija, r.conname);",
         "    RAISE NOTICE 'H4.S5.M6 contract: % de % se suelta y 20_claves la recrea', r.conname, r.hija;",
         "  END LOOP;",
         "  -- 2.a pasada: hijas antes que padres, sin CASCADE.",
         f"  FOREACH t IN ARRAY ARRAY[{lista_inv}] LOOP",
         f"    IF to_regclass(format('{origen}.%I', t)) IS NULL THEN",
         f"      RAISE NOTICE 'H4.S5.M6 contract %: {origen}.% ya no existe', t, t;",
         "      CONTINUE;",
         "    END IF;",
         f"    EXECUTE format('DROP TABLE {origen}.%I', t);",
         f"    RAISE NOTICE 'H4.S5.M6 contract %: {origen}.% eliminada (0 filas distintas)', t, t;",
         "  END LOOP;",
         "  PERFORM set_config('lock_timeout', lock_previo, true);",
         "  PERFORM set_config('row_security', rls_previo, true);",
         "END $h4s5m6c$;",
         ""]
    contract.write_text("\n".join(C), encoding="utf-8")



def escribir_migracion_h4s3m3():
    """H4.S3.M3 · MIGRATE de la mudanza identidad -> kyc (expand -> migrate -> contract, regla 97.3.5).

    Mismo patron que escribir_migracion_h4s5m6, con dos diferencias: la clave de idempotencia es la clave primaria
    de cada tabla (borrador_onboarding no tiene `id`: su clave es el correo) y, antes de copiar, se quitan las FK
    que entraban desde otros esquemas a la copia de `identidad` (FK_CORTADAS_H4S3M3): pasan a ser referencia logica
    (98.1.1) y, sin quitarlas, toda verificacion nueva de kyc referenciada por organizador o cumplimiento fallaria.
    Sobre una base nueva no hay origen: no copia nada y el DROP CONSTRAINT IF EXISTS no hace nada.
    """
    destino, origen = ESQUEMA["16"], MUDANZA_H4S3M3_ORIGEN
    for t, _ in MUDANZA_H4S3M3:
        esq = TABLA_ESQUEMA.get(t, BORRADOR_ESQUEMA if t == "borrador_onboarding" else None)
        if esq != destino:
            raise SystemExit(f"MUDANZA_H4S3M3: {t} no esta en el esquema {destino} del modelo "
                             f"(esta en {esq}): el expand no ocurrio")
    filas = ", ".join(f"('{t}', '{', '.join(pk)}')" for t, pk in MUDANZA_H4S3M3)
    L = ["-- H4.S3.M3 · migrate: expediente de identidad (documento, verificacion, borrador) de `identidad` a `kyc`.",
         "-- Generado por scripts/generar_ddl.py — no editar a mano.",
         "--",
         "-- No hay migraciones versionadas (docs/operacion/schema-changes.md): copia con nombre explicito e",
         "-- idempotente por clave primaria. Expand: el modelo ya crea las tablas en `kyc`. Migrate: esto. Contract:",
         "-- el DROP de las de `identidad` NO esta aca; lo enciende CONTRAER_H4S3M3 tras el conteo en TEST.",
         "-- Conteos por NOTICE (origen, destino antes, copiadas, destino despues, faltan). Segunda corrida: 0 copiadas.",
         "-- Los objetos de MinIO NO se mueven (AMB-F1): las columnas guardan la clave s3://, que se copia igual.",
         "--",
         "-- REVERSA: las filas de `identidad` no se tocan (se copia, no se mueve). Las FK cortadas se restituyen",
         "-- reaplicando sql/20_claves de la version anterior. Lo copiado en `kyc` es un duplicado exacto por clave.",
         "",
         "DO $h4s3m3$",
         "DECLARE",
         "  r RECORD;",
         "  cols TEXT;",
         "  cond TEXT;",
         "  n_origen BIGINT;",
         "  n_antes BIGINT;",
         "  n_copiadas BIGINT;",
         "  n_despues BIGINT;",
         "  n_faltan BIGINT;",
         "  rls_previo TEXT := current_setting('row_security');",
         "BEGIN",
         "  PERFORM set_config('row_security', 'off', true);"]
    for tabla, nombre in FK_CORTADAS_H4S3M3:
        L += [f"  IF to_regclass('{tabla}') IS NOT NULL THEN",
              f"    ALTER TABLE {tabla} DROP CONSTRAINT IF EXISTS {nombre};",
              "  END IF;"]
    L += [f"  FOR r IN SELECT * FROM (VALUES {filas}) AS m(t, pk) LOOP",
          f"    IF to_regclass(format('{origen}.%I', r.t)) IS NULL THEN",
          f"      RAISE NOTICE 'H4.S3.M3 %: no existe {origen}.% (base nueva o ya contraida); nada que copiar', r.t, r.t;",
          "      CONTINUE;",
          "    END IF;",
          "    SELECT string_agg(quote_ident(c.column_name), ', ' ORDER BY c.ordinal_position) INTO cols",
          "      FROM information_schema.columns c",
          f"     WHERE c.table_schema = '{destino}' AND c.table_name = r.t",
          "       AND EXISTS (SELECT 1 FROM information_schema.columns o",
          f"                    WHERE o.table_schema = '{origen}' AND o.table_name = r.t",
          "                      AND o.column_name = c.column_name);",
          "    SELECT string_agg(format('d.%1$I = o.%1$I', k), ' AND ') INTO cond",
          "      FROM unnest(string_to_array(r.pk, ', ')) AS k;",
          f"    EXECUTE format('SELECT count(*) FROM {origen}.%I', r.t) INTO n_origen;",
          f"    EXECUTE format('SELECT count(*) FROM {destino}.%I', r.t) INTO n_antes;",
          f"    EXECUTE format('INSERT INTO {destino}.%1$I (%2$s) SELECT %2$s FROM {origen}.%1$I '",
          "                   'ON CONFLICT (%3$s) DO NOTHING', r.t, cols, r.pk);",
          "    GET DIAGNOSTICS n_copiadas = ROW_COUNT;",
          f"    EXECUTE format('SELECT count(*) FROM {destino}.%I', r.t) INTO n_despues;",
          f"    EXECUTE format('SELECT count(*) FROM {origen}.%1$I o '",
          f"                   'WHERE NOT EXISTS (SELECT 1 FROM {destino}.%1$I d WHERE %2$s)', r.t, cond) INTO n_faltan;",
          "    RAISE NOTICE 'H4.S3.M3 %: origen=% destino_antes=% copiadas=% destino_despues=% faltan=%',",
          "      r.t, n_origen, n_antes, n_copiadas, n_despues, n_faltan;",
          "    IF n_faltan > 0 THEN",
          f"      RAISE EXCEPTION 'H4.S3.M3 %: % filas de {origen}.% no quedaron en {destino}.%', r.t, n_faltan, r.t, r.t;",
          "    END IF;",
          "  END LOOP;",
          # R-UIF-09 (EJEC-F10): fk_solicitud_organizador_kyc_reforzado_id apunta ahora a la constancia LOCAL
          # organizador.diligencia_reforzada_comprobada (98.1.1). Las solicitudes anteriores ya citaban una
          # verificacion que la FK vieja garantizaba: se heredan como constancia (nivel vacio) para que la FK nueva
          # entre en una base existente. Idempotente por clave primaria; sobre una base nueva no hay solicitudes.
          "  IF to_regclass('organizador.solicitud_organizador') IS NOT NULL",
          "     AND to_regclass('organizador.diligencia_reforzada_comprobada') IS NOT NULL THEN",
          "    INSERT INTO organizador.diligencia_reforzada_comprobada (id, usuario_id, nivel, comprobada_en)",
          "    SELECT DISTINCT ON (s.kyc_reforzado_id) s.kyc_reforzado_id, s.usuario_id, NULL, s.fecha_solicitud",
          "      FROM organizador.solicitud_organizador s",
          "     WHERE s.kyc_reforzado_id IS NOT NULL",
          "     ORDER BY s.kyc_reforzado_id, s.fecha_solicitud",
          "    ON CONFLICT (id) DO NOTHING;",
          "    GET DIAGNOSTICS n_copiadas = ROW_COUNT;",
          "    RAISE NOTICE 'R-UIF-09 diligencia_reforzada_comprobada: heredadas=%', n_copiadas;",
          "  END IF;",
          "  PERFORM set_config('row_security', rls_previo, true);",
          "END $h4s3m3$;",
          ""]
    d = OUT / "15_infra"
    d.mkdir(parents=True, exist_ok=True)
    (d / "migracion_h4s3m3_expediente_a_kyc.sql").write_text("\n".join(L), encoding="utf-8")
    contract = d / "contract_h4s3m3_expediente_identidad.sql"
    if not CONTRAER_H4S3M3:
        if contract.exists():
            contract.unlink()
        return
    inversas = ", ".join(f"('{t}', '{', '.join(pk)}')" for t, pk in reversed(MUDANZA_H4S3M3))
    C = ["-- H4.S3.M3 · CONTRACT: quita documento_identidad, verificacion_kyc y borrador_onboarding de `identidad`.",
         "-- Generado por scripts/generar_ddl.py — no editar a mano. Lo enciende CONTRAER_H4S3M3 (scripts/modelo.py),",
         "-- y solo despues del conteo en TEST. Corre DESPUES de la migracion: vuelve a contar faltantes y, si hay uno,",
         "-- aborta todo aplicar.sql sin borrar nada. DROP sin CASCADE, hijas antes que padres.",
         "-- REVERSA: restaurar las tablas desde el respaldo previo (pg_dump -t identidad.<tabla>) y apagar la bandera.",
         "",
         "DO $h4s3m3c$",
         "DECLARE",
         "  r RECORD;",
         "  cond TEXT;",
         "  n_faltan BIGINT;",
         "  rls_previo TEXT := current_setting('row_security');",
         "BEGIN",
         "  PERFORM set_config('row_security', 'off', true);",
         "  -- 1.a pasada: se cuentan las tres ANTES de borrar ninguna. Una sola con faltantes aborta todo.",
         f"  FOR r IN SELECT * FROM (VALUES {inversas}) AS m(t, pk) LOOP",
         f"    CONTINUE WHEN to_regclass(format('{origen}.%I', r.t)) IS NULL;",
         "    SELECT string_agg(format('d.%1$I = o.%1$I', k), ' AND ') INTO cond",
         "      FROM unnest(string_to_array(r.pk, ', ')) AS k;",
         f"    EXECUTE format('SELECT count(*) FROM {origen}.%1$I o '",
         f"                   'WHERE NOT EXISTS (SELECT 1 FROM {destino}.%1$I d WHERE %2$s)', r.t, cond) INTO n_faltan;",
         "    IF n_faltan > 0 THEN",
         f"      RAISE EXCEPTION 'H4.S3.M3 contract %: % filas de {origen}.% no estan en {destino}.%; no se borra nada',",
         "        r.t, n_faltan, r.t, r.t;",
         "    END IF;",
         "  END LOOP;",
         "  -- 2.a pasada: hijas antes que padres, sin CASCADE.",
         f"  FOR r IN SELECT * FROM (VALUES {inversas}) AS m(t, pk) LOOP",
         f"    IF to_regclass(format('{origen}.%I', r.t)) IS NULL THEN",
         f"      RAISE NOTICE 'H4.S3.M3 contract %: {origen}.% ya no existe', r.t, r.t;",
         "      CONTINUE;",
         "    END IF;",
         f"    EXECUTE format('DROP TABLE {origen}.%I', r.t);",
         f"    RAISE NOTICE 'H4.S3.M3 contract %: {origen}.% eliminada (0 faltantes)', r.t, r.t;",
         "  END LOOP;",
         "  PERFORM set_config('row_security', rls_previo, true);",
         "END $h4s3m3c$;",
         ""]
    contract.write_text("\n".join(C), encoding="utf-8")

def sql_expandir_webhook():
    """F1.L1.M16 · EXPAND: si `webhook_pasarela` es una tabla comun, la aparta como `webhook_pasarela_previa`.

    Corre dentro de la transaccion unica de aplicar.sql, antes de crear la particionada. Con lock_timeout: si no
    obtiene el lock aborta sin tocar nada. No borra ni una fila. Los indices de la previa se renombran (los nombres
    de indice son del esquema y la nueva tabla los reutiliza) y se suelta la FK que le apuntaba desde el historial
    (pasa a referencia logica con trigger, ver restricciones.sql). Sobre una base nueva o ya migrada no hace nada.
    """
    return [
        "-- F1.L1.M16 · EXPAND: una `webhook_pasarela` comun se aparta (sin borrar filas) antes de crear la particionada.",
        "DO $m16e$",
        "DECLARE",
        "  i RECORD;",
        "BEGIN",
        "  IF (SELECT c.relkind FROM pg_class c WHERE c.oid = to_regclass('aportes.webhook_pasarela')) = 'r' THEN",
        f"    PERFORM set_config('lock_timeout', '{LOCK_TIMEOUT_H4S5M6}', true);",
        "    BEGIN",
        "      LOCK TABLE aportes.webhook_pasarela IN ACCESS EXCLUSIVE MODE;",
        "    EXCEPTION WHEN lock_not_available THEN",
        "      RAISE EXCEPTION 'M16 expand: sin lock sobre aportes.webhook_pasarela en %; no se toca nada', current_setting('lock_timeout');",
        "    END;",
        "    IF to_regclass('aportes.webhook_pasarela_previa') IS NOT NULL THEN",
        "      RAISE EXCEPTION 'M16 expand: ya existe aportes.webhook_pasarela_previa y webhook_pasarela no esta particionada; resolver a mano';",
        "    END IF;",
        "    ALTER TABLE aportes.webhook_pasarela RENAME TO webhook_pasarela_previa;",
        "    FOR i IN SELECT ic.relname FROM pg_index x JOIN pg_class ic ON ic.oid = x.indexrelid",
        "              WHERE x.indrelid = 'aportes.webhook_pasarela_previa'::regclass LOOP",
        "      EXECUTE format('ALTER INDEX aportes.%I RENAME TO %I', i.relname, i.relname || '_previa');",
        "    END LOOP;",
        "    IF to_regclass('aportes.historial_estado_webhook') IS NOT NULL THEN",
        "      ALTER TABLE aportes.historial_estado_webhook DROP CONSTRAINT IF EXISTS fk_historial_estado_webhook_webhook_id;",
        "    END IF;",
        "    RAISE NOTICE 'M16 expand: webhook_pasarela apartada como webhook_pasarela_previa (% filas, ninguna borrada)',",
        "      (SELECT count(*) FROM aportes.webhook_pasarela_previa);",
        "  END IF;",
        "END $m16e$;"]


def sql_copiar_webhook(columnas):
    """F1.L1.M16 · MIGRATE: copia la previa a la particionada y verifica por NOTICE; aborta si falta una fila."""
    cols = ", ".join(columnas)
    return [
        "-- F1.L1.M16 · MIGRATE: copia idempotente (por id + recibido_en) desde la previa, con conteos.",
        "DO $m16c$",
        "DECLARE",
        "  m RECORD;",
        "  n_origen BIGINT;",
        "  n_antes BIGINT;",
        "  n_copiadas BIGINT := 0;",
        "  n_despues BIGINT;",
        "  n_faltan BIGINT;",
        "BEGIN",
        "  IF to_regclass('aportes.webhook_pasarela_previa') IS NULL THEN",
        "    RETURN;",
        "  END IF;",
        "  PERFORM set_config('row_security', 'off', true);",
        "  -- Una particion por cada mes con datos dentro de la ventana de 24 meses (lo anterior va al desborde).",
        "  FOR m IN SELECT DISTINCT date_trunc('month', recibido_en AT TIME ZONE 'UTC')::date AS mes",
        "             FROM aportes.webhook_pasarela_previa",
        "            WHERE recibido_en >= now() - interval '24 months' AND recibido_en < now() + interval '3 months' LOOP",
        "    EXECUTE format('CREATE TABLE IF NOT EXISTS aportes.webhook_pasarela_%s PARTITION OF aportes.webhook_pasarela '",
        "                   'FOR VALUES FROM (%L) TO (%L)', to_char(m.mes, 'YYYYMM'),",
        "                   m.mes::timestamp AT TIME ZONE 'UTC', (m.mes + interval '1 month') AT TIME ZONE 'UTC');",
        "  END LOOP;",
        "  SELECT count(*) INTO n_origen FROM aportes.webhook_pasarela_previa;",
        "  SELECT count(*) INTO n_antes FROM aportes.webhook_pasarela;",
        "  IF n_antes < n_origen THEN",
        f"    INSERT INTO aportes.webhook_pasarela ({cols})",
        f"    SELECT {cols} FROM aportes.webhook_pasarela_previa",
        "    ON CONFLICT (id, recibido_en) DO NOTHING;",
        "    GET DIAGNOSTICS n_copiadas = ROW_COUNT;",
        "  END IF;",
        "  SELECT count(*) INTO n_despues FROM aportes.webhook_pasarela;",
        "  SELECT count(*) INTO n_faltan FROM aportes.webhook_pasarela_previa o",
        "   WHERE NOT EXISTS (SELECT 1 FROM aportes.webhook_pasarela d WHERE d.id = o.id AND d.recibido_en = o.recibido_en);",
        "  RAISE NOTICE 'M16 migrate: origen=% destino_antes=% copiadas=% destino_despues=% faltan=%',",
        "    n_origen, n_antes, n_copiadas, n_despues, n_faltan;",
        "  IF n_faltan > 0 THEN",
        "    RAISE EXCEPTION 'M16 migrate: % filas de webhook_pasarela_previa no quedaron en la particionada', n_faltan;",
        "  END IF;",
        "END $m16c$;"]


def sql_poblar_webhook_clave():
    """F1.L1.M16 · MIGRATE de la idempotencia: una clave por aviso copiado (solo mientras la previa exista)."""
    return [
        "-- F1.L1.M16 · MIGRATE: la clave global de cada aviso copiado (idempotente; aborta si falta una).",
        "DO $m16k$",
        "DECLARE",
        "  n_faltan BIGINT;",
        "BEGIN",
        "  IF to_regclass('aportes.webhook_pasarela_previa') IS NULL THEN",
        "    RETURN;",
        "  END IF;",
        "  IF (SELECT count(*) FROM aportes.webhook_clave) < (SELECT count(*) FROM aportes.webhook_pasarela) THEN",
        "    INSERT INTO aportes.webhook_clave (proveedor_id, clave_idempotencia, webhook_id, recibido_en)",
        "    SELECT proveedor_id, clave_idempotencia, id, recibido_en FROM aportes.webhook_pasarela",
        "    ON CONFLICT (proveedor_id, clave_idempotencia) DO NOTHING;",
        "  END IF;",
        "  SELECT count(*) INTO n_faltan FROM aportes.webhook_pasarela w",
        "   WHERE NOT EXISTS (SELECT 1 FROM aportes.webhook_clave c",
        "                      WHERE c.proveedor_id = w.proveedor_id AND c.clave_idempotencia = w.clave_idempotencia);",
        "  RAISE NOTICE 'M16 migrate: webhook_clave=% avisos_sin_clave=%', (SELECT count(*) FROM aportes.webhook_clave), n_faltan;",
        "  IF n_faltan > 0 THEN",
        "    RAISE EXCEPTION 'M16 migrate: % avisos quedaron sin su clave de idempotencia', n_faltan;",
        "  END IF;",
        "END $m16k$;"]


def escribir_contract_webhook_m16():
    """F1.L1.M16 · CONTRACT: DROP de `webhook_pasarela_previa` solo si cada fila esta en la particionada."""
    contract = OUT / "15_infra" / "contract_m16_webhook_previa.sql"
    if not CONTRAER_WEBHOOK_M16:
        if contract.exists():
            contract.unlink()
        return
    C = ["-- F1.L1.M16 · CONTRACT: quita `aportes.webhook_pasarela_previa` (la tabla comun que la particionada reemplazo).",
         "-- Generado por scripts/generar_ddl.py — no editar a mano. Lo enciende CONTRAER_WEBHOOK_M16 (scripts/modelo.py),",
         "-- y solo tras el conteo y un respaldo restaurado en TEST (97.3.6). Si falta UNA fila en la particionada, aborta",
         f"-- sin borrar nada. Si no obtiene el lock en {LOCK_TIMEOUT_H4S5M6} aborta. DROP sin CASCADE.",
         "-- REVERSA: restaurar desde el pg_dump previo (pg_dump -t aportes.webhook_pasarela_previa) y apagar la bandera.",
         "",
         "DO $m16d$",
         "DECLARE",
         "  n_faltan BIGINT;",
         "BEGIN",
         "  IF to_regclass('aportes.webhook_pasarela_previa') IS NULL THEN",
         "    RAISE NOTICE 'M16 contract: webhook_pasarela_previa ya no existe';",
         "    RETURN;",
         "  END IF;",
         f"  PERFORM set_config('lock_timeout', '{LOCK_TIMEOUT_H4S5M6}', true);",
         "  PERFORM set_config('row_security', 'off', true);",
         "  BEGIN",
         "    LOCK TABLE aportes.webhook_pasarela_previa IN EXCLUSIVE MODE;",
         "  EXCEPTION WHEN lock_not_available THEN",
         "    RAISE EXCEPTION 'M16 contract: sin lock sobre webhook_pasarela_previa en %; no se borra nada', current_setting('lock_timeout');",
         "  END;",
         "  SELECT count(*) INTO n_faltan FROM aportes.webhook_pasarela_previa o",
         "   WHERE NOT EXISTS (SELECT 1 FROM aportes.webhook_pasarela d WHERE d.id = o.id AND d.recibido_en = o.recibido_en);",
         "  IF n_faltan > 0 THEN",
         "    RAISE EXCEPTION 'M16 contract: % filas de la previa no estan en la particionada; no se borra nada', n_faltan;",
         "  END IF;",
         "  DROP TABLE aportes.webhook_pasarela_previa;",
         "  RAISE NOTICE 'M16 contract: webhook_pasarela_previa eliminada (0 faltantes)';",
         "END $m16d$;",
         ""]
    contract.write_text("\n".join(C), encoding="utf-8")


def escribir_contract_l2s1m2():
    """CONTRACT del retiro de las tablas de subastas (D27): aborta si hay filas, si no DROP sin CASCADE."""
    contract = OUT / "15_infra" / "contract_l2s1m2_subastas.sql"
    if not CONTRAER_L2S1M2:
        if contract.exists():
            contract.unlink()
        return
    esq = RETIRO_L2S1M2_ESQUEMA
    lista = ", ".join(f"'{t}'" for t in RETIRO_L2S1M2)
    C = ["-- tanda2-l2 H1.S1.M2 · CONTRACT: quita las tablas de la subasta de cupos y la cesion de turno de `entregas`.",
         "-- Generado por scripts/generar_ddl.py — no editar a mano. Lo enciende CONTRAER_L2S1M2 (scripts/modelo.py).",
         "-- Toma LOCK EXCLUSIVE de las cuatro, cuenta sus filas y, si hay UNA sola, aborta todo aplicar.sql sin borrar",
         "-- nada. Sin filas: DROP TABLE sin CASCADE, hijas antes que padres (si algo todavia depende de una, falla).",
         f"-- Si no obtiene un lock en {LOCK_TIMEOUT_H4S5M6} aborta sin borrar nada. En una base nueva no hay nada que quitar.",
         "-- REVERSA: restaurar las tablas desde el respaldo previo (pg_dump -t entregas.<tabla>) y apagar la bandera.",
         "",
         "DO $l2s1m2c$",
         "DECLARE",
         "  t TEXT;",
         "  n BIGINT;",
         "  rls_previo TEXT := current_setting('row_security');",
         "BEGIN",
         "  PERFORM set_config('row_security', 'off', true);",
         f"  PERFORM set_config('lock_timeout', '{LOCK_TIMEOUT_H4S5M6}', true);",
         f"  FOREACH t IN ARRAY ARRAY[{lista}] LOOP",
         f"    CONTINUE WHEN to_regclass(format('{esq}.%I', t)) IS NULL;",
         "    BEGIN",
         f"      EXECUTE format('LOCK TABLE {esq}.%I IN EXCLUSIVE MODE', t);",
         "    EXCEPTION WHEN lock_not_available THEN",
         f"      RAISE EXCEPTION 'L2.S1.M2 contract %: sin lock sobre {esq}.% en %; no se borra nada', t, t, current_setting('lock_timeout');",
         "    END;",
         "  END LOOP;",
         "  -- 1.a pasada: se cuentan las cuatro ANTES de borrar ninguna. Una sola fila aborta todo.",
         f"  FOREACH t IN ARRAY ARRAY[{lista}] LOOP",
         f"    CONTINUE WHEN to_regclass(format('{esq}.%I', t)) IS NULL;",
         f"    EXECUTE format('SELECT count(*) FROM {esq}.%I', t) INTO n;",
         "    RAISE NOTICE 'L2.S1.M2 contract %: % filas', t, n;",
         "    IF n > 0 THEN",
         f"      RAISE EXCEPTION 'L2.S1.M2 contract %: {esq}.% tiene % filas; no se borra nada (D27 exige conteo 0)', t, t, n;",
         "    END IF;",
         "  END LOOP;",
         "  -- 2.a pasada: hijas antes que padres, sin CASCADE.",
         f"  FOREACH t IN ARRAY ARRAY[{lista}] LOOP",
         f"    IF to_regclass(format('{esq}.%I', t)) IS NULL THEN",
         f"      RAISE NOTICE 'L2.S1.M2 contract %: {esq}.% ya no existe', t, t;",
         "      CONTINUE;",
         "    END IF;",
         f"    EXECUTE format('DROP TABLE {esq}.%I', t);",
         f"    RAISE NOTICE 'L2.S1.M2 contract %: {esq}.% eliminada (0 filas)', t, t;",
         "  END LOOP;",
         "  PERFORM set_config('row_security', rls_previo, true);",
         "END $l2s1m2c$;",
         ""]
    contract.write_text("\n".join(C), encoding="utf-8")


def escribir_contract_h5s1m3():
    """CONTRACT del organizador profesional (D25): cuenta las filas de cada tabla (queda en el log) y la borra sin CASCADE."""
    contract = OUT / "15_infra" / "contract_h5s1m3_organizador_profesional.sql"
    if not CONTRAER_H5S1M3:
        if contract.exists():
            contract.unlink()
        return
    esq = RETIRO_H5S1M3_ESQUEMA
    t_esq, t_tabla, t_trigger, t_funcion = RETIRO_H5S1M3_TRIGGER
    lista = ", ".join(f"'{t}'" for t in RETIRO_H5S1M3)
    funciones = ", ".join(f"'{f}'" for f in RETIRO_H5S1M3_FUNCIONES)
    C = ["-- H5.S1.M3 · CONTRACT: quita las tablas del organizador profesional de `organizador` (D25, ADR-072; Pablo, 2026-12-10).",
         "-- Generado por scripts/generar_ddl.py — no editar a mano. Lo enciende CONTRAER_H5S1M3 (scripts/modelo.py).",
         "-- DESTRUCTIVO: borra las filas de las seis tablas. NO se aplica sin el respaldo restaurado y el conteo previo",
         "-- (regla 97.3.6): eso lo hace el orquestador, no este archivo. Antes de borrar deja en el log cuantas filas tenia",
         "-- cada tabla (RAISE NOTICE) para que el conteo previo quede en la salida de la aplicacion.",
         f"-- Orden: se quita el trigger {t_trigger} de {t_esq}.{t_tabla} (R-ORG-02), luego DROP TABLE sin CASCADE y al final las funciones,",
         "-- hijas antes que padres (si algo todavia depende de una tabla, falla y no se borra nada: es una sola transaccion).",
         f"-- Toma LOCK EXCLUSIVE de las seis; si no lo obtiene en {LOCK_TIMEOUT_H4S5M6} aborta sin borrar nada. En una base nueva no hay nada",
         "-- que quitar. Se queda A PROPOSITO lo que aun usa CU-93/CU-95/CU-96 o grupos (ver CONTRAER_H5S1M3 en modelo.py).",
         "-- REVERSA: restaurar las seis tablas desde el pg_dump previo y apagar la bandera.",
         "",
         "DO $h5s1m3c$",
         "DECLARE",
         "  t TEXT;",
         "  n BIGINT;",
         "  f OID;",
         "  rls_previo TEXT := current_setting('row_security');",
         "BEGIN",
         "  PERFORM set_config('row_security', 'off', true);",
         f"  PERFORM set_config('lock_timeout', '{LOCK_TIMEOUT_H4S5M6}', true);",
         f"  FOREACH t IN ARRAY ARRAY[{lista}] LOOP",
         f"    CONTINUE WHEN to_regclass(format('{esq}.%I', t)) IS NULL;",
         "    BEGIN",
         f"      EXECUTE format('LOCK TABLE {esq}.%I IN EXCLUSIVE MODE', t);",
         "    EXCEPTION WHEN lock_not_available THEN",
         f"      RAISE EXCEPTION 'H5.S1.M3 contract %: sin lock sobre {esq}.% en %; no se borra nada', t, t, current_setting('lock_timeout');",
         "    END;",
         "  END LOOP;",
         f"  IF to_regclass('{t_esq}.{t_tabla}') IS NOT NULL THEN",
         f"    EXECUTE 'DROP TRIGGER IF EXISTS {t_trigger} ON {t_esq}.{t_tabla}';",
         "  END IF;",
         "  -- Una pasada para contar (queda en el log) y otra, hijas antes que padres, para borrar.",
         f"  FOREACH t IN ARRAY ARRAY[{lista}] LOOP",
         f"    CONTINUE WHEN to_regclass(format('{esq}.%I', t)) IS NULL;",
         f"    EXECUTE format('SELECT count(*) FROM {esq}.%I', t) INTO n;",
         "    RAISE NOTICE 'H5.S1.M3 contract %: % filas (se borran)', t, n;",
         "  END LOOP;",
         f"  FOREACH t IN ARRAY ARRAY[{lista}] LOOP",
         f"    CONTINUE WHEN to_regclass(format('{esq}.%I', t)) IS NULL;",
         f"    EXECUTE format('DROP TABLE {esq}.%I', t);",
         f"    RAISE NOTICE 'H5.S1.M3 contract %: {esq}.% eliminada', t, t;",
         "  END LOOP;",
         "  -- Las funciones al final: el trigger de inmutabilidad del contrato cayo con su tabla.",
         f"  EXECUTE 'DROP FUNCTION IF EXISTS {t_funcion}';",
         f"  FOR f IN SELECT p.oid FROM pg_proc p WHERE p.proname = ANY (ARRAY[{funciones}]) LOOP",
         "    EXECUTE format('DROP FUNCTION %s', f::regprocedure);",
         "  END LOOP;",
         "  PERFORM set_config('row_security', rls_previo, true);",
         "END $h5s1m3c$;",
         ""]
    contract.write_text("\n".join(C), encoding="utf-8")


def escribir_contract_f2m3():
    """CONTRACT del respaldo empresarial y del aval (F2.M3/F2.M5): DROP COLUMN y DROP TABLE sin CASCADE, con conteo previo."""
    contract = OUT / "15_infra" / "contract_f2m3_respaldo_y_aval.sql"
    if not CONTRAER_F2M3:
        if contract.exists():
            contract.unlink()
        return
    tablas = [f"{e}.{t}" for e, t in RETIRO_F2M3_TABLAS]
    columnas = [f"{e}.{t}.{c}" for e, t, c in RETIRO_F2M3_COLUMNAS]
    arr_t = "ARRAY[" + ", ".join(f"'{x}'" for x in tablas) + "]"
    arr_c = "ARRAY[" + ", ".join(f"'{x}'" for x in columnas) + "]"
    C = ["-- F2.M3 / F2.M5 · CONTRACT: quita el respaldo empresarial y el aval entre participantes (D5/F2, D13; Pablo, 2026-12-08).",
         "-- Generado por scripts/generar_ddl.py — no editar a mano. Lo enciende CONTRAER_F2M3 (scripts/modelo.py).",
         "-- DESTRUCTIVO: borra las filas de las tablas y el valor de las columnas. NO se aplica sin el respaldo restaurado y el",
         "-- conteo previo (regla 97.3.6): eso lo hace el orquestador, no este archivo. Antes de borrar deja en el log cuantas",
         "-- filas tenia cada tabla (RAISE NOTICE) para que el conteo previo quede en la salida de la aplicacion.",
         "-- Los asientos contables NO se tocan (el mayor es append-only, regla 91.1.3). Columnas primero (sus CHECK caen con",
         "-- ellas), luego DROP TABLE sin CASCADE, hijas antes que padres: si algo todavia depende de una tabla, falla y no se",
         f"-- borra nada (una sola transaccion). Toma LOCK EXCLUSIVE de cada una; si no lo obtiene en {LOCK_TIMEOUT_H4S5M6} aborta.",
         "-- En una base nueva no hay nada que quitar.",
         "-- REVERSA: restaurar tablas y columnas desde el pg_dump previo y apagar la bandera.",
         "",
         "DO $f2m3c$",
         "DECLARE",
         "  t TEXT;",
         "  partes TEXT[];",
         "  n BIGINT;",
         "  rls_previo TEXT := current_setting('row_security');",
         "BEGIN",
         "  PERFORM set_config('row_security', 'off', true);",
         f"  PERFORM set_config('lock_timeout', '{LOCK_TIMEOUT_H4S5M6}', true);",
         f"  FOREACH t IN ARRAY {arr_t} LOOP",
         "    CONTINUE WHEN to_regclass(t) IS NULL;",
         "    BEGIN",
         "      EXECUTE format('LOCK TABLE %s IN EXCLUSIVE MODE', t);",
         "    EXCEPTION WHEN lock_not_available THEN",
         "      RAISE EXCEPTION 'F2.M3 contract: sin lock sobre % en %; no se borra nada', t, current_setting('lock_timeout');",
         "    END;",
         "    EXECUTE format('SELECT count(*) FROM %s', t) INTO n;",
         "    RAISE NOTICE 'F2.M3 contract %: % filas (se borran)', t, n;",
         "  END LOOP;",
         f"  FOREACH t IN ARRAY {arr_c} LOOP",
         "    partes := string_to_array(t, '.');",
         "    CONTINUE WHEN to_regclass(partes[1] || '.' || partes[2]) IS NULL;",
         "    EXECUTE format('ALTER TABLE %I.%I DROP COLUMN IF EXISTS %I', partes[1], partes[2], partes[3]);",
         "    RAISE NOTICE 'F2.M3 contract %: columna quitada', t;",
         "  END LOOP;",
         f"  FOREACH t IN ARRAY {arr_t} LOOP",
         "    CONTINUE WHEN to_regclass(t) IS NULL;",
         "    EXECUTE format('DROP TABLE %s', t);",
         "    RAISE NOTICE 'F2.M3 contract %: eliminada', t;",
         "  END LOOP;",
         "  PERFORM set_config('row_security', rls_previo, true);",
         "END $f2m3c$;",
         ""]
    contract.write_text("\n".join(C), encoding="utf-8")


def escribir_contract_l3m08():
    """CONTRACT de la baja de grupos.periodo.monto_recaudado (F1.L3.M08): cuenta las filas con valor y quita CHECK y columna."""
    contract = OUT / "15_infra" / "contract_l3m08_periodo_monto_recaudado.sql"
    if not CONTRAER_L3M08:
        if contract.exists():
            contract.unlink()
        return
    esq, tabla, columna, ck = RETIRO_L3M08
    C = ["-- F1.L3.M08 (H1.S1.M17) · CONTRACT: quita la segunda fuente del recaudado (regla 91.1.5): grupos.periodo.monto_recaudado.",
         "-- Generado por scripts/generar_ddl.py — no editar a mano. Lo enciende CONTRAER_L3M08 (scripts/modelo.py).",
         "-- DESTRUCTIVO: borra el valor de la columna. NO se aplica sin el respaldo restaurado y probado (regla 97.3.6): lo hace el",
         "-- orquestador, no este archivo. Antes de borrar deja en el log (RAISE NOTICE) cuantas filas tiene la tabla y cuantas",
         f"-- tenian {columna} distinto de cero. Nadie leia la columna: el recaudado sale del mayor. Sin CASCADE.",
         f"-- Toma LOCK EXCLUSIVE de {esq}.{tabla}; si no lo obtiene en {LOCK_TIMEOUT_H4S5M6} aborta sin borrar nada. Una base nueva no tiene nada que quitar.",
         "-- REVERSA: restaurar la columna desde el pg_dump previo y apagar la bandera.",
         "",
         "DO $l3m08c$",
         "DECLARE",
         "  total BIGINT;",
         "  con_valor BIGINT;",
         "  rls_previo TEXT := current_setting('row_security');",
         "BEGIN",
         f"  IF to_regclass('{esq}.{tabla}') IS NULL THEN",
         "    RETURN;",
         "  END IF;",
         "  PERFORM set_config('row_security', 'off', true);",
         f"  PERFORM set_config('lock_timeout', '{LOCK_TIMEOUT_H4S5M6}', true);",
         "  BEGIN",
         f"    LOCK TABLE {esq}.{tabla} IN EXCLUSIVE MODE;",
         "  EXCEPTION WHEN lock_not_available THEN",
         f"    RAISE EXCEPTION 'F1.L3.M08 contract: sin lock sobre {esq}.{tabla} en %; no se borra nada', current_setting('lock_timeout');",
         "  END;",
         "  IF EXISTS (SELECT 1 FROM information_schema.columns",
         f"             WHERE table_schema = '{esq}' AND table_name = '{tabla}' AND column_name = '{columna}') THEN",
         f"    EXECUTE 'SELECT count(*), count(*) FILTER (WHERE {columna} <> 0) FROM {esq}.{tabla}' INTO total, con_valor;",
         f"    RAISE NOTICE 'F1.L3.M08 contract {esq}.{tabla}: % filas, % con {columna} distinto de cero (se borra el valor)', total, con_valor;",
         f"    ALTER TABLE {esq}.{tabla} DROP CONSTRAINT IF EXISTS {ck};",
         f"    ALTER TABLE {esq}.{tabla} DROP COLUMN {columna};",
         f"    RAISE NOTICE 'F1.L3.M08 contract: {columna} y {ck} quitados de {esq}.{tabla}';",
         "  END IF;",
         "  PERFORM set_config('row_security', rls_previo, true);",
         "END $l3m08c$;",
         ""]
    contract.write_text("\n".join(C), encoding="utf-8")


def escribir_contract_f2l4m01():
    """CONTRACT de la doble aprobacion de retiros (F2.L4.M01): quita el CHECK y la columna; aborta si queda una orden EN_REVISION."""
    contract = OUT / "15_infra" / "contract_f2l4m01_doble_aprobacion.sql"
    if not CONTRAER_F2L4M01:
        if contract.exists():
            contract.unlink()
        return
    esq, tabla, columna, ck = RETIRO_F2L4M01
    C = ["-- F2.L4.M01 · CONTRACT: quita la doble aprobacion humana de retiros (ADR-055/P-09, D5).",
         "-- Generado por scripts/generar_ddl.py — no editar a mano. Lo enciende CONTRAER_F2L4M01 (scripts/modelo.py).",
         f"-- Toma LOCK EXCLUSIVE de {esq}.{tabla}; si queda UNA orden EN_REVISION (esperaba la segunda firma, que ya no",
         "-- existe) ABORTA todo aplicar.sql sin borrar nada: se resuelve antes (se autoriza o se rechaza).",
         f"-- Sin ordenes en revision: DROP CONSTRAINT {ck} y DROP COLUMN {columna} (sin CASCADE). El valor de la columna",
         "-- no se conserva; quien firmo una orden vieja sigue en `aprobada_por`. En una base nueva no hay nada que quitar.",
         f"-- Si no obtiene el lock en {LOCK_TIMEOUT_H4S5M6} aborta sin borrar nada.",
         "-- REVERSA: restaurar la columna desde el pg_dump previo (el valor era derivable: monto >= umbral) y apagar la bandera.",
         "",
         "DO $f2l4m01c$",
         "DECLARE",
         "  n BIGINT;",
         "  rls_previo TEXT := current_setting('row_security');",
         "BEGIN",
         f"  IF to_regclass('{esq}.{tabla}') IS NULL THEN",
         "    RETURN;",
         "  END IF;",
         "  PERFORM set_config('row_security', 'off', true);",
         f"  PERFORM set_config('lock_timeout', '{LOCK_TIMEOUT_H4S5M6}', true);",
         "  BEGIN",
         f"    LOCK TABLE {esq}.{tabla} IN EXCLUSIVE MODE;",
         "  EXCEPTION WHEN lock_not_available THEN",
         f"    RAISE EXCEPTION 'F2.L4.M01 contract: sin lock sobre {esq}.{tabla} en %; no se borra nada', current_setting('lock_timeout');",
         "  END;",
         f"  SELECT count(*) INTO n FROM {esq}.{tabla} WHERE estado = 'EN_REVISION';",
         "  IF n > 0 THEN",
         "    RAISE EXCEPTION 'F2.L4.M01 contract: % ordenes de retiro EN_REVISION; resolverlas antes (no existe segunda firma); no se borra nada', n;",
         "  END IF;",
         f"  ALTER TABLE {esq}.{tabla} DROP CONSTRAINT IF EXISTS {ck};",
         f"  ALTER TABLE {esq}.{tabla} DROP COLUMN IF EXISTS {columna};",
         f"  RAISE NOTICE 'F2.L4.M01 contract: {columna} y {ck} quitados de {esq}.{tabla}';",
         "  PERFORM set_config('row_security', rls_previo, true);",
         "END $f2l4m01c$;",
         ""]
    contract.write_text("\n".join(C), encoding="utf-8")


def escribir_contract_h3s8m3():
    """CONTRACT del retiro de la exencion de comision (D21): aborta si la tabla tiene filas, si no DROP sin CASCADE."""
    contract = OUT / "15_infra" / "contract_h3s8m3_exencion_comision.sql"
    if not CONTRAER_H3S8M3:
        if contract.exists():
            contract.unlink()
        return
    esq = RETIRO_H3S8M3_ESQUEMA
    lista = ", ".join(f"'{t}'" for t in RETIRO_H3S8M3)
    C = ["-- H3.S8.M3 · CONTRACT: quita la tabla de exenciones de comision de `tarifas` (D21: sin descuentos ni exenciones).",
         "-- Generado por scripts/generar_ddl.py — no editar a mano. Lo enciende CONTRAER_H3S8M3 (scripts/modelo.py).",
         "-- Toma LOCK EXCLUSIVE, cuenta las filas y, si hay UNA sola, aborta todo aplicar.sql sin borrar nada: una",
         "-- exencion cargada a mano la resuelve Pablo con respaldo restaurado (97.3.6). Sin filas: DROP TABLE sin CASCADE.",
         f"-- Si no obtiene el lock en {LOCK_TIMEOUT_H4S5M6} aborta sin borrar nada. En una base nueva no hay nada que quitar.",
         "-- REVERSA: restaurar la tabla desde el respaldo previo (pg_dump -t tarifas.exencion_comision) y apagar la bandera.",
         "",
         "DO $h3s8m3c$",
         "DECLARE",
         "  t TEXT;",
         "  n BIGINT;",
         "  rls_previo TEXT := current_setting('row_security');",
         "BEGIN",
         "  PERFORM set_config('row_security', 'off', true);",
         f"  PERFORM set_config('lock_timeout', '{LOCK_TIMEOUT_H4S5M6}', true);",
         f"  FOREACH t IN ARRAY ARRAY[{lista}] LOOP",
         f"    CONTINUE WHEN to_regclass(format('{esq}.%I', t)) IS NULL;",
         "    BEGIN",
         f"      EXECUTE format('LOCK TABLE {esq}.%I IN EXCLUSIVE MODE', t);",
         "    EXCEPTION WHEN lock_not_available THEN",
         f"      RAISE EXCEPTION 'H3.S8.M3 contract %: sin lock sobre {esq}.% en %; no se borra nada', t, t, current_setting('lock_timeout');",
         "    END;",
         f"    EXECUTE format('SELECT count(*) FROM {esq}.%I', t) INTO n;",
         "    RAISE NOTICE 'H3.S8.M3 contract %: % filas', t, n;",
         "    IF n > 0 THEN",
         f"      RAISE EXCEPTION 'H3.S8.M3 contract %: {esq}.% tiene % filas; no se borra nada (la decision de borrarlas es de Pablo, con respaldo)', t, t, n;",
         "    END IF;",
         f"    EXECUTE format('DROP TABLE {esq}.%I', t);",
         f"    RAISE NOTICE 'H3.S8.M3 contract %: {esq}.% eliminada (0 filas)', t, t;",
         "  END LOOP;",
         "  PERFORM set_config('row_security', rls_previo, true);",
         "END $h3s8m3c$;",
         ""]
    contract.write_text("\n".join(C), encoding="utf-8")


def escribir_convergencia(opcionales):
    """Pone al dia la nulabilidad de una base que YA existe.

    Las tablas se crean con `CREATE TABLE IF NOT EXISTS`, asi que sobre una base ya
    creada un cambio en el `.puml` no llega nunca: el esquema se aplica entero, no
    pasa nada, y el modelo y la base quedan diciendo cosas distintas sin que nadie se
    entere hasta que un INSERT falla en produccion.

    Esto NO es un sistema de migraciones y no hay que confundirlo con uno. Hace UNA
    sola cosa y en UNA sola direccion: **aflojar** el `NOT NULL` de las columnas que el
    modelo declara opcionales. No agrega columnas, no cambia tipos, no aprieta nada y
    no borra nada, asi que no puede perder datos ni fallar por datos existentes —
    `DROP NOT NULL` sobre una columna que ya admite nulos es un no-op—. Todo lo demas
    (una columna nueva, un tipo distinto, un NOT NULL que se quiere imponer) sigue
    necesitando decidirse a mano, y con datos de por medio eso es un trabajo aparte.

    Va DESPUES de las tablas y ANTES de las claves y los indices, que es donde un
    `NOT NULL` de mas podria estorbar.
    """
    L = ["-- Nulabilidad al dia sobre una base que ya existe.",
         "-- Generado por scripts/generar_ddl.py — no editar a mano.",
         "--",
         "-- Solo AFLOJA: cada columna que el modelo declara opcional deja de ser",
         "-- NOT NULL. No agrega columnas, no cambia tipos, no aprieta ni borra nada.",
         "-- Sobre una base recien creada no hace nada: ya nacen asi.",
         "--",
         "-- Existe porque las tablas se crean con CREATE TABLE IF NOT EXISTS: sin esto,",
         "-- un cambio de nulabilidad en el .puml no llega nunca a una base ya creada, y",
         "-- el modelo y la base quedan diciendo cosas distintas hasta que algo falla.",
         "--",
         "-- OJO EN PRODUCCION: aplicar.sql corre todo en UNA transaccion, y cada ALTER",
         "-- toma un ACCESS EXCLUSIVE sobre su tabla. Son cambios de catalogo —no",
         "-- reescriben la tabla, asi que son instantaneos— pero mientras dure la",
         "-- transaccion nadie mas toca esas tablas. Con trafico encima, esto se aplica",
         "-- en una ventana, no a media tarde.",
         ""]
    for tabla, columna in sorted(set(opcionales)):
        L.append(f"ALTER TABLE {tabla} ALTER COLUMN {columna} DROP NOT NULL;")
    L.append("")
    d = OUT / "15_infra"
    d.mkdir(parents=True, exist_ok=True)
    (d / "nulabilidad.sql").write_text("\n".join(L), encoding="utf-8")
    return len(set(opcionales))


# Columnas de `kyc.borrador_onboarding` (hasta H4.S3.M3, `identidad.borrador_onboarding`). No es una entidad del modelo: es el respaldo de un alta a medio
# llenar (la persona confirmó su correo y todavía no terminó). Cada columna sale de una de dos fuentes, y de
# ninguna otra:
#   - `servicios/identidad/src/main/resources/openapi/identidad.yaml` · schema `BorradorOnboarding`
#     (maxLength, enums y que ningún campo es obligatorio en el contrato);
#   - `servicios/identidad/.../BorradorOnboardingRepositorio.java` (nombres de columna, `ON CONFLICT (correo)`,
#     `actualizado_en`/`expira_en` como timestamptz, `paso_pendiente` siempre presente, DELETE al completar).
# Donde el contrato no fija longitud (montoMensualEstimado: `type: string` sin maxLength) se usa TEXT y no se
# inventa un tope. Los DEFAULT y el índice por vencimiento vienen del repositorio (barrido de borradores vencidos).
BORRADOR_COLUMNAS = [
    ("correo", "VARCHAR(150) NOT NULL", "Correo ya confirmado de quien está dándose de alta; identifica el borrador."),
    ("telefono_e164", "VARCHAR(20)", "Teléfono en formato E.164 que la persona cargó."),
    ("nombres", "VARCHAR(80)", "Nombres tal como los escribió la persona."),
    ("apellidos", "VARCHAR(80)", "Apellidos tal como los escribió la persona."),
    ("fecha_nacimiento", "DATE", "Fecha de nacimiento declarada."),
    ("tipo_documento", "VARCHAR(25)", "Tipo de documento elegido."),
    ("numero_documento", "VARCHAR(30)", "Número de documento que la persona cargó."),
    ("lugar_expedicion", "VARCHAR(5)", "Lugar de expedición del documento."),
    ("fecha_expiracion", "DATE", "Vencimiento del documento."),
    ("actividad_economica", "VARCHAR(10)", "Código de actividad económica elegido."),
    ("detalle_actividad", "VARCHAR(100)", "Detalle libre de la actividad."),
    ("origen_de_fondos", "VARCHAR(20)", "Origen de fondos elegido."),
    ("detalle_del_origen", "VARCHAR(100)", "Detalle libre del origen de fondos."),
    ("monto_mensual_estimado", "TEXT", "Monto mensual estimado tal como llegó en el contrato (texto, sin tope declarado)."),
    ("paso_pendiente", "VARCHAR(10) NOT NULL DEFAULT 'datos'", "Paso del alta donde la persona retoma."),
    ("actualizado_en", "TIMESTAMPTZ NOT NULL DEFAULT now()", "Último guardado del borrador."),
    ("expira_en", "TIMESTAMPTZ NOT NULL", "Desde aquí el borrador ya no se ofrece para retomar (siete días desde el último guardado)."),
]
BORRADOR_ENUMS = {
    "tipo_documento": ["CI", "PASAPORTE", "CARNET_EXTRANJERO"],
    "paso_pendiente": ["cuenta", "correo", "documento", "datos", "actividad", "contrato"],
}


# H4.S3.M3 (AMB-F5, AMB-F6): el borrador es expediente a medio cargar y pasa a `kyc`. La copia de la base que ya
# lo tenia en `identidad` la hace migracion_h4s3m3_expediente_a_kyc.sql; la de `identidad` se quita con el contract.
BORRADOR_ESQUEMA = ESQUEMA["16"]


def escribir_infra_borradores():
    """kyc.borrador_onboarding: el alta incompleta para retomarla (ver BORRADOR_COLUMNAS).

    Infraestructura del servicio, como la mensajeria: no es una entidad del modelo. aplicar.sql la incluye
    desde el commit 9cdf705 y el archivo tiene que salir de aca, porque cada corrida vacia sql/15_infra/.
    Idempotente (IF NOT EXISTS): sobre una base que ya la tiene con otros anchos no cambia nada; el tope real
    lo pone el contrato."""
    q, ancho = f"{BORRADOR_ESQUEMA}.borrador_onboarding", max(len(n) for n, _, _ in BORRADOR_COLUMNAS)
    L = ["-- Generado por scripts/generar_ddl.py — no editar a mano.",
         f"-- Borrador del alta incompleta ({BORRADOR_ESQUEMA}): lo que la persona ya cargo para retomar el alta en otro",
         "-- momento. Lo usa BorradorOnboardingRepositorio. Una fila por correo; vence a los 7 dias (expira_en) y",
         "-- se borra al terminar el alta. Anchos y enumerados: contrato BorradorOnboarding (identidad.yaml).",
         f"CREATE TABLE IF NOT EXISTS {q} ("]
    filas = [f"  {n.ljust(ancho)} {t}" for n, t, _ in BORRADOR_COLUMNAS]
    # H4.S3.M3 (regla 97.3.2): la clave primaria lleva nombre explicito; antes era el implicito *_pkey.
    filas.append(f"  CONSTRAINT {ident('pk', BORRADOR_ESQUEMA, 'borrador_onboarding')} PRIMARY KEY (correo)")
    for col, valores in BORRADOR_ENUMS.items():
        lista = ", ".join(f"'{v}'" for v in valores)
        filas.append(f"  CONSTRAINT {ident('ck', BORRADOR_ESQUEMA, 'borrador', col)} CHECK ({col} IN ({lista}))")
    L += [",\n".join(filas), ");", "",
          f"CREATE INDEX IF NOT EXISTS {ident('ix', BORRADOR_ESQUEMA, 'borrador', 'expira')}",
          f"  ON {q} (expira_en);", "",
          f"COMMENT ON TABLE {q} IS 'Datos de un alta a medio llenar para retomarla; se borra al completar el alta.';"]
    for n, _, comentario in BORRADOR_COLUMNAS:
        L.append(f"COMMENT ON COLUMN {q}.{n} IS '{comentario}';")
    L += ["", "-- Los permisos por defecto del esquema dan SELECT/INSERT/UPDATE; el borrador ademas se borra al",
          "-- confirmar el alta (BorradorOnboardingRepositorio.eliminar).",
          f"GRANT SELECT, INSERT, UPDATE, DELETE ON {q} TO {rol_de(BORRADOR_ESQUEMA)};", ""]
    d = OUT / "15_infra"
    d.mkdir(parents=True, exist_ok=True)
    (d / "borradores.sql").write_text("\n".join(L), encoding="utf-8")



def escribir_orquestador(mods):
    L = ["-- Aplica el esquema completo en orden.",
         "--   psql -v ON_ERROR_STOP=1 -f sql/aplicar.sql",
         "-- Generado por scripts/generar_ddl.py — no editar a mano.",
         "",
         "\\set ON_ERROR_STOP on",
         "-- READ COMMITTED explicito (F-3 de REV-I11): el contract de H4.S5.M6 toma LOCK y despues compara;",
         "-- eso solo ve lo confirmado si cada sentencia toma su propio snapshot. Con REPEATABLE READ o",
         "-- SERIALIZABLE por defecto (default_transaction_isolation del servidor, la base, el rol o PGOPTIONS)",
         "-- el snapshot seria el de la primera sentencia, anterior al LOCK, y se perderia un dato confirmado.",
         "BEGIN ISOLATION LEVEL READ COMMITTED;",
         "",
         "-- El DDL califica cada tabla con su esquema. El search_path existe para",
         "-- el SQL escrito a mano que viene despues (restricciones, semillas,",
         "-- prueba de humo), que referencia las tablas por nombre simple.",
         "-- Los 307 nombres de tabla son unicos, asi que resuelve sin ambiguedad.",
         SEARCH_PATH_SQL,
         "",
         "-- 1) Base",
         "\\ir 00_base/00_extensiones.sql",
         "\\ir 00_base/01_roles.sql",
         "-- Un esquema y un rol por servicio (ADR-017): la frontera entre",
         "-- servicios es el GRANT, no una convención de nombres.",
         "\\ir 00_base/02_esquemas.sql",
         "",
         "-- 2) Tablas (una por archivo, agrupadas por módulo)"]
    for k, d in sorted(mods.items()):
        carpeta = f"{k}_{MODULOS[k][1].split('_', 1)[1]}"
        L.append(f"--    módulo {k} — {MODULOS[k][0]}")
        for alias in d["orden"]:
            L.append(f"\\ir 10_tablas/{carpeta}/{d['entidades'][alias]['tabla']}.sql")
    L += ["", "-- 2b) Infraestructura de mensajería por esquema (ADR-027)",
          "\\ir 15_infra/mensajeria.sql"]
    L += ["", "-- 2b') Columnas opcionales nuevas sobre una base que ya existe.",
          "\\ir 15_infra/columnas_agregadas.sql"]
    L += ["", "-- 2c) Nulabilidad al día sobre una base que ya existe.",
          "--     Solo afloja lo que el modelo declara opcional; no es un sistema de",
          "--     migraciones. Sobre una base recién creada no hace nada.",
          "\\ir 15_infra/nulabilidad.sql"]
    L += ["", "-- 2c') GU-17: operadores con la fecha ficticia pasan a «sin dato» (una sola vez, acotado por corte).",
          "\\ir 15_infra/correccion_gu17_fecha_ficticia.sql"]
    L += ["", "-- 2c'') R10-14: cuentas destino autodeclaradas vuelven a PENDIENTE, con rastro (idempotente).",
          "\\ir 15_infra/correccion_r1014_cuentas_autodeclaradas.sql"]
    L += ["", "-- 2c''-bis) R-PUB-02/03: lo gastado en publicidad, con 4 decimales y contado desde los cargos (una sola vez).",
          "\\ir 15_infra/correccion_topes_de_publicidad.sql"]
    L += ["", "-- 2c\'\') condicion 126: las compras de antes toman la pieza de su producto (solo donde falta).",
          "\\ir 15_infra/correccion_126_pieza_de_la_compra.sql"]
    L += ["", "-- 2c\'\') 303: las filas repetidas por sembrar en dias distintos se cierran (antes de R-TAR-32).",
          "\\ir 15_infra/correccion_303_semillas_sin_repetidos.sql"]
    L += ["", "-- 2c\'\') 304: las entregas pagadas de antes toman la fecha y el monto de su orden acreditada (solo donde falta).",
          "\\ir 15_infra/correccion_304_entrega_pagada.sql"]
    L += ["", "-- 2c'') R-BIL-66: antes del indice, cada cuota queda con a lo sumo una orden de cobro viva (idempotente).",
          "\\ir 15_infra/correccion_ordenes_de_cobro_vivas.sql"]
    L += ["", "-- 2c\'\'\') H4.S5.M6: tablas AML/listas/ROS de auditoria a cumplimiento (copia idempotente, antes de las FK).",
          "\\ir 15_infra/migracion_h4s5m6_aml_a_cumplimiento.sql"]
    if CONTRAER_H4S5M6:
        L += ["", "-- 2c\'\'\'\') H4.S5.M6: contract — quita las tablas de auditoria (encendido tras el conteo en TEST).",
              "\\ir 15_infra/contract_h4s5m6_aml_auditoria.sql"]
    L += ["", "-- 2d) Borradores de onboarding incompleto.",
          "\\ir 15_infra/borradores.sql"]
    L += ["", "-- 2d') H4.S3.M3: expediente de identidad a kyc (copia idempotente, antes de las FK).",
          "\\ir 15_infra/migracion_h4s3m3_expediente_a_kyc.sql"]
    if CONTRAER_H4S3M3:
        L += ["", "-- 2d'') H4.S3.M3: contract — quita el expediente de identidad (encendido tras el conteo en TEST).",
              "\\ir 15_infra/contract_h4s3m3_expediente_identidad.sql"]
    if CONTRAER_WEBHOOK_M16:
        L += ["", "-- 2d'') F1.L1.M16: contract — quita webhook_pasarela_previa (aborta si falta una fila en la particionada).",
              "\\ir 15_infra/contract_m16_webhook_previa.sql"]
    if CONTRAER_L2S1M2:
        L += ["", "-- 2d''') L2.S1.M2: contract — quita las tablas de subastas y cesion de entregas (aborta si tienen filas).",
              "\\ir 15_infra/contract_l2s1m2_subastas.sql"]
    if CONTRAER_F2L4M01:
        L += ["", "-- 2d4) F2.L4.M01: contract — quita la doble aprobacion de retiros (aborta si queda una orden EN_REVISION).",
              "\\ir 15_infra/contract_f2l4m01_doble_aprobacion.sql"]
    if CONTRAER_H3S8M3:
        L += ["", "-- 2d4') H3.S8.M3: contract — quita la tabla de exenciones de comision (aborta si tiene filas).",
              "\\ir 15_infra/contract_h3s8m3_exencion_comision.sql"]
    if CONTRAER_H5S1M3:
        L += ["", "-- 2d5) H5.S1.M3: contract — quita las tablas del organizador profesional (DESTRUCTIVO: solo con respaldo y conteo, 97.3.6).",
              "\\ir 15_infra/contract_h5s1m3_organizador_profesional.sql"]
    if CONTRAER_L3M08:
        L += ["", "-- 2d7) F1.L3.M08: contract — quita grupos.periodo.monto_recaudado (DESTRUCTIVO: solo con respaldo restaurado, 97.3.6).",
              "\\ir 15_infra/contract_l3m08_periodo_monto_recaudado.sql"]
    if CONTRAER_F2M3:
        L += ["", "-- 2d6) F2.M3/F2.M5: contract — quita el respaldo empresarial y el aval (DESTRUCTIVO: solo con respaldo y conteo, 97.3.6).",
              "\\ir 15_infra/contract_f2m3_respaldo_y_aval.sql"]
    L += ["", "-- 3) Claves foráneas (después de todas las tablas)"]
    for k in sorted(mods):
        L.append(f"\\ir 20_claves/{k}_{MODULOS[k][1].split('_', 1)[1]}.sql")
    L += ["", "-- 4) Índices y unicidad"]
    for k in sorted(mods):
        L.append(f"\\ir 30_indices/{k}_{MODULOS[k][1].split('_', 1)[1]}.sql")
    L += ["", "-- 5) Sellado de las tablas append-only",
          "\\ir 35_append_only/append_only.sql",
          "", "-- 6) Reglas de negocio y cumplimiento (catálogo de restricciones)",
          "\\ir 40_reglas/restricciones.sql",
          "", "-- 7) Permisos sobre las tablas ya creadas (invariante 11).",
          "--    Va al final: ALTER DEFAULT PRIVILEGES solo cubre lo que se cree",
          "--    despues, y acá las tablas ya existen.",
          "\\ir 00_base/03_permisos.sql", "", "COMMIT;", "",
          "-- Verificación posterior (no forma parte de la aplicación):",
          "--   psql -f sql/50_verificacion/verificaciones.sql",
          "--   psql -f sql/50_verificacion/prueba_humo.sql", ""]
    (OUT / "aplicar.sql").write_text("\n".join(L), encoding="utf-8")


if __name__ == "__main__":
    raise SystemExit(generar())

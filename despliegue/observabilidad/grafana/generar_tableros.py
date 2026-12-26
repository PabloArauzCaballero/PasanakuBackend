#!/usr/bin/env python3
"""Genera los tableros de Grafana (E6): despliegue/observabilidad/grafana/tableros/*.json. No se editan a mano.

    python3 despliegue/observabilidad/grafana/generar_tableros.py               escribe
    python3 despliegue/observabilidad/grafana/generar_tableros.py --verificar   falla si lo versionado no coincide

Orden de lectura: primero lo que le pasa a la gente (lentitud, errores, cantidad), despues lo que lo explica (memoria, base,
colas). Son las cuatro senales de https://sre.google/sre-book/monitoring-distributed-systems/. Cada panel dice en castellano que
muestra y cuando preocuparse. Un panel sin datos dice «Sin medición»: nunca cero.

Las etiquetas que se usan son servicio, ruta como plantilla, metodo, estado, proveedor, canal, adaptador y resultado. Ninguna
identifica a una persona ni lleva un importe (regla 90.2.1).
"""
import json
import pathlib
import sys

SALIDA = pathlib.Path(__file__).resolve().parent / "tableros"
PROM = {"type": "prometheus", "uid": "prometheus"}
# Los limites de color son los mismos umbrales PROVISORIOS de despliegue/alertas/reglas.yml.
VERDE, AMARILLO, ROJO, AZUL, GRIS = "#0aac23", "#fbb315", "#dc3c3d", "#338ced", "#8e8e8e"
# Un color fijo por proveedor y por resultado: el mismo en todos los paneles. Los servicios son 17 y no hay 17 colores que se
# distingan: en sus paneles (los 5 peores) Grafana reparte los suyos y el nombre esta en la leyenda y en el detalle.
PROVEEDORES = {"CORREO_GMAIL_API": "#338ced", "CORREO_SMTP": "#e76624", "PUSH_APP": "#00a888", "SMS_LOCAL": "#d28e05",
               "WHATSAPP_BSP": "#e24d8b", "VOZ_IVR": "#9887ef", "BANDEJA_INTERNA": "#0aac23"}
RESULTADOS = {"ACEPTADO": ("Aceptadas", AZUL), "RECHAZADO": ("Rechazadas", AMARILLO), "TIEMPO_AGOTADO": ("Sin respuesta a tiempo", "#9887ef"),
              "ERROR": ("Sin conexión o con error", ROJO), "ok": ("Bien", AZUL), "error": ("Fallaron y se reintentan", ROJO)}

SUPERFICIES = {"APP_ANDROID": ("App Android", "#00a888"), "APP_IOS": ("App iPhone", AZUL), "APP_WEB": ("App web", "#9887ef"),
               "BACKOFFICE": ("Backoffice", "#d28e05"), "SITIO": ("Sitio", "#e24d8b")}
DESCARTES = {"sesion": ("Demasiados desde un mismo aparato", AMARILLO), "total": ("Demasiados entre todos", "#9887ef"), "grupos_nuevos": ("Demasiados errores distintos", ROJO)}

SERV = 'service_name=~"$servicio"'
HTTP = f'http_server_requests_milliseconds_count{{{SERV},uri!~"/actuator.*"'
BUCKET = f'http_server_requests_milliseconds_bucket{{{SERV},uri!~"/actuator.*"'
LLAM = "aportaya_mensajeria_llamadas_milliseconds"


def nuevos(serie, ventana):
    """Cuanto sumo un contador en la ventana, contando tambien los que nacieron en ella.

    `increase` no sirve para los errores: la serie status=500 nace con el primer error, ya en 1, y para `increase` eso no es un
    aumento. Medido (E6): con la base cortada hubo errores 500 y el tablero decia 0 %. Si el servicio se reinicio, la resta da
    negativo y vale lo que el contador lleva desde entonces.
    """
    return f"(({serie} - {serie} offset {ventana}) >= 0 or {serie})"


def con_error(ventana, por=""):
    """Porcentaje de respuestas 5xx; con pedidos y sin errores es 0, sin pedidos no hay medicion."""
    malos, todos = nuevos(HTTP + ',status=~"5.."}', ventana), nuevos(HTTP + "}", ventana)
    return f"100 * (sum{por} ({malos}) or 0 * sum{por} ({todos})) / (sum{por} ({todos}) > 0)"


def pasos(*pares):
    return {"mode": "absolute", "steps": [{"color": c, "value": v} for c, v in pares]}


def consulta(expr, leyenda="", ref="A", instante=False, tabla=False):
    return {"datasource": PROM, "expr": expr, "legendFormat": leyenda or "__auto", "refId": ref,
            "instant": instante, "range": not instante, "format": "table" if tabla else "time_series"}


def base(tipo, titulo, explica, consultas, unidad, ancho, alto, decimales=None, umbrales=None, maximo=None, minimo=0, fijo=None):
    d = {"unit": unidad, "noValue": "Sin medición", "min": minimo,
         "thresholds": umbrales or pasos((AZUL, None)),
         "color": {"mode": "fixed", "fixedColor": fijo} if fijo else {"mode": "thresholds" if umbrales else "palette-classic"}}
    if tipo in ("stat", "bargauge"):
        # Sin dato no es «todo bien»: va en gris y no en el color del primer umbral.
        d["mappings"] = [{"type": "special", "options": {"match": "null+nan", "result": {"text": "Sin medición", "color": GRIS, "index": 0}}}]
    if decimales is not None:
        d["decimals"] = decimales
    if maximo is not None:
        d["max"] = maximo
    return {"type": tipo, "title": titulo, "description": explica, "datasource": PROM, "targets": consultas,
            "fieldConfig": {"defaults": d, "overrides": []}, "gridPos": {"w": ancho, "h": alto}, "options": {}}


def cifra(titulo, explica, expr, unidad="short", umbrales=None, decimales=None, ancho=6):
    p = base("stat", titulo, explica, [consulta(expr, instante=True)], unidad, ancho, 4, decimales, umbrales, fijo=None if umbrales else AZUL)
    p["options"] = {"reduceOptions": {"calcs": ["lastNotNull"], "fields": "", "values": False}, "colorMode": "value",
                    "graphMode": "none", "textMode": "value", "justifyMode": "auto"}
    return p


def linea(titulo, explica, consultas, unidad="short", ancho=12, alto=8, umbral=None, apilado=False, maximo=None, colores=None):
    p = base("timeseries", titulo, explica, consultas, unidad, ancho, alto, maximo=maximo)
    c = {"drawStyle": "line", "lineWidth": 0 if apilado else 2, "fillOpacity": 80 if apilado else 0, "showPoints": "auto", "pointSize": 4, "spanNulls": False,
         "axisSoftMin": 0, "stacking": {"mode": "normal" if apilado else "none", "group": "A"}}
    if umbral is not None:
        p["fieldConfig"]["defaults"]["thresholds"] = pasos(("transparent", None), (ROJO, umbral))
        c["thresholdsStyle"] = {"mode": "dashed"}
    p["fieldConfig"]["defaults"]["custom"] = c
    for nombre, color in (colores or {}).items():
        titulo, color = color if isinstance(color, tuple) else (nombre, color)
        p["fieldConfig"]["overrides"].append({"matcher": {"id": "byName", "options": nombre}, "properties": [
            {"id": "displayName", "value": titulo}, {"id": "color", "value": {"mode": "fixed", "fixedColor": color}}]})
    p["options"] = {"legend": {"displayMode": "list", "placement": "bottom", "showLegend": True},
                    "tooltip": {"mode": "multi", "sort": "desc"}}
    return p


def barras(titulo, explica, expr, leyenda, unidad, ancho=12, alto=9, umbrales=None, maximo=None):
    p = base("bargauge", titulo, explica, [consulta(expr, leyenda, instante=True)], unidad, ancho, alto, umbrales=umbrales,
             maximo=maximo, fijo=None if umbrales else AZUL)
    p["options"] = {"orientation": "horizontal", "displayMode": "basic", "valueMode": "text", "showUnfilled": True,
                    "reduceOptions": {"calcs": ["lastNotNull"], "fields": "", "values": False}, "minVizHeight": 16}
    return p


def tabla(titulo, explica, columnas, clave, ancho=24, alto=10, orden=None, otras=()):
    """`columnas`: (titulo, promql, unidad, umbrales). `clave`: {etiqueta: titulo de la columna}."""
    p = base("table", titulo, explica, [consulta(e, ref=chr(65 + i), instante=True, tabla=True)
                                        for i, (_, e, _, _) in enumerate(columnas)], "short", ancho, alto)
    refs = {f"Value #{chr(65 + i)}": c[0] for i, c in enumerate(columnas)}
    if len(columnas) == 1:
        refs = {"Value": columnas[0][0], **refs}
    p["transformations"] = [
        {"id": "merge", "options": {}},
        {"id": "organize", "options": {"excludeByName": {"Time": True, **{o: True for o in otras}},
                                       "renameByName": {**clave, **refs},
                                       "indexByName": {k: i for i, k in enumerate([*clave, *refs])}}}]
    for t, _, unidad, um in columnas:
        props = [{"id": "unit", "value": unidad}, {"id": "decimals", "value": 1 if unidad in ("percent", "reqpm") else 0}]
        if um:
            props += [{"id": "thresholds", "value": um}, {"id": "color", "value": {"mode": "thresholds"}},
                      {"id": "custom.cellOptions", "value": {"type": "color-text"}}]
        p["fieldConfig"]["overrides"].append({"matcher": {"id": "byName", "options": t}, "properties": props})
    p["options"] = {"showHeader": True, "cellHeight": "sm", "sortBy": [{"displayName": orden or columnas[0][0], "desc": True}]}
    return p


def texto(contenido, ancho=24, alto=2):
    return {"type": "text", "title": "", "gridPos": {"w": ancho, "h": alto}, "transparent": True,
            "options": {"mode": "markdown", "content": contenido}}


def fila(titulo):
    return {"type": "row", "title": titulo, "collapsed": False, "panels": [], "gridPos": {"w": 24, "h": 1}}


def acomodar(paneles):
    """De izquierda a derecha y de arriba abajo, sin superponer. Numera los paneles."""
    x = y = alto = 0
    for i, p in enumerate(paneles, 1):
        g = p["gridPos"]
        if x + g["w"] > 24:
            x, y, alto = 0, y + alto, 0
        g["x"], g["y"], p["id"] = x, y, i
        x, alto = x + g["w"], max(alto, g["h"])
    return paneles


def tablero(uid, titulo, explica, paneles, con_servicio=True):
    variables = [{"name": "servicio", "label": "Servicio", "type": "query", "datasource": PROM, "refresh": 2, "sort": 1,
                  "query": {"query": "label_values(process_uptime_milliseconds, service_name)", "refId": "servicio"},
                  "definition": "label_values(process_uptime_milliseconds, service_name)", "includeAll": True, "multi": True,
                  "allValue": ".+", "current": {"text": ["Todos"], "value": ["$__all"]}}] if con_servicio else []
    return {"uid": uid, "title": titulo, "description": explica, "tags": ["aportaya"], "timezone": "America/La_Paz",
            "schemaVersion": 41, "version": 1, "editable": False, "graphTooltip": 1, "refresh": "1m",
            "time": {"from": "now-3h", "to": "now"}, "templating": {"list": variables},
            "links": [{"type": "dashboards", "tags": ["aportaya"], "asDropdown": False, "includeVars": True, "keepTime": True,
                       "title": "Tableros"}], "panels": acomodar(paneles)}


def p95(filtro="", por="le"):
    return f'histogram_quantile(0.95, sum by ({por}) (rate({BUCKET}{filtro}}}[$__rate_interval])))'


def servicios():
    um_err, um_ms = pasos((VERDE, None), (AMARILLO, 1), (ROJO, 5)), pasos((VERDE, None), (AMARILLO, 500), (ROJO, 2000))
    return tablero("aportaya-servicios", "Servicios", "Cómo está respondiendo la plataforma a las personas.", [
        texto("**Cómo leerlo:** si «Pedidos con error» o «Lo que espera la mayoría» están en rojo, hay gente a la que algo le falla o le "
              "tarda ahora. La tabla dice qué servicio es. Los límites de color son provisorios."),
        cifra("Servicios con señal", "Cuántos servicios mandaron métricas en los últimos 5 minutos. Si baja, alguno puede estar caído.",
              f"count(group by (service_name) (process_uptime_milliseconds{{{SERV}}}))"),
        cifra("Pedidos por minuto", "Cuántas veces por minuto se usa la plataforma. Sirve de contexto: un porcentaje de error con pocos "
              "pedidos dice poco.", f"60 * sum(rate({HTTP}}}[5m]))", decimales=1),
        cifra("Pedidos con error", "De cada 100 pedidos, cuántos fallaron por culpa nuestra (respuestas 5xx). Más de 5 dispara una alarma.",
              con_error("5m"), "percent", um_err, 2),
        cifra("Lo que espera la mayoría", "95 de cada 100 pedidos se respondieron en este tiempo o menos (p95).",
              p95().replace("$__rate_interval", "5m"), "ms", um_ms, 0),
        tabla("Cómo está cada servicio", "Un renglón por servicio, últimos 15 minutos. «Sin medición» = no recibió pedidos.", [
            ("Pedidos por minuto", f"60 * sum by (service_name) (rate({HTTP}}}[15m]))", "short", None),
            ("Con error", con_error("15m", " by (service_name)"), "percent", um_err),
            ("Espera (p95)", p95(por="service_name, le").replace("$__rate_interval", "15m"), "ms", um_ms),
            ("Encendido hace", f"max by (service_name) (process_uptime_milliseconds{{{SERV}}})", "ms", None)],
              {"service_name": "Servicio"}, alto=11, orden="Con error"),
        linea("Espera por servicio (los 5 más lentos)", "p95 de cada servicio. Una suba suele avisar antes que los errores.",
              [consulta(f"topk(5, {p95(por='service_name, le')})", "{{service_name}}")], "ms"),
        linea("Errores por servicio (los 5 peores)", "Porcentaje de respuestas 5xx. La línea punteada es el límite de la alarma.",
              [consulta(f"topk(5, {con_error('5m', ' by (service_name)')})", "{{service_name}}")], "percent", umbral=5),
        linea("Pedidos por resultado", "Bien, rechazados por un dato o permiso (4xx) y fallados por culpa nuestra (5xx).", [
            consulta(f'60 * sum(rate({HTTP},status=~"[23].."}}[$__rate_interval]))', "Bien", "A"),
            consulta(f'60 * sum(rate({HTTP},status=~"4.."}}[$__rate_interval]))', "Rechazados", "B"),
            consulta(f"sum({nuevos(HTTP + ',status=~"5.."}', '5m')}) / 5", "Con error", "C")], apilado=True,
              colores={"Bien": AZUL, "Rechazados": AMARILLO, "Con error": ROJO}),
        linea("Espera de los pedidos que salen bien y de los que fallan", "Se miran aparte: un error rápido disimula la lentitud, y un "
              "error lento la agrava.", [consulta(p95(',status!~"5.."'), "Salen bien", "A"),
                                         consulta(p95(',status=~"5.."'), "Fallan", "B")], "ms",
              colores={"Salen bien": AZUL, "Fallan": ROJO}),
        tabla("Qué falla", "Las 10 rutas con más errores 5xx en la última hora.", [
            ("Errores en 1 h", f"topk(10, sum by (service_name, method, uri) ({nuevos(HTTP + ',status=~"5.."}', '1h')}) > 0)", "short", None)],
              {"service_name": "Servicio", "method": "Método", "uri": "Ruta"}, 12, 9),
        tabla("Qué tarda", "Las 10 rutas más lentas en la última hora (p95).", [
            ("Espera (p95)", f"topk(10, {p95(por='service_name, method, uri, le').replace('$__rate_interval', '1h')})", "ms", um_ms)],
              {"service_name": "Servicio", "method": "Método", "uri": "Ruta"}, 12, 9),
        fila("Errores en las apps y las webs"),
        linea("Errores que vieron las personas", "Cuántas veces falló algo en la pantalla de alguien, por hora. «Sin medición» = ninguno. El detalle "
              "está en el backoffice, Sistemas → Errores.",
              [consulta(f"sum by (superficie) ({nuevos('aportaya_errores_cliente_recibidos_total', '1h')})", "{{superficie}}")], colores=SUPERFICIES),
        linea("Errores que no se registraron", "Envíos descartados por un tope, por hora. No incluye lo que corta antes la puerta de entrada. Tiene que ser cero.",
              [consulta(f"sum by (motivo) ({nuevos('aportaya_errores_cliente_descartados_total', '1h')})", "{{motivo}}")], colores=DESCARTES),
    ])


def java_y_base():
    um = pasos((VERDE, None), (AMARILLO, 75), (ROJO, 90))
    heap = f'100 * sum by (service_name) (jvm_memory_used_bytes{{{SERV},area="heap"}}) / sum by (service_name) (jvm_memory_max_bytes{{{SERV},area="heap"}} > 0)'
    return tablero("aportaya-java-y-base", "Java y base de datos", "Qué recurso se está por acabar.", [
        texto("**Cómo leerlo:** esto explica los problemas del tablero «Servicios». Un servicio que se queda sin memoria o sin conexiones a la "
              "base se pone lento primero y falla después."),
        barras("Memoria en uso", "De la memoria que Java puede usar, cuánta usa. Por encima de 90 % sostenido, el servicio se frena.",
               heap, "{{service_name}}", "percent", umbrales=um, maximo=100),
        barras("Conexiones a la base en uso", "De las conexiones que el servicio puede abrir, cuántas usa. Al 100 % los pedidos hacen fila.",
               f"100 * max by (service_name) (hikaricp_connections_active{{{SERV}}}) / max by (service_name) (hikaricp_connections_max{{{SERV}}})",
               "{{service_name}}", "percent", umbrales=um, maximo=100),
        linea("Pedidos esperando una conexión a la base", "Tiene que ser cero. Si no, el servicio atiende más de lo que la base le deja.",
              [consulta(f"topk(5, sum by (service_name) (hikaricp_connections_pending{{{SERV}}}))", "{{service_name}}")]),
        linea("Pedidos que se cansaron de esperar conexión", "Cada uno es un error que vio una persona. Tiene que ser cero.",
              [consulta(f"topk(5, sum by (service_name) (increase(hikaricp_connections_timeout_total{{{SERV}}}[$__rate_interval])))", "{{service_name}}")]),
        linea("Uso de procesador (los 5 más altos)", "Cuánto del procesador de la máquina usa cada servicio.",
              [consulta(f"topk(5, 100 * max by (service_name) (process_cpu_usage{{{SERV}}}))", "{{service_name}}")], "percent"),
        linea("Pausas para liberar memoria (los 5 más altos)", "Milisegundos por segundo que Java se detiene a limpiar. Más de 100 se nota.",
              [consulta(f"topk(5, sum by (service_name) (rate(jvm_gc_pause_milliseconds_sum{{{SERV}}}[$__rate_interval])))", "{{service_name}}")], "ms", umbral=100),
        fila("Esta misma herramienta"),
        cifra("Series guardadas", "Cuántas mediciones distintas lleva Prometheus. Si crece sin parar, alguna etiqueta está mal elegida.",
              "prometheus_tsdb_head_series", ancho=8),
        cifra("Memoria de Prometheus", "Tiene un tope de 512 MB.", 'process_resident_memory_bytes{job="prometheus"}', "bytes",
              pasos((VERDE, None), (AMARILLO, 380e6), (ROJO, 480e6)), 0, 8),
        cifra("Disco de Prometheus", "Guarda 15 días o 2 GB, lo que se cumpla primero.", "prometheus_tsdb_storage_blocks_bytes", "bytes", None, 0, 8),
    ])


def colas():
    cero = pasos((VERDE, None), (ROJO, 1))
    ob = "aportaya_outbox_"
    return tablero("aportaya-colas", "Colas y mensajes trabados", "Lo que quedó registrado y todavía no surtió efecto.", [
        texto("**Cómo leerlo:** cuando alguien hace algo, el resto del sistema se entera por una cola. Si la cola se traba, la operación existe "
              "pero no llega el aviso, el reporte ni el asiento. Nada se pierde: queda esperando.\n\nUn servicio **apagado** no informa su cola acá; "
              "la alarma «cola detenida» sí la mira, porque lee la base.", alto=3),
        cifra("Esperando salir", "Eventos registrados que todavía no se publicaron. Es normal que haya algunos por unos segundos.",
              f"sum(max by (service_name) ({ob}pendientes{{{SERV}}}))"),
        cifra("El más viejo espera hace", "Más de 15 minutos dispara una alarma.", f"max({ob}edad_mas_viejo_segundos{{{SERV}}})", "s",
              pasos((VERDE, None), (AMARILLO, 60), (ROJO, 900)), 0),
        cifra("No se pudieron publicar", "Eventos que agotaron sus intentos. Alguien tiene que mirarlos.",
              f"sum(max by (service_name) ({ob}fallidos{{{SERV}}}))", umbrales=cero),
        cifra("Mensajes que no salieron", "Avisos a personas que se intentaron varias veces y no salieron.",
              "max(aportaya_notificaciones_cola_muerta)", umbrales=cero),
        linea("Esperando salir, por servicio", "Una meseta alta es una cola trabada; un pico que baja solo es carga normal.",
              [consulta(f"topk(5, max by (service_name) ({ob}pendientes{{{SERV}}}))", "{{service_name}}")]),
        linea("Antigüedad del más viejo, por servicio", "La línea punteada son 15 minutos, el límite de la alarma.",
              [consulta(f"topk(5, max by (service_name) ({ob}edad_mas_viejo_segundos{{{SERV}}}))", "{{service_name}}")], "s", umbral=900),
        linea("Publicaciones por minuto", "Las que salieron bien y las que fallaron y se van a reintentar.", [
            consulta(f'60 * sum by (resultado) (rate({ob}publicaciones_total{{{SERV}}}[$__rate_interval]))', "{{resultado}}")], colores=RESULTADOS),
        linea("Eventos recibidos que no se pudieron procesar", "Quedaron en la cola muerta de Kafka, por tópico, en la última hora. «Sin medición» = ninguno.",
              [consulta(f"sum by (topico) ({nuevos(f'aportaya_kafka_cola_muerta_total{{{SERV}}}', '1h')}) > 0", "{{topico}}")]),
        linea("Compras trabadas", "Compras del marketplace con dinero apartado que hay que revisar: el negocio no cobró. Tiene que ser cero.",
              [consulta("max(aportaya_publicidad_compras_trabadas)", "Compras")], ancho=24, colores={"Compras": ROJO}),
    ])


def proveedores():
    um = pasos((VERDE, None), (AMARILLO, 5), (ROJO, 20))
    return tablero("aportaya-proveedores", "Proveedores", "Cómo responden los terceros que llevan nuestros mensajes.", [
        texto("**Cómo leerlo:** «SIMULADO» quiere decir que en este entorno ese proveedor **no manda nada**: acepta y anota. Sus números no hablan "
              "de un tercero real.\n\n**Sin medición:** los proveedores de dinero y de verificación de identidad todavía no informan métricas.", alto=3),
        tabla("Cómo está cada proveedor", "Últimas 24 horas. «Sin medición» = no se le pidió nada.", [
            ("Llamadas", f"sum by (proveedor, canal, adaptador) (increase({LLAM}_count[24h])) > 0", "short", None),
            ("Falladas", f'100 * sum by (proveedor, canal, adaptador) (increase({LLAM}_count{{resultado!="ACEPTADO"}}[24h])) '
             f"/ (sum by (proveedor, canal, adaptador) (increase({LLAM}_count[24h])) > 0)", "percent", um),
            ("Tarda (p95)", f"histogram_quantile(0.95, sum by (proveedor, canal, adaptador, le) (increase({LLAM}_bucket[24h]))) >= 0", "ms",
             pasos((VERDE, None), (AMARILLO, 1000), (ROJO, 2000)))],
              {"proveedor": "Proveedor", "canal": "Canal", "adaptador": "Adaptador en uso"}, alto=9, orden="Falladas"),
        linea("Cómo terminan las llamadas", "Aceptadas, rechazadas por el proveedor, sin respuesta a tiempo y con error de conexión.", [
            consulta(f"60 * sum by (resultado) (rate({LLAM}_count[$__rate_interval]))", "{{resultado}}")], apilado=True,
              colores={k: v for k, v in RESULTADOS.items() if k.isupper()}),
        linea("Llamadas falladas, por proveedor", "La línea punteada es el límite de la alarma (20 %).", [
            consulta(f'100 * sum by (proveedor) (rate({LLAM}_count{{resultado!="ACEPTADO"}}[$__rate_interval])) '
                     f"/ (sum by (proveedor) (rate({LLAM}_count[$__rate_interval])) > 0)", "{{proveedor}}")], "percent", umbral=20, colores=PROVEEDORES),
        linea("Cuánto tarda cada proveedor", "p95. A los 2 segundos se corta la llamada y se reintenta.", [
            consulta(f"histogram_quantile(0.95, sum by (proveedor, le) (rate({LLAM}_bucket[$__rate_interval]))) >= 0", "{{proveedor}}")], "ms", umbral=2000, colores=PROVEEDORES),
        linea("Mensajes que no salieron", "Agotaron sus intentos y nadie los reprocesó. Tiene que ser cero.",
              [consulta("max(aportaya_notificaciones_cola_muerta)", "Mensajes")], colores={"Mensajes": ROJO}),
    ], con_servicio=False)


TABLEROS = {"servicios": servicios, "java-y-base": java_y_base, "colas": colas, "proveedores": proveedores}


def main():
    verificar, malos = "--verificar" in sys.argv[1:], []
    SALIDA.mkdir(exist_ok=True)
    for nombre, armar in TABLEROS.items():
        ruta, nuevo = SALIDA / f"{nombre}.json", json.dumps(armar(), ensure_ascii=False, indent=1) + "\n"
        if not verificar:
            ruta.write_text(nuevo, encoding="utf-8")
        elif not ruta.exists() or ruta.read_text(encoding="utf-8") != nuevo:
            malos.append(ruta.name)
    if malos:
        print("Tableros desfasados, regenerar con generar_tableros.py: " + ", ".join(malos))
        return 1
    print(f"tableros: {len(TABLEROS)} {'al dia' if verificar else 'escritos'}")
    return 0


if __name__ == "__main__":
    sys.exit(main())

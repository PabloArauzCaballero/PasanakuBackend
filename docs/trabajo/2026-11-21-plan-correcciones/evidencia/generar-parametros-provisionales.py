#!/usr/bin/env python3
"""H3.S8.M6 (D32): genera parametros-provisionales.md leyendo los seeders y los application.yml tal como estan.

No inventa valores: cada celda sale del archivo citado. Uso:  python3 docs/trabajo/2026-11-21-plan-correcciones/evidencia/generar-parametros-provisionales.py
"""
import json, re, sys
from pathlib import Path

RAIZ = Path(__file__).resolve().parents[4]
SEM = RAIZ / "infra" / "seeders" / "minimos"
SALIDA = Path(__file__).resolve().parent / "parametros-provisionales.md"

# (archivo, tabla, columnas que identifican, columnas de valor). Solo tablas con plazos, recargos, topes, comisiones,
# impuestos, limites o ventanas de DINERO. No se listan roles, plantillas ni catalogos de textos.
TABLAS = [
    ("02-politicas.json", "politica_billetera", ["codigo", "moneda"], ["dias_inactividad_para_limitar", "requiere_mfa_desde", "ventana_enfriamiento_retiro_horas", "dias_vigencia_retencion", "permite_saldo_negativo", "permite_transferencia_p2p"]),
    ("02-politicas.json", "politica_redondeo", ["codigo", "moneda"], ["unidad_minima", "modo", "aplica_a"]),
    ("02-politicas.json", "politica_mora", [], ["dias_gracia", "tipo_recargo", "valor_recargo", "tope_recargo", "dias_para_mora_grave", "dias_para_incumplimiento", "aplica_automatico"]),
    ("03-limites-operativos.json", "limite_operativo_billetera", ["concepto", "nivel_debida_diligencia", "ventana"], ["monto_maximo", "cantidad_maxima", "moneda"]),
    ("04-tarifario.json", "tarifario", ["codigo", "version"], ["moneda_base", "dias_preaviso", "estado"]),
    ("04-tarifario.json", "concepto_tarifa", ["codigo"], ["metodo_calculo", "base_calculo", "valor_porcentual", "monto_minimo", "monto_maximo", "sujeto_obligado", "forma_cobro", "momento_cobro", "gravado_iva", "gravado_it"]),
    ("04-tarifario.json", "regla_tarifa", ["concepto_tarifa_id", "orden"], ["condicion", "monto_base_desde", "monto_base_hasta", "valor_porcentual", "valor_fijo", "monto_minimo", "monto_maximo"]),
    ("05-impuestos.json", "impuesto", ["codigo"], ["alicuota", "tipo_calculo"]),
    ("06-umbrales-uif.json", "umbral_reporte_uif", ["formulario", "inciso", "concepto_operacion"], ["umbral_usd", "ventana_dias_calendario", "es_acumulado"]),
    ("07-reportes-regulatorios.json", "catalogo_reporte_regulatorio", ["codigo", "organismo"], ["periodicidad", "plazo_dias"]),
    ("08-gobierno-y-licencia.json", "regla_monitoreo_lft", ["codigo"], ["ventana_evaluacion", "umbral_monto", "umbral_cantidad", "severidad"]),
    ("09-reglas-operativas.json", "regla_antifraude", ["codigo"], ["expresion", "accion", "umbral_puntaje"]),
    ("14-proveedores-externos.json", "proveedor_pago", ["codigo"], ["comision_fija", "comision_porcentual", "prioridad"]),
    ("17-organizador-y-emparejamiento.json", "requisito_habilitacion", ["codigo"], ["tipo", "valor_minimo", "es_obligatorio"]),
    ("17-organizador-y-emparejamiento.json", "criterio_emparejamiento", [], ["reputacion_minima", "max_morosos_por_grupo", "peso_reputacion", "peso_monto", "peso_historial_comun", "peso_geografia"]),
    ("18-sanciones-y-cobranza.json", "politica_sancion", ["version"], ["plazo_descargo_dias", "plazo_apelacion_dias", "prescribe_en_dias"]),
    ("18-sanciones-y-cobranza.json", "matriz_sancion", ["tipo_incumplimiento", "severidad", "numero_reincidencia"], ["tipo_sancion", "valor", "duracion_dias"]),
    ("18-sanciones-y-cobranza.json", "estrategia_cobranza", ["etapa"], ["dias_mora_desde", "dias_mora_hasta", "frecuencia_dias", "permite_quita", "quita_maxima_porcentaje"]),
    ("19-reportes-y-retencion.json", "umbral_operativo", ["concepto", "nivel_kyc_requerido"], ["monto_maximo", "moneda"]),
    ("19-reportes-y-retencion.json", "regla_cumplimiento", ["codigo"], ["umbral", "ventana_horas", "severidad"]),
    ("26-politica-medida-cuenta.json", "politica_medida_cuenta", ["version"], ["plazo_descargo_dias_habiles", "plazo_apelacion_dias_habiles", "plazo_resolucion_apelacion_dias_habiles", "prescribe_en_meses", "duracion_maxima_suspension_dias"]),
    ("16-reputacion-y-scoring.json", "desbloqueo_etapa", ["etapa_id"], ["cupos_max", "aporte_max", "moneda", "estado"]),
]
COL_PROCEDENCIA = ["base_normativa", "base_legal", "fuente_normativa", "fuente"]
CLAVES_YML = re.compile(r"plazo|tope|recargo|comision|dias|porcentaje|limite|umbral|vigencia|enfriamiento|quorum|maximo|minimo|ventana|cuota|reputacion|ttl", re.I)


def celda(v):
    if isinstance(v, dict) and "$ref" in v:
        return v.get("codigo") or v["$ref"]
    return str(json.dumps(v, ensure_ascii=False) if not isinstance(v, str) else v).replace("|", "/").replace("\n", " ")


def procedencia(fila, doc):
    for c in COL_PROCEDENCIA:
        if fila.get(c):
            return celda(fila[c])[:140]
    return "SIN PROCEDENCIA PROPIA (el seeder solo describe el catalogo, no cita fuente)"


def linea_de(archivo, fila):
    """Linea del archivo donde aparece la fila: busca el primer valor identificador (texto) entre comillas."""
    texto = archivo.read_text(encoding="utf-8").splitlines()
    for clave in fila.values():
        if isinstance(clave, str) and len(clave) > 3:
            for i, l in enumerate(texto, 1):
                if f'"{clave}"' in l:
                    return i
    return 1


def main():
    filas, n = [], 0
    for archivo, tabla, ids, vals in TABLAS:
        ruta = SEM / archivo
        doc = json.loads(ruta.read_text(encoding="utf-8"))
        for b in doc["bloques"]:
            if b["tabla"] != tabla or "filas" not in b:
                continue
            for f in b["filas"]:
                n += 1
                nombre = tabla + (" · " + " / ".join(celda(f.get(i)) for i in ids if f.get(i) is not None) if ids else "")
                valor = "; ".join(f"{c}={celda(f.get(c))}" for c in vals if c in f and f.get(c) is not None)
                filas.append((f"P{n:03d}", nombre, valor or "(sin valor numerico)", f"`infra/seeders/minimos/{archivo}:{linea_de(ruta, f)}`", procedencia(f, doc)))
    # Catalogo de parametros que NO tienen valor cargado (D32: los fija Pablo con Cumplimiento)
    cat = json.loads((SEM / "25-parametros-financieros.json").read_text(encoding="utf-8"))
    sin_valor = [(f["codigo"], f["unidad"], f["descripcion"]) for f in cat["bloques"][0]["filas"]]
    # application.yml
    yml = []
    EXCLUIR = re.compile(r"resiliencia|indicadores|circuito|kafka|hikari|management|conversaciones|boleto|feed", re.I)
    for p in sorted((RAIZ / "servicios").glob("*/src/main/resources/application*.yml")):
        pila = []
        for i, l in enumerate(p.read_text(encoding="utf-8").splitlines(), 1):
            m = re.match(r"^(\s*)([a-zA-Z0-9_.-]+):\s*(.*?)\s*(#.*)?$", l)
            if not m or l.lstrip().startswith("#"):
                continue
            nivel = len(m.group(1)) // 2
            pila = pila[:nivel] + [m.group(2)]
            ruta = ".".join(pila)
            valor = m.group(3)
            if valor and CLAVES_YML.search(m.group(2)) and not EXCLUIR.search(ruta):
                yml.append((ruta, valor, f"`{p.relative_to(RAIZ)}:{i}`", (m.group(4) or "").lstrip("# ")[:110] or "sin comentario"))
    codigo = [
        ("VENTANA de firma del webhook", "Duration.ofMinutes(5)", "servicios/aportes/src/main/java/bo/aportaya/aportes/dominio/VerificadorDeFirmaWebhook.java:30"),
        ("VENTANA_EN_DIAS del vencimiento de una obligacion", "30", "servicios/aportes/src/main/java/bo/aportaya/aportes/dominio/VencimientoDeObligacion.java:41"),
        ("Plazos de investigacion por severidad (dias): CRITICA 5, ALTA 15, MEDIA 30, BAJA 45", "5/15/30/45", "servicios/cumplimiento/src/main/java/bo/aportaya/cumplimiento/ConfiguracionDeCumplimiento.java:69-72"),
        ("Plazos de respuesta por severidad (horas): 24/48/72/120; por omision 72", "24/48/72/120/72", "servicios/cumplimiento/src/main/java/bo/aportaya/cumplimiento/ConfiguracionDeCumplimiento.java:80-84"),
    ]
    o = []
    o.append("# Inventario de parámetros financieros vigentes — para aprobación de Pablo\n")
    o.append("> **Estado: PROVISIONAL — sin firma.** Plan: `PLAN.md` H3.S8.M6 · Decisión D32 (Pablo, 2026-12-09): los parámetros financieros son **provisionales del piloto, firmados por Pablo (fuente: Pablo, fecha) y confirmados luego por Cumplimiento**.\n")
    o.append("Este archivo lo genera `evidencia/generar-parametros-provisionales.py` leyendo los seeders y los `application.yml` **tal como están hoy**: no se inventó ni se corrigió ningún valor. Para firmar: completar la columna *Decisión* (`APRUEBO` / `CAMBIO A <valor>` / `RECHAZO`), el nombre y la fecha al pie. Un valor sin firma sigue siendo provisional.\n")
    o.append(f"Totales: **{len(filas)}** valores en seeders · **{len(sin_valor)}** parámetros del catálogo sin valor cargado · **{len(yml)}** claves de configuración de servicio · **{len(codigo)}** valores escritos en código.\n")
    o.append("## 1. Valores cargados en seeders (`infra/seeders/minimos`)\n")
    o.append("| ID | Parámetro | Valor actual | Dónde vive | Procedencia declarada en el origen | Decisión de Pablo |\n|---|---|---|---|---|---|")
    for f in filas:
        o.append("| " + " | ".join(f) + " |  |")
    o.append("\n## 2. Parámetros definidos pero SIN valor (el seeder trae solo código y unidad)\n")
    o.append("Los cargan Pablo y Cumplimiento en backoffice con cuatro ojos (`version_parametro`, R-TAR-14). Hoy **no tienen valor**: no se propone ninguno. Fuente: `infra/seeders/minimos/25-parametros-financieros.json`.\n")
    o.append("| Código | Unidad | Descripción | Valor que fija Pablo | Fuente / fecha |\n|---|---|---|---|---|")
    for c in sin_valor:
        o.append(f"| `{c[0]}` | {c[1]} | {c[2]} |  |  |")
    o.append("\n## 3. Configuración de servicio (`application.yml`)\n")
    o.append("Claves con plazos, topes, límites, ventanas o porcentajes. Si el valor es `${VAR:defecto}` el valor vigente es el defecto salvo que el despliegue defina la variable.\n")
    o.append("| Clave | Valor | Dónde vive | Comentario del origen | Decisión de Pablo |\n|---|---|---|---|---|")
    for y in yml:
        o.append(f"| `{y[0]}` | `{celda(y[1])}` | {y[2]} | {celda(y[3])} |  |")
    o.append("\n## 4. Valores escritos en código (deberían migrar a catálogo)\n")
    o.append("| Valor | Literal | Dónde vive | Decisión de Pablo |\n|---|---|---|---|")
    for c in codigo:
        o.append(f"| {c[0]} | `{c[1]}` | `{c[2]}` |  |")
    o.append("\n## 5. Nuevos del 2026-12-09 (D30/D31)\n")
    o.append("| Parámetro | Valor | Dónde vive | Procedencia |\n|---|---|---|---|\n| Máximo de grupos vivos del piloto | 10 | `servicios/grupos/src/main/resources/application.yml` (`aportaya.piloto.max-grupos-vivos`) | Pablo, D31, 2026-12-09 |\n| Máximo de personas del piloto | 100 | `servicios/identidad/src/main/resources/application.yml` (`aportaya.piloto.max-personas`) | Pablo, D31, 2026-12-09 |\n| Dinero real | apagado (`false`) | `servicios/aportes/src/main/resources/application.yml` (`aportaya.dinero-real.habilitado`) | Pablo, D30, 2026-12-09 |")
    o.append("\n## 6. Qué NO cubre este inventario\n")
    o.append("- Timeouts, TTL de tokens y largos máximos de seguridad/UX (no son parámetros financieros); `15-eventos-y-plantillas`, roles y permisos.\n- Valores cargados por backoffice en una base viva (este inventario lee el repositorio, no una base desplegada): puede haber versiones de parámetro firmadas que aquí no se ven.\n- Variables de entorno definidas en el despliegue (`docker-compose.coolify.yml` y secretos).\n- Feriados (`12-calendario-habil.json`): son dataset con procedencia propia, no parámetros.\n")
    o.append("## Firma\n\nAprobado por: ____________________ (Pablo) · Fecha: __________ · Confirmación de Cumplimiento: ____________________ · Fecha: __________\n")
    SALIDA.write_text("\n".join(o) + "\n", encoding="utf-8")
    print(f"escrito {SALIDA}: {len(filas)} seeders, {len(sin_valor)} sin valor, {len(yml)} yml, {len(codigo)} codigo")


if __name__ == "__main__":
    sys.exit(main())

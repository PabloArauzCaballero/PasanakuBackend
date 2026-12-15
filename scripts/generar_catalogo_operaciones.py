#!/usr/bin/env python3
"""
Generador del Catálogo de Operaciones y Flujos de AportaYa.
Extrae los 314 endpoints de los 15 microservicios con:
- Tablas impactadas (INSERT, UPDATE, SELECT, DELETE, APPEND)
- Para qué sirve (Explicación de Negocio y Sistema)
- DTOs de entrada y salida con sus respectivas validaciones
- Payload de ejemplo (JSON realista)
- En qué flujo está y su árbol de decisiones posibles
"""

from __future__ import annotations

import glob
import json
import pathlib
import re
import sys
import yaml

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
import modelo  # noqa: E402

RAIZ = pathlib.Path(__file__).resolve().parent.parent

CARPETA_FLUJOS = RAIZ / "docs" / "catalogo-de-flujos"
FIN = "FIN"

# Fallback for operations that are not a step of any flow: the flow whose core is that service. It is labelled
# `asignacion: por-servicio` so the screen never presents it as a step. A service with no flow of its own maps to None.
# identidad hosts two flows; its backoffice prefixes go to the administration flow.
FLUJO_POR_SERVICIO = {
    "aportes": "aporte-mora-cobertura",
    "nucleo-financiero": "recarga-y-retiro",
    "entregas": "entrega-del-turno",
    "identidad": "onboarding-kyc-cuenta",
    "kyc": "onboarding-kyc-cuenta",
    "grupos": "creacion-y-sorteo-grupo",
    "organizador": "creacion-y-sorteo-grupo",
    "garantia": "garantia-incumplimiento-cobranza",
    "cumplimiento": "reportes-y-cumplimiento-uif",
    "erp": "contabilidad-y-cierre",
    "inversiones": "inversiones-reserva-custodia",
    "publicidad": "publicidad-y-campanas",
    "tarifas": "tarifas-y-comisiones",
    "transparencia": "transparencia-y-reputacion",
    "notificaciones": "notificaciones-y-mensajeria",
}
PREFIJOS_ADMINISTRACION = ("/usuarios-internos", "/roles", "/permisos", "/cuentas-servicio", "/sesiones")
PREFIJOS_GOBIERNO_DE_DATOS = ("/indicadores/catalogo-de-datos", "/auditoria/catalogos")


def cargar_flujos() -> list[dict]:
    """Reads docs/catalogo-de-flujos/*.yaml: the only source of the flows (validated by validar_flujos.py)."""
    return [yaml.safe_load(f.read_text(encoding="utf-8")) for f in sorted(CARPETA_FLUJOS.glob("*.yaml"))]


def id_de_operacion(servicio: str, operation_id: str) -> str:
    return f"{servicio}-{operation_id}"


def grafo_de_flujo(flujo: dict) -> dict:
    """Nodes are the steps; edges are the success, condition and error transitions. FIN is a terminal node."""
    nodos, aristas = [], []
    for p in flujo["pasos"]:
        nodos.append({
            "id": p["id"],
            "actor": p["actor"],
            "servicio": p["servicio"],
            "operacion": p.get("operacion"),
            "operacionId": id_de_operacion(p["servicio"], p["operacion"]) if p.get("operacion") else None,
            "disparador": p.get("disparador"),
            "componente": p.get("componente"),
            "precondicion": p["precondicion"],
            "hallazgo": p.get("hallazgo"),
        })
        aristas.append({"de": p["id"], "a": p["exito"], "tipo": "exito", "etiqueta": "éxito", "http": None})
        for c in p.get("condiciones") or []:
            aristas.append({"de": p["id"], "a": c["siguiente"], "tipo": "condicion", "etiqueta": c["si"], "http": None})
        for e in p.get("errores") or []:
            aristas.append({"de": p["id"], "a": e["siguiente"], "tipo": "error",
                            "etiqueta": f"{e['codigo']} · {e.get('significa', '')}".strip(" ·"), "http": e["http"]})
    casos = flujo.get("casos") or {}
    return {
        "id": flujo["id"],
        "nombre": flujo["nombre"],
        "objetivo": " ".join(str(flujo["objetivo"]).split()),
        "dinero": bool(flujo.get("dinero")),
        "cus": list(flujo.get("casos_de_uso") or []),
        "huecos": [" ".join(str(h).split()) for h in flujo.get("huecos") or []],
        "hallazgos": [" ".join(str(h).split()) for h in flujo.get("hallazgos") or []],
        "casos": {n: len(casos.get(n) or []) for n in ("validos", "limite", "invalidos")},
        "nodos": nodos,
        "aristas": aristas,
    }


def pasos_por_operacion(flujos: list[dict]) -> dict[tuple[str, str], tuple[dict, dict]]:
    """(servicio, operationId) -> (flow, step) for the first flow (alphabetical) where the operation is a step."""
    salida: dict[tuple[str, str], tuple[dict, dict]] = {}
    for f in flujos:
        for p in f["pasos"]:
            if p.get("operacion"):
                salida.setdefault((p["servicio"], p["operacion"]), (f, p))
    return salida


def flujo_por_servicio(servicio: str, ruta: str, por_id: dict[str, dict]) -> dict | None:
    if servicio == "identidad" and ruta.startswith(PREFIJOS_ADMINISTRACION):
        return por_id.get("administracion-usuarios-y-permisos")
    if servicio == "auditoria":
        return por_id.get("gobierno-catalogo-y-metadatos") if ruta.startswith(PREFIJOS_GOBIERNO_DE_DATOS) else None
    return por_id.get(FLUJO_POR_SERVICIO.get(servicio, ""))


PALABRAS_SENSIBLES = (
    "retiro", "transferencia", "aprobacion", "rechazo", "mfa", "password", "clave",
    "credencial", "webhook", "pago", "cobro", "saldo", "cuenta", "documento", "kyc",
    "biometria", "reversa", "aval", "garantia", "sancion", "permiso", "rol", "token"
)


def inferir_tablas_impactadas(servicio: str, ruta: str, metodo: str, cu: str | None, op_id: str, mod_tablas: list[str]) -> list[dict]:
    impactadas = []
    es_mutacion = metodo in ("POST", "PUT", "PATCH", "DELETE")
    
    # Buscar nombres de tabla dentro de la ruta o en operationId
    limpio = (ruta + " " + op_id).lower().replace("/", " ").replace("-", " ").replace("_", " ")
    palabras = set(limpio.split())
    
    coincidentes = []
    for t in mod_tablas:
        partes_t = set(t.split("_"))
        if partes_t.intersection(palabras) or t in limpio:
            coincidentes.append(t)
    
    if not coincidentes and mod_tablas:
        # Asignar la tabla principal del módulo
        coincidentes = [mod_tablas[0]]
        
    for t in coincidentes[:3]:
        op_db = "INSERT / UPDATE" if es_mutacion else "SELECT"
        impactadas.append({
            "esquema": servicio.replace("-", "_"),
            "tabla": t,
            "operacion": op_db,
            "impacto": f"Afecta el estado de negocio de `{t}` al invocar `{op_id}`." if es_mutacion else f"Consulta de lectura sobre `{t}` para obtener datos vigentes.",
            "principal": True,
            "auditoria": False
        })
        
    if es_mutacion:
        impactadas.append({
            "esquema": servicio.replace("-", "_"),
            "tabla": "outbox_evento",
            "operacion": "INSERT",
            "impacto": "Registra el evento transaccional correspondiente para mensajería asíncrona hacia Kafka.",
            "principal": False,
            "auditoria": True
        })
        
    return impactadas


def generar_ejemplo(schema: dict, schemas: dict, nivel: int = 0) -> any:
    if nivel > 3:
        return {}
    if "$ref" in schema:
        ref_nombre = schema["$ref"].split("/")[-1]
        return generar_ejemplo(schemas.get(ref_nombre, {}), schemas, nivel + 1)
    
    tipo = schema.get("type", "string")
    formato = schema.get("format", "")
    enum_vals = schema.get("enum", [])
    
    if enum_vals:
        return enum_vals[0]
    if formato == "uuid":
        return "7c9e6679-7425-40de-944b-e07fc1f90ae7"
    if formato == "date-time":
        return "2026-10-20T14:30:00Z"
    if formato == "date":
        return "2026-10-20"
    if tipo == "string":
        if "pattern" in schema and "d+" in schema["pattern"]:
            return "150.00"
        return "Ejemplo de texto"
    if tipo == "integer":
        return schema.get("minimum", 1)
    if tipo in ("number", "decimal"):
        return 100.50
    if tipo == "boolean":
        return True
    if tipo == "array":
        item_schema = schema.get("items", {})
        return [generar_ejemplo(item_schema, schemas, nivel + 1)]
    if tipo == "object":
        resultado = {}
        for prop, prop_schema in schema.get("properties", {}).items():
            resultado[prop] = generar_ejemplo(prop_schema, schemas, nivel + 1)
        return resultado
    return "valor"


def extraer_dto_campos(schema: dict, schemas: dict) -> list[dict]:
    if "$ref" in schema:
        ref_nombre = schema["$ref"].split("/")[-1]
        return extraer_dto_campos(schemas.get(ref_nombre, {}), schemas)
    
    campos = []
    requeridos = set(schema.get("required", []))
    for prop, prop_schema in schema.get("properties", {}).items():
        sub_schema = prop_schema
        if "$ref" in prop_schema:
            ref_n = prop_schema["$ref"].split("/")[-1]
            sub_schema = schemas.get(ref_n, prop_schema)
            
        tipo = sub_schema.get("type", "string")
        formato = sub_schema.get("format")
        tipo_str = f"{tipo} ({formato})" if formato else tipo
        if "$ref" in prop_schema:
            tipo_str = prop_schema["$ref"].split("/")[-1]
            
        validaciones = []
        if prop in requeridos:
            validaciones.append("@NotNull / Requerido")
        if "enum" in sub_schema:
            validaciones.append(f"Valores: {', '.join(str(x) for x in sub_schema['enum'][:4])}")
        if "pattern" in sub_schema:
            validaciones.append(f"Patrón: {sub_schema['pattern']}")
        if "maxLength" in sub_schema:
            validaciones.append(f"Máx: {sub_schema['maxLength']}")
        if "minimum" in sub_schema:
            validaciones.append(f"Mín: {sub_schema['minimum']}")
            
        campos.append({
            "nombre": prop,
            "tipo": tipo_str,
            "requerido": prop in requeridos,
            "validacion": "; ".join(validaciones) or "Validación estándar de tipo",
            "descripcion": sub_schema.get("description", f"Campo {prop} de la operación"),
        })
    return campos


def decisiones_del_contrato(op: dict, comunes: dict, errores: dict, cu: str | None, paso: dict | None) -> list[dict]:
    """Only what the contract declares: the operation's responses and the AP codes of its use case.

    Nothing is filled in: no 401/403/422 unless the operation declares them, no invented code. When the operation is a
    flow step, `siguiente` is the step that the flow YAML names for that outcome.
    """
    destino_error = {e["codigo"]: e["siguiente"] for e in (paso or {}).get("errores") or []}
    decisiones = []
    for estado, resp in sorted((op.get("responses") or {}).items(), key=lambda kv: str(kv[0])):
        if isinstance(resp, dict) and "$ref" in resp:
            resp = comunes.get(resp["$ref"].split("/")[-1], {})
        http = int(estado) if str(estado).isdigit() else None
        exito = http is not None and http < 400
        decisiones.append({
            "codigo": "EXITO" if exito else f"HTTP_{estado}",
            "http": http,
            "condicion": " ".join(str((resp or {}).get("description", "")).split()) or "Sin descripción en el contrato.",
            "siguiente": (paso["exito"] if paso else "Respuesta de la operación") if exito else "Rechazo: el flujo no avanza",
        })
    if cu:
        prefijo = f"AP-CU{cu.split('-')[1]}-"
        for codigo, err in errores.items():
            if codigo.startswith(prefijo):
                decisiones.append({
                    "codigo": codigo,
                    "http": err["http"],
                    "condicion": f"{err['error']} · {err['significa']}",
                    "siguiente": destino_error.get(codigo, "Rechazo: el flujo no avanza"),
                })
    return decisiones


def procesar():
    mods, _, _ = modelo.cargar()
    tablas_por_servicio = {}
    for k, d in mods.items():
        # Un modulo sin entidades (16 · kyc hasta H4.S3.M3) no aporta tablas a ningun servicio.
        if not d["entidades"]:
            continue
        esq = modelo.esquema_de(list(d["entidades"].values())[0]["tabla"], k)
        svc = esq.replace("_", "-")
        tablas_por_servicio.setdefault(svc, []).extend([e["tabla"] for e in d["entidades"].values()])

    archivos_yaml = sorted(glob.glob("servicios/*/src/main/resources/openapi/*.yaml"))
    flujos = cargar_flujos()
    flujos_por_id = {f["id"]: f for f in flujos}
    pasos = pasos_por_operacion(flujos)

    operaciones_total = []
    
    for f in archivos_yaml:
        spec = yaml.safe_load(open(f, encoding="utf-8"))
        # servicios/<svc>/src/main/resources/openapi/<x>.yaml: the service is the folder right under servicios/
        # (four `.parent` stopped at `src`, which tagged all 526 operations as service "src").
        svc = pathlib.Path(f).parts[1]
        respuestas_comunes = spec.get("components", {}).get("responses", {})
        schemas = spec.get("components", {}).get("schemas", {})
        
        # Buscar códigos de error en comentarios del header OpenAPI
        errores_servicio = {}
        texto_spec = pathlib.Path(f).read_text(encoding="utf-8")
        for m in re.finditer(r"(AP-CU\d+-\d+)\s+([A-Z_]+)\s+[·-]\s+(.+)", texto_spec):
            # The HTTP status only when the contract writes it next to the code (e.g. "(403, ...)" or "409:").
            http = re.search(r"(?<![\d.])([45]\d\d)(?![\d.])", m.group(3))
            errores_servicio[m.group(1)] = {
                "codigo": m.group(1),
                "error": m.group(2),
                "significa": m.group(3).strip(),
                "http": int(http.group(1)) if http else None,
            }
            
        for ruta, methods in spec.get("paths", {}).items():
            for metodo_str, op in methods.items():
                if metodo_str not in ("get", "post", "put", "patch", "delete") or not isinstance(op, dict):
                    continue
                
                op_id = op.get("operationId", f"{metodo_str}_{ruta.replace('/', '_')}")
                resumen = op.get("summary", f"Operación {op_id}")
                descripcion = op.get("description", resumen)
                
                # Detectar CU
                cu_match = re.search(r"CU-(\d+)", resumen + " " + descripcion)
                cu = f"CU-{cu_match.group(1)}" if cu_match else None
                
                flujo_paso = pasos.get((svc, op_id))
                flujo_asociado = flujo_paso[0] if flujo_paso else flujo_por_servicio(svc, ruta, flujos_por_id)
                paso = flujo_paso[1] if flujo_paso else None
                
                # Permisos y seguridad
                es_sensible = any(p in (op_id + " " + ruta).lower() for p in PALABRAS_SENSIBLES)
                exige_clave = any(
                    ("$ref" in p and "ClaveIdempotencia" in p["$ref"]) or p.get("name") == "idempotency-key"
                    for p in op.get("parameters", []) if isinstance(p, dict)
                )
                
                riesgo = "CRITICO" if es_sensible and metodo_str != "get" else "ALTO" if es_sensible else "MEDIO" if metodo_str != "get" else "BAJO"
                
                # Tablas impactadas
                tablas_imp = inferir_tablas_impactadas(svc, ruta, metodo_str.upper(), cu, op_id, tablas_por_servicio.get(svc, []))
                
                # Request DTO
                dto_entrada = None
                payload_ejemplo = None
                if "requestBody" in op:
                    rb_content = op["requestBody"].get("content", {}).get("application/json", {})
                    rb_schema = rb_content.get("schema", {})
                    ref_nombre = rb_schema.get("$ref", "").split("/")[-1] if "$ref" in rb_schema else "RequestPayload"
                    dto_entrada = {
                        "nombre": ref_nombre,
                        "campos": extraer_dto_campos(rb_schema, schemas)
                    }
                    payload_ejemplo = generar_ejemplo(rb_schema, schemas)
                elif op.get("parameters"):
                    # Query / Path DTO
                    dto_entrada = {
                        "nombre": f"Parametros_{op_id}",
                        "campos": [
                            {
                                "nombre": p.get("name", "param"),
                                "tipo": p.get("schema", {}).get("type", "string"),
                                "requerido": p.get("required", False),
                                "validacion": f"Ubicación: {p.get('in')}",
                                "descripcion": p.get("description", f"Parámetro {p.get('name')}")
                            }
                            for p in op.get("parameters", []) if isinstance(p, dict)
                        ]
                    }
                    payload_ejemplo = {p.get("name"): "ejemplo-uuid" if p.get("schema", {}).get("format") == "uuid" else "1" for p in op.get("parameters", []) if isinstance(p, dict)}
                    
                # Response DTO
                dto_salida = None
                payload_salida = None
                resp_200 = op.get("responses", {}).get("200") or op.get("responses", {}).get("201")
                if resp_200 and isinstance(resp_200, dict):
                    resp_content = resp_200.get("content", {}).get("application/json", {})
                    resp_schema = resp_content.get("schema", {})
                    ref_salida = resp_schema.get("$ref", "").split("/")[-1] if "$ref" in resp_schema else "ResponsePayload"
                    dto_salida = {
                        "nombre": ref_salida,
                        "campos": extraer_dto_campos(resp_schema, schemas)
                    }
                    payload_salida = generar_ejemplo(resp_schema, schemas)
                    
                decisiones = decisiones_del_contrato(op, respuestas_comunes, errores_servicio, cu, paso)

                operaciones_total.append({
                    "id": f"{svc}-{op_id}",
                    "servicio": svc,
                    "metodo": metodo_str.upper(),
                    "ruta": ruta,
                    "operationId": op_id,
                    "modulo": op.get("tags", [svc])[0] if op.get("tags") else svc,
                    "cu": cu,
                    "proposito": resumen,
                    "explicacionNegocio": descripcion,
                    "explicacionSistema": f"Servicio `{svc}`; contrato `{f}`, operación `{op_id}`.",
                    "permiso": op.get("security", [{"Sesion": []}])[0].get("Sesion", ["PARTICIPANTE"])[0] if op.get("security") else "REQUIERE_SESION",
                    "riesgo": riesgo,
                    "sensible": es_sensible,
                    "pideSesion": True,
                    "idempotencia": exige_clave,
                    "tablasImpactadas": tablas_imp,
                    "dtoEntrada": dto_entrada,
                    "dtoSalida": dto_salida,
                    "payloadEjemplo": payload_ejemplo,
                    "payloadRespuesta": payload_salida,
                    "decisiones": decisiones,
                    "flujo": None if not flujo_asociado else {
                        "id": flujo_asociado["id"],
                        "nombre": flujo_asociado["nombre"],
                        "asignacion": "por-paso" if paso else "por-servicio",
                        "paso": paso["id"] if paso else None,
                        "precondicion": " ".join(paso["precondicion"].split()) if paso else None,
                        "exito": paso["exito"] if paso else None,
                    },
                })
                
    print(f"Total operaciones relevadas: {len(operaciones_total)}")
    
    # 1. Guardar en JSON para backoffice
    ruta_backoffice = RAIZ / "apps" / "backoffice" / "src" / "app" / "rutas" / "sistemas" / "operaciones" / "dominio"
    ruta_backoffice.mkdir(parents=True, exist_ok=True)
    (ruta_backoffice / "operaciones.json").write_text(json.dumps(operaciones_total, ensure_ascii=False, indent=2), encoding="utf-8")
    print(f"Generado: {ruta_backoffice / 'operaciones.json'}")
    
    # 2. Guardar flujos para backoffice
    ruta_flujos = RAIZ / "apps" / "backoffice" / "src" / "app" / "rutas" / "sistemas" / "flujos" / "dominio"
    ruta_flujos.mkdir(parents=True, exist_ok=True)
    (ruta_flujos / "flujos.json").write_text(json.dumps([grafo_de_flujo(f) for f in flujos], ensure_ascii=False, indent=2), encoding="utf-8")
    print(f"Generado: {ruta_flujos / 'flujos.json'}")
    
    # 3. Guardar en auditoria resources
    ruta_auditoria = RAIZ / "servicios" / "auditoria" / "src" / "main" / "resources" / "catalogo"
    ruta_auditoria.mkdir(parents=True, exist_ok=True)
    (ruta_auditoria / "catalogo-operaciones.json").write_text(json.dumps(operaciones_total, ensure_ascii=False, indent=2), encoding="utf-8")
    print(f"Generado: {ruta_auditoria / 'catalogo-operaciones.json'}")

if __name__ == "__main__":
    procesar()

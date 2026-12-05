#!/usr/bin/env python3
"""
H4.S1.M2 ronda 2 — auditoría de SOLO LECTURA de cada afirmación HECHO de inventario/propuesta.md e inventario/matriz.md.

    cd <raiz del repo> && python3 -I docs/trabajo/2026-12-02-kong-capturas-microservicios/evidencia/H4.S1.M2-auditoria.py

Cada fila: (id, archivo — basta el nombre si es único bajo servicios/ —, rango de líneas, regex que tiene que aparecer
en ese rango). Las filas "AUSENTE" verifican que algo NO existe (la búsqueda tiene que dar 0). Imprime PASS/FALLA por
fila y sale 1 si alguna falla. No escribe nada.
"""
import pathlib
import re
import subprocess
import sys

RAIZ = pathlib.Path.cwd()
MVP = "origin/claude/nice-mayer-29szbv"


def ubicar(nombre):
    """Ruta exacta si existe; si no, por nombre de archivo, acotado al servicio si la cita lo nombra
    (`servicios/<s>/.../X.java`). Devuelve None si no aparece o si es ambiguo."""
    nombre = nombre.lstrip("/")
    p = RAIZ / nombre
    if p.exists() and p.is_file():
        return p
    m = re.match(r"servicios/([a-z\-]+)/", nombre)
    base = RAIZ / "servicios" / m.group(1) if m else RAIZ / "servicios"
    archivo = nombre.split("/")[-1]
    hall = [h for h in base.rglob(archivo) if "/src/main/" in str(h)]
    if len(hall) != 1 and not m:
        hall = [h for h in RAIZ.rglob(archivo) if ".git" not in h.parts and "docs/trabajo" not in str(h)]
    return hall[0] if len(hall) == 1 else None


def git(*a):
    return subprocess.run(["git", *a], capture_output=True, text=True).stdout


CITAS = [
    # --- propuesta C1
    ("C1 nivel identidad", "servicios/identidad/descriptor.yml", (9, 9), r"nivel: N1"),
    ("C1 nivel cumplimiento", "servicios/cumplimiento/descriptor.yml", (9, 9), r"nivel: N3"),
    ("C1 min réplicas grupos", "servicios/grupos/descriptor.yml", (13, 13), r"min: 3"),
    ("C1 ruta /usuarios/{id}/kyc", "servicios/identidad/src/main/resources/openapi/identidad.yaml", (1089, 1091), r"consultarNivelKyc"),
    ("C1 transparencia llama /kyc", "servicios/transparencia/src/main/java/bo/aportaya/transparencia/infraestructura/clientes/IdentidadPorHttp.java", (35, 35), r"/kyc"),
    ("C1 grupos llama /kyc", "PersonasPorHttp.java", (25, 25), r"/kyc"),
    ("C1 readiness aportes", "servicios/aportes/descriptor.yml", (22, 22), r"readiness: /actuator/health/readiness"),
    ("C1 PREFIJOS", "scripts/modelo.py", (199, 199), r"PREFIJOS = \{"),
    ("C1 evento diligencia_observada", "CU02ElevarDiligencia.java", (113, 113), r"cumplimiento\.diligencia_observada"),
    ("C1 evento diligencia_elevada", "CU02ElevarDiligencia.java", (159, 159), r"cumplimiento\.diligencia_elevada"),
    ("C1 evento pep_declarado", "CU03DeclararPep.java", (149, 149), r"cumplimiento\.pep_declarado"),
    ("C1 evento kyc_revisado", "CU06RevisarConocimiento.java", (164, 164), r"cumplimiento\.kyc_revisado"),
    ("C1/F2 cumplimiento lee nivel de la billetera", "servicios/cumplimiento/src/main/java/bo/aportaya/cumplimiento/infraestructura/LimiteRepositorio.java", (114, 117), r"nucleo_financiero.*cuenta_billetera|nivel_debida_diligencia"),
    ("F2 apertura fija SIMPLIFICADA", "AperturaDeBilleteras.java", (118, 126), r'"SIMPLIFICADA"'),
    ("C1 ADR-058 VerificadorDeIdentidad", "docs/Arquitectura/ADR-058 Integración con proveedores externos.md", (56, 56), r"VerificadorDeIdentidad"),
    ("C1 plugin servicio", "servicios/aportes/build.gradle.kts", (5, 5), r'id\("aportaya\.servicio"\)'),
    ("C1 esqueleto generado", "servicios/aportes/build.gradle.kts", (1, 1), r"nuevo_servicio\.py"),
    # --- C3
    ("C3 sorteo publica grupos.sorteo_revelado", "CU60Sortear.java", (220, 220), r"grupos\.sorteo_revelado"),
    ("C3 ADR-040 §4 átomo compartido", "docs/Arquitectura/ADR-040 Fronteras de transparencia, reputación y riesgo.md", (62, 64), r"átomos del sorteo viven en `plataforma/comun-dominio`"),
    ("C1 ADR-029 denegar por omisión", "docs/Arquitectura/ADR-029 Catálogo legible por todos los servicios.md", (14, 14), r"denegar por omisi"),
    ("M5 EntregaAutomatica por evento", "EntregaAutomatica.java", (19, 19), r"periodo_recaudado"),
    ("M5 ADR-040 restriccion (86-95)", "docs/Arquitectura/ADR-040 Fronteras de transparencia, reputación y riesgo.md", (86, 95), r"restriccion"),
    ("C4 aportes.yaml ruta webhook", "servicios/aportes/src/main/resources/openapi/aportes.yaml", (309, 309), r"/pagos/webhooks/\{proveedorCodigo\}"),
    ("C4 aportes.yaml uq_webhook_idem", "servicios/aportes/src/main/resources/openapi/aportes.yaml", (321, 321), r"uq_webhook_idem"),
    ("C3 cesion_derecho solo lectura", "CesionRepositorio.java", (21, 22), r'select[\s\S]*name\("entregas", "cesion_derecho"\)'),
    ("C5 descargo_participante en uso (CU25)", "CU25DeclararIncumplimiento.java", (190, 190), r"descargo_participante"),
    ("C5 descargo_participante en uso (CU25 b)", "CU25DeclararIncumplimiento.java", (245, 245), r"descargo_participante"),
    ("C5 descargo_participante en uso (repo)", "servicios/garantia/src/main/java/bo/aportaya/garantia/infraestructura/ExpedienteRepositorio.java", (188, 188), r'name\("garantia", "descargo_partic'),
    ("C5 sancion_organizador en uso (CU93)", "CU93SancionarOrganizador.java", (107, 107), r"sancion_organizador"),
    ("C5 apelacion_sancion_org en uso (CU93)", "CU93SancionarOrganizador.java", (229, 229), r"apelacion_sancion_org"),
    ("C5 sancion_organizador INSERT", "DesempenoRepositorio.java", (93, 93), r'insertInto.*"organizador", "sancion'),
    ("C5 apelacion_sancion_org SELECT", "DesempenoRepositorio.java", (138, 138), r'"organizador", "apelaci'),
    ("C5 apelacion_sancion_org INSERT", "DesempenoRepositorio.java", (163, 163), r'insertInto.*"organizador", "apelac'),
    # --- C4
    ("C4 aportes N1 4-10", "servicios/aportes/descriptor.yml", (9, 14), r"nivel: N1[\s\S]*min: 4[\s\S]*max: 10"),
    ("C4 CU21 repositorios", "CU21CobrarAporte.java", (44, 45), r"ObligacionRepositorio obligaciones;[\s\S]*PagoRepositorio pagos;"),
    ("C4 CU21 @Transactional", "CU21CobrarAporte.java", (58, 58), r"@Transactional"),
    ("C4 CU21 registra pago", "CU21CobrarAporte.java", (103, 103), r"pagos\.registrar\("),
    ("C4 CU21 acredita obligación", "CU21CobrarAporte.java", (127, 127), r"obligaciones\.acreditar\("),
    ("C4 CU100 @Transactional", "CU100RecibirWebhookPasarela.java", (83, 83), r"@Transactional"),
    ("C4 CU100 busca el pago por referencia", "CU100RecibirWebhookPasarela.java", (152, 155), r"pagos\.porReferenciaProveedor"),
    ("C4 CU100 simplificación declarada", "CU100RecibirWebhookPasarela.java", (45, 47), r"CU21CobrarAporte\}? acredita de forma s"),
    ("C4 ADR-058 RM-04 lo pide", "docs/Arquitectura/ADR-058 Integración con proveedores externos.md", (78, 78), r"RM-04.*comun-web"),
    ("C4 ADR-055 E1 solo webhook cobra", "docs/Arquitectura/ADR-055 Sin aprobaciones en el circuito.md", (60, 60), r"E1.*webhook firmado"),
    # --- C6
    ("F3 disputa_pago SELECT", "DisputaPagoRepositorio.java", (18, 18), r'name\("aportes", "disputa_pago"\)'),
    ("F3 disputa_pago INSERT", "DisputaPagoRepositorio.java", (42, 42), r'insertInto.*disputa_pago'),
    ("F3 CU19 consulta disputa", "CU19ReembolsarPago.java", (258, 258), r"hayDisputaAbierta"),
    ("C6 garantia → /reclamos", "servicios/garantia/src/main/java/bo/aportaya/garantia/infraestructura/EfectoDeReclamosPorHttp.java", (33, 33), r"aportaya\.servicios\.cumplimiento"),
    ("C6 organizador → /reclamos", "servicios/organizador/src/main/java/bo/aportaya/organizador/infraestructura/EfectoDeReclamosPorHttp.java", (32, 32), r"aportaya\.servicios\.cumplimiento"),
    ("C6 garantia consulta /reclamos/usuarios/{id}/efecto", "servicios/garantia/src/main/java/bo/aportaya/garantia/infraestructura/EfectoDeReclamosPorHttp.java", (52, 52), r"/reclamos/usuarios/"),
    ("C6 organizador consulta /reclamos/usuarios/{id}/efecto", "servicios/organizador/src/main/java/bo/aportaya/organizador/infraestructura/EfectoDeReclamosPorHttp.java", (51, 51), r"/reclamos/usuarios/"),
    # --- C7
    ("C7 erp lee libro (Periodo)", "PeriodoRepositorio.java", (162, 163), r"nucleo_financiero"),
    ("C7 comentario vista materializada", "PeriodoRepositorio.java", (158, 161), r"vista materializada"),
    ("C7 erp lee libro (Presupuesto)", "PresupuestoRepositorio.java", (134, 136), r"nucleo_financiero"),
    ("C7 erp lee cuenta_contable", "PresupuestoRepositorio.java", (193, 193), r"cuenta_contable"),
    ("C7 grants svc_erp", "sql/00_base/03_permisos.sql", (27, 31), r"svc_erp"),
    ("C7 ADR-014 única fusión", "docs/Arquitectura/ADR-014 Arquitectura de servicios.md", (61, 71), r"fusiona dos m"),
    ("C7 erp N3", "servicios/erp/descriptor.yml", (9, 9), r"nivel: N3"),
    # --- C8 / C9 / F
    ("C8 ADR-034 AlmacenDeArchivos", "docs/Arquitectura/ADR-034 Almacenamiento de archivos.md", (50, 61), r"AlmacenDeArchivos"),
    ("C8 ADR-034 sin tabla de objetos", "docs/Arquitectura/ADR-034 Almacenamiento de archivos.md", (181, 181), r"no hay tabla de objetos"),
    ("C9 tarifas N1", "servicios/tarifas/descriptor.yml", (9, 9), r"nivel: N1"),
    ("C9 puerto SIN", "ServicioDeImpuestos.java", (8, 12), r"su caida no puede"),
    ("F ADR-057 O4", "docs/Arquitectura/ADR-057 Poder de compra · dónde vive el comercio aliado.md", (65, 80), r"No se crea un servicio nuevo"),
    ("F ADR-054 D1 vigente", "docs/Arquitectura/ADR-054 Grupos sin organizador humano.md", (85, 85), r"D1.*Existen grupos sin organizador humano"),
    ("F ADR-054 D6 deja de regir", "docs/Arquitectura/ADR-054 Grupos sin organizador humano.md", (15, 17), r"D6 \(organizador[\s\S]*no existe"),
    ("F ADR-055 E5 organizador no existe", "docs/Arquitectura/ADR-055 Sin aprobaciones en el circuito.md", (64, 64), r"E5.*organizador profesional no existe"),
    # --- hallazgos
    ("H1 cumplimiento lee consumo_limite", "servicios/cumplimiento/src/main/java/bo/aportaya/cumplimiento/infraestructura/LimiteRepositorio.java", (84, 84), r"nucleo_financiero.*consumo_limite"),
    ("H1 publicidad lee organizador (CU110)", "CU110AltaDeAnunciante.java", (177, 177), r"organizador"),
    ("H1 publicidad lee organizador (Creativa)", "CreativaRepositorio.java", (94, 94), r"organizador"),
    ("H2 entregas: consumo apagado y productor inexistente", "servicios/entregas/src/main/resources/application.yml", (57, 59), r"APAGADA por omision: los productores no existen"),
    ("H2 grupos: derecho_cedido encendido", "servicios/grupos/src/main/resources/application.yml", (115, 118), r"CESION_CONSUMO_HABILITADO:true"),
    ("H2 consumidor periodo_recaudado", "ConsumidorDePeriodoRecaudadoKafka.java", (40, 40), r"aportaya\.aportes\.periodo_recaudado"),
    ("H2 consumidor derecho_cedido", "ConsumidorDeCesionesKafka.java", (46, 47), r"aportaya\.entregas\.derecho_cedido"),
    ("H3 garantia publica restriccion_levantada", "CU27RestringirDeudor.java", (146, 146), r"garantia\.restriccion_levantada"),
    ("H3 ADR-040 restriccion.aplicada/levantada", "docs/Arquitectura/ADR-040 Fronteras de transparencia, reputación y riesgo.md", (89, 90), r"restriccion\.aplicada[\s\S]*restriccion\.levantada"),
    ("H3 ADR-040 reputacion.recalculada", "docs/Arquitectura/ADR-040 Fronteras de transparencia, reputación y riesgo.md", (53, 53), r"reputacion\.recalculada"),
    ("H3 ADR-040 la verificación no llama a grupos", "docs/Arquitectura/ADR-040 Fronteras de transparencia, reputación y riesgo.md", (56, 60), r"no llama a\s+`grupos`"),
    ("H3 transparencia pide el paquete a grupos", "PaquetePorHttp.java", (14, 25), r"/grupos/sorteos/|paquete"),
    ("H4 ADR-037 peor dependiente", "docs/Arquitectura/ADR-037 Alta disponibilidad y balanceo.md", (39, 39), r"peor dependiente"),
    ("H4 aportes→grupos admisibilidad: dinero se rechaza", "HechosDeGruposPorHttp.java", (1, 40), r"para dinero eso se rechaza"),
    ("H5 borrador es infra del generador", "scripts/generar_ddl.py", (1295, 1298), r"Infraestructura del servicio, como la mensajeria: no es una entidad del modelo"),
    ("H5 BORRADOR_COLUMNAS", "scripts/generar_ddl.py", (1270, 1270), r"BORRADOR_COLUMNAS = \["),
    ("H5 monto_mensual_estimado TEXT", "scripts/generar_ddl.py", (1284, 1284), r'"monto_mensual_estimado", "TEXT"'),
    ("H5 el generador la invoca", "scripts/generar_ddl.py", (715, 715), r"escribir_infra_borradores\(\)"),
    # --- matriz §4 (clientes HTTP)
    ("M4 aportes HechosDeGrupos", "HechosDeGruposPorHttp.java", (23, 23), r"aportaya\.servicios\.grupos"),
    ("M4 aportes Calendario", "CalendarioDelPeriodoPorHttp.java", (33, 33), r"aportaya\.servicios\.grupos"),
    ("M4 nf HechosPorHttp", "servicios/nucleo-financiero/src/main/java/bo/aportaya/nucleofinanciero/infraestructura/clientes/HechosPorHttp.java", (42, 42), r"aportaya\.servicios"),
    ("M4 nf RecaudoDelDia", "RecaudoDelDiaPorHttp.java", (26, 26), r"aportaya\.servicios\.aportes"),
    ("M4 nf Cotizador", "CotizadorPorHttp.java", (60, 60), r"aportaya\.servicios\.tarifas"),
    ("M4 identidad Grupos", "servicios/identidad/src/main/java/bo/aportaya/identidad/infraestructura/clientes/GruposPorHttp.java", (23, 23), r"aportaya\.servicios\.grupos"),
    ("M4 identidad Organizador", "servicios/identidad/src/main/java/bo/aportaya/identidad/infraestructura/clientes/OrganizadorPorHttp.java", (23, 23), r"aportaya\.servicios\.organizador"),
    ("M4 grupos HechosPorHttp 8 destinos", "servicios/grupos/src/main/java/bo/aportaya/grupos/infraestructura/clientes/HechosPorHttp.java", (46, 53), r"organizador[\s\S]*identidad"),
    ("M4 grupos PrimerAporte", "PrimerAportePorHttp.java", (32, 32), r"aportaya\.servicios\.aportes"),
    ("M4 entregas Titular", "TitularPorHttp.java", (45, 45), r"aportaya\.servicios\.identidad"),
    ("M4 entregas MedidaDeCuenta", "MedidaDeCuentaPorHttp.java", (33, 33), r"aportaya\.servicios\.identidad"),
    ("M4 entregas Recaudo", "servicios/entregas/src/main/java/bo/aportaya/entregas/infraestructura/RecaudoPorHttp.java", (38, 38), r"aportaya\.servicios\.aportes"),
    ("M4 garantia Recaudo", "servicios/garantia/src/main/java/bo/aportaya/garantia/infraestructura/RecaudoPorHttp.java", (36, 36), r"aportaya\.servicios\.aportes"),
    ("M4 transparencia Paquete", "PaquetePorHttp.java", (25, 25), r"aportaya\.servicios\.grupos"),
    ("M4 transparencia Grupos", "servicios/transparencia/src/main/java/bo/aportaya/transparencia/infraestructura/clientes/GruposPorHttp.java", (22, 22), r"aportaya\.servicios\.grupos"),
    ("M4 transparencia Identidad", "servicios/transparencia/src/main/java/bo/aportaya/transparencia/infraestructura/clientes/IdentidadPorHttp.java", (27, 27), r"aportaya\.servicios\.identidad"),
    ("M4 inversiones Libro", "LibroPorHttp.java", (79, 79), r"aportaya\.servicios"),
    # --- matriz §0/§1
    ("M0 modelo.cargar", "scripts/modelo.py", (602, 602), r"def cargar"),
    ("M0 esquema_de", "scripts/modelo.py", (185, 185), r"def esquema_de"),
    ("M0 INFRA_MENSAJERIA", "scripts/modelo.py", (157, 157), r"INFRA_MENSAJERIA"),
    ("M0 INFRA_ORQUESTADOR", "scripts/modelo.py", (167, 167), r"INFRA_ORQUESTADOR"),
    ("M0 tablas_infra_de", "scripts/modelo.py", (177, 177), r"def tablas_infra_de"),
    ("M0 esquema jOOQ aportes", "servicios/aportes/build.gradle.kts", (55, 55), r"esquema\.set"),
    ("M1 LIBRO_CONTABLE", "scripts/modelo.py", (78, 78), r"LIBRO_CONTABLE"),
    ("M1 PARTICIONADAS", "scripts/modelo.py", (358, 358), r"PARTICIONADAS"),
    ("M6 comun INSERT", "scripts/modelo.py", (127, 127), r"COMPARTIDAS_ESCRITURA"),
    ("M6 auditoria lee bitacora", "scripts/modelo.py", (138, 139), r"COMPARTIDAS_LECTURA|bitacora_evento\": \"auditoria"),
    ("M3 catalogo escritor", "scripts/modelo.py", (101, 101), r"CATALOGO|catalogo"),
    ("M0 listar_topicos regla", "scripts/listar_topicos.py", (30, 30), r"."),
    ("M0 ADR-037 cuadro de niveles", "docs/Arquitectura/ADR-037 Alta disponibilidad y balanceo.md", (43, 45), r"N1[\s\S]*N3"),
]


def leer(p, a, b):
    lineas = p.read_text(encoding="utf-8", errors="replace").splitlines()
    return "\n".join(lineas[a - 1:b])


fallas = 0
print("== Citas ruta:línea (deben contener el patrón) ==")
for ident, nombre, (a, b), patron in CITAS:
    p = ubicar(nombre)
    if p is None:
        print(f"FALLA {ident}: no se ubicó {nombre}")
        fallas += 1
        continue
    ok = re.search(patron, leer(p, a, b)) is not None
    fallas += not ok
    print(f"{'PASS ' if ok else 'FALLA'} {ident}: {p.relative_to(RAIZ)}:{a}-{b} /{patron}/")

print("\n== Consumidores citados en matriz §2 (la línea tiene @KafkaListener o topics) ==")
DOCS = [RAIZ / "docs/trabajo/2026-12-02-kong-capturas-microservicios/inventario/matriz.md",
        RAIZ / "docs/trabajo/2026-12-02-kong-capturas-microservicios/inventario/propuesta.md"]
mat = DOCS[0].read_text(encoding="utf-8")
for nombre, ln in sorted(set(re.findall(r"(ConsumidorDe\w+Kafka\.java):(\d+)", mat))):
    q = ubicar(nombre)
    ok = q is not None and re.search(r"@KafkaListener|topics|topicPattern", leer(q, int(ln) - 1, int(ln) + 1)) is not None
    fallas += not ok
    print(f"{'PASS ' if ok else 'FALLA'} {nombre}:{ln}")

print("\n== Toda cita archivo:línea de matriz.md y propuesta.md resuelve a un archivo y está en rango ==")
RE_CITA = re.compile(r"`?([A-Za-z0-9_./-]+\.(?:java|yml|yaml|py|sql|kts)):(\d+)(?:-(\d+))?")
vistas = set()
for d in DOCS:
    for nombre, a, b in RE_CITA.findall(d.read_text(encoding="utf-8")):
        base = nombre
        clave = (base, a, b)
        if clave in vistas:
            continue
        vistas.add(clave)
        q = ubicar(base)
        if q is None:
            print(f"FALLA {base}:{a}{'-' + b if b else ''}: archivo no ubicado (o ambiguo)")
            fallas += 1
            continue
        n = len(q.read_text(encoding="utf-8", errors="replace").splitlines())
        ok = int(b or a) <= n
        fallas += not ok
        if not ok:
            print(f"FALLA {base}:{a}{'-' + b if b else ''}: fuera de rango ({n} líneas)")
print(f"citas archivo:línea distintas revisadas: {len(vistas)}")

print("\n== Ausencias (deben dar 0) ==")
AUS = [
    ("F1 'webhook' en plataforma/comun-web (HEAD)", ["grep", "-il", "webhook", "HEAD", "--", "plataforma/comun-web"]),
    ("F1 'webhook' en plataforma/comun-web (origin/dev)", ["grep", "-il", "webhook", "origin/dev", "--", "plataforma/comun-web"]),
    ("F1 'webhook' en plataforma/comun-web (MVP)", ["grep", "-il", "webhook", MVP, "--", "plataforma/comun-web"]),
    ("F2 UPDATE de nivel_debida_diligencia (HEAD)", ["grep", "-nE", r'set\(DSL\.field\("nivel_debida_diligencia', "HEAD", "--", "servicios"]),
    ("F2 UPDATE de nivel_debida_diligencia (MVP)", ["grep", "-nE", r'set\(DSL\.field\("nivel_debida_diligencia', MVP, "--", "servicios"]),
    ("F2 consumidor de eventos de diligencia fuera de cumplimiento (HEAD)", ["grep", "-lE", "diligencia_elevada|kyc_revisado|diligencia_observada", "HEAD", "--", ":(glob)servicios/*/src/main/java/**", ":(exclude)servicios/cumplimiento/**"]),
    ("F2 consumidor de eventos de diligencia fuera de cumplimiento (MVP)", ["grep", "-lE", "diligencia_elevada|kyc_revisado|diligencia_observada", MVP, "--", ":(glob)servicios/*/src/main/java/**", ":(exclude)servicios/cumplimiento/**"]),
    ("H2 productor de aportes.periodo_recaudado en aportes (HEAD)", ["grep", "-n", "periodo_recaudado", "HEAD", "--", "servicios/aportes/src/main"]),
    ("C3 escritura de entregas.cesion_derecho (HEAD)", ["grep", "-nE", r'insertInto\(DSL\.table\(DSL\.name\("entregas", "cesion_derecho"|update\(DSL\.table\(DSL\.name\("entregas", "cesion_derecho"', "HEAD", "--", "servicios"]),
    ("H2 productor de entregas.derecho_cedido en entregas (HEAD)", ["grep", "-n", "derecho_cedido", "HEAD", "--", "servicios/entregas/src/main"]),
]
for ident, cmd in AUS:
    out = git(*cmd).strip()
    n = len(out.splitlines()) if out else 0
    ok = n == 0
    fallas += not ok
    print(f"{'PASS ' if ok else 'FALLA'} {ident}: git {' '.join(cmd)} → {n} líneas")

print("\n== Presencias por servicio ==")
out = git("grep", "-il", "webhook", "HEAD", "--", ":(glob)servicios/*/src/main/java/**", ":(glob)plataforma/*/src/main/**")
cuenta = {}
for l in out.splitlines():
    k = l.split(":", 1)[1].split("/")[0:2]
    cuenta["/".join(k)] = cuenta.get("/".join(k), 0) + 1
print(f"INFO  archivos Java main con 'webhook' por módulo (HEAD): {cuenta}")
for ident, patron in [("C2 alerta_monitoreo_lft", "alerta_monitoreo_lft"), ("C6 reclamo_cliente", "reclamo_cliente"),
                      ("F3 disputa_pago", "disputa_pago")]:
    out = git("grep", "-lw", patron, "HEAD", "--", ":(glob)servicios/*/src/main/java/**")
    archivos = sorted({l.split(":", 1)[1] for l in out.splitlines()})
    print(f"INFO  {ident}: {len(archivos)} archivos Java main la nombran: {[a.split('/')[-1] for a in archivos]}")
print(f"INFO  historia superficial: {git('rev-parse', '--is-shallow-repository').strip()}")

print(f"\nfallas: {fallas}")
sys.exit(1 if fallas else 0)

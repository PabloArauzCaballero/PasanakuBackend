#!/usr/bin/env python3
"""
Matriz negativa de autorización por endpoint (H1.S2.M3 del plan de correcciones).

    python3 scripts/verificar_matriz_negativa.py              (imprime el resumen y falla si un servicio empeora)
    python3 scripts/verificar_matriz_negativa.py --escribir   (además escribe docs/auditoria-produccion/matriz-negativa.md)
    python3 scripts/verificar_matriz_negativa.py --self-test

Qué mide: cada endpoint del contrato cuya ruta identifica un recurso (`{...}`) y que cambia o lee datos
de una persona o de un grupo debe tener, en las pruebas del servicio, UN método de prueba que lo pida
y afirme un rechazo de objeto ajeno (401, 403 o 404). El borde sin token y con rol insuficiente lo
cubre `SeguridadWebTest` para todas las rutas; lo que no cubre es el recurso ajeno (BOLA), y eso es lo
que se cuenta acá.

Qué NO es: no ejecuta nada. Es el inventario estático que dice dónde falta la prueba. La prueba
que demuestra el rechazo sigue siendo la del servicio, contra la base real.

Puerta: `docs/auditoria-produccion/matriz-negativa-tope.json` guarda los huecos por servicio. Un servicio
no puede tener más huecos que su tope (un endpoint nuevo sale con su prueba negativa); al cerrar huecos
se baja el tope con `--bajar-tope`.
"""
from __future__ import annotations

import argparse
import json
import pathlib
import re
import sys
from collections import defaultdict

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))

from inventario_endpoints import relevar  # noqa: E402
from matriz_de_pruebas import _cu_de_controladores, normalizar_ruta, rutas_pedidas  # noqa: E402

if hasattr(sys.stdout, "reconfigure"):
    sys.stdout.reconfigure(encoding="utf-8")

RAIZ = pathlib.Path(__file__).resolve().parent.parent
SALIDA = RAIZ / "docs" / "auditoria-produccion" / "matriz-negativa.md"
TOPE = RAIZ / "docs" / "auditoria-produccion" / "matriz-negativa-tope.json"

RE_NEGATIVO = re.compile(
    r"isForbidden\(\)|isNotFound\(\)|isUnauthorized\(\)|is4xxClientError\(\)"
    r"|status\(\)\.is\((?:401|403|404)\)|statusCode\(\s*(?:401|403|404)\s*\)"
    r"|\b(?:401|403|404)\b\s*,\s*[a-zA-Z_.()]*\.(?:statusCode|getStatus)"
    r"|HttpStatus\.(?:UNAUTHORIZED|FORBIDDEN|NOT_FOUND)|AccessDenied|RecursoAjeno|NoEsDelGrupo"
)
RE_RECHAZO_4XX = re.compile(r"isUnprocessableEntity\(\)|isConflict\(\)|isBadRequest\(\)|status\(\)\.is\(4\d\d\)")
RE_TEST = re.compile(r"@(?:ParameterizedTest|Test)\b")
# Prueba de caso de uso (sin HTTP): lanza el error de negocio Y lo hace con un actor que no es el dueño.
RE_LANZA = re.compile(r"assertThatThrownBy|assertThrows|catchThrowable|isInstanceOf\(\s*ErrorDeNegocio")
RE_AJENO = re.compile(r"(?i)\b(ajen[oa]s?|intruso|otro ?usuari[oa]|otra ?persona|no es (?:de|suy[oa]|del)|otroGrupo|otroTitular|noEsTitular)\b")


# Actor ajeno con otros nombres habituales y el error que lo rechaza sin contar si el recurso existe.
RE_EXTRANO = re.compile(r"(?i)\b(extran[oa]s?|extra\u00f1[oa]s?|forastero|noMiembro|sinAcceso)\b")
RE_DENEGADO = re.compile(r"ConversacionNoVisible|ErrorDeSocio|NoEncontrado|RecursoNoEncontrado|AccesoDenegado|NoEsDelGrupo|NoAutorizado|isForbidden\(\)|isNotFound\(\)")
# Llamadas del controlador que NO son un caso de uso (construcci\u00f3n de la respuesta, sesi\u00f3n, etc.).
RUIDO = {
    "getObject", "actual", "ok", "status", "body", "build", "of", "map", "toList", "stream", "getValue", "orElseThrow",
    "marcarCasoDeUso", "toString", "accepted", "noContent", "created", "contentType", "valueOf", "equals", "size",
    "getBytes", "getSize", "isEmpty", "orElse", "collect", "forEach", "format", "formatted", "getInputStream",
}


# receptor.método, atravesando `.getObject()` de los ObjectProvider: `cu156.getObject().bloquear(` -> (cu156, bloquear).
PARES = re.compile(r"\b([A-Za-z_]\w*)(?:\.getObject\(\))?\s*\.\s*(\w+)\(")


RE_RECHAZADA = re.compile(r"(?:assertThatThrownBy|assertThrows|catchThrowable)\(\s*(?:[\w.]+\.class\s*,\s*)?\(\)\s*->(.*?)\)\s*\n?\s*\.(?:as|isInstanceOf|hasMessage|satisfies|isExactlyInstanceOf)", re.S)

# Excepciones DECLARADAS (H1.S2.M3: «o excepción declarada»): la ruta lleva un identificador pero NO identifica un
# recurso de una persona ni de un grupo, asi que no hay objeto ajeno que rechazar. Cada una se verifico en el
# controlador (anotacion `@Publico` o `@Permiso` sobre un catalogo) y se imprime en la matriz con su motivo.
# Vinculos DECLARADOS: la prueba existe y rechaza al actor ajeno contra la base real, pero afirma el codigo de negocio
# (`AP-CU123-01`) y no una de las marcas que el detector sabe leer. Se valida que el archivo y el metodo existan.
VINCULOS_DECLARADOS: dict[tuple[str, str], tuple[str, str]] = {
    ("inversiones", "listarComprobantesDeInversion"): ("CU123Test.java", "posicionAjena"),
    ("aportes", "pagarCuotaConSaldo"): ("PagoConSaldoWebTest.java", "obligacionAjena"),
    ("aportes", "recibirWebhookPasarela"): ("PagosEnrutamientoYWebhookWebTest.java", "webhookFirmaInvalida"),
    ("entregas", "recibirAvisoDelProveedorDeDesembolso"): ("AvisoDelProveedorWebTest.java", "firmaInvalida"),
    ("nucleo-financiero", "consultarCuentaBancariaDeSocio"): ("CU149CuentaDelNegocioTest.java", "cuentaDeSocioAjeno"),
    # 404 igual que una conversacion inexistente (D4): la prueba mockea el caso de uso y lee el estado HTTP; el rechazo
    # real contra la base lo prueban CU153LecturaTest / CU153ReanudacionTest (ConversacionNoVisible con un actor ajeno).
    ("conversaciones", "marcarLectura"): ("TiempoRealWebTest.java", "lecturaDeAjena"),
    ("conversaciones", "listarEventosDeConversacion"): ("TiempoRealWebTest.java", "eventosDeAjena"),
    # grupos: el organizador de OTRO grupo no decide ni ve la cola (CU68, contra la base real); quien no participa del
    # grupo del acuerdo no vota (422 «No participas de ese grupo», el controlador no llega al caso de uso).
    ("grupos", "listarSolicitudesDeIngreso"): ("CU68AceptarIngresoTest.java", "cola"),
    ("grupos", "proponerAdmision"): ("CU68AceptarIngresoTest.java", "ajenoNoDecide"),
    ("grupos", "votarAcuerdo"): ("AcuerdosControllerWebTest.java", "quienNoParticipaNoVota"),
    ("grupos", "invitarAlGrupo"): ("CU69InvitarAjenoTest.java", "emisorAjenoNoInvita"),
    ("publicidad", "cargarImportacionDeCatalogo"): ("ImportacionDeCatalogoWebTest.java", "cargarRechazos"),
    ("publicidad", "descargarDocumentoDeSocio"): ("DocumentoDeSocioWebTest.java", "descargar"),
    # dec8 lote5 (H2.S1.M4): pruebas REALES contra la base que ya rechazan al actor ajeno, pero llaman al caso de uso por un
    # ayudante local (`calificar(...)`) o afirman la excepcion `NoEncontrado`, que el detector no reconoce como marca.
    ("auditoria", "descargarExportacion"): ("AutorizacionNegativaTest.java", "rechazaDescargaDeOtroAuditor"),
    ("grupos", "canjearInvitacion"): ("CU69CanjeTest.java", "canjeAjenoNoSeApropiaLaInvitacion"),
    ("publicidad", "calificarCompra"): ("CU141RechazosTest.java", "compraAjena"),
    ("publicidad", "responderResena"): ("CU141RechazosTest.java", "responderSinRepresentar"),
    ("publicidad", "denunciarResena"): ("CU141RechazosTest.java", "denunciarInvisible"),
    ("publicidad", "listarResenasDePublicacion"): ("CU141RechazosTest.java", "listarInvisible"),
    ("publicidad", "listarResenasDeSocio"): ("CU141RechazosTest.java", "listarInvisible"),
    ("publicidad", "listarResenasDelPortal"): ("CU141RechazosTest.java", "listarInvisible"),
    ("publicidad", "sugerirAlSocio"): ("CU142RechazosTest.java", "socioNoActivo"),
    ("publicidad", "subirDocumentoDeSocio"): ("CU143DocumentosDelExpedienteTest.java", "expedienteAjeno"),
    # dec9 lote1 (H1.S2.M3, BOLA): el organizador de OTRO grupo no aprueba ni anota la ejecucion de la tarea (404 igual que
    # una inexistente, D4). La capa web fija que el guardia corre antes del caso de uso; CUAdministradorDelGrupoTest lo
    # decide contra la base real y un doble de `grupos` en tres niveles.
    ("organizador", "aprobarTarea"): ("AdministracionDelGrupoWebTest.java", "aprobarAjena"),
    ("organizador", "anotarEjecucion"): ("AdministracionDelGrupoWebTest.java", "anotarAjena"),
    # ADR-100: ruta publica; el «ajeno» es quien confirma con otro numero el identificador de otra persona (AP-CU01-27,
    # contra la base real).
    ("identidad", "confirmarVerificacionTelefono"): ("CU01VerificacionCelularTest.java", "unCodigoQueNoSirveNoConfirma"),
}

EXCEPCIONES: dict[tuple[str, str], str] = {
    # L12/L7: company-wide catalogs, not resources owned by a person or group. Their permission denials are executed
    # by CatalogosOperativosEscrituraWebTest.matrizNegativa and FichaDeServicioWebTest (403 without systems access).
    ("auditoria", "crearElementoCatalogo"): "catalogo operativo comun; CATALOGO_EDITAR, sin titular personal",
    ("auditoria", "editarElementoCatalogo"): "elemento de catalogo comun; CATALOGO_EDITAR, sin titular personal",
    ("auditoria", "darDeBajaElementoCatalogo"): "elemento de catalogo comun; CATALOGO_EDITAR, sin titular personal",
    ("auditoria", "obtenerFichaDeServicio"): "ficha tecnica comun del servicio; TABLERO_SISTEMAS_VER o AUDITORIA_LEER",

    ("inversiones", "verProductoDeInversion"): "catalogo de productos: el mismo para toda persona con BILLETERA_VER (CU-120)",
    ("tarifas", "consultarTarifarioVigente"): "tarifa vigente por codigo: dato comun de la empresa, sin titular (BILLETERA_VER)",
    ("auditoria", "consultarCatalogoOperativo"): "catalogo operativo por codigo: sin datos de personas; lo acota el permiso",
    ("auditoria", "listarElementosCatalogo"): "elementos de un catalogo operativo: sin datos de personas; lo acota el permiso",
    ("auditoria", "obtenerTablaDelCatalogo"): "ficha del catalogo de datos (metadatos del esquema): sin datos de personas",
    ("transparencia", "verificarSorteo"): "@Publico CU-61: verificar el sorteo desde afuera es el sentido de la ruta",
    ("transparencia", "verificarCadena"): "@Publico CU-73: la cadena de transparencia se comprueba desde afuera",
    ("transparencia", "listarBloques"): "@Publico CU-72: los eslabones se publican para rehacer el encadenado",
    ("transparencia", "verificarCertificado"): "@Publico CU-75: un certificado se verifica desde afuera",
    ("garantia", "devolverFondo"): "retirada (410 incondicional, AP-CU29-06): el controlador lanza antes de leer nada; la dispara el sistema",
    ("aportes", "cobroDeCuotaRetirado"): "retirada (410 incondicional, D28, AP-CU21-11): el controlador lanza sin leer la obligacion",
    # H2.S1.M4 (dec7): operaciones de backoffice o de servicio cuyo recurso NO tiene titular (objetos de la empresa:
    # roles, usuarios internos, documentos contables, catalogos, expedientes de cumplimiento). Cada una se verifico
    # en su controlador: el UNICO limite es el permiso (`@Permiso`), que SeguridadWebTest ya prueba para toda ruta.
    # Supuesto a confirmar con Pablo: si alguna debe acotarse ademas por organizacion o por area, deja de ser excepcion.
    ("identidad", "actualizarUsuarioInterno"): "usuario INTERNO de la empresa; sin titular externo: lo acota USUARIOS_INTERNOS_GESTIONAR",
    ("identidad", "desbloquearUsuarioInterno"): "usuario INTERNO de la empresa; sin titular externo: lo acota USUARIOS_INTERNOS_GESTIONAR",
    ("identidad", "editarRol"): "rol del catalogo interno de la empresa; lo acota ROLES_INTERNOS_GESTIONAR",
    ("identidad", "retirarRol"): "rol del catalogo interno de la empresa; lo acota ROLES_INTERNOS_GESTIONAR",
    ("identidad", "revocarAccesoDeSocio"): "llamada de SERVICIO (SERVICIO_PUBLICIDAD): ningun participante la invoca",
    ("aportes", "rechazarResolucionDePago"): "pago por QR sin aplicar, tarea de Tesoreria; ningun participante la invoca: lo acota TESORERIA_OPERAR",
    ("aportes", "proponerResolucionDePago"): "pago por QR sin aplicar, tarea de Tesoreria; ningun participante la invoca: lo acota TESORERIA_OPERAR",
    ("erp", "aprobarPresupuesto"): "documento contable de la empresa; sin titular: lo acota CONTABILIDAD_ERP_PRESUPUESTO",
    ("erp", "aprobarOrdenDeCompra"): "documento contable de la empresa; sin titular: lo acota CONTABILIDAD_ERP_COMPRAS",
    ("erp", "registrarCobro"): "cuenta por cobrar de la empresa; sin titular: lo acota CONTABILIDAD_ERP_COBRAR",
    ("erp", "depreciarActivo"): "activo fijo de la empresa; sin titular: lo acota CONTABILIDAD_ERP_ACTIVOS_FIJOS",
    ("erp", "validarPlantillaDeAsiento"): "plantilla contable de la empresa; lectura acotada por CONTABILIDAD_ERP_REPORTES",
    ("cumplimiento", "reportarIncidente"): "incidente de seguridad de la empresa; lo acota RESPONSABLE_SEGURIDAD",
    ("cumplimiento", "notificarTitulares"): "incidente de seguridad de la empresa; lo acota RESPONSABLE_SEGURIDAD",
    ("cumplimiento", "prepararRespuestaDeRequerimiento"): "requerimiento de la autoridad a la empresa; lo acota OFICIAL_CUMPLIMIENTO",
    ("cumplimiento", "consultarCribado"): "cribado de una contraparte comercial (sin nombres ni NIT); lo acota SERVICIO_PUBLICIDAD u OFICIAL_CUMPLIMIENTO",
    ("cumplimiento", "resolverCribado"): "cribado de una contraparte comercial; lo acota OFICIAL_CUMPLIMIENTO",
    ("auditoria", "actualizarEstadoElementoCatalogo"): "catalogo operativo de la empresa; lo acota CATALOGO_EDITAR",
    ("auditoria", "ejecutarReporte"): "definicion de reporte de la empresa; lo acota AUDITORIA_LEER",
    ("auditoria", "guardarFichaDeGobierno"): "ficha del catalogo de datos (metadatos del esquema); lo acota CATALOGO_DATOS_EDITAR",
    ("auditoria", "revisarColumna"): "ficha del catalogo de datos (metadatos del esquema); lo acota CATALOGO_DATOS_EDITAR",
    ("grupos", "resolverAdmision"): "decision de BACKOFFICE (ADMIN_PLATAFORMA) sobre la bandeja de todos los grupos; la regla propia (no decide la suya) la prueba CU68AceptarIngresoTest#backofficeNoDecideLaSuya",
    ("grupos", "sustituirAdministrador"): "decision de BACKOFFICE (ADMIN_PLATAFORMA) sobre cualquier grupo: es la salida cuando el administrador no responde",
    ("grupos", "aprobarSustitucionDeAdministrador"): "la segunda persona de lo mismo; que no sea quien lo pidio lo prueba CU68SustitucionDosPersonasTest",
    ("grupos", "rechazarSustitucionDeAdministrador"): "rechazar deja todo como estaba: lo hace otra persona, o quien lo pidio para retirarlo; quien quedaria administrando no puede (CU68SustitucionRechazadaTest)",
    ("grupos", "listarSustitucionesPendientes"): "decision de BACKOFFICE sobre cualquier grupo; solo ids, sin datos de personas",
    ("tarifas", "proponerVersionDeParametro"): "parametro financiero de la empresa; lo acota TARIFARIO_ADMINISTRAR (y cuatro ojos en CU-132)",
    ("grupos", "consultarPaqueteDelSorteo"): "@Publico CU-61: el paquete del sorteo es publico por diseno",
    # D-dec7 (supuesto a confirmar con Pablo): operaciones de back-office por PERMISO sobre datos de la empresa
    # (ERP contable, catalogo de datos, tarifario, expedientes de cumplimiento). El recurso no tiene titular persona
    # ni grupo: el control es el permiso (BFLA), no la propiedad del objeto (BOLA). Verificado en cada controlador.
    ("erp", "aprobarPresupuesto"): "ERP de la empresa: lo acota CONTABILIDAD_ERP_PRESUPUESTO; el presupuesto no es de una persona",
    ("erp", "aprobarOrdenDeCompra"): "ERP de la empresa: lo acota CONTABILIDAD_ERP_COMPRAS; la orden no es de una persona",
    ("erp", "registrarCobro"): "ERP de la empresa: lo acota CONTABILIDAD_ERP_COBRAR; la cuenta por cobrar es de un tercero contable, no de un usuario",
    ("erp", "depreciarActivo"): "ERP de la empresa: lo acota CONTABILIDAD_ERP_ACTIVOS_FIJOS; el activo es de la empresa",
    ("erp", "validarPlantillaDeAsiento"): "ERP de la empresa: lo acota CONTABILIDAD_ERP_REPORTES; la plantilla no tiene titular",
    ("auditoria", "actualizarEstadoElementoCatalogo"): "catalogo operativo: lo acota CATALOGO_EDITAR (o AUDITORIA_GESTIONAR/SISTEMAS_ADMIN); sin datos de personas",
    ("auditoria", "guardarFichaDeGobierno"): "ficha del catalogo de datos (metadatos del esquema): lo acota CATALOGO_DATOS_EDITAR; sin datos de personas",
    ("auditoria", "revisarColumna"): "revision de una columna del catalogo de datos: lo acota CATALOGO_DATOS_EDITAR; sin datos de personas",
    ("tarifas", "proponerVersionDeParametro"): "parametro del tarifario de la empresa: lo acota TARIFARIO_ADMINISTRAR; sin titular",
    ("cumplimiento", "reportarIncidente"): "incidente de seguridad de la empresa: lo acota RESPONSABLE_SEGURIDAD; el incidente no es de una persona",
    ("cumplimiento", "notificarTitulares"): "incidente de seguridad de la empresa: lo acota RESPONSABLE_SEGURIDAD (el incidente no es de una persona)",
    ("cumplimiento", "prepararRespuestaDeRequerimiento"): "requerimiento de la autoridad a la empresa: lo acota OFICIAL_CUMPLIMIENTO",
    ("cumplimiento", "liberarSalidasDePersona"): "cola de cribados: lo acota OFICIAL_CUMPLIMIENTO y exige otra persona que quien descarto (R-UIF-29)",
    ("cumplimiento", "resolverCribado"): "cola de cribados del oficial: lo acota OFICIAL_CUMPLIMIENTO; el oficial resuelve toda la cola por diseno (91.4)",
}


def metodos_de_prueba(texto: str) -> list[str]:
    """Cada bloque que arranca en `@Test` hasta el siguiente `@Test` (una prueba = un bloque)."""
    cortes = [m.start() for m in RE_TEST.finditer(texto)]
    return [texto[a:b] for a, b in zip(cortes, cortes[1:] + [len(texto)])]


def negativas_del_servicio(servicio: str, raiz: pathlib.Path = RAIZ) -> set[tuple[str, str]]:
    """(verbo, ruta normalizada) que algún método de prueba pide y a la vez afirma un rechazo 401/403/404."""
    salida: set[tuple[str, str]] = set()
    base = raiz / "servicios" / servicio / "src" / "test"
    for p in base.rglob("*Test.java"):
        texto = p.read_text(encoding="utf-8")
        # Las constantes de ruta viven en el archivo, no en el método: se pasan juntas.
        constantes = "\n".join(re.findall(r"^\s*(?:private |public |static |final )*String\s+\w+\s*=\s*\"[^\"]*\"\s*;", texto, re.M))
        for bloque in metodos_de_prueba(texto):
            # 401/403/404 a secas, o un 4xx de negocio (422, 409) en una prueba que dice que el recurso es de otro.
            if RE_NEGATIVO.search(bloque) or (RE_RECHAZO_4XX.search(bloque) and RE_AJENO.search(bloque)):
                salida |= rutas_pedidas(constantes + "\n" + bloque)
    return salida


def cus_negativos_del_servicio(servicio: str, raiz: pathlib.Path = RAIZ) -> set[str]:
    """Números de CU (`18`) que tienen, en su `CU<nn>*Test`, un método que lanza el error con un actor ajeno."""
    salida: set[str] = set()
    base = raiz / "servicios" / servicio / "src" / "test"
    for p in base.rglob("CU*Test.java"):
        m = re.match(r"CU(\d+)", p.name)
        if not m:
            continue
        for bloque in metodos_de_prueba(p.read_text(encoding="utf-8")):
            if RE_LANZA.search(bloque) and RE_AJENO.search(bloque):
                salida.add(m.group(1))
                break
    return salida


def llamadas_del_controlador(servicio: str, operacion: str, raiz: pathlib.Path = RAIZ) -> set[str]:
    """Nombres de método que el cuerpo del controlador de `operacion` invoca (candidatos a caso de uso)."""
    base = raiz / "servicios" / servicio / "src" / "main" / "java"
    for p in base.rglob("*.java"):
        t = p.read_text(encoding="utf-8")
        m = re.search(r"public\s+[^\n(;]*\b" + re.escape(operacion) + r"\s*\(", t)
        if not m:
            continue
        i = t.index("{", m.end())
        prof, j = 0, i
        while j < len(t):
            prof += (t[j] == "{") - (t[j] == "}")
            j += 1
            if prof == 0:
                break
        return {f"{r}.{n}" for r, n in PARES.findall(t[i:j])
                if n not in RUIDO and not n.startswith(("get", "set", "with")) and r[0].islower()}
    return set()


def pruebas_de_caso_de_uso(servicio: str, raiz: pathlib.Path = RAIZ) -> list[tuple[str, str, set[str]]]:
    """(archivo, método de prueba, métodos invocados) de cada prueba que lanza un rechazo con un actor ajeno."""
    salida = []
    base = raiz / "servicios" / servicio / "src" / "test"
    for p in base.rglob("*Test.java"):
        texto = p.read_text(encoding="utf-8")
        for bloque in metodos_de_prueba(texto):
            if not (RE_LANZA.search(bloque) and RE_DENEGADO.search(bloque) and (RE_AJENO.search(bloque) or RE_EXTRANO.search(bloque))):
                continue
            nombre = re.search(r"void\s+(\w+)\s*\(", bloque)
            # Solo lo que está DENTRO del rechazo esperado: lo demás es preparación con un actor legítimo.
            rechazadas = "\n".join(RE_RECHAZADA.findall(bloque))
            llamados = {f"{r}.{n}" for r, n in PARES.findall(rechazadas)}
            salida.append((p.name, nombre.group(1) if nombre else "?", llamados))
    return salida


def identifica_recurso(ruta: str) -> bool:
    return "{" in ruta


def construir(raiz: pathlib.Path = RAIZ) -> list[dict]:
    endpoints, _ = relevar()
    por_servicio: dict[str, set[tuple[str, str]]] = {}
    por_cu: dict[str, set[str]] = {}
    cu_de_op: dict[str, dict[str, str]] = {}
    uc_tests: dict[str, list] = {}
    filas = []
    for e in endpoints:
        if not identifica_recurso(e.ruta):
            continue
        if e.servicio not in por_servicio:
            por_servicio[e.servicio] = negativas_del_servicio(e.servicio, raiz)
            por_cu[e.servicio] = cus_negativos_del_servicio(e.servicio, raiz)
            cu_de_op[e.servicio] = _cu_de_controladores(e.servicio)
            uc_tests[e.servicio] = pruebas_de_caso_de_uso(e.servicio, raiz)
        if (e.servicio, e.operation_id) in EXCEPCIONES:
            filas.append({"servicio": e.servicio, "metodo": e.metodo, "ruta": e.ruta, "operacion": e.operation_id,
                          "negativa": True, "vinculo": "", "excepcion": EXCEPCIONES[(e.servicio, e.operation_id)]})
            continue
        declarado = VINCULOS_DECLARADOS.get((e.servicio, e.operation_id))
        if declarado and any(
            f"void {declarado[1]}(" in f.read_text(encoding="utf-8")
            for f in (raiz / "servicios" / e.servicio / "src" / "test").rglob(declarado[0])
        ):
            filas.append({"servicio": e.servicio, "metodo": e.metodo, "ruta": e.ruta, "operacion": e.operation_id,
                          "negativa": True, "vinculo": f"{declarado[0]}#{declarado[1]} (declarado)"})
            continue
        con = (e.metodo.lower(), normalizar_ruta(e.ruta)) in por_servicio[e.servicio]
        if not con:
            cu = e.cu or cu_de_op[e.servicio].get(e.operation_id) or ""
            con = bool(re.search(r"\d+", cu)) and re.search(r"\d+", cu).group(0) in por_cu[e.servicio]
        vinculo = ""
        if not con:
            llamadas = llamadas_del_controlador(e.servicio, e.operation_id, raiz)
            # Primero la prueba del propio caso de uso (`cu152` -> `CU152*Test`): es la que mejor lo documenta.
            candidatas = []
            for archivo, nombre, llamados in uc_tests[e.servicio]:
                comunes = sorted(llamadas & llamados)
                if comunes:
                    propia = archivo.lower().startswith(comunes[0].split(".")[0].lower())
                    candidatas.append((not propia, not re.search(r"(?i)ajen|extran|intruso|noRepresentante", nombre), archivo, nombre, comunes[0]))
            if candidatas:
                *_, archivo, nombre, par = sorted(candidatas)[0]
                con, vinculo = True, f"{archivo}#{nombre} ({par})"
        filas.append({"servicio": e.servicio, "metodo": e.metodo, "ruta": e.ruta, "operacion": e.operation_id, "negativa": con, "vinculo": vinculo})
    return filas


def resumen(filas: list[dict]) -> dict[str, dict[str, int]]:
    r: dict[str, dict[str, int]] = defaultdict(lambda: {"con": 0, "hueco": 0})
    for f in filas:
        r[f["servicio"]]["con" if f["negativa"] else "hueco"] += 1
    return dict(sorted(r.items()))


def markdown(filas: list[dict]) -> str:
    res = resumen(filas)
    t_con = sum(v["con"] for v in res.values())
    t_h = sum(v["hueco"] for v in res.values())
    l = ["# Matriz negativa de autorización por endpoint", "",
         "Generada por `scripts/verificar_matriz_negativa.py --escribir`. Estática: dice dónde hay un método de prueba",
         "que pide el endpoint y afirma 401/403/404; no ejecuta nada. El borde sin token y con rol insuficiente lo",
         "cubre `SeguridadWebTest` para todas las rutas; esta matriz cuenta el recurso ajeno (BOLA).", "",
         f"**{t_con} con prueba negativa · {t_h} huecos** sobre {t_con + t_h} endpoints con identificador de recurso.", "",
         "| Servicio | Con prueba negativa | Huecos |", "|---|---|---|"]
    l += [f"| {s} | {v['con']} | {v['hueco']} |" for s, v in res.items()]
    l += ["", "## Huecos", "", "| Servicio | Verbo | Ruta | operationId |", "|---|---|---|---|"]
    l += [f"| {f['servicio']} | {f['metodo']} | `{f['ruta']}` | {f['operacion']} |" for f in filas if not f["negativa"]]
    vinc = [f for f in filas if f.get("vinculo")]
    if vinc:
        l += ["", "## Cubiertos por prueba de caso de uso encadenada", "",
              "Operación → método del caso de uso que llama su controlador → prueba contra la base real que lo llama con un",
              "actor ajeno y espera `NoEncontrado`/denegado. Es un vínculo por nombre de método: se revisa a mano al agregarlo.", "",
              "| Servicio | Operación | Prueba (método compartido) |", "|---|---|---|"]
        l += [f"| {f['servicio']} | {f['operacion']} | {f['vinculo']} |" for f in vinc]
    exc = [f for f in filas if f.get("excepcion")]
    if exc:
        l += ["", "## Excepciones declaradas", "",
              "La ruta lleva identificador pero no identifica un recurso de una persona ni de un grupo: no hay objeto ajeno.", "",
              "| Servicio | Operación | Motivo |", "|---|---|---|"]
        l += [f"| {f['servicio']} | {f['operacion']} | {f['excepcion']} |" for f in exc]
    return "\n".join(l) + "\n"


def tope_actual() -> dict[str, int]:
    return json.loads(TOPE.read_text(encoding="utf-8")) if TOPE.exists() else {}


def self_test() -> int:
    import tempfile
    fallas = 0
    with tempfile.TemporaryDirectory() as d:
        t = pathlib.Path(d) / "servicios" / "x" / "src" / "test"
        t.mkdir(parents=True)
        (t / "AWebTest.java").write_text(
            'class AWebTest {\n  private static final String R = "/g/{id}/m";\n'
            '  @Test void ok() { mvc.perform(get("/g/" + id + "/ok")).andExpect(status().isOk()); }\n'
            '  @Test void ajeno() { mvc.perform(get("/g/" + id + "/m")).andExpect(status().isForbidden()); }\n}\n',
            encoding="utf-8")
        n = negativas_del_servicio("x", pathlib.Path(d))
        for esperado, nombre in (((("get", "/g/{}/m")) in n, "correcto: pide y rechaza"),
                                 ((("get", "/g/{}/ok")) not in n, "límite: pide pero no afirma rechazo"),
                                 (("post", "/g/{}/m") not in n, "inválido: otro verbo no cuenta")):
            print(("PASS " if esperado else "FAIL ") + nombre)
            fallas += 0 if esperado else 1
        # Vínculo encadenado: operación -> receptor.método del controlador -> prueba de caso de uso con actor ajeno.
        (t / "CU9RechazosTest.java").write_text(
            'class CU9RechazosTest {\n'
            '  @Test void ajena() {\n    cu9.preparar(dueno);\n'
            '    assertThatThrownBy(() -> cu9.leer(c, como(extrano)))\n        .isInstanceOf(NoEncontrado.class);\n  }\n'
            '  @Test void otraCosa() {\n'
            '    assertThatThrownBy(() -> otro.leer(c, como(extrano)))\n        .isInstanceOf(NoEncontrado.class);\n  }\n}\n',
            encoding="utf-8")
        llamados = set().union(*(l for _, _, l in pruebas_de_caso_de_uso("x", pathlib.Path(d))))
        for esperado, nombre in (("cu9.leer" in llamados, "correcto: caso de uso llamado dentro del rechazo con actor ajeno"),
                                 ("cu9.preparar" not in llamados, "límite: la preparación con actor legítimo no cuenta"),
                                 ("cu9.escribir" not in llamados, "inválido: otro método del mismo caso de uso no cuenta")):
            print(("PASS " if esperado else "FAIL ") + nombre)
            fallas += 0 if esperado else 1
    return 1 if fallas else 0


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--escribir", action="store_true")
    ap.add_argument("--bajar-tope", action="store_true", help="guarda los huecos actuales como nuevo tope (solo si no suben)")
    ap.add_argument("--self-test", action="store_true")
    a = ap.parse_args()
    if a.self_test:
        return self_test()
    filas = construir()
    res = resumen(filas)
    tope = tope_actual()
    mal = []
    for s, v in res.items():
        if s in tope and v["hueco"] > tope[s]:
            mal.append(f"{s}: {v['hueco']} huecos > tope {tope[s]}")
        elif s not in tope and tope and v["hueco"]:
            mal.append(f"{s}: servicio sin tope con {v['hueco']} huecos")
    mal += [f"{s}: esta en el tope y no se encontro su contrato: no se miro" for s in tope if s not in res]
    if a.bajar_tope or not tope:
        nuevo = {s: min(v["hueco"], tope.get(s, v["hueco"])) for s, v in res.items()}
        TOPE.write_text(json.dumps(nuevo, indent=2, sort_keys=True) + "\n", encoding="utf-8")
        print(f"tope escrito: {sum(nuevo.values())} huecos")
    if a.escribir:
        SALIDA.write_text(markdown(filas), encoding="utf-8")
    for s, v in res.items():
        print(f"{s:20} con={v['con']:3} huecos={v['hueco']:3}")
    print(f"TOTAL con={sum(v['con'] for v in res.values())} huecos={sum(v['hueco'] for v in res.values())}")
    for m in mal:
        print("FALLA", m)
    return 1 if mal else 0


if __name__ == "__main__":
    sys.exit(main())

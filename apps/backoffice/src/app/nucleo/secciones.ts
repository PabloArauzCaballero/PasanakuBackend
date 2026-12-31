import { PERMISOS_QUE_ABREN_PERSONAL } from '../rutas/sistemas/personal-y-accesos'

/**
 * **Qué permiso real abre cada sección del backoffice.**
 *
 * Las secciones se protegen con `ver:<seccion>`, un nombre que el carril B inventó
 * mientras no existía el catálogo de permisos (docs/planes/informes/carril-B.md). El catálogo
 * ya existe —`sql/60_semillas/10-roles-y-permisos.sql`— y el token de `identidad` trae
 * esos códigos, no los `ver:*`. Sin esta traducción, un operador con sesión abierta veía
 * el menú vacío.
 *
 * Una sección se abre si el token trae **al menos uno** de sus permisos. Cada lista sale
 * de lo que hacen las pantallas de la sección, no de un rol: así el mapa sobrevive a que
 * cambie qué rol recibe qué permiso.
 *
 * Es un solo archivo a propósito, para revisarlo de un vistazo. Recordatorio de la
 * regla 4 del shell: **el rol oculta, no protege** — cada endpoint vuelve a decidir.
 */
export const PERMISOS_POR_SECCION: Readonly<Record<string, readonly string[]>> = {
  // Billetera de terceros, reclamos, solicitudes escaladas, estado de la plataforma.
  // `RECLAMO_VER` y `SOLICITUD_INGRESO_*` ya están sembrados y son los que piden las rutas `operacion/reclamos` y
  // `operacion/solicitudes-escaladas`: sin ellos acá, quien solo los tuviera no veía la sección.
  'ver:operacion': [
    'RECARGA_VER',
    'BILLETERA_VER_TERCEROS',
    'RECLAMO_ATENDER',
    'RECLAMO_VER',
    'SOLICITUD_INGRESO_VER',
    'SOLICITUD_INGRESO_RESOLVER',
    'ENTREGA_AUTORIZAR',
    'ENTREGA_EJECUTAR',
    'REVERSO_AUTORIZAR',
    // Carril B · L1: conciliación de custodia (CU-50) y cierre diario (CU-51) los exige el servidor por permiso,
    // igual que acreditar una recarga (CU-10).
    // AUDITORIA_LEER NO se agrega: abriría Operación al administrador de plataforma (ver secciones.spec y AMB-B4 del plan).
    'RECARGA_ACREDITAR',
    'CUSTODIA_CONCILIAR',
    'CIERRE_DIARIO_EJECUTAR',
    'TESORERIA',
    'TESORERIA_OPERAR',
    'CONTABILIDAD',
    // Quien solo firma como segunda persona llega a «Esperan una segunda persona».
    'PROVEEDOR_PAGO_REGISTRAR',
    'INVERSIONES_PROCESAR',
    'GRUPO_ADMINISTRADOR_SUSTITUIR',
  ],
  // CU-161 (ADR-075): los tickets de soporte. Un permiso propio: atenderlos no da reclamos ni billeteras, ni al revés.
  // CU-63: detener una votación también la abre Riesgos, que no atiende tickets. Cada pantalla vuelve a exigir el suyo.
  'ver:soporte': ['TICKET_ATENDER', 'VOTACION_FRENAR'],
  // Verificación de identidad, alertas, casos, actas, habilitación de organizadores.
  // Carril B · L2: las colas de UIF, requerimientos, actas, continuidad, riesgo e incidentes (CU-43/45/94/56/54/55) las abre el
  // ROL del plan §3 (oficial, riesgos, seguridad, auditor), no AUDITORIA_LEER: ese permiso lo tienen casi todos los roles y le
  // abriría Cumplimiento a Tesorería y Contabilidad. Cada ruta vuelve a filtrar y el servidor decide.
  'ver:cumplimiento': [
    'VERIFICACION_RESOLVER',
    'CUMPLIMIENTO_ALERTAS',
    'CUMPLIMIENTO_CASOS',
    // P-12 (garantia 1.6.0): quien resuelve descargos abre Cumplimiento.
    'INCUMPLIMIENTO_RESOLVER',
    // CU-17 (pedido de L1): la bandeja de bloqueos por orden de autoridad la abren los mismos dos permisos que su listado.
    'BLOQUEO_AUTORIDAD_REGISTRAR',
    'BLOQUEO_AUTORIDAD_LEVANTAR',
    // CU-07: atender los pedidos sobre datos personales.
    'DERECHOS_DATOS_ATENDER',
    // CU-134: el directorio y la ficha del participante.
    'PARTICIPANTES_LEER',
    'CUMPLIMIENTO_REPORTAR',
    'OPERACIONES_RELEVANTES_VER',
    // CU-06 y CU-143: el cribado contra listas.
    'CRIBADO_VER',
    'CRIBADO_RESOLVER',
    'OFICIAL_CUMPLIMIENTO',
    'RESPONSABLE_RIESGOS',
    'RESPONSABLE_SEGURIDAD',
    'AUDITOR_INTERNO',
  ],
  // Accesos y factores de operadores, catálogos, despliegues e interruptores.
  // Solicitudes de ingreso a grupos: resolver la admisión exige `SOLICITUD_INGRESO_RESOLVER` en `grupos`.
  'ver:admisiones': ['SOLICITUD_INGRESO_RESOLVER'],
  // Consulta de grupos (solo lectura): `grupos` exige AUDITORIA_LEER en `/grupos/backoffice`.
  'ver:grupos': ['AUDITORIA_LEER'],
  // Catálogo de datos con su ficha de gobierno (CU-130): el mismo permiso que exige su ruta.
  'ver:catalogo': ['TABLERO_SISTEMAS_VER'],
  // Las pantallas de «Personal y accesos» cuelgan de `/sistemas/...`: sus permisos propios abren la rama, y cada pantalla
  // vuelve a exigir el suyo (`guardia-rol-sistemas.ts`). Las demás pantallas de Sistemas siguen cerradas a esos permisos.
  'ver:sistemas': ['ACCESOS_ADMINISTRAR', 'SEGURIDAD_ACCESO_RESTABLECER', 'SEGURIDAD_FACTOR_REINSCRIBIR', 'CATALOGO_EDITAR', 'INCIDENTE_GESTIONAR', ...PERMISOS_QUE_ABREN_PERSONAL],
  'ver:contabilidad': [
    'CONTABILIDAD_ERP_CERRAR',
    'CONTABILIDAD_ERP_PRESUPUESTO',
    'CONTABILIDAD_ERP_COMPRAS',
    'CONTABILIDAD_ERP_CUENTAS_POR_PAGAR',
    'CONTABILIDAD_ERP_PAGAR',
    'CONTABILIDAD_ERP_APROBAR_COMPRA_GRANDE',
    'CONTABILIDAD_ERP_COBRAR',
    'CONTABILIDAD_ERP_ACTIVOS_FIJOS',
    'CONTABILIDAD_ERP_REPORTES',
    'CONTABILIDAD_ERP_EXTRACTO',
    'CONTABILIDAD_ERP_RENDIR_GASTOS',
    'CONTABILIDAD_ERP_APROBAR_GASTOS',
    'CONTABILIDAD_ERP_CONTRATOS',
    // CU-245: Dirección autoriza dar por perdida una plata; con esto llega a Restituciones.
    'RESTITUCION_ASUMIR',
  ],
  // `CONVERSACIONES_MODERAR` (CU-158): las denuncias del chat se resuelven desde esta sección; quien solo tiene ese permiso también la abre.
  // CU-185: administrar enlaces y aprobar destinos son permisos distintos; con cualquiera de los dos se entra a mirarlos.
  'ver:enlaces': ['ENLACES_GESTIONAR', 'ENLACES_APROBAR'],
  'ver:publicidad': ['PUBLICIDAD_ADMINISTRAR', 'PUBLICIDAD_ANUNCIANTES', 'PUBLICIDAD_APROBAR_CAMPANA', 'PUBLICIDAD_LIQUIDAR', 'PUBLICIDAD_MODERAR', 'CONVERSACIONES_MODERAR', 'PUSH_CAMPANA_GESTIONAR', 'PUSH_CAMPANA_APROBAR'],
  // Tarifario, mensajería y reportes: `listarTarifarios` pide TARIFARIO_PUBLICAR o AUDITORIA_LEER (tarifas.yaml); los listados de
  // `notificaciones.yaml` y `auditoria.yaml` piden AUDITORIA_LEER. La sección la abren TARIFARIO_PUBLICAR y quien tiene AUDITORIA_LEER, que es lo que
  // el servidor pide para ver y correr reportes (2026-12-25: once roles podían y no llegaban); `TARIFARIO_ADMINISTRAR` abre la sección solo para CU-132.
  'ver:configuracion': ['TARIFARIO_PUBLICAR', 'TARIFARIO_PROPONER', 'TARIFARIO_CONSULTAR', 'TARIFARIO_ADMINISTRAR', 'TARIFARIO_PARAMETRO_DECIDIR', 'OFICIAL_CUMPLIMIENTO', 'AUDITOR_INTERNO', 'RESPONSABLE_RIESGOS', 'AUDITORIA_LEER'],
}

/**
 * ¿Estos permisos reales alcanzan para `permiso`?
 *
 * - Si el permiso viene tal cual en la sesión, alcanza (así lo arman las pruebas y
 *   cualquier otorgamiento explícito).
 * - `ver:tablero` lo tiene toda sesión abierta: es el punto de entrada.
 * - Otro `ver:*` se traduce con el mapa; uno que no esté en el mapa **no abre** (un
 *   nombre nuevo sin traducir queda cerrado, nunca abierto por omisión).
 */
export function alcanza(permiso: string, reales: readonly string[], sesionAbierta: boolean): boolean {
  if (!sesionAbierta) return false
  if (reales.includes(permiso)) return true
  if (permiso === 'ver:tablero') return true
  // El centro de ayuda lo tiene toda sesión abierta, como el tablero: aprender a usar
  // el backoffice no es un privilegio. Lo que se muestra ADENTRO sí se filtra por rol
  // (`RegistroDeTutoriales`), así que nadie ve el tutorial de una sección que no puede
  // abrir.
  if (permiso === 'ver:ayuda') return true
  if (permiso.startsWith('ver:')) {
    const requeridos = PERMISOS_POR_SECCION[permiso]
    return requeridos !== undefined && requeridos.some((codigo) => reales.includes(codigo))
  }
  return false
}

/** Lo que cada rol debe ver. Escrito a mano desde las concesiones del catálogo, para que un cambio en cualquiera de los dos se note. */
// 2026-12-25: AUDITORIA_LEER abre Configuración, por Reportes: once roles podían correrlos y no llegaban.
export const ESPERADO: Record<string, string[]> = {
  // CU-185: los enlaces los manejan comercial y también quien administra; aprobar lo propio lo impide el servidor.
  // D-2 (2026-12-25): el administrador administra Publicidad (PUBLICIDAD_ADMINISTRAR): no aprueba, no modera ni da de alta anunciantes o socios.
  ADMIN_PLATAFORMA: ['operacion', 'cumplimiento', 'admisiones', 'sistemas', 'publicidad', 'enlaces', 'configuracion'],
  OFICIAL_CUMPLIMIENTO: ['operacion', 'cumplimiento', 'configuracion'],
  // P-3 (2026-11-24): el oficial registra los bloqueos por autoridad y el supervisor los levanta. Con
  // BLOQUEO_AUTORIDAD_LEVANTAR entra a Cumplimiento (la bandeja de bloqueos); AUDITORIA_LEER no abre otra sección.
  SUPERVISOR_CUMPLIMIENTO: ['cumplimiento', 'configuracion'],
  ANALISTA_CUMPLIMIENTO: ['operacion', 'cumplimiento'],
  AUDITOR_INTERNO: ['operacion', 'cumplimiento', 'contabilidad', 'configuracion'],
  RESPONSABLE_RIESGOS: ['operacion', 'cumplimiento', 'configuracion'],
  RESPONSABLE_SEGURIDAD: ['cumplimiento', 'sistemas', 'configuracion'],
  TESORERIA: ['operacion', 'contabilidad', 'configuracion'],
  CONTABILIDAD: ['operacion', 'contabilidad', 'configuracion'],
  // CU-134 (2026-11-25): soporte busca participantes y abre su ficha justificada (PARTICIPANTES_LEER), que vive en Cumplimiento.
  SOPORTE: ['operacion', 'cumplimiento'],
  // 2026-12-25: quien puede revelar un dato puede abrir la ficha enmascarada donde se pide (PUNTO_RECLAMO, RISK_ANALYST y los analistas).
  PUNTO_RECLAMO: ['operacion', 'cumplimiento'],
  OPERADOR_PUBLICIDAD: ['publicidad', 'enlaces'],
  // P-3 (2026-11-24): publicidad son tres personas. El operador da de alta anunciantes y liquida; el aprobador aprueba
  // campañas (PUBLICIDAD_APROBAR_CAMPANA, que abre la cola de campañas); el moderador modera piezas.
  APROBADOR_PUBLICIDAD: ['publicidad', 'enlaces'],
  MODERADOR_CONTENIDO: ['publicidad'],
  // Tableros por rol (2026-10-16): COMERCIAL ve su tablero (`/tablero/comercial`). Desde CU-132 (2026-11-23) TARIFARIO_ADMINISTRAR
  // propone y aprueba parámetros financieros (decisión de Pablo): abre Configuración, y en ella solo «Parámetros financieros».
  COMERCIAL: ['configuracion'],
  // Roles de la app: no son de backoffice. Un participante o un organizador que llegara con su token no abre NINGUNA sección.
  PARTICIPANTE: [],
  ORGANIZADOR: [],
  ANUNCIANTE: [],
  // D6 (2026-12-10, confirmado por Pablo 2026-12-10): los roles de Atlas con equivalente declarado heredan los permisos
  // de ese equivalente (`10-roles-y-permisos.sql`): SUPER_ADMIN=ADMIN_PLATAFORMA, RISK_MANAGER=RESPONSABLE_RIESGOS,
  // COMPLIANCE_MANAGER=OFICIAL_CUMPLIMIENTO, COMPLIANCE_ANALYST=ANALISTA_CUMPLIMIENTO, FINANCE_MANAGER=TESORERIA,
  // AUDITOR_READONLY=AUDITOR_INTERNO, SUPPORT_AGENT=SOPORTE. MERCHANT_OPERATIONS sigue sin permisos (comercios fuera de alcance):
  // deniega por omisión y no abre NINGUNA sección.
  SUPER_ADMIN: ['operacion', 'cumplimiento', 'admisiones', 'sistemas', 'publicidad', 'enlaces', 'configuracion'],
  RISK_MANAGER: ['operacion', 'cumplimiento', 'configuracion'],
  COMPLIANCE_MANAGER: ['operacion', 'cumplimiento', 'configuracion'],
  COMPLIANCE_ANALYST: ['operacion', 'cumplimiento'],
  FINANCE_MANAGER: ['operacion', 'contabilidad', 'configuracion'],
  MERCHANT_OPERATIONS: [],
  AUDITOR_READONLY: ['operacion', 'contabilidad', 'configuracion'],
  SUPPORT_AGENT: ['operacion', 'cumplimiento'],
  // La jefatura de soporte solo abre Soporte, que esta lista de secciones no mira: se comprueba aparte, abajo.
  SUPPORT_MANAGER: [],
  // Dirección (2026-12-27): tableros, metas y la segunda aprobación de compras grandes (CU-103, CU-211): solo abre Contabilidad.
  DIRECCION: ['contabilidad'],
  // Identidades de servicio: no son personas ni abren pantallas del backoffice.
  SERVICIO_ALARMAS: [],
  SERVICIO_APORTES: [],
  SERVICIO_CUMPLIMIENTO: [],
  SERVICIO_ENTREGAS: [],
  SERVICIO_ERP: [],
  SERVICIO_GARANTIA: [],
  SERVICIO_GRUPOS: [],
  SERVICIO_IDENTIDAD: [],
  SERVICIO_INVERSIONES: [],
  SERVICIO_KYC: [],
  // MKT Ola 2 (ADR-065): identidad de servicio de nucleo-financiero para consultarRepresentacion; no es una persona.
  SERVICIO_NOTIFICACIONES: [],
  SERVICIO_NUCLEO_FINANCIERO: [],
  SERVICIO_ORGANIZADOR: [],
  SERVICIO_PUBLICIDAD: [],
  SERVICIO_TRANSPARENCIA: [],
  // Roles internos de Atlas adaptados a Pasanaku (H6):
  INTERNAL_IDENTITY_ADMIN: ['sistemas', 'configuracion'],
  // 2026-12-25: gestiona incidentes de plataforma y ya podía leer toda la sección en el servidor.
  SYSTEMS_ADMIN: ['sistemas', 'configuracion'],
  // 2026-12-25: resuelve solicitudes de ingreso; el servidor ya acepta su permiso (antes, solo el cargo del administrador).
  OPERATIONS_MANAGER: ['operacion', 'admisiones'],
  OPERATIONS_ANALYST: ['operacion'],
  RISK_ANALYST: ['cumplimiento'],
  FRAUD_ANALYST: ['cumplimiento', 'configuracion'],
  COLLECTIONS_MANAGER: ['operacion'],
  COLLECTIONS_AGENT: ['operacion'],
  DATA_GOVERNANCE_MANAGER: [],
  DATA_QUALITY_ANALYST: [],
  QA_ENGINEER: [],
  EXECUTIVE_READONLY: [],
}

import { readdirSync, readFileSync } from 'node:fs'
import { join } from 'node:path'
import { describe, expect, it } from 'vitest'
import { leerCatalogoDeRoles } from './catalogo-de-roles.pruebas'
import { alcanza, PERMISOS_POR_SECCION } from './secciones'

const CATALOGO = leerCatalogoDeRoles(readFileSync(join(process.cwd(), '../../sql/60_semillas/10-roles-y-permisos.sql'), 'utf8'))
const { tokenDe } = CATALOGO

const SECCIONES = ['ver:operacion', 'ver:cumplimiento', 'ver:admisiones', 'ver:sistemas', 'ver:contabilidad', 'ver:publicidad', 'ver:enlaces', 'ver:configuracion'] as const
const seccionesDe = (rol: string) => SECCIONES.filter((s) => alcanza(s, tokenDe(rol), true)).map((s) => s.slice(4))

/** Lo que cada rol debe ver. Escrito a mano desde las concesiones del catálogo, para que un cambio en cualquiera de los dos se note. */
// 2026-12-25: AUDITORIA_LEER abre Configuración, por Reportes: once roles podían correrlos y no llegaban.
const ESPERADO: Record<string, string[]> = {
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

describe('matriz de roles · qué secciones abre cada rol del catálogo', () => {
  it('el catálogo parseado tiene los cincuenta y cuatro roles y la prueba cubre cada uno (si se agrega un rol, hay que decidir qué ve)', () => {
    expect(CATALOGO.roles.size).toBe(54)
    expect([...CATALOGO.roles].sort()).toEqual(Object.keys(ESPERADO).sort())
  })

  for (const [rol, esperado] of Object.entries(ESPERADO)) {
    it(`${rol} abre ${esperado.length ? esperado.join(', ') : 'ninguna sección'}`, () => {
      expect(seccionesDe(rol)).toEqual(esperado)
    })
  }

  it('Soporte lo abren quienes atienden; las respuestas guardadas las cambia solo la jefatura', () => {
    const quienes = (permiso: string) => [...CATALOGO.roles].filter((r) => alcanza(permiso, tokenDe(r), true)).sort()
    expect(quienes('ver:soporte')).toEqual(['SOPORTE', 'SUPPORT_AGENT', 'SUPPORT_MANAGER'])
    expect(quienes('RESPUESTA_SOPORTE_EDITAR')).toEqual(['SUPPORT_MANAGER'])
  })

  it('participante y organizador (los roles de la app) solo tienen tablero y ayuda en el backoffice', () => {
    for (const rol of ['PARTICIPANTE', 'ORGANIZADOR']) {
      expect(alcanza('ver:tablero', tokenDe(rol), true)).toBe(true)
      expect(alcanza('ver:ayuda', tokenDe(rol), true)).toBe(true)
      expect(SECCIONES.some((s) => alcanza(s, tokenDe(rol), true))).toBe(false)
      for (const accion of ['BILLETERA_VER_TERCEROS', 'RECLAMO_ATENDER', 'ADMIN_PLATAFORMA', 'VERIFICACION_RESOLVER']) {
        expect(alcanza(accion, tokenDe(rol), true), `${rol} no debe poder ${accion}`).toBe(false)
      }
    }
  })

  it('sin sesión abierta nadie tiene nada, ni siquiera con un token armado', () => {
    for (const rol of CATALOGO.roles) for (const s of [...SECCIONES, 'ver:tablero', 'ver:ayuda']) expect(alcanza(s, tokenDe(rol), false)).toBe(false)
  })

  it('segregación de funciones: el administrador de la plataforma resuelve admisiones y no atiende reclamos ni ve billeteras de terceros, y viceversa', () => {
    const admin = tokenDe('ADMIN_PLATAFORMA')
    expect(alcanza('SOLICITUD_INGRESO_RESOLVER', admin, true)).toBe(true)
    expect(alcanza('RECLAMO_ATENDER', admin, true)).toBe(false)
    expect(alcanza('BILLETERA_VER_TERCEROS', admin, true)).toBe(false)
    expect(alcanza('SOLICITUD_INGRESO_RESOLVER', tokenDe('SOPORTE'), true)).toBe(false)
    expect(alcanza('ver:admisiones', tokenDe('SOPORTE'), true)).toBe(false)
    expect(alcanza('ver:grupos', admin, true)).toBe(true)
    expect(alcanza('ver:grupos', tokenDe('SOPORTE'), true)).toBe(false)
  })

  it('billetera de un tercero: solo la ven los roles que el catálogo habilita, y quien solo atiende reclamos por otra vía no', () => {
    const quienes = [...CATALOGO.roles].filter((r) => alcanza('BILLETERA_VER_TERCEROS', tokenDe(r), true)).sort()
    expect(quienes).toEqual([
      ...['ANALISTA_CUMPLIMIENTO', 'AUDITOR_INTERNO', 'AUDITOR_READONLY', 'COMPLIANCE_ANALYST', 'COMPLIANCE_MANAGER', 'CONTABILIDAD', 'FINANCE_MANAGER'],
      ...['OFICIAL_CUMPLIMIENTO', 'PUNTO_RECLAMO', 'RESPONSABLE_RIESGOS', 'RISK_MANAGER', 'SOPORTE', 'SUPPORT_AGENT', 'TESORERIA'],
    ])
  })
})

function fuentes(dir: string): string[] {
  return readdirSync(dir, { withFileTypes: true }).flatMap((e) => {
    const ruta = join(dir, e.name)
    if (e.isDirectory()) return fuentes(ruta)
    return e.name.endsWith('.ts') && !e.name.endsWith('.spec.ts') ? [ruta] : []
  })
}

/**
 * Permisos que el backoffice pide y que el catálogo NO tiene. Hoy: ninguno. `RECLAMO_VER`, `SOLICITUD_INGRESO_VER` y
 * `SOLICITUD_INGRESO_RESOLVER` entraron al catálogo (`sql/60_semillas/10-roles-y-permisos.sql`) y esta lista se vació.
 * Solo puede ENCOGER: un permiso nuevo pedido sin catálogo hace fallar la prueba, no se agrega acá en silencio.
 */
const SIN_CATALOGO_DECLARADOS: string[] = []

describe('contrato de permisos · lo que el backoffice pide existe en el catálogo', () => {
  const literales = new Set(
    fuentes(join(process.cwd(), 'src/app'))
      .flatMap((f) => [...readFileSync(f, 'utf8').matchAll(/\b(?:puede|requierePermiso|alcanza)\('([A-Za-z_:]+)'/g)].map((m) => m[1]!))
      .filter((p) => !p.startsWith('ver:')),
  )

  it('hay literales que revisar (la búsqueda no está vacía)', () => {
    expect(literales.size).toBeGreaterThan(10)
  })

  it('cada permiso o rol que el código pide está en el catálogo, salvo los declarados como pendientes', () => {
    const desconocidos = [...literales].filter((p) => !CATALOGO.permisos.has(p) && !CATALOGO.roles.has(p)).sort()
    expect(desconocidos).toEqual([...SIN_CATALOGO_DECLARADOS].sort())
  })

  it('cada permiso de PERMISOS_POR_SECCION existe en el catálogo (un nombre inventado dejaría una sección cerrada para todos)', () => {
    const todos = Object.values(PERMISOS_POR_SECCION).flat()
    expect(todos.filter((p) => !CATALOGO.permisos.has(p) && !CATALOGO.roles.has(p))).toEqual([])
  })

  it('la lista de pendientes no se pudre: ninguno de los declarados está ya en el catálogo', () => {
    expect(SIN_CATALOGO_DECLARADOS.filter((p) => CATALOGO.permisos.has(p) || CATALOGO.roles.has(p))).toEqual([])
  })

  it('los tres permisos que antes faltaban (RECLAMO_VER y SOLICITUD_INGRESO_*) están sembrados y los concede el rol que corresponde', () => {
    const quienes = (permiso: string) => [...CATALOGO.roles].filter((r) => tokenDe(r).includes(permiso)).sort()
    expect(CATALOGO.permisos.has('RECLAMO_VER')).toBe(true)
    expect(quienes('RECLAMO_VER')).toEqual([
      ...['ADMIN_PLATAFORMA', 'COLLECTIONS_AGENT', 'COLLECTIONS_MANAGER', 'COMPLIANCE_MANAGER', 'OFICIAL_CUMPLIMIENTO', 'OPERATIONS_ANALYST'],
      ...['OPERATIONS_MANAGER', 'PUNTO_RECLAMO', 'SOPORTE', 'SUPER_ADMIN', 'SUPPORT_AGENT'],
    ])
    expect(quienes('SOLICITUD_INGRESO_VER')).toEqual(['ADMIN_PLATAFORMA', 'OPERATIONS_ANALYST', 'OPERATIONS_MANAGER', 'SOPORTE', 'SUPER_ADMIN', 'SUPPORT_AGENT'])
    expect(quienes('SOLICITUD_INGRESO_RESOLVER')).toEqual(['ADMIN_PLATAFORMA', 'OPERATIONS_MANAGER', 'SUPER_ADMIN'])
  })

  it('cada ruta de operación que pide uno de esos permisos queda alcanzable desde la sección: quien lo tiene ve «operacion»', () => {
    for (const permiso of ['RECLAMO_VER', 'SOLICITUD_INGRESO_VER', 'SOLICITUD_INGRESO_RESOLVER']) {
      expect(PERMISOS_POR_SECCION['ver:operacion']).toContain(permiso)
      expect(alcanza('ver:operacion', [permiso], true), `un token con solo ${permiso} debe abrir operación`).toBe(true)
    }
  })
})

import { readFileSync } from 'node:fs'
import { join } from 'node:path'
import { describe, expect, it } from 'vitest'
import { leerCatalogoDeRoles } from './catalogo-de-roles.pruebas'
import { alcanza } from './secciones'

const CATALOGO = leerCatalogoDeRoles(readFileSync(join(process.cwd(), '../../sql/60_semillas/10-roles-y-permisos.sql'), 'utf8'))
const { tokenDe } = CATALOGO

describe('quién lee el libro de asientos, según las semillas', () => {
  it('libro de asientos (CU-192): lo leen contabilidad, finanzas, tesorería y auditoría, y SUPER_ADMIN conserva su lectura; la bitácora no alcanza', () => {
    const quienes = [...CATALOGO.roles].filter((r) => alcanza('CONTABILIDAD_LIBRO_LEER', tokenDe(r), true)).sort()
    expect(quienes).toEqual(['AUDITOR_INTERNO', 'AUDITOR_READONLY', 'CONTABILIDAD', 'FINANCE_MANAGER', 'SUPER_ADMIN', 'TESORERIA'])
    // Los cinco del trabajo diario abren la sección donde vive: el permiso sin la sección sería una pantalla que nadie encuentra.
    // SUPER_ADMIN conserva lo que ya leía y nada más (ADR-091): ni la sección Contabilidad ni la exportación, que nunca tuvo.
    for (const r of quienes.filter((q) => q !== 'SUPER_ADMIN')) expect(alcanza('ver:contabilidad', tokenDe(r), true), r).toBe(true)
    for (const p of ['ver:contabilidad', 'CONTABILIDAD_ERP_REPORTES']) expect(alcanza(p, tokenDe('SUPER_ADMIN'), true), p).toBe(false)
    for (const r of ['SYSTEMS_ADMIN', 'INTERNAL_IDENTITY_ADMIN', 'FRAUD_ANALYST', 'RESPONSABLE_SEGURIDAD']) expect(alcanza('AUDITORIA_LEER', tokenDe(r), true), r).toBe(true)
  })

  it('reverso (CU-14): lo piden contabilidad, finanzas y tesorería, y ninguno lo autoriza', () => {
    const con = (permiso: string) => [...CATALOGO.roles].filter((r) => alcanza(permiso, tokenDe(r), true)).sort()
    expect(con('REVERSO_SOLICITAR')).toEqual(['CONTABILIDAD', 'FINANCE_MANAGER', 'TESORERIA'])
    expect(con('REVERSO_AUTORIZAR').filter((r) => con('REVERSO_SOLICITAR').includes(r))).toEqual([])
    // Se pide desde la operación del libro: quien pide lo tiene que poder leer.
    for (const r of con('REVERSO_SOLICITAR')) expect(alcanza('CONTABILIDAD_LIBRO_LEER', tokenDe(r), true), r).toBe(true)
  })
})

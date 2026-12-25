import { readFileSync } from 'node:fs'
import { join } from 'node:path'
import { describe, expect, it } from 'vitest'
import { leerCatalogoDeRoles } from './catalogo-de-roles.pruebas'
import { alcanza } from './secciones'

const CATALOGO = leerCatalogoDeRoles(readFileSync(join(process.cwd(), '../../sql/60_semillas/10-roles-y-permisos.sql'), 'utf8'))
const { tokenDe } = CATALOGO

describe('quién lee el libro de asientos, según las semillas', () => {
  it('libro de asientos (CU-192): lo leen contabilidad, finanzas, tesorería y auditoría; leer la bitácora no alcanza', () => {
    const quienes = [...CATALOGO.roles].filter((r) => alcanza('CONTABILIDAD_LIBRO_LEER', tokenDe(r), true)).sort()
    expect(quienes).toEqual(['AUDITOR_INTERNO', 'AUDITOR_READONLY', 'CONTABILIDAD', 'FINANCE_MANAGER', 'TESORERIA'])
    // Todos abren la sección donde vive: el permiso sin la sección sería una pantalla que nadie encuentra.
    for (const r of quienes) expect(alcanza('ver:contabilidad', tokenDe(r), true), r).toBe(true)
    for (const r of ['SYSTEMS_ADMIN', 'INTERNAL_IDENTITY_ADMIN', 'FRAUD_ANALYST', 'RESPONSABLE_SEGURIDAD']) expect(alcanza('AUDITORIA_LEER', tokenDe(r), true), r).toBe(true)
  })
})

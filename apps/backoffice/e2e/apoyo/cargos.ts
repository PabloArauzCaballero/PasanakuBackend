import { readFileSync } from 'node:fs'
import path from 'node:path'
import { leerCatalogoDeRoles } from '../../src/app/nucleo/catalogo-de-roles.pruebas'

const { roles, tokenDe } = leerCatalogoDeRoles(readFileSync(path.resolve(__dirname, '../../../../sql/60_semillas/10-roles-y-permisos.sql'), 'utf8'))

/**
 * Los permisos con los que entra un cargo de verdad: su código más los que le concede la semilla. Una prueba que entra
 * así falla si alguien le quita al cargo un permiso que necesita; una con permisos escritos a mano, no.
 */
export function permisosDeCargo(cargo: string): string[] {
  if (!roles.has(cargo)) throw new Error(`El cargo ${cargo} no está en la semilla de roles`)
  return tokenDe(cargo)
}

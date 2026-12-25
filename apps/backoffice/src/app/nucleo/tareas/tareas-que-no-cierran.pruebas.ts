import type { Llamada } from './llamadas-en-el-codigo.pruebas'
import type { Operacion } from './permisos-del-servidor.pruebas'

export type PantallaConLlamadas = { readonly ruta: string; readonly pide: readonly Llamada[] }
export type Recorrido = {
  readonly pantallas: readonly PantallaConLlamadas[]
  readonly operaciones: readonly Operacion[]
  /** Rol del personal → los códigos de su token. */
  readonly tokens: ReadonlyMap<string, readonly string[]>
  /** ¿Las guardias dejan entrar a este rol en esta ruta? */
  readonly abre: (rol: string, ruta: string) => boolean
  /** Pantallas que piden cada panel solo si la sesión lo puede ver: sus lecturas no cuentan como negadas. */
  readonly condicionales?: readonly string[]
}

/**
 * Lo que alguien del personal no puede terminar, una línea por caso:
 *
 * - `nadie POST /x`: hay pantalla y ningún rol la abre **y** tiene el permiso. La tarea no la termina nadie.
 * - `rol ROL POST /x`: el servidor se lo permite y otra persona lo hace desde una pantalla que a este rol no se le abre.
 * - `lectura /pantalla GET /x · ROLES`: la pantalla se les abre y el servidor les niega algo que ella pide.
 * - `sin-pantalla POST /x`: un rol del personal tiene el permiso y ninguna pantalla lo ofrece.
 */
export function tareasQueNoCierran({ pantallas, operaciones, tokens, abre, condicionales = [] }: Recorrido): string[] {
  const roles = [...tokens.keys()]
  const puede = (rol: string, o: Operacion) => o.codigos.length === 0 || o.codigos.some((c) => tokens.get(rol)!.includes(c))
  const salida: string[] = []
  for (const o of operaciones) {
    const clave = `${o.metodo} ${o.ruta}`
    const escribe = o.metodo !== 'GET'
    const donde = pantallas.filter((p) => p.pide.includes(clave))
    const termina = (rol: string) => puede(rol, o) && donde.some((p) => abre(rol, p.ruta))
    if (donde.length === 0) {
      if (escribe && !o.retirada && o.codigos.length > 0 && roles.some((r) => puede(r, o))) salida.push(`sin-pantalla ${clave}`)
      continue
    }
    if (!roles.some(termina)) salida.push(`nadie ${clave}`)
    else if (escribe && o.codigos.length > 0) salida.push(...roles.filter((r) => puede(r, o) && !termina(r)).map((r) => `rol ${r} ${clave}`))
    if (escribe) continue
    for (const p of donde.filter((d) => !condicionales.includes(d.ruta))) {
      const negados = roles.filter((r) => abre(r, p.ruta) && !puede(r, o))
      if (negados.length) salida.push(`lectura ${p.ruta} ${clave} · ${negados.sort().join(' ')}`)
    }
  }
  return [...new Set(salida)].sort()
}

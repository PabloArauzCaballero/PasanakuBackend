import { readdirSync, readFileSync } from 'node:fs'
import { join } from 'node:path'

/** Una operación del contrato con los códigos que el servidor acepta para dejarla pasar (basta uno). Vacío: basta la sesión. */
export type Operacion = { readonly id: string; readonly metodo: string; readonly ruta: string; readonly codigos: readonly string[]; readonly retirada?: boolean }

/** Los `.java` de una carpeta, en profundidad. */
function fuentes(dir: string): string[] {
  return readdirSync(dir, { withFileTypes: true }).flatMap((e) => (e.isDirectory() ? fuentes(join(dir, e.name)) : e.name.endsWith('.java') ? [join(dir, e.name)] : []))
}

/** De `"A"`, `CONSTANTE` o `{A, "B"}` a los códigos. Una constante que no se resuelve queda con su nombre y ningún rol la tiene. */
function codigosDe(expresion: string, constantes: ReadonlyMap<string, string>): string[] {
  return [...expresion.matchAll(/"([^"]+)"|\b(?:\w+\.)*([A-Za-z_]\w*)\b/g)].map((m) => m[1] ?? constantes.get(m[2]!) ?? m[2]!)
}

/** operationId → códigos, leídos de `@Permiso` y `@PermisoAlternativo` en los controladores de un servicio. */
export function permisosDe(javas: readonly string[]): Map<string, string[]> {
  const constantes = new Map(javas.flatMap((j) => [...j.matchAll(/static final String (\w+) = "([^"]+)"/g)].map((m) => [m[1]!, m[2]!] as const)))
  const salida = new Map<string, string[]>()
  for (const j of javas) {
    for (const m of j.matchAll(/^ {4}@Permiso\(([^)]*)\)([\s\S]*?)^ {4}(?:public )?[\w<>[\], .?]+? (\w+)\(/gm)) {
      const alternativos = /@PermisoAlternativo\(([^)]*)\)/.exec(m[2]!)?.[1] ?? ''
      salida.set(m[3]!, [...codigosDe(m[1]!, constantes), ...codigosDe(alternativos, constantes)])
    }
  }
  return salida
}

/** Todas las operaciones publicadas, con lo que cada una exige según el código del servidor (no según su documentación). */
export function operacionesDelServidor(raiz: string): Operacion[] {
  const catalogo = JSON.parse(readFileSync(join(raiz, 'apps/backoffice/src/app/rutas/sistemas/operaciones/dominio/operaciones.json'), 'utf8')) as {
    servicio: string
    operationId: string
    metodo: string
    ruta: string
    proposito: string
    explicacionNegocio: string
  }[]
  const permisos = new Map<string, Map<string, string[]>>()
  for (const servicio of new Set(catalogo.map((o) => o.servicio))) {
    permisos.set(servicio, permisosDe(fuentes(join(raiz, 'servicios', servicio, 'src/main/java')).map((f) => readFileSync(f, 'utf8'))))
  }
  return catalogo.map((o) => ({ id: `${o.servicio} ${o.operationId}`, metodo: o.metodo, ruta: o.ruta, codigos: permisos.get(o.servicio)!.get(o.operationId) ?? [], retirada: /\bRETIRADA\b[\s\S]*?responde 410/i.test(`${o.proposito} ${o.explicacionNegocio}`) }))
}

/** Encuentra la ruta publicada de una escrita en el código, donde cada `${…}` ya es `{x}`. */
export function contratoDe(operaciones: readonly Operacion[]) {
  const verbos = new Map<string, string[]>()
  for (const o of operaciones) verbos.set(o.ruta, [...(verbos.get(o.ruta) ?? []), o.metodo])
  const variable = (s: string) => s.startsWith('{')
  const coincide = (publicada: string, escrita: string, estricta: boolean) => {
    const [a, b] = [publicada.split('/'), escrita.split('/')]
    return a.length === b.length && a.every((s, i) => s === b[i] || (variable(s) && (variable(b[i]!) || !estricta)) || (!estricta && variable(b[i]!)))
  }
  const porNombre = new Map(operaciones.map((o) => [o.id.split(' ')[1]!, `${o.metodo} ${o.ruta}`]))
  return {
    delCliente: (operationId: string) => porNombre.get(operationId),
    rutas(escrita: string) {
      const todas = [...verbos].map(([ruta, v]) => ({ ruta, verbos: v }))
      const exactas = todas.filter((r) => coincide(r.ruta, escrita, true))
      return exactas.length ? exactas : todas.filter((r) => coincide(r.ruta, escrita, false))
    },
  }
}

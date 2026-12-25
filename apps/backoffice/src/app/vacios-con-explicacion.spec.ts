import { readFileSync, readdirSync, statSync } from 'node:fs'
import { join } from 'node:path'
import { describe, expect, it } from 'vitest'

/**
 * H3.S3.M1 (regla 95.2.2): el estado vacío orienta, dice por qué está vacío y qué hacer. Prohibido el vacío mudo.
 * Barrido de las plantillas: toda pantalla que pasa su texto de vacío (`mensajeVacio`/`textoVacio`) o usa
 * `ap-estado-vacio` por «sin datos» debe pasar también su explicación. El vacío por filtro y por permiso ya la deduce del motivo.
 */
const APP = join(__dirname, 'rutas')
const archivosDe = (c: string): string[] =>
  readdirSync(c).flatMap((e) => (statSync(join(c, e)).isDirectory() ? archivosDe(join(c, e)) : [join(c, e)]))
const ETIQUETAS = ['ap-estado-de-pantalla', 'ap-tabla-por-cursor', 'ap-listado', 'ap-listado-por-cursor', 'ap-listado-de-bandeja', 'ap-estado-vacio']
const TAG = new RegExp(`<(${ETIQUETAS.join('|')})\\b((?:[^>]|=>)*?)/?>`, 'gs')

const sinExplicacion = (): string[] => {
  const mudos: string[] = []
  for (const archivo of archivosDe(APP).filter((a) => a.endsWith('.ts') && !a.endsWith('.spec.ts'))) {
    const fuente = readFileSync(archivo, 'utf8')
    for (const m of fuente.matchAll(TAG)) {
      const etiqueta = m[1] ?? '', atributos = m[2] ?? ''
      if (atributos.includes('explicacion')) continue
      const poneTexto = etiqueta === 'ap-estado-de-pantalla' ? /mensajeVacio/.test(atributos) : etiqueta === 'ap-estado-vacio' ? /titulo/.test(atributos) : /textoVacio/.test(atributos)
      if (!poneTexto) continue
      if (etiqueta === 'ap-estado-vacio' && /motivo="por(Filtro|Permiso)"/.test(atributos)) continue
      mudos.push(`${archivo.slice(APP.length + 1)}:${fuente.slice(0, m.index ?? 0).split('\n').length}`)
    }
  }
  return mudos
}

describe('estados vacíos con explicación (regla 95.2.2)', () => {
  it('ninguna pantalla deja el vacío mudo', () => {
    expect(sinExplicacion()).toEqual([])
  })
})

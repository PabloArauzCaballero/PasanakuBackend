import { describe, expect, it } from 'vitest'
import { entradaDeVersion, erroresDeVersion, marcasDe, versionCompleta } from './formulario-de-version'

const base = { idioma: 'es-BO', asunto: '', cuerpo: '', tipos: {} }

describe('formulario de versión · variables derivadas del texto', () => {
  it('correcto: marcas del asunto y el cuerpo, sin repetir, con espacios opcionales (como lee el servidor)', () => {
    expect(marcasDe('Cuota de {{nombre}}', 'Hola {{ nombre }}, vence {{fecha}} por {{monto.importe}}')).toEqual(['nombre', 'fecha', 'monto.importe'])
    expect(entradaDeVersion({ ...base, cuerpo: 'Vence {{fecha}}', tipos: { fecha: 'date' } })).toEqual({ idioma: 'es-BO', cuerpo: 'Vence {{fecha}}', variables: [{ nombre: 'fecha', tipo: 'date' }] })
  })

  it('límite: sin marcas no hay variables; un tipo sin elegir es texto; el asunto vacío no viaja', () => {
    expect(entradaDeVersion({ ...base, asunto: '  ', cuerpo: 'Texto fijo' })).toEqual({ idioma: 'es-BO', cuerpo: 'Texto fijo', variables: [] })
    expect(entradaDeVersion({ ...base, cuerpo: '{{a}}' }).variables).toEqual([{ nombre: 'a', tipo: 'string' }])
    expect(erroresDeVersion({ ...base, cuerpo: 'x'.repeat(4000) })).toEqual({})
    expect(versionCompleta({ ...base, cuerpo: 'x' })).toBe(true)
  })

  it('inválido: idioma fuera de patrón, cuerpo > 4000, asunto > 160 y nombre de marca inválido', () => {
    const e = erroresDeVersion({ idioma: 'ES', asunto: 'a'.repeat(161), cuerpo: `${'x'.repeat(4000)}{{nombre-con-guion}}`, tipos: {} })
    expect(Object.keys(e).sort()).toEqual(['asunto', 'cuerpo', 'idioma', 'variables'])
    expect(e['variables']).toContain('nombre-con-guion')
    expect(versionCompleta({ ...base, cuerpo: '   ' })).toBe(false)
  })
})

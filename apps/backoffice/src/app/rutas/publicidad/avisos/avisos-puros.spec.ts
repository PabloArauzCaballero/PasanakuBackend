import { describe, expect, it } from 'vitest'
import { consecuenciaDe } from './acciones-de-aviso'
import { armarEntrada, errorDeLargo, type Borrador } from './borrador-de-aviso'
import { aInstante, cantidadDePersonas, deInstante, enDescanso, politicaEnPalabras, porcentajeDeToques, valorDeMedida } from './textos-de-avisos'

const NOCHE = { descansoDesde: '20:00', descansoHasta: '09:00' }
const BORRADOR: Borrador = { nombre: ' Novedades ', titulo: 'Hola', cuerpo: 'Una\nlínea', ruta: '/pasanaku', publico: 'TODOS', objetivo: 'INFORMAR', cuando: 'YA', dia: '', hora: '' }

describe('avisos · horario de descanso', () => {
  it('cruza la medianoche: a las 20:00 ya se descansa y a las 09:00 en punto ya no', () => {
    expect(['19:59', '20:00', '23:30', '08:59', '09:00'].map((h) => enDescanso(h, NOCHE))).toEqual([false, true, true, true, false])
  })
  it('dentro del mismo día', () => {
    expect(['12:59', '13:00', '15:00'].map((h) => enDescanso(h, { descansoDesde: '13:00', descansoHasta: '15:00' }))).toEqual([false, true, false])
  })
  it('se dice en palabras, en singular y en plural', () => {
    expect(politicaEnPalabras({ ...NOCHE, maximoEnvios: 2, ventanaDias: 7, provisoria: true })).toContain('como máximo 2 avisos cada 7 días.')
    expect(politicaEnPalabras({ ...NOCHE, maximoEnvios: 1, ventanaDias: 1, provisoria: true })).toContain('como máximo 1 aviso cada día.')
  })
})

describe('avisos · fecha de La Paz', () => {
  it('va y vuelve sin correrse, también cuando en UTC ya es el día siguiente', () => {
    expect(aInstante('2026-12-31', '21:30')).toBe('2027-01-01T01:30:00.000Z')
    expect(deInstante('2027-01-01T01:30:00Z')).toEqual({ dia: '2026-12-31', hora: '21:30' })
  })
})

describe('avisos · números', () => {
  it('lo que no se mide no es cero', () => {
    expect([valorDeMedida(undefined), valorDeMedida(0), valorDeMedida(1234567)]).toEqual(['Sin medición', '0', '1.234.567'])
  })
  it('el porcentaje lleva un decimal, y sin aceptados no existe', () => {
    expect([porcentajeDeToques(1, 3), porcentajeDeToques(5, 5), porcentajeDeToques(0, 0), porcentajeDeToques(undefined, 5)]).toEqual(['Es el 33,3 % de los aceptados.', 'Es el 100,0 % de los aceptados.', null, null])
  })
  it('singular y plural', () => expect([cantidadDePersonas(1), cantidadDePersonas(1200)]).toEqual(['1 persona', '1.200 personas']))
  it('antes de aprobar se dice a cuántas personas sale; si no se pudo contar, no se inventa', () => {
    expect(consecuenciaDe('APROBAR', 1200, null)).toContain('Va a salir a 1.200 personas.')
    expect(consecuenciaDe('APROBAR', undefined, null)).toContain('Va a salir a las personas elegidas.')
  })
})

describe('avisos · lo que se manda', () => {
  it('limpia espacios y saltos de línea; sin fecha, no la manda', () => {
    expect(armarEntrada(BORRADOR)).toEqual({ nombre: 'Novedades', titulo: 'Hola', cuerpo: 'Una línea', ruta: '/pasanaku', publico: 'TODOS', objetivo: 'INFORMAR' })
  })
  it('con fecha manda el instante; con la fecha a medias, nada', () => {
    expect(armarEntrada({ ...BORRADOR, cuando: 'FECHA', dia: '2026-12-30', hora: '10:00' })?.programadaPara).toBe('2026-12-30T14:00:00.000Z')
    expect(armarEntrada({ ...BORRADOR, cuando: 'FECHA', dia: '2026-12-30' })).toBeNull()
  })
  it('límite: 50 letras de título entran, 51 no', () => {
    expect(armarEntrada({ ...BORRADOR, titulo: 'a'.repeat(50) })).not.toBeNull()
    expect(armarEntrada({ ...BORRADOR, titulo: 'a'.repeat(51) })).toBeNull()
    expect(errorDeLargo('a'.repeat(51), 50, false)).toBe('Es muy largo: entran 50 letras y tiene 51.')
    expect(errorDeLargo('', 50, false)).toBeUndefined()
  })
})

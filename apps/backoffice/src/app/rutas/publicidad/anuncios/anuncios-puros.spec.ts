import { describe, expect, it } from 'vitest'
import { armarEntrada, hoyEnLaPaz, problemasDe, type Borrador } from './borrador-de-anuncio'
import { CON_VISTAS, SIN_VISTAS } from './anuncios.apoyo'
import { estadoEnPalabras, gastoEnPalabras, porcentajeEnPalabras, queSigueCon, resultadosDe, tonoDelEstado, vistasEnPalabras } from './textos-de-anuncios'

const HOY = '2026-12-25'
const borrador = (p: Partial<Borrador> = {}): Borrador => ({ cuenta: 'cp-1', imagen: 'p-1', nombre: 'Enero', lugar: 'INICIO', publico: 'TODAS', desde: '2026-12-26', hasta: '2026-12-31', moneda: 'BOB', total: '500', diario: '50', cobro: 'POR_MIL_VISTAS', precio: '20,10', tope: '3', ...p })

describe('anuncios · lo que se manda', () => {
  it('el último día entra entero, en hora de La Paz, y los importes viajan como cadena', () => {
    expect(armarEntrada(borrador(), HOY)).toMatchObject({ fechaInicio: '2026-12-26T04:00:00.000Z', fechaFin: '2027-01-01T04:00:00.000Z', presupuestoTotal: '500.00', precio: '20.10', topePorPersonaDia: 3 })
    expect(armarEntrada(borrador({ desde: HOY, hasta: HOY }), HOY)).not.toBeNull()
  })

  it.each([
    [{ hasta: '2026-12-25' }, 'hasta', 'después del inicio'],
    [{ desde: '2026-12-01', hasta: '2026-12-24' }, 'hasta', 'ya pasó'],
    [{ diario: '500,01' }, 'diario', 'más que el total'],
    [{ precio: '20,05' }, 'precio', '10 centavos'],
    [{ cobro: 'POR_TOQUE', precio: '50,01' }, 'precio', 'por día'],
    [{ total: '0' }, 'total', 'mayor a cero'],
    [{ imagen: '' }, 'imagen', 'Completá'],
  ] as [Partial<Borrador>, keyof Borrador, string][])('con %o se marca %s', (cambio, campo, dice) => {
    expect(problemasDe(borrador(cambio), HOY)[campo]).toContain(dice)
    expect(armarEntrada(borrador(cambio), HOY)).toBeNull()
  })

  it('cobrando por toque no se exige el paso de 10 centavos', () => {
    expect(armarEntrada(borrador({ cobro: 'POR_TOQUE', precio: '0,55' }), HOY)?.precio).toBe('0.55')
  })

  it('hoy es el día de La Paz, no el de Londres', () => {
    expect(hoyEnLaPaz(new Date('2026-12-26T03:59:00Z'))).toBe('2026-12-25')
    expect(hoyEnLaPaz(new Date('2026-12-26T04:00:00Z'))).toBe('2026-12-26')
  })
})

describe('anuncios · lo que se cuenta', () => {
  it('sin vistas dice «Sin medición» y nunca un cero por ciento', () => {
    expect(vistasEnPalabras(SIN_VISTAS)).toBe('Sin medición')
    expect(porcentajeEnPalabras(SIN_VISTAS)).toBeNull()
    expect(resultadosDe(SIN_VISTAS, 'BOB').map((r) => r.valor)).toEqual(['Sin medición', 'Sin medición', 'Sin medición', 'Sin medición', '0,00 BOB'])
  })

  it('el gasto no muestra ceros de más ni pierde fracciones de centavo', () => {
    expect(['0.0200', '0.0025', '12.3450', '7.0000'].map(gastoEnPalabras)).toEqual(['0,02', '0,0025', '12,345', '7,00'])
  })

  it('con vistas, los números del servidor; si no se puede tocar, lo dice', () => {
    expect(resultadosDe(CON_VISTAS, 'BOB').map((r) => r.valor)).toEqual(['1.250', '900', '50', '4,00 %', '25,00 BOB'])
    const mudo = resultadosDe({ ...CON_VISTAS, admiteToques: false, toques: 0, porcentajeDeToques: null }, 'BOB')
    expect(mudo[2]?.valor).toBe('No se puede tocar')
    expect(mudo[3]?.valor).toBe('No corresponde')
  })
})

describe('anuncios · aprobado no es lo mismo que saliendo', () => {
  it.each([
    [undefined, 'Saliendo', 'mientras le quede presupuesto', 'ok'],
    ['SIN_LUGAR', 'Espera lugar', 'ya tiene todos sus anuncios', 'aviso'],
    ['EMPIEZA_DESPUES', 'Aprobado, todavía no empieza', 'en la fecha elegida', 'aviso'],
    ['LIMITE_DEL_MES', 'Sin saldo este mes', 'el mes que viene', 'aviso'],
    ['TERMINO', 'Terminado', 'último día', 'apagado'],
  ] as const)('%s se lee «%s» y dice qué sigue', (noSalePor, estado, sigue, tono) => {
    const a = { estado: 'ACTIVA', noSalePor } as const
    expect(estadoEnPalabras(a)).toBe(estado)
    expect(queSigueCon(a)).toContain(sigue)
    expect(tonoDelEstado(a)).toBe(tono)
  })
})

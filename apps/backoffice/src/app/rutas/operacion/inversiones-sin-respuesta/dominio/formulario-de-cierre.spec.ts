import { describe, expect, it } from 'vitest'
import type { OrdenSinRespuesta } from './cu122-sin-respuesta'
import { CIERRE_VACIO, cuerpoDeCierre, erroresDeCierre } from './formulario-de-cierre'
import { textosSinRespuesta } from '../textos'

const F = textosSinRespuesta.falta
const HECHA = { ...CIERRE_VACIO, desenlace: 'CONFIRMADA', comprobante: 'NOTA-77', motivo: 'El aliado respondió por nota', transaccion: 'T', posicionExterna: 'P', constitucion: '2026-12-24' }
const FONDO = { tipoDeProducto: 'FONDO', monto: { monto: '1000.00', moneda: 'BOB' } } as OrdenSinRespuesta

describe('formulario del cierre a mano (CU-122)', () => {
  it('un depósito vence después del día en que empieza', () => {
    expect(erroresDeCierre({ ...HECHA, vencimiento: '2026-12-24' }, 'DPF')).toEqual({ vencimiento: F.vencimiento })
    expect(erroresDeCierre({ ...HECHA, vencimiento: '2026-12-25' }, 'DPF')).toEqual({})
  })

  it('un fondo pide cuotas y valor con seis decimales, y viajan como texto', () => {
    expect(erroresDeCierre({ ...HECHA, cuotas: '12.5', valorCuota: '80.000000' }, 'FONDO')).toEqual({ cuotas: F.seisDecimales })
    expect(cuerpoDeCierre({ ...HECHA, cuotas: ' 12.500000 ', valorCuota: '80.000000' }, FONDO).confirmacion).toEqual({
      transaccion: 'T', posicionExterna: 'P', monto: FONDO.monto, constitucion: '2026-12-24', cuotas: '12.500000', valorCuota: '80.000000',
    })
  })

  it('si no se invirtió no viaja ningún dato de la inversión, aunque haya quedado escrito', () => {
    expect(erroresDeCierre({ ...HECHA, desenlace: 'NO_INVERTIDA' }, 'DPF')).toEqual({})
    expect(cuerpoDeCierre({ ...HECHA, desenlace: 'NO_INVERTIDA' }, FONDO)).toEqual({ desenlace: 'NO_INVERTIDA', comprobante: 'NOTA-77', motivo: HECHA.motivo })
  })
})

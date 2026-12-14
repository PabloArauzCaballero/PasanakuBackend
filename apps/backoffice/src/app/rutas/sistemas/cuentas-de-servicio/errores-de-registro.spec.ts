import { describe, expect, it } from 'vitest'
import { traducirErrorDeGobierno } from '../dominio/errores-de-gobierno'
import { campoDelRegistro, errorDelCampo } from './errores-de-registro'

const rechazo = (codigo: string) => traducirErrorDeGobierno({ codigo, estado: 422, mensaje: 'crudo' }, 'genérico')

describe('errores del registro de cuenta de servicio (regla 95.3.2)', () => {
  it('cada código de CU-136 va a su campo propio, no al genérico «rol»', () => {
    expect(campoDelRegistro(rechazo('AP-CU136-05'))).toBe('cuenta')
    expect(campoDelRegistro(rechazo('AP-CU136-06'))).toBe('cuenta')
    expect(campoDelRegistro(rechazo('AP-CU136-01'))).toBe('nombre')
    expect(campoDelRegistro(rechazo('AP-CU136-03'))).toBe('vigencia')
  })

  it('los que no son de un campo del formulario quedan sin campo (los muestra el diálogo)', () => {
    expect(campoDelRegistro(rechazo('AP-CU136-09'))).toBeUndefined()
    expect(campoDelRegistro(rechazo('AP-CU136-02'))).toBeUndefined()
    expect(campoDelRegistro(null)).toBeUndefined()
  })

  it('el mensaje aparece solo bajo el campo al que pertenece', () => {
    const e = rechazo('AP-CU136-06')
    expect(errorDelCampo(e, 'cuenta')).toBe('Esa cuenta ya está registrada.')
    expect(errorDelCampo(e, 'nombre')).toBeUndefined()
    expect(errorDelCampo(null, 'cuenta')).toBeUndefined()
  })
})

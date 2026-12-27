import { HttpErrorResponse } from '@angular/common/http'
import { describe, expect, it } from 'vitest'
import { codigoDe, ERROR_GENERAL, esSinPermiso, mensajeDe, SIN_CONEXION, TIEMPO_AGOTADO } from './errores'

/** El mismo fallo en las tres formas en que llega: crudo, traducido por quien aloja el chat, y envuelto por un recurso. */
const formas = (estado: number, codigo?: string): [string, unknown][] => {
  const traducido = { mensaje: 'otro texto', estado, codigo, sinConexion: estado === 0 }
  return [
    ['crudo', new HttpErrorResponse({ status: estado, error: codigo ? { codigo } : null })],
    ['traducido', traducido],
    ['envuelto', new Error('recurso', { cause: traducido })],
  ]
}

describe('errores del chat, los lea crudos o ya traducidos por el portal', () => {
  it('sin conexión lo dice, y no manda a esperar unos minutos', () => {
    for (const [forma, e] of formas(0)) {
      expect(mensajeDe(codigoDe(e)), forma).toBe(SIN_CONEXION)
      expect(mensajeDe(codigoDe(e)), forma).not.toContain('unos minutos')
    }
  })

  it('el código del contrato conserva su mensaje', () => {
    for (const [forma, e] of formas(409, 'AP-CU152-01')) expect(mensajeDe(codigoDe(e)), forma).toContain('está bloqueada')
  })

  it('un 404 es «sin permiso»; un 500 no', () => {
    for (const [forma, e] of formas(404)) expect(esSinPermiso(e), forma).toBe(true)
    for (const [forma, e] of formas(500)) {
      expect(esSinPermiso(e), forma).toBe(false)
      expect(mensajeDe(codigoDe(e)), forma).toBe(ERROR_GENERAL)
    }
  })

  it('con el plazo vencido avisa que pudo haber quedado registrado; lo que no se entiende es el mensaje general', () => {
    expect(mensajeDe(codigoDe({ mensaje: 'x', tiempoAgotado: true }))).toBe(TIEMPO_AGOTADO)
    for (const raro of [null, undefined, 'texto', {}, new Error('x')]) expect(mensajeDe(codigoDe(raro))).toBe(ERROR_GENERAL)
  })
})

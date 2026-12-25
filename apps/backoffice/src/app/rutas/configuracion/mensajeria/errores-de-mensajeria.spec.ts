import { HttpErrorResponse } from '@angular/common/http'
import { describe, expect, it } from 'vitest'
import { errorDelCampo, errorGeneral, leerErrorDeFormulario } from './errores-de-mensajeria'
import { textosMensajeria } from './textos-mensajeria'

const leer = (e: unknown) => leerErrorDeFormulario(e, textosMensajeria.errores)

describe('errores de mensajería · por código, nunca el crudo', () => {
  it('correcto: HttpErrorResponse con AP-CU80-08 va al campo código con texto propio y conserva la traza', () => {
    const e = leer(new HttpErrorResponse({ status: 409, error: { codigo: 'AP-CU80-08', mensaje: 'duplicate key', trazaId: 't-1' } }))
    expect(e).toMatchObject({ campo: 'codigo', codigo: 'AP-CU80-08', trazaId: 't-1', estado: 409 })
    expect(e.mensaje).not.toContain('duplicate')
    expect(errorDelCampo(e, 'codigo')).toBe('Ya existe una plantilla con ese código. Elegí otro.')
    expect(errorGeneral(e)).toBeNull()
  })

  it('límite: ErrorTraducido del interceptor sin código conocido conserva su texto (5xx, sin conexión)', () => {
    expect(leer({ mensaje: 'Este servicio no está disponible en este momento.', estado: 503 }).mensaje).toBe('Este servicio no está disponible en este momento.')
    expect(leer({ mensaje: 'No hay conexión.', estado: 0, sinConexion: true })).toMatchObject({ sinConexion: true })
  })

  it('inválido: 403 dice qué rol falta; 422 sin código pide revisar; un HttpErrorResponse 500 nunca muestra su mensaje', () => {
    expect(leer(new HttpErrorResponse({ status: 403, error: { codigo: 'AP-SEG-01' } })).mensaje).toBe(textosMensajeria.errores.sinPermiso)
    expect(leer(new HttpErrorResponse({ status: 422, error: {} })).mensaje).toBe(textosMensajeria.errores.invalido)
    expect(leer(new HttpErrorResponse({ status: 500, error: { mensaje: 'SQLException' } })).mensaje).toBe(textosMensajeria.errores.generico)
    expect(leer(null).mensaje).toBe(textosMensajeria.errores.generico)
  })
})

import { describe, expect, it } from 'vitest'
import { DENUNCIA_YA_RESUELTA, traducirErrorDelChat } from './cu158-denuncias-chat'
import { textoDelMensaje } from '../chat/textos-del-chat'
import { mensaje } from '../chat/chat.apoyo'

describe('CU-158 · traducción de errores del chat', () => {
  it('correcto · AP-CU158-03 se dice con palabras del dominio y conserva la traza', () => {
    const t = traducirErrorDelChat({ mensaje: 'interno', codigo: DENUNCIA_YA_RESUELTA, trazaId: 'tz-1', estado: 409 })
    expect(t.mensaje).toContain('ya la resolvió otra persona')
    expect(t.trazaId).toBe('tz-1')
  })
  it('límite · un código sin traducción propia conserva el mensaje ya traducido por el interceptor', () => {
    expect(traducirErrorDelChat({ mensaje: 'No tenés acceso a esto.', codigo: 'AP-OTRO-01', estado: 403 }).mensaje).toBe('No tenés acceso a esto.')
  })
  it('inválido · algo que no es un error traducido cae al mensaje genérico, nunca al texto crudo', () => {
    expect(traducirErrorDelChat(new Error('SELECT * FROM denuncia_mensaje')).mensaje).toBe('Algo salió mal de nuestro lado. Probá de nuevo en un momento.')
    expect(traducirErrorDelChat(undefined).mensaje).toContain('Algo salió mal')
  })
})

describe('CU-158 · qué se muestra de un mensaje', () => {
  const m = (extra: Record<string, unknown>) => mensaje(2, 'Contenido sintético', extra) as never
  it('correcto · el texto solo si el mensaje sigue vigente', () => {
    expect(textoDelMensaje(m({ estado: 'EN_REVISION' }))).toBe('Contenido sintético')
  })
  it('límite · retirado, borrado y purgado muestran el estado, no el contenido', () => {
    expect(textoDelMensaje(m({ estado: 'RETIRADO' }))).toBe('Mensaje retirado por moderación')
    expect(textoDelMensaje(m({ estado: 'BORRADO_PARA_TODOS' }))).toBe('Mensaje eliminado')
    expect(textoDelMensaje(m({ estado: 'PURGADO' }))).toBe('Mensaje eliminado')
  })
  it('inválido · tipos sin texto y texto vacío tienen descripción propia', () => {
    expect(textoDelMensaje(m({ tipo: 'IMAGEN', texto: undefined }))).toBe('Imagen adjunta')
    expect(textoDelMensaje(m({ tipo: 'UBICACION', texto: undefined }))).toBe('Ubicación compartida')
    expect(textoDelMensaje(m({ texto: '   ' }))).toBe('Mensaje sin texto')
  })
})

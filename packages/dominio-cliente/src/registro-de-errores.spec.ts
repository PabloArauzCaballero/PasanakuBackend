import { describe, expect, it, vi } from 'vitest'
import { describir, pantallaSinDatos, pasosDe, plataformaDe, RegistroDeErrores, versionDe, type ErrorParaRegistrar } from './registro-de-errores'

const contexto = { superficie: 'BACKOFFICE', version: 'RLQZIIUH', plataforma: 'Chrome 131', sesionId: '00000000-0000-4000-8000-0000000000f1' } as const

describe('lo que se cuenta de un error', () => {
  it.each([
    ['/sistemas/outbox', '/sistemas/outbox'],
    ['/', '/'],
    ['/usuarios/4821934?telefono=70011223', '/usuarios/:id'],
    ['/grupos/3fa85f64-5717-4562-b3fc-2c963f66afa6/turnos#x', '/grupos/:id/turnos'],
    ['/perfil/ana@ejemplo.test', '/perfil/:id'],
  ])('la pantalla %s queda %s', (de, a) => expect(pantallaSinDatos(de)).toBe(a))

  it('el mensaje no sale por ningún lado, tampoco por la pila', () => {
    const e = new TypeError('No se encontró a Ana Prueba, documento 4821934, saldo Bs 1.500,00')
    e.stack = `TypeError: ${e.message}\n    at abrir (https://x.test/chunk-AbCdEfGh.js?t=secreto:1:20)\n    at https://x.test/main-RLQZIIUH.js:2:3`
    const d = describir(e, '/usuarios/4821934', contexto)
    expect(d).toMatchObject({ tipo: 'TypeError', pantalla: '/usuarios/:id', pasos: ['abrir (chunk-AbCdEfGh.js:1:20)', 'anonimo (main-RLQZIIUH.js:2:3)'] })
    expect(JSON.stringify(d)).not.toMatch(/Ana|4821934|1\.500|secreto/)
  })

  it('un mensaje con forma de paso tampoco pasa', () => {
    const e = new Error('falló\n    at Ana (documento:1:2)')
    e.stack = `Error: ${e.message}\n    at abrir (https://x.test/main.js:1:20)`
    expect(describir(e, '/a', contexto).pasos).toEqual(['abrir (main.js:1:20)'])
  })

  it('del error ya traducido de la API toma el código y la traza, y no el texto', () => {
    const d = describir({ mensaje: 'Ana no tiene saldo', codigo: 'AP-CU30-02', estado: 422, trazaId: '0123456789abcdef0123456789abcdef' }, '/a', contexto)
    expect(d).toMatchObject({ tipo: 'ErrorDeApi422', codigo: 'AP-CU30-02', correlacion: '0123456789abcdef0123456789abcdef', pasos: [] })
    expect(JSON.stringify(d)).not.toContain('Ana')
  })

  it.each([undefined, null, 'Ana', 7, { name: 'Ana Prueba' }])('algo que no es un error (%s) no filtra su contenido', (e) =>
    expect(describir(e, '/a', contexto).tipo).toBe('ErrorSinClase'))

  it('lee la pila de Firefox y Safari', () =>
    expect(pasosDe('abrir@https://x.test/main.js:1:2\n@https://x.test/main.js:3:4')).toEqual(['abrir (main.js:1:2)', 'anonimo (main.js:3:4)']))

  it('la versión sale del código que corre', () => {
    expect(versionDe(['https://x.test/otro.js', 'https://x.test/main-RLQZIIUH.js'])).toBe('RLQZIIUH')
    expect(versionDe(['https://x.test/main.js'])).toBe('desarrollo')
  })

  it('del navegador, solo nombre y versión mayor', () => {
    expect(plataformaDe('Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36')).toBe('Chrome 131')
    expect(plataformaDe('Mozilla/5.0 (Macintosh) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.1 Safari/605.1.15')).toBe('Safari 18')
  })
})

describe('RegistroDeErrores', () => {
  const armado = (enviar = vi.fn(), maximoDeEnvios?: number) => {
    const tareas: (() => void)[] = []
    const registro = new RegistroDeErrores({ enviar, luego: (h) => void tareas.push(h), maximoDeEnvios })
    return { registro, enviar, correr: () => tareas.splice(0).forEach((t) => t()) }
  }
  const error = (pantalla = '/a'): ErrorParaRegistrar => ({ ...contexto, pantalla, tipo: 'E', pasos: [], veces: 1 })

  it('un error en bucle es un solo envío, con su cuenta', () => {
    const { registro, enviar, correr } = armado()
    for (let i = 0; i < 5000; i++) registro.anotar(() => error())
    correr()
    expect(enviar).toHaveBeenCalledTimes(1)
    expect(enviar.mock.calls[0]![0].veces).toBe(1000)
  })

  it('una pestaña no pasa su máximo de envíos', () => {
    const { registro, enviar, correr } = armado(vi.fn(), 3)
    for (let i = 0; i < 10; i++) {
      registro.anotar(() => error(`/${'abcdefghij'[i]}`))
      correr()
    }
    expect(enviar).toHaveBeenCalledTimes(3)
  })

  it('si falla el envío o el armado, no lanza y sigue con el siguiente', () => {
    const { registro, enviar, correr } = armado(vi.fn().mockImplementationOnce(() => { throw new Error('sin red') }))
    registro.anotar(() => { throw new Error('armado') })
    registro.anotar(() => error('/a'))
    registro.anotar(() => error('/b'))
    expect(correr).not.toThrow()
    expect(enviar).toHaveBeenCalledTimes(2)
  })
})

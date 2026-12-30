import { describe, expect, it } from 'vitest'
import { boton, configurar, esperar, GW, texto } from '../publicidad.apoyo'
import { FichaDeSocio } from './ficha-de-socio'
import { SOCIO, errorApi, expediente, montarCon } from './socios.apoyo'

const EXP = `${GW}/socios/expedientes/${SOCIO}`
const CUENTA = `${GW}/billeteras-de-socio/${SOCIO}/cuenta-bancaria`

/** CU-143 · La ficha del expediente contra el doble del gateway (regla 65): datos, faltantes, cribado, 403/404/500. */
describe('FichaDeSocio · CU-143', () => {
  const abrir = async (e: Parameters<typeof expediente>[0], paso?: string) => {
    const http = configurar(['PUBLICIDAD_ANUNCIANTES'])
    const f = await montarCon(FichaDeSocio, { socioId: SOCIO, ...(paso ? { paso } : {}) })
    http.expectOne(EXP).flush(expediente(e))
    http.expectOne(CUENTA).flush(errorApi('AP-VAL-404'), { status: 404, statusText: 'x' })
    await esperar(f)
    return { http, f }
  }
  const actual = (f: { nativeElement: HTMLElement }) => f.nativeElement.querySelector('[aria-current="step"]')?.textContent ?? ''

  it('aceptado · retoma en el paso que dice el servidor y muestra los siete con su estado en texto', async () => {
    const { f } = await abrir({})
    expect(texto(f)).toContain('Panadería Sintética SRL')
    expect(actual(f)).toContain('Documentos')
    expect(actual(f)).toContain('Falta 1')
    expect(f.nativeElement.querySelectorAll('nav li').length).toBe(7)
    expect(texto(f)).toContain('Después de aprobar')
    expect(texto(f)).toContain('Después del paquete')
    expect(boton(f.nativeElement, 'Subir documento')).toBeDefined()
  })

  it('aceptado · la URL manda sobre el paso, y completar algo no salta solo de paso', async () => {
    const { http, f } = await abrir({}, 'cuenta')
    expect(actual(f)).toContain('Cuenta y listas')
    expect(texto(f)).toContain('Todavía no hay cuenta registrada')
    boton(f.nativeElement, 'Pedir cribado')!.click()
    boton(f.nativeElement, 'Pedir cribado')!.click()
    await esperar(f)
    const pedidos = http.match(`${EXP}/cribado`)
    expect(pedidos.length).toBe(1)
    expect(pedidos[0]!.request.headers.get('Idempotency-Key')).toBeTruthy()
    const luego = expediente({ cribado: { cribadoId: 'c-1', resultado: 'COINCIDENCIA_POTENCIAL' }, pasoActual: 'DECISION' })
    pedidos[0]!.flush(luego)
    await esperar(f)
    http.expectOne(EXP).flush(luego)
    await esperar(f)
    expect(actual(f)).toContain('Cuenta y listas')
    expect(texto(f)).toContain('Coincidencia en revisión')
    expect(texto(f)).toContain('no informa el motivo')
  })

  it('inválido · cribado con la dependencia caída (503) explica que no cambió nada', async () => {
    const { http, f } = await abrir({}, 'cuenta')
    boton(f.nativeElement, 'Pedir cribado')!.click()
    await esperar(f)
    http.expectOne(`${EXP}/cribado`).flush(errorApi('AP-CU143-08'), { status: 503, statusText: 'x' })
    await esperar(f)
    expect(texto(f)).toContain('No se cambió nada')
  })

  it('límite · aprobado sin paquete: los datos no se editan, el paquete es lo que sigue y los accesos esperan', async () => {
    const { http, f } = await abrir({ estado: 'APROBADO', estadoSocio: 'ACTIVO', faltantes: [], pasoActual: 'PAQUETE' })
    http.expectOne(`${GW}/socios/paquetes`).flush({ items: [], categoriasDisponibles: [] })
    await esperar(f)
    expect(actual(f)).toContain('Paquete')
    expect(texto(f)).toContain('No hay paquetes activos')
    boton(f.nativeElement, /Datos del negocio/)!.click()
    await esperar(f)
    expect(texto(f)).toContain('ya está resuelto')
    expect(boton(f.nativeElement, 'Guardar cambios')).toBeUndefined()
    boton(f.nativeElement, /^Accesos/)!.click()
    await esperar(f)
    expect(texto(f)).toContain('Los accesos se habilitan cuando')
    expect(boton(f.nativeElement, 'Enviar invitación')).toBeUndefined()
  })

  it('límite · quien cargó algo no ve «Aprobar»; un borrador completo ofrece enviarlo a revisión con su versión', async () => {
    const { http, f } = await abrir({ estado: 'BORRADOR', faltantes: ['CUENTA_BANCARIA_VERIFICADA'], cargadoPorMi: true }, 'decision')
    expect(texto(f)).toContain('lo tiene que aprobar otro operador')
    expect([...f.nativeElement.querySelectorAll('option')].map((o) => o.textContent?.trim())).not.toContain('Aprobar')
    boton(f.nativeElement, 'Enviar a revisión')!.click()
    await esperar(f)
    expect(http.expectOne(`${EXP}/revision`).request.body).toEqual({ version: 3 })
  })

  it('inválido · 404 dice que no existe; 403 dice que no tenés acceso', async () => {
    const http = configurar(['PUBLICIDAD_ANUNCIANTES'])
    const f = await montarCon(FichaDeSocio, { socioId: SOCIO })
    http.expectOne(EXP).flush(errorApi('X'), { status: 404, statusText: 'x' })
    http.expectOne(CUENTA).flush(errorApi('X'), { status: 404, statusText: 'x' })
    await esperar(f)
    expect(texto(f)).toContain('Ese expediente no existe')
    f.componentRef.setInput('socioId', 'otro')
    await esperar(f)
    http.expectOne(`${GW}/socios/expedientes/otro`).flush(errorApi('X'), { status: 403, statusText: 'x' })
    http.expectOne(`${GW}/billeteras-de-socio/otro/cuenta-bancaria`).flush(errorApi('X'), { status: 403, statusText: 'x' })
    await esperar(f)
    expect(texto(f)).toContain('No tenés acceso a los expedientes de socios.')
  })

  it('inválido · un 500 ofrece reintentar y no muestra el cuerpo crudo', async () => {
    const http = configurar(['PUBLICIDAD_ANUNCIANTES'])
    const f = await montarCon(FichaDeSocio, { socioId: SOCIO })
    http.expectOne(EXP).flush(errorApi('X'), { status: 500, statusText: 'x' })
    http.expectOne(CUENTA).flush(errorApi('X'), { status: 404, statusText: 'x' })
    await esperar(f)
    expect(texto(f)).not.toContain('mensaje del servidor')
    boton(f.nativeElement, /intentar/i)!.click()
    await esperar(f)
    http.expectOne(EXP).flush(expediente())
    await esperar(f)
    expect(texto(f)).toContain('Panadería Sintética SRL')
  })

  it('límite · quien ya representa con una verificación incompleta figura marcado; con la completa, no', async () => {
    const persona = { usuarioId: 'u-1', nombre: 'Persona Sintética', kycAprobado: true, verificacionPendiente: true }
    const { f } = await abrir({ representanteLegal: persona }, 'personas')
    expect(texto(f)).toContain('Falta la verificación completa')
  })

  it('correcto · con la verificación completa no hay marca', async () => {
    const persona = { usuarioId: 'u-1', nombre: 'Persona Sintética', kycAprobado: true, verificacionPendiente: false }
    const { f } = await abrir({ representanteLegal: persona }, 'personas')
    expect(texto(f)).toContain('Persona Sintética')
    expect(texto(f)).not.toContain('Falta la verificación completa')
  })
})

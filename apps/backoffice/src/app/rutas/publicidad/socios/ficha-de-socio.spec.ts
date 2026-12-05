import { describe, expect, it } from 'vitest'
import { boton, configurar, esperar, GW, texto } from '../publicidad.apoyo'
import { FichaDeSocio } from './ficha-de-socio'
import { SOCIO, errorApi, expediente, montarCon } from './socios.apoyo'

const EXP = `${GW}/socios/expedientes/${SOCIO}`
const CUENTA = `${GW}/billeteras-de-socio/${SOCIO}/cuenta-bancaria`

/** CU-143 · La ficha del expediente contra el doble del gateway (regla 65): datos, faltantes, cribado, 403/404/500. */
describe('FichaDeSocio · CU-143', () => {
  it('aceptado · muestra datos, representante con KYC, lo que falta y la cuenta vacía con su formulario', async () => {
    const http = configurar(['PUBLICIDAD_ANUNCIANTES'])
    const f = await montarCon(FichaDeSocio, { socioId: SOCIO })
    http.expectOne(EXP).flush(expediente())
    http.expectOne(CUENTA).flush(errorApi('AP-VAL-404'), { status: 404, statusText: 'x' })
    await esperar(f)
    expect(texto(f)).toContain('Panadería Sintética SRL')
    expect(texto(f)).toContain('En revisión')
    expect(texto(f)).toContain('Identidad verificada')
    expect(texto(f)).toContain('Cribado limpio en listas restrictivas')
    expect(texto(f)).toContain('Todavía no hay cuenta registrada')
    expect(texto(f)).toContain('Las credenciales se envían cuando el expediente está aprobado.')
  })

  it('aceptado · pedir cribado vuelve a pedir el expediente y muestra el resultado sin motivo', async () => {
    const http = configurar(['PUBLICIDAD_ANUNCIANTES'])
    const f = await montarCon(FichaDeSocio, { socioId: SOCIO })
    http.expectOne(EXP).flush(expediente())
    http.expectOne(CUENTA).flush(errorApi('X'), { status: 404, statusText: 'x' })
    await esperar(f)
    boton(f.nativeElement, 'Pedir cribado')!.click()
    boton(f.nativeElement, 'Pedir cribado')!.click()
    await esperar(f)
    const pedidos = http.match(`${EXP}/cribado`)
    expect(pedidos.length).toBe(1)
    expect(pedidos[0]!.request.headers.get('Idempotency-Key')).toBeTruthy()
    pedidos[0]!.flush(expediente({ cribado: { cribadoId: 'c-1', resultado: 'COINCIDENCIA_POTENCIAL' } }))
    await esperar(f)
    http.expectOne(EXP).flush(expediente({ cribado: { cribadoId: 'c-1', resultado: 'COINCIDENCIA_POTENCIAL' } }))
    await esperar(f)
    expect(texto(f)).toContain('Coincidencia potencial: la revisa cumplimiento')
    expect(texto(f)).toContain('no informa el motivo')
  })

  it('inválido · cribado con la dependencia caída (503) explica que no cambió nada', async () => {
    const http = configurar(['PUBLICIDAD_ANUNCIANTES'])
    const f = await montarCon(FichaDeSocio, { socioId: SOCIO })
    http.expectOne(EXP).flush(expediente())
    http.expectOne(CUENTA).flush(errorApi('X'), { status: 404, statusText: 'x' })
    await esperar(f)
    boton(f.nativeElement, 'Pedir cribado')!.click()
    await esperar(f)
    http.expectOne(`${EXP}/cribado`).flush(errorApi('AP-CU143-08'), { status: 503, statusText: 'x' })
    await esperar(f)
    expect(texto(f)).toContain('No se cambió nada')
  })

  it('límite · aprobado: no ofrece decidir ni subir y sí «Enviar credenciales»', async () => {
    const http = configurar(['PUBLICIDAD_ANUNCIANTES'])
    const f = await montarCon(FichaDeSocio, { socioId: SOCIO })
    http.expectOne(EXP).flush(expediente({ estado: 'APROBADO', estadoSocio: 'ACTIVO', faltantes: [] }))
    http.expectOne(CUENTA).flush({ instrumentoId: 'i', entidadFinanciera: 'Banco Sintético', enmascarado: '****4321', titularNombre: 'Panadería Sintética SRL', moneda: 'BOB', estadoVerificacion: 'VERIFICADO' })
    await esperar(f)
    expect(texto(f)).toContain('No falta nada')
    expect(boton(f.nativeElement, 'Subir documento')).toBeUndefined()
    expect(f.nativeElement.querySelector('ap-seccion-de-decision')).toBeNull()
    expect(boton(f.nativeElement, 'Enviar credenciales')).toBeDefined()
    expect(texto(f)).toContain('Importar catálogo')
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
})

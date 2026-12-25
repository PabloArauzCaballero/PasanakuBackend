import { describe, expect, it, vi } from 'vitest'
import { boton, configurar, esperar, GW, texto } from '../publicidad.apoyo'
import { SeccionDeDecision } from './seccion-de-decision'
import { SOCIO, errorApi, escribir, expediente, montarCon } from './socios.apoyo'

const URL = `${GW}/socios/expedientes/${SOCIO}/decision`
const elegirDecision = async (f: Awaited<ReturnType<typeof montarCon>>, valor: string) => {
  const select = (f.nativeElement as HTMLElement).querySelector('ap-lista-de-opciones select') as HTMLSelectElement
  select.value = valor
  select.dispatchEvent(new Event('change'))
  await esperar(f)
}

/** CU-143 · La decisión: motivo obligatorio, confirmación al aprobar, segregación de funciones y 409 con faltantes. */
describe('SeccionDeDecision · CU-143', () => {
  it('inválido · observar sin motivo no envía y marca el campo', async () => {
    const http = configurar(['PUBLICIDAD_ANUNCIANTES'])
    const f = await montarCon(SeccionDeDecision, { expediente: expediente() })
    boton(f.nativeElement, 'Observar')!.click()
    await esperar(f)
    http.expectNone(URL)
    expect(texto(f)).toContain('Escribí el motivo')
    expect(f.nativeElement.querySelector('[aria-invalid="true"]')).not.toBeNull()
  })

  it('aceptado · rechazar manda decisión y motivo, una sola vez aunque se pulse dos', async () => {
    const http = configurar(['PUBLICIDAD_ANUNCIANTES'])
    const f = await montarCon(SeccionDeDecision, { expediente: expediente() })
    const cambio = vi.fn()
    f.componentInstance.cambio.subscribe(cambio)
    await elegirDecision(f, 'RECHAZAR')
    await escribir(f, 'Motivo', 'Documentos ilegibles')
    boton(f.nativeElement, 'Rechazar')!.click()
    boton(f.nativeElement, 'Rechazar')!.click()
    await esperar(f)
    const pedidos = http.match(URL)
    expect(pedidos.length).toBe(1)
    expect(pedidos[0]!.request.body).toEqual({ decision: 'RECHAZAR', motivo: 'Documentos ilegibles', version: 3 })
    pedidos[0]!.flush(expediente({ estado: 'RECHAZADO' }))
    await esperar(f)
    expect(cambio).toHaveBeenCalled()
  })

  it('límite · aprobar pide confirmación y recién entonces envía, sin motivo', async () => {
    const http = configurar(['PUBLICIDAD_ANUNCIANTES'])
    const f = await montarCon(SeccionDeDecision, { expediente: expediente() })
    await elegirDecision(f, 'APROBAR')
    boton(f.nativeElement, 'Aprobar')!.click()
    await esperar(f)
    http.expectNone(URL)
    expect(document.body.textContent).toContain('activa al socio')
    const confirmar = [...document.querySelectorAll('ap-dialogo-de-confirmacion button')].find((b) => b.textContent?.trim() === 'Aprobar') as HTMLButtonElement
    confirmar.click()
    await esperar(f)
    expect(http.expectOne(URL).request.body).toEqual({ decision: 'APROBAR', version: 3 })
  })

  it('inválido · 409 AP-CU143-05 explica que faltan requisitos, conserva el motivo y pide refrescar la ficha', async () => {
    const http = configurar(['PUBLICIDAD_ANUNCIANTES'])
    const f = await montarCon(SeccionDeDecision, { expediente: expediente() })
    const cambio = vi.fn()
    f.componentInstance.cambio.subscribe(cambio)
    await escribir(f, 'Motivo', 'Falta el poder notarial')
    boton(f.nativeElement, 'Observar')!.click()
    await esperar(f)
    http.expectOne(URL).flush({ ...errorApi('AP-CU143-05'), detalle: { faltantes: ['CRIBADO'] } }, { status: 409, statusText: 'x' })
    await esperar(f)
    expect(texto(f)).toContain('Faltan requisitos para aprobar')
    expect(texto(f)).not.toContain('mensaje del servidor')
    expect(((f.nativeElement as HTMLElement).querySelector('textarea') as HTMLTextAreaElement).value).toBe('Falta el poder notarial')
    expect(cambio).toHaveBeenCalled()
  })

  it('límite · quien abrió el expediente no ve «Aprobar» y se le explica por qué', async () => {
    configurar(['PUBLICIDAD_ANUNCIANTES'])
    const f = await montarCon(SeccionDeDecision, { expediente: expediente({ cargadoPorMi: true }) })
    const opciones = [...(f.nativeElement as HTMLElement).querySelectorAll('ap-lista-de-opciones option')].map((o) => o.textContent?.trim())
    expect(opciones).not.toContain('Aprobar')
    expect(texto(f)).toContain('lo tiene que aprobar otro operador')
  })
})

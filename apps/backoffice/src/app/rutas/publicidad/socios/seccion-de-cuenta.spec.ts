import { describe, expect, it, vi } from 'vitest'
import { boton, configurar, esperar, GW, texto } from '../publicidad.apoyo'
import { SeccionDeCuenta } from './seccion-de-cuenta'
import { SOCIO, errorApi, escribir, montarCon } from './socios.apoyo'

const URL = `${GW}/billeteras-de-socio/${SOCIO}/cuenta-bancaria`
const pendiente = { instrumentoId: 'i-1', entidadFinanciera: 'Banco Sintético', enmascarado: '****4321', titularNombre: 'Panadería Sintética SRL', moneda: 'BOB', estadoVerificacion: 'PENDIENTE', bloqueadoHasta: '2026-12-08T12:00:00Z' }

async function completar(f: Awaited<ReturnType<typeof montarCon>>) {
  await escribir(f, 'Entidad financiera', 'Banco Sintético')
  await escribir(f, 'Número de cuenta', '1000200030004321')
  await escribir(f, 'Titular', 'Panadería Sintética SRL')
  await escribir(f, 'Documento del titular', '1234567')
}

/** CU-143/CU-149 · La cuenta del negocio: validación local, PUT con el número solo en el cuerpo, errores al campo. */
describe('SeccionDeCuenta · CU-149', () => {
  it('inválido · sin datos no envía y marca cada campo', async () => {
    const http = configurar(['PUBLICIDAD_ANUNCIANTES'])
    const f = await montarCon(SeccionDeCuenta, { socioId: SOCIO, cuenta: null })
    boton(f.nativeElement, 'Registrar cuenta')!.click()
    await esperar(f)
    http.expectNone(URL)
    expect(texto(f)).toContain('Solo dígitos (entre 6 y 20).')
    expect(texto(f)).toContain('El NIT son solo dígitos')
  })

  it('aceptado · registra con PUT e Idempotency-Key, una sola vez, y avisa el cambio', async () => {
    const http = configurar(['PUBLICIDAD_ANUNCIANTES'])
    const f = await montarCon(SeccionDeCuenta, { socioId: SOCIO, cuenta: null })
    const cambio = vi.fn()
    f.componentInstance.cambio.subscribe(cambio)
    await completar(f)
    boton(f.nativeElement, 'Registrar cuenta')!.click()
    boton(f.nativeElement, 'Registrar cuenta')!.click()
    await esperar(f)
    const pedidos = http.match((r) => r.method === 'PUT' && r.url === URL)
    expect(pedidos.length).toBe(1)
    expect(pedidos[0]!.request.headers.get('Idempotency-Key')).toBeTruthy()
    expect(pedidos[0]!.request.body).toEqual({ entidadFinanciera: 'Banco Sintético', numeroCuenta: '1000200030004321', titularNombre: 'Panadería Sintética SRL', titularDocumento: '1234567' })
    pedidos[0]!.flush(pendiente)
    await esperar(f)
    expect(cambio).toHaveBeenCalled()
  })

  it('inválido · 422 AP-CU149-05 va junto al titular y lo escrito se conserva', async () => {
    const http = configurar(['PUBLICIDAD_ANUNCIANTES'])
    const f = await montarCon(SeccionDeCuenta, { socioId: SOCIO, cuenta: null })
    await completar(f)
    boton(f.nativeElement, 'Registrar cuenta')!.click()
    await esperar(f)
    http.expectOne(URL).flush(errorApi('AP-CU149-05'), { status: 422, statusText: 'x' })
    await esperar(f)
    const titular = [...(f.nativeElement as HTMLElement).querySelectorAll('ap-campo')].find((c) => c.textContent?.includes('Titular'))!
    expect(titular.textContent).toContain('El titular tiene que ser el negocio')
    expect((titular.querySelector('input') as HTMLInputElement).getAttribute('aria-invalid')).toBe('true')
    const numero = [...(f.nativeElement as HTMLElement).querySelectorAll('ap-campo input')][1] as HTMLInputElement
    expect(numero.value).toBe('1000200030004321')
  })

  it('límite · pendiente: muestra el enmascarado, el fin del enfriamiento y quién verifica', async () => {
    configurar(['PUBLICIDAD_ANUNCIANTES'])
    const f = await montarCon(SeccionDeCuenta, { socioId: SOCIO, cuenta: pendiente })
    expect(texto(f)).toContain('4321')
    expect(texto(f)).not.toContain('1000200030004321')
    expect(texto(f)).toContain('Pendiente de verificación')
    expect(texto(f)).toContain('enfriamiento')
    expect(texto(f)).toContain('operador distinto')
  })

  it('inválido · verificar quien la registró → 403 AP-CU149-04 explicado; rechazar exige motivo', async () => {
    const http = configurar(['PUBLICIDAD_ANUNCIANTES'])
    const f = await montarCon(SeccionDeCuenta, { socioId: SOCIO, cuenta: pendiente })
    expect(texto(f)).not.toContain('Motivo del rechazo')
    boton(f.nativeElement, 'Rechazar cuenta')!.click()
    await esperar(f)
    expect(texto(f)).toContain('Motivo del rechazo')
    boton(f.nativeElement, 'Confirmar rechazo')!.click()
    await esperar(f)
    http.expectNone(`${URL}/verificacion`)
    expect(texto(f)).toContain('Escribí el motivo')
    boton(f.nativeElement, 'Cancelar')!.click()
    await esperar(f)
    expect(texto(f)).not.toContain('Motivo del rechazo')
    boton(f.nativeElement, 'Verificar cuenta')!.click()
    await esperar(f)
    const pedido = http.expectOne(`${URL}/verificacion`)
    expect(pedido.request.body).toEqual({ decision: 'VERIFICAR' })
    pedido.flush(errorApi('AP-CU149-04'), { status: 403, statusText: 'x' })
    await esperar(f)
    expect(texto(f)).toContain('la tiene que verificar otro operador')
  })
})

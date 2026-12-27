import { TestBed } from '@angular/core/testing'
import { firstValueFrom } from 'rxjs'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { cobrar, COBRO, fallo, GW, montar } from './cadena-de-red.apoyo'
import { ESPERAS_DE_CONSULTA_MS, olvidarIntentos } from './idempotencia.interceptor'
import { Sesion } from './sesion'

/**
 * Condición 181 · lo que no es un rechazo definitivo deja la operación en duda: la clave se conserva. Antes, un 409 «sigue en
 * proceso» la soltaba y el siguiente clic registraba la operación otra vez.
 */
const EN_PROCESO = { codigo: 'AP-CU00-02', mensaje: 'x', trazaId: 't' }

describe('cadena de red · qué suelta la clave', () => {
  beforeEach(() => olvidarIntentos())

  const claveDelSiguiente = async (estado: number, codigo?: string) => {
    const { http, backend } = montar()
    const p1 = fallo(firstValueFrom(cobrar(http)))
    const r1 = backend.expectOne(COBRO)
    r1.flush(codigo ? { codigo } : {}, { status: estado, statusText: 'x' })
    if (estado === 401) backend.expectOne(`${GW}/sesion/refrescar`).flush({}, { status: 503, statusText: 'x' })
    await p1
    const p2 = firstValueFrom(cobrar(http))
    const r2 = backend.expectOne(COBRO)
    r2.flush({ ok: true })
    await p2
    return { antes: r1.request.headers.get('Idempotency-Key'), despues: r2.request.headers.get('Idempotency-Key') }
  }

  it.each([
    [403, undefined],
    [408, undefined],
    [409, 'AP-BD-01'],
    [409, undefined],
    [422, 'AP-DOM-01'],
    [422, 'AP-CU100-06'],
    [422, undefined],
    [429, 'AP-VAL-01'],
    [500, 'AP-VAL-01'],
    [503, undefined],
    [504, undefined],
  ])('%i %s conserva la clave', async (estado, codigo) => {
    const { antes, despues } = await claveDelSiguiente(estado, codigo)
    expect(antes).toMatch(/^[0-9a-f-]{36}$/)
    expect(despues).toBe(antes)
  })

  it.each([
    [400, 'AP-VAL-01'],
    [422, 'AP-CU103-04'],
    [409, 'AP-CU103-02'],
  ])('%i %s es un rechazo definitivo: la suelta', async (estado, codigo) => {
    const { antes, despues } = await claveDelSiguiente(estado, codigo)
    expect(despues).not.toBe(antes)
  })

  it('el reintento tras refrescar la sesión por un 401 lleva la MISMA clave', async () => {
    const { http, backend } = montar()
    TestBed.inject(Sesion).abrir('viejo', [], 'oficial')
    const p = firstValueFrom(cobrar(http))
    const r1 = backend.expectOne(COBRO)
    r1.flush({}, { status: 401, statusText: 'x' })
    backend.expectOne(`${GW}/sesion/refrescar`).flush({ acceso: 'nuevo', permisos: [], rol: 'oficial' })
    const r2 = backend.expectOne(COBRO)
    expect(r2.request.headers.get('Idempotency-Key')).toBe(r1.request.headers.get('Idempotency-Key'))
    r2.flush({ ok: true })
    await p
  })
})

describe('cadena de red · 409 «sigue en proceso»', () => {
  beforeEach(() => {
    olvidarIntentos()
    vi.useFakeTimers()
  })
  afterEach(() => vi.useRealTimers())

  it('vuelve a consultar con la misma clave y entrega la respuesta de la primera', async () => {
    const { http, backend } = montar()
    const p = firstValueFrom(cobrar(http))
    const r1 = backend.expectOne(COBRO)
    r1.flush(EN_PROCESO, { status: 409, statusText: 'x' })
    backend.expectNone(COBRO)
    await vi.advanceTimersByTimeAsync(ESPERAS_DE_CONSULTA_MS[0]!)
    const r2 = backend.expectOne(COBRO)
    expect(r2.request.headers.get('Idempotency-Key')).toBe(r1.request.headers.get('Idempotency-Key'))
    r2.flush({ saldo: '0.00' })
    await expect(p).resolves.toEqual({ saldo: '0.00' })
  })

  it('si no termina, para tras tres consultas, lo dice, y el próximo clic conserva la clave', async () => {
    const { http, backend } = montar()
    const p = fallo(firstValueFrom(cobrar(http)))
    const r1 = backend.expectOne(COBRO)
    r1.flush(EN_PROCESO, { status: 409, statusText: 'x' })
    for (const espera of ESPERAS_DE_CONSULTA_MS) {
      await vi.advanceTimersByTimeAsync(espera)
      backend.expectOne(COBRO).flush(EN_PROCESO, { status: 409, statusText: 'x' })
    }
    const e = await p
    expect(e?.mensaje).toContain('todavía se está procesando')
    await vi.advanceTimersByTimeAsync(60_000)
    backend.expectNone(COBRO)
    const p2 = firstValueFrom(cobrar(http))
    const r2 = backend.expectOne(COBRO)
    expect(r2.request.headers.get('Idempotency-Key')).toBe(r1.request.headers.get('Idempotency-Key'))
    r2.flush({ ok: true })
    await p2
  })

  it('si la persona sale durante la espera no se manda nada más, y el pedido termina', async () => {
    const { http, backend } = montar()
    const p = fallo(firstValueFrom(cobrar(http)))
    backend.expectOne(COBRO).flush(EN_PROCESO, { status: 409, statusText: 'x' })
    await vi.advanceTimersByTimeAsync(ESPERAS_DE_CONSULTA_MS[0]! / 2)
    olvidarIntentos()
    expect((await p)?.codigo).toBe('AP-CU00-02')
    await vi.advanceTimersByTimeAsync(60_000)
    backend.expectNone(COBRO)
  })

  it.each([['sin nadie adentro', false], ['con otra persona adentro', true]])('si el 409 llega después de salir, %s, no se reenvía', async (_, entraOtra) => {
    const { http, backend } = montar()
    const sesion = TestBed.inject(Sesion)
    sesion.abrir('token-a', [], 'oficial')
    const p = fallo(firstValueFrom(cobrar(http)))
    const deA = backend.expectOne(COBRO)
    sesion.cerrar()
    if (entraOtra) sesion.abrir('token-b', [], 'oficial')
    deA.flush(EN_PROCESO, { status: 409, statusText: 'x' })
    expect((await p)?.codigo).toBe('AP-CU00-02')
    await vi.advanceTimersByTimeAsync(60_000)
    backend.expectNone(COBRO)
  })

  it.each([
    ['un éxito', 200, {}],
    ['un rechazo definitivo', 422, { codigo: 'AP-CU104-02' }],
  ])('%s de quien salió no borra la clave de quien entró', async (_, estado, cuerpo) => {
    const { http, backend } = montar()
    const sesion = TestBed.inject(Sesion)
    sesion.abrir('token-a', [], 'oficial')
    const pa = firstValueFrom(cobrar(http)).catch(() => null)
    const deA = backend.expectOne(COBRO)
    sesion.cerrar()
    sesion.abrir('token-b', [], 'oficial')
    const pb = fallo(firstValueFrom(cobrar(http)))
    const deB = backend.expectOne(COBRO)
    deB.error(new ProgressEvent('error'), { status: 0 })
    await pb
    deA.flush(cuerpo, { status: estado, statusText: 'x' })
    await pa
    const pb2 = firstValueFrom(cobrar(http))
    const otraDeB = backend.expectOne(COBRO)
    expect(otraDeB.request.headers.get('Idempotency-Key')).toBe(deB.request.headers.get('Idempotency-Key'))
    expect(deB.request.headers.get('Idempotency-Key')).not.toBe(deA.request.headers.get('Idempotency-Key'))
    otraDeB.flush({ ok: true })
    await pb2
  })

  it('otro 409 no se consulta solo: sale en el momento', async () => {
    const { http, backend } = montar()
    const p = fallo(firstValueFrom(cobrar(http)))
    backend.expectOne(COBRO).flush({ codigo: 'AP-CU00-01' }, { status: 409, statusText: 'x' })
    expect((await p)?.mensaje).toContain('con otros datos')
    await vi.advanceTimersByTimeAsync(60_000)
    backend.expectNone(COBRO)
  })
})

import { firstValueFrom } from 'rxjs'
import { beforeEach, describe, expect, it } from 'vitest'
import { contextoIdempotente, olvidarIntentos } from './idempotencia.interceptor'
import { fallo, GW, montar } from './cadena-de-red.apoyo'

/** F1.L6.M11 · la clave de idempotencia sigue al intento de negocio, no al contenido del cuerpo (cadena de red real). */
const corte = () => new ProgressEvent('error')

describe('cadena de red · F1.L6.M11 · la clave sigue al intento de negocio (entregaId, fecha del cierre)', () => {
  beforeEach(() => olvidarIntentos())
  const URL_DESEMBOLSO = `${GW}/desembolsos`
  const emitir = (http: ReturnType<typeof montar>['http'], entregaId: string, cuerpo: object) =>
    firstValueFrom(http.post(URL_DESEMBOLSO, { entregaId, ...cuerpo }, { context: contextoIdempotente(`desembolso:${entregaId}`) }))

  it('correcto: el reintento del MISMO intento sale con la MISMA clave aunque el cuerpo cambie (otro JWT de step-up, otra glosa)', async () => {
    const { http, backend } = montar()
    const p1 = fallo(emitir(http, 'E1', { glosa: 'a', evidenciaMfa: 'jwt-1' }))
    const r1 = backend.expectOne(URL_DESEMBOLSO)
    const clave = r1.request.headers.get('Idempotency-Key')
    r1.error(corte(), { status: 0 })
    await p1
    const p2 = fallo(emitir(http, 'E1', { glosa: 'b', evidenciaMfa: 'jwt-2' }))
    const r2 = backend.expectOne(URL_DESEMBOLSO)
    expect(r2.request.headers.get('Idempotency-Key')).toBe(clave)
    r2.error(corte(), { status: 0 })
    await p2
  })

  it('límite: otro intento de negocio (otra entrega) es otra operación y lleva otra clave', async () => {
    const { http, backend } = montar()
    const p1 = fallo(emitir(http, 'E1', { glosa: 'a' }))
    const r1 = backend.expectOne(URL_DESEMBOLSO)
    const clave = r1.request.headers.get('Idempotency-Key')
    r1.error(corte(), { status: 0 })
    await p1
    const p2 = fallo(emitir(http, 'E2', { glosa: 'a' }))
    const r2 = backend.expectOne(URL_DESEMBOLSO)
    expect(r2.request.headers.get('Idempotency-Key')).not.toBe(clave)
    r2.error(corte(), { status: 0 })
    await p2
  })

  it('inválido: un rechazo definitivo (422 con un código de la lista) libera el intento; el siguiente lleva clave nueva', async () => {
    const { http, backend } = montar()
    const p1 = fallo(emitir(http, 'E1', { glosa: 'a' }))
    const r1 = backend.expectOne(URL_DESEMBOLSO)
    const clave = r1.request.headers.get('Idempotency-Key')
    r1.flush({ codigo: 'AP-VAL-02', mensaje: 'x', trazaId: 't' }, { status: 422, statusText: 'x' })
    await p1
    const p2 = fallo(emitir(http, 'E1', { glosa: 'a' }))
    const r2 = backend.expectOne(URL_DESEMBOLSO)
    expect(r2.request.headers.get('Idempotency-Key')).not.toBe(clave)
    r2.error(corte(), { status: 0 })
    await p2
  })
})

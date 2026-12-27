import { provideHttpClient, withInterceptors } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { provideRouter } from '@angular/router'
import { afterEach, describe, expect, it } from 'vitest'
import { erroresInterceptor } from '../../../nucleo/errores.interceptor'
import { GATEWAY } from '../../../nucleo/gateway'
import { idempotenciaInterceptor, olvidarIntentos } from '../../../nucleo/idempotencia.interceptor'
import { Sesion } from '../../../nucleo/sesion'
import { PantallaDeTarifario } from './pantalla-de-tarifario'

const GW = 'http://gw/api/v1'
const URL = `${GW}/tarifas/tarifarios`
// L9 · Synthetic rows shaped like `TarifarioEnLista` (HttpTestingController double of `tarifas`, rule 65).
const VIGENTE = { tarifarioId: 't-2', codigo: 'TAR-EJEMPLO', version: 2, nombre: 'Ejemplo', estado: 'VIGENTE', monedaBase: 'BOB', vigenteDesde: '2026-11-01T04:00:00Z', diasPreaviso: 0 }
const NUEVA = { ...VIGENTE, tarifarioId: 't-3', version: 3, estado: 'EN_PREAVISO', vigenteDesde: '2027-01-11T04:00:00Z', diasPreaviso: 30 }

async function pintar(fixture: { whenStable: () => Promise<unknown>; detectChanges: () => void }) {
  await new Promise<void>((r) => queueMicrotask(r))
  await Promise.resolve()
  await fixture.whenStable()
  fixture.detectChanges()
}

async function montar(permisos: string[]) {
  TestBed.configureTestingModule({
    providers: [
      provideZonelessChangeDetection(),
      provideHttpClient(withInterceptors([idempotenciaInterceptor, erroresInterceptor])),
      provideHttpClientTesting(),
      provideRouter([]),
      { provide: GATEWAY, useValue: GW },
    ],
  })
  TestBed.inject(Sesion).abrir('t', permisos, 'oficial', 'op-1')
  const fixture = TestBed.createComponent(PantallaDeTarifario)
  fixture.detectChanges()
  await fixture.whenStable()
  const http = TestBed.inject(HttpTestingController)
  http.expectOne((r) => r.url === URL && r.method === 'GET').flush({ items: [VIGENTE] })
  await pintar(fixture)
  return { fixture, http, raiz: fixture.nativeElement as HTMLElement }
}

const boton = (raiz: HTMLElement, texto: string) => Array.from(raiz.querySelectorAll('button')).find((b) => b.textContent?.trim() === texto)
const control = (raiz: HTMLElement, etiqueta: string) => {
  const label = Array.from(raiz.querySelectorAll('label')).find((l) => l.textContent?.trim().startsWith(etiqueta))
  return raiz.querySelector<HTMLInputElement | HTMLSelectElement>(`#${label!.htmlFor}`)!
}
function escribir(raiz: HTMLElement, etiqueta: string, valor: string) {
  const c = control(raiz, etiqueta)
  c.value = valor
  c.dispatchEvent(new Event(c instanceof HTMLSelectElement ? 'change' : 'input'))
}

async function completar(fixture: Parameters<typeof pintar>[0], raiz: HTMLElement) {
  boton(raiz, 'Nueva versión')!.click()
  await pintar(fixture)
  escribir(raiz, 'Nombre de la versión', 'Tarifario 2027')
  escribir(raiz, 'Tipo de cambio', 'INCREMENTO')
  await pintar(fixture)
  escribir(raiz, 'Días de preaviso', '30')
  escribir(raiz, 'Acta del comité', 'ACTA-2026-12')
  escribir(raiz, 'Enlace al documento', 'https://aportaya.test/tarifario/v3')
  escribir(raiz, 'Huella SHA-256', 'b'.repeat(64))
  escribir(raiz, 'Canal por el que se avisa', 'CORREO')
  escribir(raiz, 'Delta de ingreso estimado', '1200.00')
  await pintar(fixture)
}

const enviar = (raiz: HTMLElement) => raiz.querySelector('ap-formulario-nueva-version form')!.dispatchEvent(new Event('submit', { cancelable: true }))

describe('PantallaDeTarifario · «Nueva versión» (L9, contra HTTP simulado)', () => {
  afterEach(() => olvidarIntentos())

  it('correcto: desde la fila VIGENTE publica la siguiente con clave de idempotencia, avisa la fecha y recarga el historial', async () => {
    const { fixture, http, raiz } = await montar(['TARIFARIO_PUBLICAR'])
    await completar(fixture, raiz)
    expect(raiz.textContent).toContain('entraría en vigencia el')
    enviar(raiz)
    enviar(raiz) // double submit: must not send twice
    await pintar(fixture)
    const req = http.expectOne((r) => r.url === URL && r.method === 'POST')
    expect(req.request.headers.get('Idempotency-Key')).toMatch(/^[0-9a-f-]{36}$/)
    expect(req.request.body).toEqual({
      tarifarioBaseId: 't-2', nombre: 'Tarifario 2027', tipoCambio: 'INCREMENTO', diasPreaviso: 30, actaComite: 'ACTA-2026-12',
      urlPublicacion: 'https://aportaya.test/tarifario/v3', hashDocumento: 'b'.repeat(64), canalAviso: 'CORREO', permiteRescisionSinCosto: false,
      deltaIngresoEstimado: '1200.00', moneda: 'BOB',
    })
    req.flush({ tarifarioNuevoId: 't-3', cambioId: 'c-1', version: 3, estado: 'EN_PREAVISO', entraEnVigencia: NUEVA.vigenteDesde, requierePreaviso: true }, { status: 201, statusText: 'Created' })
    await pintar(fixture)
    expect(raiz.textContent).toContain('TAR-EJEMPLO v3 quedó publicada en preaviso')
    expect(raiz.querySelector('ap-formulario-nueva-version')).toBeNull()
    http.expectOne((r) => r.url === URL && r.method === 'GET').flush({ items: [NUEVA, VIGENTE] })
    await pintar(fixture)
    expect(raiz.textContent).toContain('En preaviso')
    http.verify()
  })

  it('límite: sin TARIFARIO_PUBLICAR no hay «Nueva versión» (el servidor vuelve a exigir el permiso)', async () => {
    const { raiz } = await montar(['AUDITORIA_LEER'])
    expect(boton(raiz, 'Nueva versión')).toBeUndefined()
  })

  it('inválido (cliente): un formulario incompleto no llama al servidor y señala cada campo', async () => {
    const { fixture, http, raiz } = await montar(['TARIFARIO_PUBLICAR'])
    boton(raiz, 'Nueva versión')!.click()
    await pintar(fixture)
    enviar(raiz)
    await pintar(fixture)
    http.expectNone((r) => r.method === 'POST')
    expect(control(raiz, 'Nombre de la versión').getAttribute('aria-invalid')).toBe('true')
    expect(control(raiz, 'Acta del comité').getAttribute('aria-describedby')).toContain('-error')
  })

  it('inválido (servidor): AP-CU34-07 se explica sin texto crudo y conserva lo escrito', async () => {
    const { fixture, http, raiz } = await montar(['TARIFARIO_PUBLICAR'])
    await completar(fixture, raiz)
    enviar(raiz)
    http.expectOne((r) => r.method === 'POST').flush({ codigo: 'AP-CU34-07', mensaje: 'crudo del backend', trazaId: 't' }, { status: 422, statusText: 'x' })
    await pintar(fixture)
    expect(raiz.textContent).toContain('ya tiene una versión siguiente publicada')
    expect(raiz.textContent).not.toContain('crudo del backend')
    expect(control(raiz, 'Nombre de la versión').value).toBe('Tarifario 2027')
    expect(boton(raiz, 'Publicar versión')?.disabled).toBe(false)
  })

  it('inválido (servidor): AP-CU34-01 al publicar se pega a los días de preaviso', async () => {
    const { fixture, http, raiz } = await montar(['TARIFARIO_PUBLICAR'])
    await completar(fixture, raiz)
    enviar(raiz)
    http.expectOne((r) => r.method === 'POST').flush({ codigo: 'AP-CU34-01', mensaje: 'crudo del backend', trazaId: 't' }, { status: 422, statusText: 'x' })
    await pintar(fixture)
    expect(raiz.textContent).toContain('lleva al menos un día de preaviso')
    expect(raiz.textContent).not.toContain('crudo del backend')
  })

  it('inválido (servidor): AP-VAL-01 de la moneda se pega al campo del delta', async () => {
    const { fixture, http, raiz } = await montar(['TARIFARIO_PUBLICAR'])
    await completar(fixture, raiz)
    enviar(raiz)
    http.expectOne((r) => r.method === 'POST').flush({ codigo: 'AP-VAL-01', trazaId: 't' }, { status: 400, statusText: 'x' })
    await pintar(fixture)
    expect(control(raiz, 'Delta de ingreso estimado').getAttribute('aria-invalid')).toBe('true')
    expect(raiz.textContent).toContain('Revisá los campos señalados.')
  })
})

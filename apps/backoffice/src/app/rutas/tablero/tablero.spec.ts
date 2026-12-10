import { provideHttpClient } from '@angular/common/http'
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing'
import { provideZonelessChangeDetection } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { provideRouter } from '@angular/router'
import { afterEach, describe, expect, it } from 'vitest'
import { GATEWAY } from '../../nucleo/gateway'
import { Sesion } from '../../nucleo/sesion'
import { Tablero } from './tablero'

const GW = 'http://gw/api/v1'

function montar(permisos: string[], rol = 'BACKOFFICE') {
  TestBed.configureTestingModule({
    providers: [provideZonelessChangeDetection(), provideHttpClient(), provideHttpClientTesting(), provideRouter([]), { provide: GATEWAY, useValue: GW }],
  })
  TestBed.inject(Sesion).abrir('t', permisos, rol, 'op-1')
  const fixture = TestBed.createComponent(Tablero)
  fixture.detectChanges()
  return { fixture, http: TestBed.inject(HttpTestingController), raiz: fixture.nativeElement as HTMLElement }
}

/** Deja correr las promesas de las lecturas (`firstValueFrom` → `then`) antes de pintar. */
async function estabilizar(fixture: { whenStable: () => Promise<unknown>; detectChanges: () => void }) {
  await new Promise<void>((resolver) => queueMicrotask(resolver))
  await Promise.resolve()
  await fixture.whenStable()
  fixture.detectChanges()
}

const tarjeta = (raiz: HTMLElement, id: string) => raiz.querySelector<HTMLElement>(`[data-bandeja="${id}"]`)
/** El texto de la tarjeta sin la hora de consulta: lo que no puede llevar ningún número. */
const sinHora = (el: HTMLElement) => Array.from(el.children).filter((c) => !c.classList.contains('hora')).map((c) => c.textContent).join(' ')

describe('Tablero · «Requiere tu acción» desde las bandejas reales', () => {
  afterEach(() => TestBed.inject(HttpTestingController).verify())

  it('correcto: solo las bandejas que el permiso habilita; «hay pendientes» / «al día» con hora, sin número', async () => {
    const { fixture, http, raiz } = montar(['RECLAMO_VER', 'CUMPLIMIENTO_ALERTAS'])
    expect(tarjeta(raiz, 'reclamos')?.querySelector('[role="status"]')).toBeTruthy()
    http.expectOne(`${GW}/reclamos?limite=1`).flush({ items: [{ reclamoId: 'rec-1' }], proximoFecha: 'f', proximoId: 'i' })
    http.expectOne(`${GW}/cumplimiento/alertas?limite=1`).flush({ items: [], proximoFecha: null, proximoId: null })
    await estabilizar(fixture)

    expect(raiz.querySelectorAll('[data-bandeja]')).toHaveLength(2)
    expect(tarjeta(raiz, 'casos')).toBeNull()
    const reclamos = tarjeta(raiz, 'reclamos')!
    expect(reclamos.textContent).toContain('Hay pendientes')
    expect(reclamos.querySelector('time[datetime]')).toBeTruthy()
    expect(reclamos.querySelector('a')?.getAttribute('href')).toBe('/operacion/reclamos')
    expect(sinHora(reclamos)).not.toMatch(/\d/)
    expect(tarjeta(raiz, 'alertas')!.textContent).toContain('Al día')
  })

  it('límite: sin ningún permiso de bandeja no se pide nada y el vacío orienta', async () => {
    const { fixture, raiz } = montar(['CONTABILIDAD_ERP_CERRAR'])
    await estabilizar(fixture)
    expect(raiz.querySelectorAll('[data-bandeja]')).toHaveLength(0)
    expect(raiz.textContent).toContain('Tu rol no atiende ninguna bandeja con pendientes.')
  })

  it('límite: desembolsos se abre con AUDITORIA_LEER aunque no tenga ENTREGA_EJECUTAR', async () => {
    const { fixture, http, raiz } = montar(['AUDITORIA_LEER'])
    http.expectOne(`${GW}/desembolsos?limite=1`).flush({ items: [] })
    await estabilizar(fixture)
    expect(tarjeta(raiz, 'desembolsos')!.textContent).toContain('Al día')
  })

  it('inválido: un 403 deja la tarjeta en error accionable y no afecta a las demás', async () => {
    const { fixture, http, raiz } = montar(['RECLAMO_VER', 'CUMPLIMIENTO_CASOS'])
    http.expectOne(`${GW}/reclamos?limite=1`).flush({ codigo: 'AP-SEG-01', trazaId: 'tr-9' }, { status: 403, statusText: 'Forbidden' })
    http.expectOne(`${GW}/cumplimiento/casos?limite=1`).flush({ items: [{ casoId: 'c' }] })
    await estabilizar(fixture)
    const reclamos = tarjeta(raiz, 'reclamos')!
    expect(reclamos.querySelector('[role="alert"]')?.textContent).toContain('No tenés acceso a esto.')
    expect(reclamos.textContent).toContain('tr-9')
    expect(reclamos.textContent).not.toContain('Al día')
    expect(reclamos.textContent).not.toContain('Hay pendientes')
    expect(tarjeta(raiz, 'casos')!.textContent).toContain('Hay pendientes')
  })

  it('inválido: un 500 se dice como error, sin cifra ni mensaje crudo', async () => {
    const { fixture, http, raiz } = montar(['CUMPLIMIENTO_CASOS'])
    http.expectOne(`${GW}/cumplimiento/casos?limite=1`).flush({ mensaje: 'NullPointerException' }, { status: 500, statusText: 'Error' })
    await estabilizar(fixture)
    const casos = tarjeta(raiz, 'casos')!
    expect(casos.querySelector('[role="alert"]')).toBeTruthy()
    expect(casos.textContent).not.toContain('NullPointerException')
    expect(sinHora(casos)).not.toMatch(/\d/)
  })

  it('«Actualizar» vuelve a consultar cada bandeja visible', async () => {
    const { fixture, http, raiz } = montar(['RECLAMO_VER'])
    http.expectOne(`${GW}/reclamos?limite=1`).flush({ items: [] })
    await estabilizar(fixture)
    raiz.querySelector<HTMLButtonElement>('ap-boton button')!.click()
    fixture.detectChanges()
    http.expectOne(`${GW}/reclamos?limite=1`).flush({ items: [{ reclamoId: 'rec-2' }] })
    await estabilizar(fixture)
    expect(tarjeta(raiz, 'reclamos')!.textContent).toContain('Hay pendientes')
  })

  it('error: la tarjeta muestra «Último intento» y su botón «Reintentar» vuelve a consultar solo esa bandeja', async () => {
    const { fixture, http, raiz } = montar(['RECLAMO_VER'])
    http.expectOne(`${GW}/reclamos?limite=1`).flush({ codigo: 'AP-SEG-01', trazaId: 'tr-42' }, { status: 403, statusText: 'Forbidden' })
    await estabilizar(fixture)

    const reclamos = tarjeta(raiz, 'reclamos')!
    expect(reclamos.querySelector('.hora')?.textContent).toContain('Último intento')
    expect(reclamos.querySelector('.hora')?.textContent).not.toContain('Consultada')
    expect(reclamos.querySelector('.traza-codigo')?.textContent).toBe('tr-42')

    reclamos.querySelector<HTMLButtonElement>('.boton-reintentar')!.click()
    fixture.detectChanges()
    http.expectOne(`${GW}/reclamos?limite=1`).flush({ items: [{ reclamoId: 'rec-1' }] })
    await estabilizar(fixture)

    expect(reclamos.textContent).toContain('Hay pendientes')
    expect(reclamos.querySelector('.hora')?.textContent).toContain('Consultada')
  })
})

describe('Tablero · monitoreo y accesos', () => {
  it('los indicadores sin proyección se declaran «no disponible», con motivo y sin cifra', () => {
    const { raiz } = montar([])
    const indicadores = raiz.querySelectorAll<HTMLElement>('[data-indicador]')
    expect(indicadores).toHaveLength(2)
    for (const i of Array.from(indicadores)) {
      expect(i.textContent).toContain('Indicador no disponible')
      expect(i.textContent).not.toMatch(/\d/)
    }
  })

  it('los accesos siguen filtrados por permiso y con el ancla de los tutoriales', () => {
    const { raiz } = montar(['ver:operacion'])
    const accesos = raiz.querySelector('[data-tutorial-id="tablero-accesos"]')!
    expect(accesos.querySelector('[data-tutorial-id="tablero-operacion"]')).toBeTruthy()
    // F2.L4.M01: no hay acceso a una pantalla de aprobacion de retiros
    expect(accesos.querySelector('[data-tutorial-id="tablero-operacion/retiros"]')).toBeNull()
    expect(accesos.querySelector('[data-tutorial-id="tablero-contabilidad"]')).toBeNull()
    expect(accesos.querySelector('[data-tutorial-id="tablero-configuracion"]')).toBeNull()
  })

  it('límite: un acceso con dos segmentos lleva a esa ruta, sin codificar la barra como %2F', () => {
    const { raiz } = montar(['TABLERO_FINANCIERO_VER', 'TABLERO_SISTEMAS_VER'])
    const href = (id: string) => raiz.querySelector<HTMLAnchorElement>(`[data-tutorial-id="tablero-${id}"]`)?.getAttribute('href')
    expect(href('tablero/financiero')).toBe('/tablero/financiero')
    expect(href('tablero/catalogo-de-datos')).toBe('/tablero/catalogo-de-datos')
  })

  it('límite: «Sistemas» solo se ofrece a los roles que su ruta deja entrar (si no, rebotaría a Operación)', () => {
    const sinRol = montar(['ver:sistemas']).raiz
    expect(sinRol.querySelector('[data-tutorial-id="tablero-sistemas"]')).toBeNull()
    TestBed.resetTestingModule()
    const conRol = montar(['ver:sistemas'], 'PLATAFORMA').raiz
    expect(conRol.querySelector('[data-tutorial-id="tablero-sistemas"]')).not.toBeNull()
  })

  it('cada tarjeta de bandeja dice a cuál lleva su «Abrir bandeja» y lleva ícono', () => {
    const { http, raiz } = montar(['RECLAMO_VER'])
    http.expectOne(`${GW}/reclamos?limite=1`).flush({ items: [] })
    const enlace = tarjeta(raiz, 'reclamos')!.querySelector('a.abrir')!
    expect(enlace.getAttribute('aria-label')).toBe('Abrir bandeja: Reclamos abiertos')
    expect(tarjeta(raiz, 'reclamos')!.querySelector('h3 ap-icono')).not.toBeNull()
  })
})

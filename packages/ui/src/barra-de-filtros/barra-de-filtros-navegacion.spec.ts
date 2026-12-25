import { Location } from '@angular/common'
import { ChangeDetectionStrategy, Component, inject, provideZonelessChangeDetection, signal } from '@angular/core'
import { TestBed } from '@angular/core/testing'
import { Router, provideRouter } from '@angular/router'
import { RouterTestingHarness } from '@angular/router/testing'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { BarraDeFiltros } from './barra-de-filtros'

const avisos: string[] = []

/** Como las pantallas reales: la búsqueda va a la URL con otra navegación. */
@Component({
  selector: 'ap-lista-de-prueba',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [BarraDeFiltros],
  template: `<ap-barra-de-filtros [busqueda]="q()" (busquedaChange)="buscar($event)" />`,
})
class Lista {
  private readonly router = inject(Router)
  readonly q = signal('')
  buscar(q: string): void {
    avisos.push(q)
    this.q.set(q)
    void this.router.navigate([], { queryParams: { q: q || null }, queryParamsHandling: 'merge' })
  }
}

@Component({ selector: 'ap-ficha-de-prueba', template: 'ficha', changeDetection: ChangeDetectionStrategy.OnPush })
class Ficha {}

describe('BarraDeFiltros mientras se navega', () => {
  /** La ficha se baja cuando la prueba lo dice: es la primera vez que se abre. */
  let bajada: () => void
  let permitida = true

  beforeEach(() => {
    vi.useFakeTimers()
    avisos.length = 0
    permitida = true
    const descarga = new Promise<void>((listo) => (bajada = listo))
    TestBed.configureTestingModule({
      providers: [
        provideZonelessChangeDetection(),
        provideRouter([
          { path: 'lista', component: Lista },
          { path: 'ficha', canActivate: [() => permitida], loadComponent: () => descarga.then(() => Ficha) },
        ]),
      ],
    })
  })
  afterEach(() => vi.useRealTimers())

  const escribir = (el: HTMLElement, texto: string) => {
    const input = el.querySelector('input[type="search"]') as HTMLInputElement
    input.value = texto
    input.dispatchEvent(new Event('input'))
  }
  const abrir = async () => {
    const arnes = await RouterTestingHarness.create('/lista')
    // El arnés no escucha el «atrás» del navegador; la aplicación sí.
    TestBed.inject(Router).setUpLocationChangeListener()
    return { arnes, router: TestBed.inject(Router), location: TestBed.inject(Location) }
  }

  it('correcto: escribir y tocar una fila enseguida abre la ficha, aunque tarde más que la espera', async () => {
    const { arnes, router } = await abrir()
    escribir(arnes.routeNativeElement!, 'pago')
    const salida = router.navigateByUrl('/ficha')
    await vi.advanceTimersByTimeAsync(2000)
    expect(avisos).toEqual([])
    bajada()
    await vi.advanceTimersByTimeAsync(0)
    expect(await salida).toBe(true)
    expect(router.url).toBe('/ficha')
  })

  it('correcto: al volver atrás la búsqueda se aplica, una sola vez', async () => {
    const { arnes, router, location } = await abrir()
    escribir(arnes.routeNativeElement!, 'pago')
    bajada()
    void router.navigateByUrl('/ficha')
    await vi.advanceTimersByTimeAsync(500)
    expect(router.url).toBe('/ficha')

    location.back()
    await vi.advanceTimersByTimeAsync(500)
    expect(avisos).toEqual(['pago'])
    expect(router.url).toBe('/lista?q=pago')

    location.back()
    await vi.advanceTimersByTimeAsync(500)
    expect(router.url).toBe('/lista')
    expect(avisos).toEqual(['pago'])
  })

  it('límite: si la salida no ocurre, la búsqueda se avisa igual', async () => {
    const { arnes, router } = await abrir()
    permitida = false
    escribir(arnes.routeNativeElement!, 'pago')
    expect(await router.navigateByUrl('/ficha')).toBe(false)
    await vi.advanceTimersByTimeAsync(500)
    expect(avisos).toEqual(['pago'])
    expect(router.url).toBe('/lista?q=pago')
  })

  it('límite: lo que se escribe mientras la ficha se baja tampoco la cancela, y vuelve lo último', async () => {
    const { arnes, router, location } = await abrir()
    escribir(arnes.routeNativeElement!, 'pa')
    void router.navigateByUrl('/ficha')
    await vi.advanceTimersByTimeAsync(100)
    escribir(arnes.routeNativeElement!, 'pago')
    await vi.advanceTimersByTimeAsync(1000)
    expect(avisos).toEqual([])
    bajada()
    await vi.advanceTimersByTimeAsync(0)
    expect(router.url).toBe('/ficha')
    location.back()
    await vi.advanceTimersByTimeAsync(500)
    expect(avisos).toEqual(['pago'])
  })

  it('límite: cambiar la consulta de la misma pantalla no es salir, ni adelanta el aviso', async () => {
    const { arnes, router } = await abrir()
    escribir(arnes.routeNativeElement!, 'pago')
    void router.navigateByUrl('/lista?estado=ACTIVA')
    await vi.advanceTimersByTimeAsync(300)
    expect(avisos).toEqual([])
    await vi.advanceTimersByTimeAsync(200)
    expect(avisos).toEqual(['pago'])
    expect(router.url).toBe('/lista?estado=ACTIVA&q=pago')
  })

  it('inválido: sin nada pendiente, salir y volver no avisa nada', async () => {
    const { router, location } = await abrir()
    bajada()
    void router.navigateByUrl('/ficha')
    await vi.advanceTimersByTimeAsync(0)
    location.back()
    await vi.advanceTimersByTimeAsync(500)
    expect(avisos).toEqual([])
    expect(router.url).toBe('/lista')
  })
})

import { Location } from '@angular/common'
import { DestroyRef, inject } from '@angular/core'
import { takeUntilDestroyed } from '@angular/core/rxjs-interop'
import { NavigationCancel, NavigationEnd, NavigationError, NavigationSkipped, NavigationStart, Router } from '@angular/router'

const ESPERA_DE_BUSQUEDA_MS = 350
const CLAVE = 'busquedaPendiente'

/**
 * Espera a que se deje de escribir antes de avisar, y nunca avisa mientras se está saliendo de la pantalla: quien aloja la barra
 * suele responder con otra navegación, que cancelaría la que está en curso y el clic en una fila se perdería (condición 176).
 *
 * Lo escrito no se pierde. Si la salida no ocurre, se avisa entonces. Si ocurre, queda en la entrada del historial de la lista, y se
 * avisa al volver atrás. Se crea en el constructor o en un campo de la barra.
 */
export class BusquedaDemorada {
  private readonly router = inject(Router)
  private readonly location = inject(Location)
  private temporizador: ReturnType<typeof setTimeout> | undefined
  private pendiente: string | undefined
  /** Si se está saliendo, y si la entrada actual del historial todavía es la de esta pantalla. */
  private saliendo: { guardable: boolean } | undefined
  /** Lo pendiente vino de volver atrás: ya se había dejado de escribir. */
  private recuperada = false

  /** @param nombre cuál buscador es, por si la pantalla tiene más de uno */
  constructor(
    private readonly avisar: (texto: string) => void,
    private readonly nombre: () => string,
  ) {
    this.router.events.pipe(takeUntilDestroyed()).subscribe((e) => {
      if (e instanceof NavigationStart) this.alSalir(e)
      else if (e instanceof NavigationEnd || e instanceof NavigationCancel || e instanceof NavigationError || e instanceof NavigationSkipped) this.alTerminar()
    })
    inject(DestroyRef).onDestroy(() => clearTimeout(this.temporizador))
  }

  escribir(texto: string): void {
    clearTimeout(this.temporizador)
    this.pendiente = texto
    if (this.saliendo) this.guardar(texto)
    // Borrar con la cruz avisa al instante: la persona ya decidió.
    else if (texto === '') this.emitir()
    else this.temporizador = setTimeout(() => this.emitir(), ESPERA_DE_BUSQUEDA_MS)
  }

  /** Al crearse la barra: si se volvió atrás a una lista que quedó con algo escrito, se avisa cuando la pantalla terminó de abrir. */
  recuperar(): void {
    const texto = this.guardados()[this.nombre()]
    if (texto === undefined) return
    this.guardar(undefined)
    this.pendiente = texto
    if (this.router.currentNavigation()) this.recuperada = true
    else this.emitir()
  }

  private emitir(): void {
    const texto = this.pendiente
    this.pendiente = undefined
    if (texto !== undefined) this.avisar(texto)
  }

  private alSalir(e: NavigationStart): void {
    if (ruta(e.url) === ruta(this.router.url)) return
    clearTimeout(this.temporizador)
    // Con «atrás» el navegador ya está en otra entrada: guardar ahí pondría la búsqueda en una pantalla ajena.
    this.saliendo = { guardable: e.navigationTrigger === 'imperative' }
    if (this.pendiente !== undefined) this.guardar(this.pendiente)
  }

  /** Si la barra sigue viva es que no se salió. */
  private alTerminar(): void {
    // Otra navegación de la misma pantalla, como elegir un filtro, no adelanta lo que se está escribiendo.
    if (!this.saliendo && !this.recuperada) return
    if (this.saliendo && this.pendiente !== undefined) this.guardar(undefined)
    this.saliendo = undefined
    this.recuperada = false
    clearTimeout(this.temporizador)
    // En otro turno: si la canceló una navegación nueva, su aviso de inicio llega antes y vuelve a esperar.
    this.temporizador = setTimeout(() => this.emitir())
  }

  private guardados(): Record<string, string> {
    const estado = this.location.getState() as Record<string, unknown> | null
    return (estado?.[CLAVE] as Record<string, string> | undefined) ?? {}
  }

  private guardar(texto: string | undefined): void {
    if (this.saliendo && !this.saliendo.guardable) return
    const todos = con(this.guardados(), this.nombre(), texto)
    const estado = (this.location.getState() as Record<string, unknown> | null) ?? {}
    this.location.replaceState(this.location.path(true), '', con(estado, CLAVE, Object.keys(todos).length ? todos : undefined))
  }
}

/** Una copia con esa clave cambiada, o sin ella si no hay valor. */
function con<T>(objeto: Record<string, T>, clave: string, valor: T | undefined): Record<string, T> {
  const otros = Object.entries(objeto).filter(([c]) => c !== clave)
  return Object.fromEntries(valor === undefined ? otros : [...otros, [clave, valor]])
}

function ruta(url: string): string {
  return url.split(/[?#]/)[0]!
}

import { ChangeDetectionStrategy, Component, DestroyRef, effect, inject, signal } from '@angular/core'
import { Router, RouterOutlet } from '@angular/router'
import { finalize } from 'rxjs'
import { CajonLateral } from '@aportaya/ui/cajon-lateral/cajon-lateral'
import { EstadoDePantalla } from '@aportaya/ui/estado-de-pantalla/estado-de-pantalla'
import { Icono } from '@aportaya/ui/icono/icono'
import { Sesion } from '../nucleo/sesion'
import { SocioActivo } from '../nucleo/socio-activo'
import { crearSalir } from './dominio/salir'
import { EleccionDeSocio } from './eleccion-de-socio'
import { MenuLateral } from './menu-lateral'
import { SelectorDeSocio } from './selector-de-socio'

// Por debajo del escritorio la barra lateral es un cajón (mismo corte que el backoffice).
const ANGOSTO = '(max-width: 64rem)'

/**
 * El shell del portal con la anatomía del backoffice: barra lateral oscura FIJA en escritorio (nunca plegable), cajón
 * en el celular, cabecera con el negocio elegido y su rol, y el contenido. Antes de mostrar nada pide la lista de
 * negocios de la persona (`listarMisSocios`): cargando, error accionable, vacío que orienta o elección.
 */
@Component({
  selector: 'ap-shell',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterOutlet, CajonLateral, EstadoDePantalla, Icono, EleccionDeSocio, MenuLateral, SelectorDeSocio],
  templateUrl: './shell.html',
  styleUrl: './shell.css',
})
export class Shell {
  protected readonly socio = inject(SocioActivo)
  private readonly sesion = inject(Sesion)
  private readonly router = inject(Router)
  private readonly salirDelServidor = crearSalir()
  protected readonly angosto = signal(typeof matchMedia === 'function' && matchMedia(ANGOSTO).matches)
  protected readonly menuAbierto = signal(false)
  protected readonly saliendo = signal(false)
  protected readonly sinNegocios = (l: { items: unknown[] }): boolean => l.items.length === 0

  constructor() {
    // Vencida o sin acceso: se va al ingreso, que dice qué pasó. Quedarse mostraba «no representás a ningún negocio».
    effect(() => {
      if (this.sesion.terminada()) void this.router.navigateByUrl('/ingreso')
    })
    if (typeof matchMedia !== 'function') return
    const consulta = matchMedia(ANGOSTO)
    const alCambiar = (e: MediaQueryListEvent): void => {
      this.angosto.set(e.matches)
      if (!e.matches) this.menuAbierto.set(false)
    }
    consulta.addEventListener('change', alCambiar)
    inject(DestroyRef).onDestroy(() => consulta.removeEventListener('change', alCambiar))
  }

  protected salir(): void {
    if (this.saliendo()) return
    this.saliendo.set(true)
    this.salirDelServidor()
      .pipe(
        finalize(() => {
          this.sesion.cerrar()
          void this.router.navigateByUrl('/ingreso')
        }),
      )
      .subscribe({ error: () => undefined })
  }
}

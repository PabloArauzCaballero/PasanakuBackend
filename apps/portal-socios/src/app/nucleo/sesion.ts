import { computed, Injectable, signal } from '@angular/core'

export type EstadoSesion = 'DESCONOCIDA' | 'RESTAURANDO' | 'ABIERTA' | 'ANONIMA' | 'FALLO'

/**
 * El token de acceso vive SOLO en memoria; el refresco, en la cookie HttpOnly que maneja el gateway (regla 95.6.2,
 * igual que el backoffice). Un token en `localStorage` lo lee cualquier script que llegue a la página, y el portal
 * muestra ventas y saldos del negocio.
 *
 * El portal no lee roles del token: el rol es por socio y sale de `listarMisSocios` (`SocioActivo`).
 */
@Injectable({ providedIn: 'root' })
export class Sesion {
  private readonly acceso = signal<string | null>(null)
  private readonly estadoInterno = signal<EstadoSesion>('DESCONOCIDA')
  readonly estado = this.estadoInterno.asReadonly()
  readonly abierta = computed(() => this.estadoInterno() === 'ABIERTA')

  token(): string | null {
    return this.acceso()
  }

  /** De quién es la sesión (el `sub` del token). Solo separa lo que la pantalla recuerda: no autoriza nada. */
  quien(): string | null {
    try {
      const carga = this.acceso()?.split('.')[1]
      const { sub } = carga ? JSON.parse(atob(carga.replace(/-/g, '+').replace(/_/g, '/'))) : {}
      return typeof sub === 'string' ? sub : null
    } catch {
      return null
    }
  }

  abrir(acceso: string): void {
    this.acceso.set(acceso)
    this.estadoInterno.set('ABIERTA')
  }

  cerrar(): void {
    this.acceso.set(null)
    this.estadoInterno.set('ANONIMA')
  }

  restaurando(): void {
    this.estadoInterno.set('RESTAURANDO')
  }

  /** El refresco no se pudo determinar (servicio caído, sin red): ni abierta ni anónima. */
  fallo(): void {
    this.estadoInterno.set('FALLO')
  }
}

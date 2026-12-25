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

  /** Se cortó estando adentro (venció o le quitaron el acceso), no porque la persona haya salido. */
  private readonly cortada = signal(false)
  readonly terminada = this.cortada.asReadonly()

  token(): string | null {
    return this.acceso()
  }

  abrir(acceso: string): void {
    this.acceso.set(acceso)
    this.cortada.set(false)
    this.estadoInterno.set('ABIERTA')
  }

  cerrar(): void {
    this.acceso.set(null)
    this.estadoInterno.set('ANONIMA')
  }

  /** Dos pedidos pueden rechazarse a la vez: el segundo encuentra la sesión ya cerrada y no borra el aviso. */
  terminar(): void {
    const estaba = this.abierta() || this.cortada()
    this.cerrar()
    this.cortada.set(estaba)
  }

  restaurando(): void {
    this.estadoInterno.set('RESTAURANDO')
  }

  /** El refresco no se pudo determinar (servicio caído, sin red): ni abierta ni anónima. */
  fallo(): void {
    this.estadoInterno.set('FALLO')
  }
}

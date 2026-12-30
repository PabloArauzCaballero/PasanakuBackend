import { httpResource } from '@angular/common/http'
import { ChangeDetectionStrategy, Component, inject, input } from '@angular/core'
import type { PaginaVisible } from 'clientes/angular/publicidad/model/paginaVisible'
import { BloquesDePaginaVista } from '@aportaya/ui/bloques-de-pagina/bloques-de-pagina'
import { EstadoDePantalla } from '@aportaya/ui/estado-de-pantalla/estado-de-pantalla'
import { GATEWAY } from '../nucleo/gateway'

/**
 * CU-186 — lo publicado de una página de enlaces, sin sesión. Los destinos no llegan: cada botón es una dirección nuestra
 * por identificador del bloque, que redirige y suma el clic. Todo el texto se escribe como texto.
 */
@Component({
  selector: 'ap-bloques-de-pagina',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [EstadoDePantalla, BloquesDePaginaVista],
  template: `
    <ap-estado-de-pantalla [recurso]="pagina" mensajeVacio="Esta página no está disponible." etiquetaDeCarga="Cargando la página" (reintentar)="pagina.reload()">
      @if (pagina.hasValue()) {
        <ap-bloques-de-pagina-vista [bloques]="pagina.value().bloques" [direccionDe]="destino" />
      }
    </ap-estado-de-pantalla>
  `,
})
export class BloquesDePagina {
  private readonly gateway = inject(GATEWAY)
  readonly codigo = input.required<string>()

  protected readonly pagina = httpResource<PaginaVisible>(() => this.base())

  private base(): string {
    return `${this.gateway}/paginas-de-enlaces/publicas/${encodeURIComponent(this.codigo())}`
  }

  protected readonly destino = (bloqueId: string): string => `${this.base()}/bloques/${encodeURIComponent(bloqueId)}`
}

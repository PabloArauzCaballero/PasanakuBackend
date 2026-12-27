import { httpResource } from '@angular/common/http'
import { ChangeDetectionStrategy, Component, inject, input } from '@angular/core'
import type { PaginaVisible } from 'clientes/angular/publicidad/model/paginaVisible'
import { EstadoDePantalla } from '@aportaya/ui/estado-de-pantalla/estado-de-pantalla'
import { GATEWAY } from '../nucleo/gateway'

/**
 * CU-186 — lo publicado de una página de enlaces, sin sesión. Los destinos no llegan: cada botón es una dirección nuestra
 * por posición, que redirige y suma el clic. Todo el texto se escribe como texto.
 */
@Component({
  selector: 'ap-bloques-de-pagina',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [EstadoDePantalla],
  template: `
    <ap-estado-de-pantalla [recurso]="pagina" mensajeVacio="Esta página no está disponible." etiquetaDeCarga="Cargando la página" (reintentar)="pagina.reload()">
      @if (pagina.hasValue()) {
        <div class="bloques">
          @for (b of pagina.value().bloques; track b.posicion) {
            @switch (b.tipo) {
              @case ('TITULO') { <h2>{{ b.texto }}</h2> }
              @case ('TEXTO') { <p>{{ b.texto }}</p> }
              @case ('ENLACE') { <a [href]="destino(b.posicion)" rel="noreferrer">{{ b.texto }}</a> }
            }
          }
        </div>
      }
    </ap-estado-de-pantalla>
  `,
  styles: `
    .bloques { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); text-align: center; overflow-wrap: anywhere; }
    h2, p { margin: 0; }
    p { white-space: pre-line; }
    a { display: flex; align-items: center; justify-content: center; min-height: var(--area-tactil); padding: var(--s3); border: var(--borde-fino) solid var(--border); border-radius: var(--r-lg); color: var(--brand-texto); font: var(--t-cuerpo-fuerte); text-decoration: none; }
    a:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
  `,
})
export class BloquesDePagina {
  private readonly gateway = inject(GATEWAY)
  readonly codigo = input.required<string>()

  protected readonly pagina = httpResource<PaginaVisible>(() => this.base())

  private base(): string {
    return `${this.gateway}/paginas-de-enlaces/publicas/${encodeURIComponent(this.codigo())}`
  }

  protected destino(posicion: number): string {
    return `${this.base()}/bloques/${posicion}`
  }
}

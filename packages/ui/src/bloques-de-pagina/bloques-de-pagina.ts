import { ChangeDetectionStrategy, Component, input } from '@angular/core'

export interface BloqueVisible {
  readonly tipo: string
  readonly texto?: string | null
  readonly destino?: string | null
  readonly posicion?: number
  readonly id?: string
}

/**
 * CU-186 — los bloques de una página de enlaces, todos como texto. Es el mismo dibujo en la página pública y en la vista
 * previa del backoffice: con `direccionDe` cada botón es un enlace; sin ella es un botón que no lleva a ninguna parte, y
 * `conDestinos` muestra debajo a dónde va (lo que se revisa al aprobar).
 */
@Component({
  selector: 'ap-bloques-de-pagina-vista',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @for (b of bloques(); track $index) {
      @switch (b.tipo) {
        @case ('TITULO') { <h2>{{ b.texto }}</h2> }
        @case ('TEXTO') { <p>{{ b.texto }}</p> }
        @case ('ENLACE') {
          @if (direccionDe() && b.id) {
            <a class="boton" [href]="direccionDe()!(b.id)" rel="noreferrer">{{ b.texto }}</a>
          } @else {
            <p class="boton">{{ b.texto }}</p>
            @if (conDestinos()) { <p class="destino">{{ b.destino }}</p> }
          }
        }
      }
    }
  `,
  styles: `
    :host { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); min-width: 0; text-align: center; overflow-wrap: anywhere; }
    h2, p { margin: 0; }
    p { white-space: pre-line; }
    .boton { display: flex; align-items: center; justify-content: center; min-height: var(--area-tactil); padding: var(--s3); border: var(--borde-fino) solid var(--border); border-radius: var(--r-lg); font: var(--t-cuerpo-fuerte); }
    a.boton { color: var(--brand-texto); text-decoration: none; }
    a.boton:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
    .destino { color: var(--text-2); font: var(--t-cuerpo-chico); }
  `,
})
export class BloquesDePaginaVista {
  readonly bloques = input.required<readonly BloqueVisible[]>()
  readonly direccionDe = input<((bloqueId: string) => string) | null>(null)
  readonly conDestinos = input(false)
}

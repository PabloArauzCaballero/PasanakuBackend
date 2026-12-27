import { ChangeDetectionStrategy, Component, input } from '@angular/core'
import type { BloqueDePagina } from '../dominio/cu186-paginas'

/** Los bloques como texto plano. Con `conDestinos`, muestra a dónde lleva cada botón: es lo que se revisa al aprobar. */
@Component({
  selector: 'ap-vista-previa-de-pagina',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @for (b of bloques(); track $index) {
      @switch (b.tipo) {
        @case ('TITULO') { <p class="titulo">{{ b.texto }}</p> }
        @case ('TEXTO') { <p class="texto">{{ b.texto }}</p> }
        @case ('ENLACE') {
          <p class="boton">{{ b.texto }}</p>
          @if (conDestinos()) { <p class="destino">{{ b.destino }}</p> }
        }
      }
    }
  `,
  styles: `
    :host { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s3); min-width: 0; text-align: center; }
    p { margin: 0; overflow-wrap: anywhere; }
    .titulo { font: var(--t-cuerpo-fuerte); }
    .texto { white-space: pre-line; }
    .boton { padding: var(--s3); border: var(--borde-fino) solid var(--border); border-radius: var(--r-lg); font: var(--t-cuerpo-fuerte); }
    .destino { color: var(--text-2); font: var(--t-cuerpo-chico); }
  `,
})
export class VistaPreviaDePagina {
  readonly bloques = input.required<readonly BloqueDePagina[]>()
  readonly conDestinos = input(false)
}

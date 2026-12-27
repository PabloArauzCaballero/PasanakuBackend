import { ChangeDetectionStrategy, Component, input } from '@angular/core'
import { ImagenDeAnuncioVista } from './imagen-de-anuncio'

/** Cómo queda la tarjeta en la app. Presentacional: la marca «Publicidad» va siempre, no se puede sacar. */
@Component({
  selector: 'ap-vista-previa-de-anuncio',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ImagenDeAnuncioVista],
  template: `
    <figure>
      <div class="tarjeta">
        <p class="marca">Publicidad · {{ anunciante() || 'El anunciante' }}</p>
        <ap-imagen-de-anuncio [pieza]="pieza()" [descripcion]="titulo()" />
        <p class="titulo">{{ titulo() || 'El título de la imagen' }}</p>
        @if (texto()) { <p class="texto">{{ texto() }}</p> }
      </div>
      <figcaption>Así se ve en la app, más o menos.</figcaption>
    </figure>
  `,
  styles: `
    figure { display: grid; gap: var(--s2); margin: 0; width: 100%; max-width: 22rem; }
    .tarjeta { display: grid; gap: var(--s2); padding: var(--s3); border: var(--borde-fino) solid var(--border); border-radius: var(--r-lg); background: var(--surface); overflow-wrap: anywhere; }
    p { margin: 0; }
    .marca { color: var(--text-2); font: var(--t-cuerpo-chico); font-weight: 600; }
    .titulo { font: var(--t-cuerpo-fuerte); color: var(--text); }
    .texto, figcaption { color: var(--text-2); font: var(--t-cuerpo-chico); }
  `,
})
export class VistaPreviaDeAnuncio {
  readonly pieza = input('')
  readonly anunciante = input('')
  readonly titulo = input('')
  readonly texto = input<string | null | undefined>('')
}

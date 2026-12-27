import { ChangeDetectionStrategy, Component, input, signal } from '@angular/core'
import { Icono } from '@aportaya/ui/icono/icono'
import { SelectorSegmentado } from '@aportaya/ui/selector-segmentado/selector-segmentado'

/**
 * Cómo se ve el aviso en la pantalla bloqueada, en Android y en iPhone. Presentacional y aproximada: cada teléfono
 * corta el texto distinto, y por eso la pantalla ofrece además la prueba en el teléfono propio.
 */
@Component({
  selector: 'ap-vista-previa-de-aviso',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Icono, SelectorSegmentado],
  template: `
    <ap-selector-segmentado etiqueta="Teléfono" [segmentos]="telefonos" [(elegido)]="telefono" />
    <figure>
      <div class="telefono" [class.iphone]="telefono() === 'IPHONE'">
        <p class="hora" aria-hidden="true">10:30</p>
        <div class="aviso">
          <p class="app"><span class="marca"><ap-icono nombre="campana" tamano="s4" /></span>AportaYa<span class="ahora">ahora</span></p>
          <p class="titulo">{{ titulo().trim() || 'El título va acá' }}</p>
          <p class="cuerpo">{{ cuerpo().trim() || 'Y acá, lo que le querés contar.' }}</p>
        </div>
      </div>
      <figcaption>Así se ve, más o menos. Al tocarlo se abre «{{ destino() }}».</figcaption>
    </figure>
  `,
  styles: `
    :host { display: grid; gap: var(--s3); justify-items: center; min-width: 0; }
    figure { display: grid; gap: var(--s2); margin: 0; width: 100%; max-width: 20rem; }
    .telefono { display: grid; align-content: start; gap: var(--s5); min-height: 22rem; padding: var(--s6) var(--s3); border: var(--borde-foco) solid var(--borde-control); border-radius: var(--r-lg); background: var(--surface-2); }
    .iphone { border-radius: calc(var(--r-lg) * 2); }
    p { margin: 0; }
    .hora { text-align: center; font: var(--t-cifra-grande); color: var(--text-2); }
    .aviso { display: grid; gap: var(--s1); padding: var(--s3); border: var(--borde-fino) solid var(--border); border-radius: var(--r-md); background: var(--surface); color: var(--text); box-shadow: var(--sombra-1); overflow-wrap: anywhere; }
    .iphone .aviso { border-radius: var(--r-lg); }
    .app { display: flex; align-items: center; gap: var(--s2); color: var(--text-2); font: var(--t-cuerpo-chico); }
    .ahora { margin-left: auto; color: var(--text-3); }
    .marca { display: inline-flex; color: var(--brand-texto); }
    .titulo { font: var(--t-cuerpo-fuerte); }
    figcaption { color: var(--text-2); font: var(--t-cuerpo-chico); text-align: center; }
  `,
})
export class VistaPreviaDeAviso {
  readonly titulo = input('')
  readonly cuerpo = input('')
  readonly destino = input('')
  protected readonly telefonos = [{ valor: 'ANDROID', texto: 'Android' }, { valor: 'IPHONE', texto: 'iPhone' }]
  protected readonly telefono = signal('ANDROID')
}

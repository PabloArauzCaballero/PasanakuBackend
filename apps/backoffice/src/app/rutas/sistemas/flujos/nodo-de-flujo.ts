import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core'
import { RouterLink } from '@angular/router'
import type { NodoPosicionado } from './dominio/layout-de-flujo'

const DISPARADORES: Record<string, string> = {
  evento: 'Lo dispara un evento',
  programado: 'Lo dispara un trabajo programado',
  'sin-cablear': 'Sin cablear: nada lo dispara hoy',
}

/**
 * One step of the flow graph, absolutely placed by the layout. A step backed by an HTTP operation is a real link to its
 * operation sheet; an asynchronous step is focusable so keyboard users still read it in order.
 */
@Component({
  selector: 'ap-nodo-de-flujo',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterLink],
  host: {
    class: 'nodo',
    '[style.left.px]': 'nodo().x',
    '[style.top.px]': 'nodo().y',
    '[style.width.px]': 'nodo().ancho',
    '[style.height.px]': 'nodo().alto',
  },
  template: `
    @if (nodo().paso; as p) {
      @if (p.operacionId) {
        <a class="caja operacion" [routerLink]="['/sistemas/operaciones', p.operacionId]" [attr.aria-label]="descripcion()" [title]="p.precondicion">
          <span class="actor">{{ p.actor }} · {{ p.servicio }}</span>
          <code class="nombre">{{ p.operacion }}</code>
          <span class="tipo">Operación HTTP · ver ficha</span>
        </a>
      } @else {
        <div class="caja asincrono" [class.sin-cablear]="p.disparador === 'sin-cablear'" tabindex="0" role="group" [attr.aria-label]="descripcion()" [title]="p.hallazgo ?? p.precondicion">
          <span class="actor">{{ p.actor }} · {{ p.servicio }}</span>
          <code class="nombre">{{ p.componente }}</code>
          <span class="tipo">{{ disparador() }}</span>
        </div>
      }
    } @else {
      <div class="caja fin" aria-label="Fin del flujo">Fin</div>
    }
  `,
  styles: `
    :host { position: absolute; display: block; box-sizing: border-box; }
    .caja { box-sizing: border-box; display: flex; flex-direction: column; justify-content: center; gap: var(--s1); width: 100%; height: 100%;
      padding: var(--s2) var(--s3); border-radius: var(--r-md); background: var(--surface); color: var(--text);
      border: var(--borde-fino) solid var(--border); border-left: var(--s1) solid var(--brand); box-shadow: var(--sombra-1); text-decoration: none; }
    .operacion:hover { background: var(--brand-bg); }
    .asincrono { border-left-color: var(--info); border-style: dashed; border-left-style: solid; }
    .sin-cablear { border-left-color: var(--warn); background: var(--warn-bg); }
    .actor { font: var(--t-etiqueta); color: var(--text-3); white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
    .nombre { font: var(--t-cuerpo-chico); font-family: var(--mono); font-weight: 600; color: var(--text); overflow-wrap: anywhere; }
    .tipo { font: var(--t-etiqueta); color: var(--brand-texto); }
    .asincrono .tipo { color: var(--info-texto); }
    .sin-cablear .tipo { color: var(--aviso-texto); }
    .fin { align-items: center; padding: 0; border-left-width: var(--borde-fino); border-radius: var(--r-pill); font: var(--t-etiqueta); color: var(--text-2); background: var(--surface-2); box-shadow: none; }
  `,
})
export class NodoDeFlujo {
  readonly nodo = input.required<NodoPosicionado>()

  protected readonly disparador = computed(() => DISPARADORES[this.nodo().paso?.disparador ?? ''] ?? '')

  protected readonly descripcion = computed(() => {
    const p = this.nodo().paso
    if (!p) return 'Fin del flujo'
    const que = p.operacion ? `operación ${p.operacion}, abre su ficha` : `${p.componente}, ${this.disparador()}`
    return `Paso ${p.id}: ${p.actor} en ${p.servicio}, ${que}. Precondición: ${p.precondicion}`
  })
}

import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core'
import type { HistorialDibujable } from '../dominio/historial-de-despliegues'

/**
 * The timeline: one lane per service and one mark per deployment, placed by the instant it finished inside the window.
 * Result is told by color AND shape (circle successful, square failed, diamond cancelled), never by color alone.
 */
@Component({
  selector: 'ap-linea-de-tiempo-de-despliegues',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="carriles" aria-hidden="true">
      @for (servicio of servicios(); track servicio) {
        <span class="servicio">{{ servicio }}</span>
        <span class="carril">
          @for (p of puntosDe(servicio); track p.id) {
            <span class="marca" [class]="'marca ' + p.resultado" [style.left.%]="p.posicion * 100" [title]="p.etiqueta"></span>
          }
        </span>
      }
    </div>
  `,
  styles: `
    :host { display: block; min-width: 0; }
    .carriles { display: grid; grid-template-columns: minmax(5rem, max-content) minmax(0, 1fr); align-items: center; gap: var(--s2) var(--s3); }
    .servicio { font: var(--t-cuerpo-chico); color: var(--text-2); }
    .carril { position: relative; height: var(--s4); border-bottom: var(--borde-fino) dashed var(--border); margin-inline: var(--s1); }
    .marca { position: absolute; top: 50%; width: calc(var(--s2) + var(--borde-desfase)); height: calc(var(--s2) + var(--borde-desfase)); transform: translate(-50%, -50%); box-shadow: 0 0 0 var(--borde-desfase) var(--surface); }
    .exitoso { border-radius: 50%; background: var(--ok); }
    .fallido { border-radius: var(--borde-desfase); background: var(--err); }
    .cancelado { background: var(--warn); transform: translate(-50%, -50%) rotate(45deg); }
  `,
})
export class LineaDeTiempoDeDespliegues {
  readonly historial = input.required<HistorialDibujable>()
  protected readonly servicios = computed(() => this.historial().filas.map((f) => f.servicio))

  protected puntosDe(servicio: string) {
    return this.historial().puntos.filter((p) => p.servicio === servicio)
  }
}

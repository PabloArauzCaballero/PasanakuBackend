import { ChangeDetectionStrategy, Component, input } from '@angular/core'
import type { BarraDelDia, HistorialDibujable } from '../dominio/historial-de-despliegues'

/**
 * One row per service, one stacked bar per day: successful at the base, failed (hatched) and cancelled on top, with a
 * surface gap between segments. Height is relative to the busiest day of the window, so rows compare. Presentational:
 * the accessible reading is the table of the container; here every bar carries its own `title` for the mouse.
 */
@Component({
  selector: 'ap-barras-por-servicio',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="grilla" [style.--dias]="historial().dias.length" aria-hidden="true">
      @for (fila of historial().filas; track fila.servicio) {
        <span class="servicio">{{ fila.servicio }}</span>
        <span class="barras">
          @for (b of fila.barras; track b.dia) {
            <span class="dia" [title]="titulo(fila.servicio, b)">
              @if (b.total) {
                <span class="pila" [style.height.%]="(b.total / historial().maximoPorDia) * 100">
                  @if (b.cancelados) { <span class="seg cancelado" [style.flex-grow]="b.cancelados"></span> }
                  @if (b.fallidos) { <span class="seg fallido" [style.flex-grow]="b.fallidos"></span> }
                  @if (b.exitosos) { <span class="seg exitoso" [style.flex-grow]="b.exitosos"></span> }
                </span>
              }
            </span>
          }
        </span>
        <span class="total">{{ fila.total }}</span>
      }
      <span></span>
      <span class="eje"><span>{{ historial().dias[0] }}</span><span>{{ historial().dias[historial().dias.length - 1] }}</span></span>
      <span></span>
    </div>
  `,
  styles: `
    :host { display: block; min-width: 0; }
    .grilla { display: grid; grid-template-columns: minmax(5rem, max-content) minmax(0, 1fr) max-content; align-items: end; gap: var(--s2) var(--s3); }
    .servicio, .total { font: var(--t-cuerpo-chico); color: var(--text-2); align-self: center; }
    .total { font-variant-numeric: tabular-nums; color: var(--text); }
    .barras { display: grid; grid-template-columns: repeat(var(--dias), minmax(0, 1fr)); gap: var(--borde-desfase); height: calc(var(--s6) + var(--s2)); padding-bottom: var(--borde-fino); border-bottom: var(--borde-fino) solid var(--border); }
    .dia { display: flex; align-items: flex-end; min-width: 0; height: 100%; }
    .pila { display: flex; flex-direction: column; gap: var(--borde-desfase); width: 100%; min-height: var(--s1); }
    .seg { min-height: var(--borde-desfase); flex-basis: 0; }
    .seg:first-child { border-radius: var(--s1) var(--s1) 0 0; }
    .exitoso { background: var(--ok); }
    .fallido { background: repeating-linear-gradient(45deg, var(--err) 0 var(--borde-foco), var(--err-bg) var(--borde-foco) calc(var(--borde-foco) + var(--borde-desfase))); }
    .cancelado { background: var(--warn); }
    .eje { display: flex; justify-content: space-between; font: var(--t-ayuda); color: var(--text-3); }
  `,
})
export class BarrasPorServicio {
  readonly historial = input.required<HistorialDibujable>()

  protected titulo(servicio: string, b: BarraDelDia): string {
    return `${servicio} · ${b.dia}: ${b.total} despliegue(s), ${b.exitosos} exitoso(s), ${b.fallidos} fallido(s), ${b.cancelados} cancelado(s)`
  }
}

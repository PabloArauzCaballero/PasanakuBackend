import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core'
import { CabeceraDeSeccion } from '@aportaya/ui/cabecera-de-seccion/cabecera-de-seccion'
import { historialDibujable } from '../dominio/historial-de-despliegues'
import type { Despliegue } from '../dominio/puertos'
import { BarrasPorServicio } from './barras-por-servicio'
import { LineaDeTiempoDeDespliegues } from './linea-de-tiempo'

/**
 * L6 · Grafana-like history of Sistemas › Despliegues: a timeline (one lane per service) and stacked bars per service
 * and day, with a shared legend that names color AND shape, and a table with the same numbers for keyboard and screen
 * readers (the drawings are `aria-hidden`). Only drawn with real instants: the window comes from the server.
 */
@Component({
  selector: 'ap-historial-de-despliegues',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [BarrasPorServicio, CabeceraDeSeccion, LineaDeTiempoDeDespliegues],
  template: `
    @if (historial(); as h) {
      <section class="historial" aria-labelledby="titulo-historial">
        <ap-cabecera-de-seccion idTitulo="titulo-historial" icono="historial" [titulo]="'Historial de ' + h.dias.length + ' días'" />
        <ul class="leyenda" aria-label="Leyenda">
          <li><span class="muestra exitoso"></span>Exitoso</li>
          <li><span class="muestra fallido"></span>Fallido</li>
          <li><span class="muestra cancelado"></span>Cancelado</li>
        </ul>
        <h3>Línea de tiempo</h3>
        <ap-linea-de-tiempo-de-despliegues [historial]="h" />
        <h3>Por servicio y día</h3>
        <ap-barras-por-servicio [historial]="h" />
        <details class="tabla">
          <summary>Ver los números como tabla</summary>
          <table>
            <caption>Despliegues por servicio en la ventana</caption>
            <thead><tr><th scope="col">Servicio</th><th scope="col">Total</th><th scope="col">Exitosos</th><th scope="col">Fallidos</th><th scope="col">Cancelados</th><th scope="col">Días con despliegue</th></tr></thead>
            <tbody>
              @for (f of resumen(); track f.servicio) {
                <tr><th scope="row">{{ f.servicio }}</th><td>{{ f.total }}</td><td>{{ f.exitosos }}</td><td>{{ f.fallidos }}</td><td>{{ f.cancelados }}</td><td>{{ f.dias }}</td></tr>
              }
            </tbody>
          </table>
        </details>
      </section>
    }
  `,
  styles: `
    :host { display: block; min-width: 0; }
    .historial { display: grid; gap: var(--s3); min-width: 0; padding: var(--s4); border: var(--borde-fino) solid var(--border); border-radius: var(--r-lg); background: var(--surface); box-shadow: var(--sombra-1); }
    h3 { margin: var(--s2) 0 0; font: var(--t-etiqueta); color: var(--text-2); }
    .leyenda { display: flex; flex-wrap: wrap; gap: var(--s4); margin: 0; padding: 0; list-style: none; font: var(--t-cuerpo-chico); color: var(--text); }
    .leyenda li { display: inline-flex; align-items: center; gap: var(--s2); }
    .muestra { display: inline-block; width: calc(var(--s2) + var(--borde-desfase)); height: calc(var(--s2) + var(--borde-desfase)); }
    .muestra.exitoso { border-radius: 50%; background: var(--ok); }
    .muestra.fallido { border-radius: var(--borde-desfase); background: var(--err); }
    .muestra.cancelado { background: var(--warn); transform: rotate(45deg); }
    details { font: var(--t-cuerpo-chico); color: var(--text); }
    summary { cursor: pointer; color: var(--brand-texto); font-weight: 600; min-height: var(--area-tactil); display: flex; align-items: center; }
    summary:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
    .tabla { overflow-x: auto; }
    table { width: 100%; border-collapse: collapse; font-variant-numeric: tabular-nums; }
    caption { text-align: start; color: var(--text-2); padding-bottom: var(--s2); }
    th, td { padding: var(--s2); border-bottom: var(--borde-fino) solid var(--border); text-align: end; }
    th[scope='row'], thead th:first-child { text-align: start; }
  `,
})
export class HistorialDeDespliegues {
  readonly despliegues = input.required<readonly Despliegue[]>()
  readonly ventana = input<{ desdeIso: string; hastaIso: string } | undefined>(undefined)

  protected readonly historial = computed(() => {
    const v = this.ventana()
    const h = v ? historialDibujable(this.despliegues(), v) : null
    return h && h.filas.length ? h : null
  })

  protected readonly resumen = computed(() =>
    (this.historial()?.filas ?? []).map((f) => ({
      servicio: f.servicio,
      total: f.total,
      exitosos: f.barras.reduce((s, b) => s + b.exitosos, 0),
      fallidos: f.barras.reduce((s, b) => s + b.fallidos, 0),
      cancelados: f.barras.reduce((s, b) => s + b.cancelados, 0),
      dias: f.barras.filter((b) => b.total > 0).length,
    })),
  )
}

import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core'
import { CabeceraDeSeccion } from '@aportaya/ui/cabecera-de-seccion/cabecera-de-seccion'
import { EstadoDeError } from '@aportaya/ui/estado-de-error/estado-de-error'
import { EstadoVacio } from '@aportaya/ui/estado-vacio/estado-vacio'
import { Esqueleto } from '@aportaya/ui/esqueleto/esqueleto'
import { formatearDia } from '@aportaya/ui/fecha/fecha'
import { traducirError } from '../publicidad/dominio/lotes-por-cursor'
import { recursoDeAperturas } from './dominio/cu186-paginas'
import { textosPaginas } from './paginas/textos-de-paginas'

const t = textosPaginas.aperturas

/** CU-187 · Aperturas por día. Solo lista los días con algo, el más nuevo primero. */
@Component({
  selector: 'ap-aperturas-por-dia',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [CabeceraDeSeccion, EstadoDeError, EstadoVacio, Esqueleto],
  template: `
    <ap-cabecera-de-seccion [titulo]="t.titulo" />
    <p class="nota">{{ t.explica }}</p>
    @if (error(); as e) { <ap-estado-de-error [mensaje]="e.mensaje" [trazaId]="e.trazaId" (reintentar)="aperturas.reload()" /> }
    @else if (aperturas.hasValue()) {
      @if (dias().length) {
        <div class="marco" tabindex="0" role="region" [attr.aria-label]="t.titulo">
          <table>
            <thead><tr><th scope="col">{{ t.dia }}</th><th scope="col">{{ t.vistas }}</th><th scope="col">{{ t.clics }}</th><th scope="col">{{ t.escaneos }}</th><th scope="col">{{ t.robots }}</th></tr></thead>
            <tbody>
              @for (d of dias(); track d.dia) {
                <tr><th scope="row">{{ fecha(d.dia) }}</th><td>{{ d.vistas }}</td><td>{{ d.clics }}</td><td>{{ d.escaneos }}</td><td>{{ d.robots }}</td></tr>
              }
            </tbody>
          </table>
        </div>
      } @else { <ap-estado-vacio [titulo]="t.vacio" [explicacion]="t.explica" /> }
    } @else { <ap-esqueleto [lineas]="4" etiqueta="Cargando las aperturas" /> }
  `,
  styles: `
    :host { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s3); min-width: 0; }
    .nota { margin: 0; color: var(--text-2); font: var(--t-cuerpo-chico); }
    .marco { overflow-x: auto; }
    .marco:focus-visible { outline: var(--borde-foco) solid var(--g300); }
    table { width: 100%; border-collapse: collapse; font-variant-numeric: tabular-nums; }
    th, td { padding: var(--s2); border-bottom: var(--borde-fino) solid var(--border); text-align: right; white-space: nowrap; }
    th:first-child { text-align: left; }
  `,
})
export class AperturasPorDia {
  readonly recurso = input.required<'enlaces' | 'paginas-de-enlaces'>()
  readonly id = input.required<string>()
  protected readonly t = t
  protected readonly fecha = formatearDia
  protected readonly aperturas = recursoDeAperturas(() => this.recurso(), () => this.id())
  protected readonly error = computed(() => (this.aperturas.error() ? traducirError(this.aperturas.error()) : null))
  protected readonly dias = computed(() =>
    this.aperturas.hasValue() ? this.aperturas.value().dias.filter((d) => d.vistas || d.clics || d.escaneos || d.robots).reverse() : [],
  )
}

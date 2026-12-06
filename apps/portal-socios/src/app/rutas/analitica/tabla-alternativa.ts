import { ChangeDetectionStrategy, Component, input } from '@angular/core'

export type FilaAlternativa = { clave: string; celdas: string[] }

/**
 * La tabla exacta detrás de un gráfico: encabezados con `scope`, números alineados a la derecha y en cifras tabulares.
 * Es lo que lee un lector de pantalla y lo que copia quien quiere el dato fino.
 */
@Component({
  selector: 'ap-tabla-alternativa',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="marco">
      <table>
        <caption>{{ titulo() }}</caption>
        <thead><tr>@for (c of columnas(); track c; let i = $index) { <th scope="col" [class.num]="i > 0">{{ c }}</th> }</tr></thead>
        <tbody>
          @for (f of filas(); track f.clave) {
            <tr>@for (v of f.celdas; track $index; let i = $index) { @if (i === 0) { <th scope="row">{{ v }}</th> } @else { <td class="num">{{ v }}</td> } }</tr>
          } @empty { <tr><td [attr.colspan]="columnas().length">Sin datos en este período.</td></tr> }
        </tbody>
      </table>
    </div>
  `,
  styles: `
    .marco { overflow-x: auto; }
    table { width: 100%; border-collapse: collapse; font: var(--t-cuerpo-chico); color: var(--text); }
    caption { text-align: left; padding-bottom: var(--s2); font: var(--t-ayuda); color: var(--text-3); }
    th, td { padding: var(--s2) var(--s3); border-bottom: var(--borde-fino) solid var(--border); text-align: left; }
    thead th { font: var(--t-cabecera-tabla); color: var(--text-3); }
    tbody th { font-weight: inherit; }
    .num { text-align: right; font-variant-numeric: tabular-nums; }
  `,
})
export class TablaAlternativa {
  readonly titulo = input.required<string>()
  readonly columnas = input.required<string[]>()
  readonly filas = input.required<FilaAlternativa[]>()
}

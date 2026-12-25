import { ChangeDetectionStrategy, Component, input } from '@angular/core'
import { Icono } from '@aportaya/ui/icono/icono'
import type { Barra } from './dominio/analitica'

/**
 * Barras horizontales del tablero (`forma="filas"`) o una sola barra apilada con su leyenda (`forma="apilada"`).
 * Cada barra lleva su texto, su número y su ícono: el color refuerza, nunca informa solo (95.4.6). El dibujo es
 * decorativo para el lector de pantalla (`aria-hidden`): lo mismo se lee en la lista de textos y en la tabla.
 * Anima con `transform` (no con el ancho) y respeta el movimiento reducido (estilos globales de @aportaya/ui).
 */
@Component({
  selector: 'ap-barras',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Icono],
  template: `
    @if (forma() === 'apilada') {
      <div class="pila" aria-hidden="true">
        @for (b of barras(); track b.clave) { @if (b.porcentaje) { <span class="tramo" [class]="'tinta-' + b.tinta" [style.flex-grow]="b.porcentaje"></span> } }
      </div>
      <ul class="leyenda">
        @for (b of barras(); track b.clave) {
          <li><span class="muestra" [class]="'tinta-' + b.tinta" aria-hidden="true">@if (b.icono) { <ap-icono [nombre]="b.icono" tamano="s4" /> }</span>
            <span class="etiqueta">{{ b.etiqueta }}</span> <strong>{{ b.porcentaje }} %</strong> <span class="cuenta">({{ b.valor }})</span></li>
        }
      </ul>
    } @else {
      <ul class="filas">
        @for (b of barras(); track b.clave) {
          <li>
            <span class="etiqueta">@if (b.icono) { <ap-icono [nombre]="b.icono" tamano="s4" [class]="'tinta-texto-' + b.tinta" /> }{{ b.etiqueta }}</span>
            <span class="riel" aria-hidden="true"><span class="relleno" [class]="'tinta-' + b.tinta" [style.transform]="'scaleX(' + b.porcentaje / 100 + ')'"></span></span>
            <span class="numero">{{ b.valor }}@if (mostrarPorcentaje()) { <span class="cuenta"> · {{ b.porcentaje }} %</span> }</span>
          </li>
        }
      </ul>
    }
  `,
  styles: `
    :host { display: block; min-width: 0; }
    ul { margin: 0; padding: 0; list-style: none; }
    .pila { display: flex; gap: var(--borde-desfase); height: var(--s5); overflow: hidden; border-radius: var(--r-pill); background: var(--surface-2); }
    .tramo { flex-basis: 0; min-width: var(--s1); }
    .leyenda { display: flex; flex-wrap: wrap; gap: var(--s2) var(--s5); margin-top: var(--s4); }
    .leyenda li { display: inline-flex; align-items: center; gap: var(--s2); font: var(--t-cuerpo-chico); color: var(--text-2); }
    .muestra { display: inline-flex; align-items: center; justify-content: center; width: var(--s5); height: var(--s5); border-radius: var(--r-sm); color: var(--white); }
    .filas { display: grid; gap: var(--s3); }
    .filas li { --ancho-de-etiqueta: 7rem; --ancho-de-cifra: 3.5rem; display: grid; grid-template-columns: minmax(var(--ancho-de-etiqueta), 3fr) minmax(0, 5fr) minmax(var(--ancho-de-cifra), auto); align-items: center; gap: var(--s3); }
    .etiqueta { display: inline-flex; align-items: center; gap: var(--s2); min-width: 0; font: var(--t-cuerpo-chico); color: var(--text); overflow-wrap: anywhere; }
    .riel { display: block; height: var(--s3); border-radius: var(--r-pill); background: var(--surface-2); overflow: hidden; }
    .relleno { display: block; height: 100%; border-radius: inherit; transform-origin: left center; transition: transform var(--mov-entrada) var(--curva-llega); }
    .numero { font: var(--t-cuerpo-fuerte); font-variant-numeric: tabular-nums; color: var(--text); text-align: right; white-space: nowrap; }
    .cuenta { font: var(--t-ayuda); color: var(--text-3); font-variant-numeric: tabular-nums; }
    .tinta-ok { background: var(--ok); } .tinta-err { background: var(--err); } .tinta-neutro { background: var(--n400); } .tinta-marca { background: var(--brand); }
    .tinta-texto-ok { color: var(--ok-texto); } .tinta-texto-err { color: var(--err-texto); } .tinta-texto-neutro { color: var(--text-3); } .tinta-texto-marca { color: var(--aviso-texto); }
    @media (max-width: 30rem) { .filas li { grid-template-columns: minmax(0, 1fr) auto; } .riel { grid-column: 1 / -1; grid-row: 2; } }
  `,
})
export class Barras {
  readonly barras = input.required<Barra[]>()
  readonly forma = input<'filas' | 'apilada'>('filas')
  readonly mostrarPorcentaje = input(true)
}

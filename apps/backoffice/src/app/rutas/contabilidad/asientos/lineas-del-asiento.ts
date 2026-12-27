import { ChangeDetectionStrategy, Component, input } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Monto } from '@aportaya/ui/monto/monto'
import type { AsientoDelMayor } from '../dominio/cu192-libro'
import { textosDelLibro } from '../textos-del-libro'

const CERO = '0.00'

/** El debe y el haber, línea por línea, con el total de cada lado como lo sumó el servidor. Un total por moneda. */
@Component({
  selector: 'ap-lineas-del-asiento',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Monto],
  template: `
    <h2>{{ t.lineas }}</h2>
    @if (asiento().lineas.length > 0) {
      <div class="marco">
        <table>
          <caption class="solo-lector">{{ t.lineas }}</caption>
          <thead><tr><th scope="col">{{ t.cuenta }}</th><th scope="col">{{ t.debe }}</th><th scope="col">{{ t.haber }}</th></tr></thead>
          <tbody>
            @for (l of asiento().lineas; track $index) {
              <tr>
                <th scope="row"><code>{{ l.cuentaCodigo }}</code> {{ l.cuentaNombre }}
                  @if (l.billeteraId) { <span class="auxiliar">{{ t.billetera }} <code>{{ l.billeteraId }}</code></span> }</th>
                <td>@if (l.debe !== CERO) { <ap-monto [monto]="l.debe" [moneda]="l.moneda" [etiqueta]="t.debe" /> }</td>
                <td>@if (l.haber !== CERO) { <ap-monto [monto]="l.haber" [moneda]="l.moneda" [etiqueta]="t.haber" /> }</td>
              </tr>
            }
          </tbody>
          <tfoot>
            @for (x of asiento().totales; track x.moneda) {
              <tr>
                <th scope="row">{{ t.total }}@if (asiento().totales.length > 1) { {{ ' ' + x.moneda }} }</th>
                <td><ap-monto [monto]="x.debe" [moneda]="x.moneda" [etiqueta]="t.total + ' ' + t.debe" /></td>
                <td><ap-monto [monto]="x.haber" [moneda]="x.moneda" [etiqueta]="t.total + ' ' + t.haber" /></td>
              </tr>
            }
          </tfoot>
        </table>
      </div>
    } @else { <p>{{ t.sinLineas }}</p> }
    <ap-alerta [tono]="asiento().cuadra ? 'ok' : 'error'">{{ asiento().cuadra ? t.cuadra : t.noCuadra }}</ap-alerta>
  `,
  styles: `
    :host { display: flex; flex-direction: column; gap: var(--s3); min-width: 0; padding: var(--s4); background: var(--surface); border: var(--borde-fino) solid var(--border); border-radius: var(--r-lg); }
    h2, p { margin: 0; }
    h2 { font: var(--t-cuerpo-fuerte); }
    .marco { overflow-x: auto; }
    table { width: 100%; border-collapse: collapse; }
    th, td { padding: var(--s2); text-align: right; vertical-align: baseline; border-bottom: var(--borde-fino) solid var(--border); }
    td { white-space: nowrap; }
    th:first-child { text-align: left; font-weight: inherit; overflow-wrap: anywhere; }
    thead th { color: var(--text-2); font: var(--t-cuerpo-chico); }
    tfoot th, tfoot td { font-weight: 700; border-bottom: 0; }
    code { font-family: var(--mono); overflow-wrap: anywhere; }
    .auxiliar { display: block; color: var(--text-2); font: var(--t-cuerpo-chico); }
    /* En un teléfono el lugar se le saca al nombre de la cuenta, nunca al importe: uno cortado se lee como otra cifra. */
    @media (max-width: 40rem) { table { font: var(--t-cuerpo-chico); } th, td { padding-inline: var(--s1); } }
    .solo-lector { position: absolute; clip-path: inset(50%); overflow: hidden; white-space: nowrap; }
  `,
})
export class LineasDelAsiento {
  readonly asiento = input.required<AsientoDelMayor>()
  protected readonly t = textosDelLibro.asiento
  protected readonly CERO = CERO
}

import { ChangeDetectionStrategy, Component, input } from '@angular/core'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { Monto } from '@aportaya/ui/monto/monto'
import type { RetiroEnRevision } from './dominio/cu11-retiros-en-revision'
import { textosRetiros } from './textos'

/**
 * UX-P-01 · lo que se decide, leído del servidor: montos, cuándo se pidió, segundo factor, enfriamiento, quién lo pidió y
 * de qué billetera sale. El contrato de la bandeja no trae la cuenta bancaria de destino ni su titular (respuesta mínima):
 * se dice en la tarjeta en vez de simularlo. Presentacional: no pide nada.
 */
@Component({
  selector: 'ap-resumen-de-retiro',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ChipEstado, Fecha, Monto],
  template: `
    @let r = retiro();
    <dl class="resumen">
      <dt>{{ c.solicitado }}</dt><dd><ap-monto [monto]="r.solicitado.monto" [moneda]="r.solicitado.moneda" [etiqueta]="c.solicitado" /></dd>
      <dt>{{ c.costo }}</dt><dd><ap-monto [monto]="r.costo.monto" [moneda]="r.costo.moneda" [etiqueta]="c.costo" /></dd>
      <dt class="neto">{{ c.neto }}</dt><dd class="neto"><ap-monto [monto]="r.neto.monto" [moneda]="r.neto.moneda" [etiqueta]="c.neto" /></dd>
      <dt>{{ c.solicitadaEn }}</dt><dd><ap-fecha [iso]="r.solicitadaEn" /></dd>
      <dt>{{ c.mfaVerificado }}</dt>
      <dd><ap-chip-estado [tono]="r.mfaVerificado ? 'ok' : 'aviso'">{{ r.mfaVerificado ? t.conSegundoFactor : t.sinSegundoFactor }}</ap-chip-estado></dd>
      <dt>{{ c.ventanaEnfriamientoHasta }}</dt>
      <dd>@if (r.ventanaEnfriamientoHasta) { <ap-fecha [iso]="r.ventanaEnfriamientoHasta" /> } @else { {{ t.sinEnfriamiento }} }</dd>
      <dt>{{ d.solicitadaPor }}</dt><dd><code>{{ r.solicitadaPor }}</code></dd>
      <dt>{{ d.billetera }}</dt><dd><code>{{ r.cuentaBilleteraId }}</code></dd>
      <dt>{{ c.quienDecide }}</dt>
      <dd><ap-chip-estado [tono]="r.puedeDecidir ? 'info' : 'aviso'">{{ r.puedeDecidir ? t.decideOtro : t.propia }}</ap-chip-estado></dd>
    </dl>
    <p class="nota">{{ d.sinCuentaDestino }}</p>
  `,
  styles: `
    :host { display: flex; flex-direction: column; gap: var(--s3); min-width: 0; }
    .resumen { display: grid; grid-template-columns: auto minmax(0, 1fr); gap: var(--s2) var(--s3); margin: 0; }
    dt { color: var(--text-2); }
    dd { margin: 0; text-align: right; overflow-wrap: anywhere; }
    .neto { font: var(--t-cuerpo-fuerte); }
    code { font: var(--t-cuerpo-chico); font-family: var(--mono); }
    .nota { margin: 0; color: var(--text-2); font: var(--t-cuerpo-chico); }
  `,
})
export class ResumenDeRetiro {
  readonly retiro = input.required<RetiroEnRevision>()
  protected readonly t = textosRetiros.bandeja
  protected readonly c = textosRetiros.bandeja.columnas
  protected readonly d = textosRetiros.detalle
}

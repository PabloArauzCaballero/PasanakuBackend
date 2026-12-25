import { ChangeDetectionStrategy, Component, input, output } from '@angular/core'
import { CajonLateral } from '@aportaya/ui/cajon-lateral/cajon-lateral'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { EstadoDePantalla } from '@aportaya/ui/estado-de-pantalla/estado-de-pantalla'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { formatearMonto } from '@aportaya/ui/monto/formatear'
import { Monto } from '@aportaya/ui/monto/monto'
import { pagosDeFactura, type PagoDeFactura } from '../dominio/cu210-anulaciones'
import { ANULACION_SIN_ASENTAR } from '../dominio/contrato-erp'
import { textosContabilidad } from '../textos'
import { AnularDocumento } from './anular-documento'

/** CU-103 y CU-210 · Los pagos de una factura, incluidos los anulados: un pago no desaparece, deja de contar. */
@Component({
  selector: 'ap-pagos-de-factura',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AnularDocumento, CajonLateral, ChipEstado, EstadoDePantalla, Fecha, Monto],
  template: `
    <ap-cajon-lateral [titulo]="'Pagos de la factura ' + numeroFactura()" [abierto]="true" (cerrado)="cerrada.emit()">
      <ap-estado-de-pantalla [recurso]="pagos" [vacio]="vacio" mensajeVacio="Todavía no se pagó" explicacionVacio="Cuando Tesorería registre un pago, aparece acá con su comprobante." etiquetaDeCarga="Cargando los pagos" (reintentar)="pagos.reload()">
        <ul>
          @for (p of lista(); track p.pagoId) {
            <li>
              <div class="linea">
                <strong><ap-monto [monto]="p.monto.monto" [moneda]="p.monto.moneda" etiqueta="Monto del pago" /></strong>
                <ap-chip-estado [tono]="p.estado === 'VIGENTE' ? 'ok' : p.estado === 'ANULADO' ? 'error' : 'aviso'">{{ t.estadosDePago[p.estado] }}</ap-chip-estado>
              </div>
              <p><ap-fecha [iso]="p.fechaPago" /></p>
              <p>{{ t.formas[p.formaPago] ?? p.formaPago }} · {{ p.numeroComprobante ?? 'sin número' }}</p>
              @if (!p.asientoContableId && p.estado !== 'ANULADO') { <p>Sin asentar</p> }
              @if (p.anulacionSinAsentar) { <p>{{ ANULACION_SIN_ASENTAR }}</p> }
              @if (p.estado === 'VIGENTE') {
                <ap-anular-documento tipo="PAGO" [documentoId]="p.pagoId" [nombre]="'Pago de ' + importe(p)" (pedida)="alPedir()" />
              }
            </li>
          }
        </ul>
      </ap-estado-de-pantalla>
    </ap-cajon-lateral>
  `,
  styles: `
    ul { display: grid; gap: var(--s3); margin: 0; padding: 0; list-style: none; }
    li { display: grid; justify-items: start; gap: var(--s2); padding: var(--s4); border: var(--borde-fino) solid var(--border); border-radius: var(--r-lg); }
    p { margin: 0; color: var(--text-2); overflow-wrap: anywhere; }
    .linea { display: flex; flex-wrap: wrap; align-items: center; gap: var(--s2) var(--s3); }
  `,
})
export class PagosDeFactura {
  protected readonly t = textosContabilidad.anulaciones
  protected readonly ANULACION_SIN_ASENTAR = ANULACION_SIN_ASENTAR
  readonly facturaId = input.required<string>()
  readonly numeroFactura = input.required<string>()
  readonly cerrada = output<void>()
  /** Se pidió anular un pago: la lista que está detrás puede haber cambiado. */
  readonly pedida = output<void>()
  protected readonly pagos = pagosDeFactura(() => this.facturaId())
  protected readonly vacio = (d: { items: PagoDeFactura[] }) => d.items.length === 0
  protected readonly lista = () => (this.pagos.hasValue() ? this.pagos.value().items : [])
  protected readonly importe = (p: PagoDeFactura) => formatearMonto(p.monto)

  protected alPedir(): void {
    this.pagos.reload()
    this.pedida.emit()
  }
}

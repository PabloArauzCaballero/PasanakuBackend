import { ChangeDetectionStrategy, Component, computed, inject, input, output } from '@angular/core'
import { RouterLink } from '@angular/router'
import { CajonLateral } from '@aportaya/ui/cajon-lateral/cajon-lateral'
import { formatearDia } from '@aportaya/ui/fecha/fecha'
import { Monto } from '@aportaya/ui/monto/monto'
import { Sesion } from '../../../nucleo/sesion'
import type { FacturaDeProveedor } from '../dominio/cu103-facturas'
import { textosContabilidad } from '../textos'

/** CU-103 · La ficha de una factura con su asiento. El asiento lo escribe el libro después: mientras no llega, se dice. */
@Component({
  selector: 'ap-asiento-de-factura',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [CajonLateral, Monto, RouterLink],
  template: `
    <ap-cajon-lateral [titulo]="'Factura ' + factura().numeroFactura" [abierto]="true" (cerrado)="cerrada.emit()">
      <dl>
        <dt>Proveedor</dt><dd>{{ factura().terceroRazonSocial }}</dd>
        <dt>Emitida</dt><dd>{{ dia(factura().fechaEmision) }}</dd>
        <dt>Vence</dt><dd>{{ dia(factura().fechaVencimiento) }}</dd>
        <dt>Estado</dt><dd>{{ estado() }}</dd>
        <dt>Monto</dt><dd><ap-monto [monto]="factura().monto.monto" [moneda]="factura().monto.moneda" etiqueta="Monto de la factura" /></dd>
        @if (factura().ivaDeclarado; as iva) { <dt>IVA declarado</dt><dd><ap-monto [monto]="iva.monto" [moneda]="iva.moneda" etiqueta="IVA que dice la factura" /></dd> }
        <dt>Saldo pendiente</dt><dd><ap-monto [monto]="factura().saldoPendiente.monto" [moneda]="factura().saldoPendiente.moneda" etiqueta="Saldo pendiente" /></dd>
        <dt>Asiento</dt>
        <dd>
          @if (!factura().asientoContableId) { Todavía sin asiento }
          @else if (leeElLibro()) { <a class="enlace" [routerLink]="['/contabilidad/asientos', factura().asientoContableId]">Ver el asiento</a> }
          @else { Asentada. Para ver el asiento hace falta el permiso de leer el libro. }
          @if (factura().anulacionSinAsentar) { <small>La anulación todavía no tiene su contra-asiento.</small> }
        </dd>
      </dl>
    </ap-cajon-lateral>
  `,
  styleUrl: '../asientos/enlace.css',
  styles: `
    dl { display: grid; grid-template-columns: auto minmax(0, 1fr); gap: var(--s3) var(--s4); align-items: baseline; margin: 0; }
    dt { color: var(--text-2); font: var(--t-etiqueta); }
    dd { margin: 0; overflow-wrap: anywhere; }
    small { display: block; margin-top: var(--s1); color: var(--text-2); font: var(--t-cuerpo-chico); }
  `,
})
export class AsientoDeFactura {
  readonly factura = input.required<FacturaDeProveedor>()
  readonly cerrada = output<void>()
  private readonly sesion = inject(Sesion)
  protected readonly leeElLibro = computed(() => this.sesion.puede('CONTABILIDAD_LIBRO_LEER'))
  protected readonly estado = computed(() => textosContabilidad.compras.estadosFactura[this.factura().estado])
  protected readonly dia = formatearDia
}

import { ChangeDetectionStrategy, Component, computed, input, output } from '@angular/core'
import { CajonLateral } from '@aportaya/ui/cajon-lateral/cajon-lateral'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { EstadoDePantalla } from '@aportaya/ui/estado-de-pantalla/estado-de-pantalla'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { formatearMonto } from '@aportaya/ui/monto/formatear'
import { Monto } from '@aportaya/ui/monto/monto'
import { movimientosDe, type MovimientoDeDocumento, type TipoDeMovimiento } from '../dominio/cu210-anulaciones'
import { ANULACION_SIN_ASENTAR } from '../dominio/contrato-erp'
import { textosContabilidad } from '../textos'
import { AnularDocumento } from './anular-documento'

const TEXTOS = {
  PAGO: { nombre: 'Pago', cargando: 'Cargando los pagos', vacio: 'Todavía no se pagó', explicacion: 'Cuando Tesorería registre un pago, aparece acá con su comprobante.' },
  COBRO: { nombre: 'Cobro', cargando: 'Cargando los cobros', vacio: 'Todavía no se cobró', explicacion: 'Cuando Tesorería registre un cobro, aparece acá.' },
} as const

/** CU-103, CU-104 y CU-210 · Los pagos de una factura o los cobros de una cuenta, con los anulados: no desaparecen, dejan de contar. */
@Component({
  selector: 'ap-movimientos-de-documento',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AnularDocumento, CajonLateral, ChipEstado, EstadoDePantalla, Fecha, Monto],
  template: `
    <ap-cajon-lateral [titulo]="titulo()" [abierto]="true" (cerrado)="cerrada.emit()">
      <ap-estado-de-pantalla [recurso]="movimientos" [vacio]="vacio" [mensajeVacio]="textos().vacio" [explicacionVacio]="textos().explicacion" [etiquetaDeCarga]="textos().cargando" (reintentar)="movimientos.reload()">
        <ul>
          @for (p of lista(); track p.id) {
            <li>
              <div class="linea">
                <strong><ap-monto [monto]="p.monto.monto" [moneda]="p.monto.moneda" [etiqueta]="'Monto del ' + textos().nombre.toLowerCase()" /></strong>
                <ap-chip-estado [tono]="p.estado === 'VIGENTE' ? 'ok' : p.estado === 'ANULADO' ? 'error' : 'aviso'">{{ t.estadosDeMovimiento[p.estado] }}</ap-chip-estado>
              </div>
              <p><ap-fecha [iso]="p.fecha" /></p>
              <p>{{ t.formas[p.forma] ?? p.forma }}@if (tipo() === 'PAGO') { · {{ p.numero ?? 'sin número' }} }</p>
              @if (!p.asentado && p.estado !== 'ANULADO') { <p>Sin asentar</p> }
              @if (p.porReemplazar) { <p>Se cargó con un dato equivocado: falta volver a registrarlo con los datos correctos. El dinero ya salió.</p> }
              @if (reemplazadoPor(p); as anulado) { <p>Corrige al pago anulado del <ap-fecha [iso]="anulado.fecha" /> por {{ importe(anulado) }}.</p> }
              @if (p.anulacionSinAsentar) { <p>{{ ANULACION_SIN_ASENTAR }}</p> }
              @if (p.estado === 'VIGENTE') {
                <ap-anular-documento [tipo]="tipo()" [documentoId]="p.id" [nombre]="textos().nombre + ' de ' + importe(p)" [registradoPorLaSesion]="p.registradoPorLaSesion" (pedida)="alPedir()" />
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
export class MovimientosDeDocumento {
  protected readonly t = textosContabilidad.anulaciones
  protected readonly ANULACION_SIN_ASENTAR = ANULACION_SIN_ASENTAR
  readonly tipo = input.required<TipoDeMovimiento>()
  /** La factura de los pagos o la cuenta de los cobros. */
  readonly documentoId = input.required<string>()
  readonly titulo = input.required<string>()
  readonly cerrada = output<void>()
  /** Se pidió anular uno: la lista que está detrás puede haber cambiado. */
  readonly pedida = output<void>()
  protected readonly textos = computed(() => TEXTOS[this.tipo()])
  protected readonly movimientos = movimientosDe(this.tipo, this.documentoId)
  protected readonly vacio = (d: MovimientoDeDocumento[]) => d.length === 0
  protected readonly lista = () => (this.movimientos.hasValue() ? this.movimientos.value() : [])
  protected readonly reemplazadoPor = (p: MovimientoDeDocumento) => this.lista().find((o) => o.id === p.reemplazaA)
  protected readonly importe = (p: MovimientoDeDocumento) => formatearMonto(p.monto)

  protected alPedir(): void {
    this.movimientos.reload()
    this.pedida.emit()
  }
}

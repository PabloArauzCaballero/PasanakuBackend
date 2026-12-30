import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core'
import { AccionesDeFila } from '@aportaya/ui/acciones-de-fila/acciones-de-fila'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import { formatearDia } from '@aportaya/ui/fecha/fecha'
import { Icono } from '@aportaya/ui/icono/icono'
import { Monto } from '@aportaya/ui/monto/monto'
import type { Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { Sesion } from '../../../nucleo/sesion'
import { textoDeImporte } from '../dominio/contrato-erp'
import { admiteAnulacion, cargadorDeFacturas, esperaAprobacion, facturaSinAsentar, motivoParaNoPagar, PAGOS_SIN_HABILITAR, vencida, type FacturaDeProveedor } from '../dominio/cu103-facturas'
import { crearListadoPorCursor, filtroInicialDeLaUrl, opcionesDe } from '../listado/listado-por-cursor'
import { TablaPorCursor } from '../listado/tabla-por-cursor'
import { ArchivosDeFactura } from './archivos-de-factura'
import { AsientoDeFactura } from './asiento-de-factura'
import { AnularDocumento } from '../anulaciones/anular-documento'
import { MovimientosDeDocumento } from '../anulaciones/movimientos-de-documento'
import { APROBAR_COMPRA_GRANDE } from '../dominio/cu211-tope'
import { AprobarFactura } from './aprobar-factura'
import { FichaDeFactura } from './ficha-de-factura'
import { textosContabilidad } from '../textos'

const t = textosContabilidad.compras
const hoy = () => new Date().toISOString()

const COLUMNAS: Columna<FacturaDeProveedor>[] = [
  { clave: 'numeroFactura', titulo: 'Número', mono: true },
  { clave: 'terceroRazonSocial', titulo: 'Proveedor' },
  { clave: 'fechaVencimiento', titulo: 'Vence' },
  { clave: 'monto', titulo: 'Monto', numerica: true },
  { clave: 'saldoPendiente', titulo: 'Saldo pendiente', numerica: true },
  { clave: 'estado', titulo: 'Estado' },
]

const EXPORTABLES = [
  { clave: 'numeroFactura', titulo: 'Número' },
  { clave: 'proveedor', titulo: 'Proveedor', valor: (f: FacturaDeProveedor) => f.terceroRazonSocial },
  { clave: 'fechaEmision', titulo: 'Emitida' },
  { clave: 'fechaVencimiento', titulo: 'Vence' },
  { clave: 'monto', titulo: 'Monto', valor: (f: FacturaDeProveedor) => textoDeImporte(f.monto) },
  { clave: 'iva', titulo: 'IVA declarado', valor: (f: FacturaDeProveedor) => (f.ivaDeclarado ? textoDeImporte(f.ivaDeclarado) : '') },
  { clave: 'pagado', titulo: 'Pagado', valor: (f: FacturaDeProveedor) => textoDeImporte(f.montoPagado) },
  { clave: 'saldoPendiente', titulo: 'Saldo pendiente', valor: (f: FacturaDeProveedor) => textoDeImporte(f.saldoPendiente) },
  { clave: 'estado', titulo: 'Estado', valor: (f: FacturaDeProveedor) => t.estadosFactura[f.estado] },
  { clave: 'libro', titulo: 'Libro', valor: (f: FacturaDeProveedor) => facturaSinAsentar(f) ?? '' },
]

/**
 * CU-103 · Cuentas por pagar, por cursor del servidor. El estado viaja como `estados`; lo demás filtra la página cargada.
 *
 * **Registrar ≠ pagar.** La acción de fila «Registrar el pago» aparece solo si la sesión tiene `CONTABILIDAD_ERP_PAGAR`
 * y **no** fue esta cuenta la que aprobó la factura (`R-CTB-05`); si no, queda el motivo escrito. Una factura emitida
 * no se edita ni se borra (append-only, regla 91.1.3): no hay Editar ni Eliminar. Tras el pago, la lista se recarga.
 */
@Component({
  selector: 'ap-tabla-de-facturas',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AccionesDeFila, ArchivosDeFactura, AsientoDeFactura, Alerta, AnularDocumento, AprobarFactura, MovimientosDeDocumento, ChipEstado, ErrorDeEnvio, Icono, Monto, TablaPorCursor, FichaDeFactura],
  template: `
    @if (pagada(); as numero) { <ap-alerta tono="ok" titulo="Pago registrado">El pago de la factura {{ numero }} quedó registrado. La lista ya muestra el saldo nuevo.</ap-alerta> }
    @if (aprobada(); as numero) { <ap-alerta tono="ok" titulo="Factura aprobada">{{ numero }}</ap-alerta> }
    @if (porAnular(); as texto) { <ap-alerta tono="aviso" titulo="Anulación pedida">{{ texto }}</ap-alerta> }
    <ap-error-de-envio [error]="errorDeEnvio()" />
    <ap-tabla-por-cursor densidad="compacta" [titulo]="t.facturas" explicacionVacio="No hay facturas de compra cargadas. Registrá la primera desde una orden recibida y aparece acá." [columnas]="COLUMNAS" [listado]="listado" [identidad]="identidad" [exportables]="EXPORTABLES" nombreDeRegistros="facturas" [textoVacio]="t.enCeroFacturas" ayudaDeBusqueda="Busca por número o proveedor en la página cargada: el servidor no busca por texto.">
      <ng-template #celda let-f let-columna="columna">
        @switch (columna.clave) {
          @case ('fechaVencimiento') {
            <span class="vence"><time [attr.datetime]="f.fechaVencimiento">{{ dia(f.fechaVencimiento) }}</time>@if (esVencida(f)) { <ap-chip-estado tono="error" icono="reloj">Vencida</ap-chip-estado> }</span>
          }
          @case ('monto') { <ap-monto [monto]="f.monto.monto" [moneda]="f.monto.moneda" etiqueta="Monto de la factura" />@if (f.ivaDeclarado; as iva) { <small class="nota">IVA <ap-monto [monto]="iva.monto" [moneda]="iva.moneda" etiqueta="IVA que dice la factura" /></small> } }
          @case ('saldoPendiente') { <ap-monto [monto]="f.saldoPendiente.monto" [moneda]="f.saldoPendiente.moneda" [etiqueta]="t.saldoPendiente" /> }
          @case ('estado') { <ap-chip-estado [tono]="f.estado === 'PAGADA' ? 'ok' : f.estado === 'ANULADA' ? 'error' : 'aviso'">{{ etiqueta(f) }}</ap-chip-estado>@if (sinAsentar(f); as texto) { <small class="nota">{{ texto }}</small> } }
          @default { <span class="texto">{{ f[columna.clave] }}@if (columna.clave === 'terceroRazonSocial' && f.sinAsignar && f.estado !== 'ANULADA') { <small class="nota">Gasto sin asignar</small> }@if (columna.clave === 'terceroRazonSocial' && f.pagoPorReemplazar) { <small class="nota">Falta volver a cargar un pago</small> }</span> }
        }
      </ng-template>
      <ng-template #acciones let-f>
        @if (muestraAprobar(f)) {
          <ap-aprobar-factura [factura]="f" (aprobada)="alAprobar(f, $event)" (fallo)="errorDeEnvio.set($event)" />
        } @else if (motivo(f); as porQueNo) {
          <span class="motivo">{{ porQueNo }}</span>
        } @else {
          <ap-acciones-de-fila [fila]="'Factura ' + f.numeroFactura">
            <button type="button" apAccionDeFila [attr.aria-label]="t.pagar + ' de la factura ' + f.numeroFactura" (click)="elegida.set(f)"><ap-icono nombre="billetera" tamano="s4" /><span>{{ t.pagar }}</span></button>
          </ap-acciones-de-fila>
        }
        <div class="otras">
          <ap-acciones-de-fila [fila]="'Factura ' + f.numeroFactura" [ver]="true" textoVer="Ficha" (verPulsado)="conAsiento.set(f)" />
          <ap-acciones-de-fila [fila]="'Factura ' + f.numeroFactura" [ver]="true" textoVer="Archivos" (verPulsado)="conArchivos.set(f)" />
          @if (f.estado !== 'REGISTRADA' && f.pagoHabilitado !== false) {
            <ap-acciones-de-fila [fila]="'Factura ' + f.numeroFactura" [ver]="true" textoVer="Pagos" (verPulsado)="conPagos.set(f)" />
          }
          @if (anulable(f)) { <ap-anular-documento tipo="FACTURA" [documentoId]="f.facturaProveedorId" [nombre]="'Factura ' + f.numeroFactura" (pedida)="alPedirAnulacion(f)" /> }
        </div>
      </ng-template>
    </ap-tabla-por-cursor>

    @if (conPagos(); as f) { <ap-movimientos-de-documento tipo="PAGO" [documentoId]="f.facturaProveedorId" [titulo]="'Pagos de la factura ' + f.numeroFactura" (pedida)="listado.recargar()" (cerrada)="conPagos.set(null)" /> }
    @if (conArchivos(); as f) { <ap-archivos-de-factura [factura]="f" (cerrada)="conArchivos.set(null)" /> }
    @if (conAsiento(); as f) { <ap-asiento-de-factura [factura]="f" (cerrada)="conAsiento.set(null)" /> }
    @if (elegida(); as f) {
      <ap-ficha-de-factura [factura]="f" (pagada)="alPagar(f)" (cerrada)="elegida.set(null)" />
    }
  `,
  styles: `
    /* Los textos largos se parten en la celda: así la tabla entra en su marco y la columna fija de acciones no tapa un importe. */
    .texto { display: inline-block; min-width: 3.5rem; white-space: normal; overflow-wrap: anywhere; }
    :host { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); min-width: 0; }
    .vence { display: inline-flex; min-width: 3rem; flex-wrap: wrap; align-items: center; gap: var(--s2); }
    :host ap-chip-estado { white-space: normal; } /* El estado largo se parte: en tablet lo tapaban las acciones. */
    .nota { display: block; margin-top: var(--s1); color: var(--text-2); white-space: normal; font: var(--t-cuerpo-chico); }
    .otras { display: flex; flex-wrap: wrap; gap: var(--s1); margin-top: var(--s1); }
    .motivo { display: block; min-width: 6.5rem; max-width: 13rem; color: var(--text-2); white-space: normal; overflow-wrap: anywhere; font: var(--t-cuerpo-chico); }
  `,
})
export class TablaDeFacturas {
  protected readonly t = t
  protected readonly COLUMNAS = COLUMNAS
  protected readonly EXPORTABLES = EXPORTABLES
  protected readonly identidad = (f: FacturaDeProveedor) => f.facturaProveedorId
  protected readonly etiqueta = (f: FacturaDeProveedor) => t.estadosFactura[f.estado]
  protected readonly esVencida = (f: FacturaDeProveedor) => vencida(f, hoy())
  protected readonly elegida = signal<FacturaDeProveedor | null>(null)
  protected readonly pagada = signal<string | null>(null)
  private readonly sesion = inject(Sesion)
  protected readonly puedePagar = computed(() => this.sesion.puede('CONTABILIDAD_ERP_PAGAR'))
  protected readonly puedeAprobar = computed(() => this.sesion.puede('CONTABILIDAD_ERP_CUENTAS_POR_PAGAR'))
  protected readonly muestraAprobar = (f: FacturaDeProveedor) => esperaAprobacion(f) && (this.puedeAprobar() || this.sesion.puede(APROBAR_COMPRA_GRANDE))
  protected readonly dia = formatearDia // Un vencimiento es un día, sin zona.
  protected readonly anulable = admiteAnulacion
  protected readonly sinAsentar = facturaSinAsentar
  protected readonly pagosHabilitados = computed(() => this.listado.filas().every((f) => f.pagoHabilitado !== false))
  protected readonly conPagos = signal<FacturaDeProveedor | null>(null)
  protected readonly conArchivos = signal<FacturaDeProveedor | null>(null)
  protected readonly conAsiento = signal<FacturaDeProveedor | null>(null)
  protected readonly porAnular = signal<string | null>(null)
  protected readonly aprobada = signal<string | null>(null)
  protected readonly errorDeEnvio = signal<ErrorTraducido | null>(null)
  protected readonly motivo = (f: FacturaDeProveedor): string | null => motivoParaNoPagar(f, this.puedePagar())
  private readonly estados = opcionesDe(t.estadosFactura).filter((o) => this.puedeAprobar() || !['REGISTRADA', 'ANULADA'].includes(o.valor)) // El servidor no se las da a quien solo paga.
  protected readonly listado = crearListadoPorCursor<FacturaDeProveedor>({
    cargador: cargadorDeFacturas(),
    camposDeBusqueda: ['numeroFactura', 'terceroRazonSocial'],
    servidor: { nombre: 'estado', etiqueta: 'Estado de la factura', opciones: this.estados, inicial: filtroInicialDeLaUrl(this.estados) },
    filtros: [
      { nombre: 'proveedor', etiqueta: 'Proveedor', valor: (f) => f.terceroRazonSocial },
      { nombre: 'vencimiento', etiqueta: 'Vencimiento', valor: (f) => (vencida(f, hoy()) ? 'VENCIDA' : f.estado === 'ANULADA' ? '' : 'AL_DIA'), opciones: [{ valor: 'VENCIDA', texto: 'Vencida con saldo' }, { valor: 'AL_DIA', texto: 'Al día' }] },
    ],
    textosDeError: textosContabilidad.erroresDeListado,
  })

  protected alPedirAnulacion(f: FacturaDeProveedor): void {
    this.porAnular.set(textosContabilidad.anulaciones.pedida(`la factura ${f.numeroFactura}`))
    this.listado.recargar()
  }

  protected alAprobar(f: FacturaDeProveedor, faltaOtra: boolean): void {
    this.errorDeEnvio.set(null)
    this.pagada.set(null)
    this.aprobada.set(`La factura ${f.numeroFactura} ` + (faltaOtra ? 'tiene tu aprobación. Por su importe, falta la de otra persona.' : this.pagosHabilitados() ? 'ya se puede pagar. La tiene que pagar otra persona.' : `quedó aprobada. ${PAGOS_SIN_HABILITAR}`))
    this.listado.recargar()
  }

  protected alPagar(f: FacturaDeProveedor): void {
    this.aprobada.set(null)
    this.pagada.set(f.numeroFactura)
    this.listado.recargar()
  }
}

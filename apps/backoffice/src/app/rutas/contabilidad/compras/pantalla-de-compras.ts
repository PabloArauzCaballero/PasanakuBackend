import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { Pestanas, type Pestana } from '@aportaya/ui/pestanas/pestanas'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { Sesion } from '../../../nucleo/sesion'
import { TablaDeAnulaciones } from '../anulaciones/tabla-de-anulaciones'
import { TablaDeOrdenes } from './tabla-de-ordenes'
import { TablaDeProveedores } from './tabla-de-proveedores'
import { TablaDeFacturas } from './tabla-de-facturas'
import { TablaDeDocumentosSinAutor } from './tabla-de-documentos-sin-autor'
import { TopeDeCompraVigente } from './tope-de-compra'
import { APROBAR_COMPRA_GRANDE } from '../dominio/cu211-tope'
import { textosContabilidad } from '../textos'

const [COMPRAS, POR_PAGAR, PAGAR, GRANDE] = ['CONTABILIDAD_ERP_COMPRAS', 'CONTABILIDAD_ERP_CUENTAS_POR_PAGAR', 'CONTABILIDAD_ERP_PAGAR', APROBAR_COMPRA_GRANDE] as const

/** Cada pestaña pide lo mismo que el servidor para leer su lista: así nadie abre una que solo le devuelve un rechazo. */
const PESTANAS: readonly (Pestana & { requiere: readonly string[] })[] = [
  { valor: 'proveedores', texto: 'Proveedores', requiere: [COMPRAS, POR_PAGAR] },
  { valor: 'ordenes', texto: 'Órdenes de compra', requiere: [COMPRAS, POR_PAGAR] },
  { valor: 'facturas', texto: 'Facturas de proveedor', requiere: [POR_PAGAR, PAGAR, GRANDE] },
  { valor: 'anulaciones', texto: 'Anulaciones', requiere: [POR_PAGAR, PAGAR] },
  { valor: 'sin-autor', texto: 'Por reconfirmar', requiere: [COMPRAS, POR_PAGAR] },
  { valor: 'tope', texto: 'Compras grandes', requiere: [COMPRAS, POR_PAGAR, PAGAR, GRANDE] },
]

/**
 * CU-102 y CU-103 en una sola ruta (`contabilidad/compras`, como la fija
 * `docs/Flujo de pantallas · backoffice administrador` §5): primero la orden autorizada,
 * después la factura que de ella nace. Cada una es un organismo con su propio archivo.
 *
 * **Por qué pestañas y no las dos tablas una debajo de la otra.** Es una sola tarjeta de trabajo (regla del cliente:
 * pestañas donde cabe una) y hay un solo listado montado por vez: una sola barra de filtros y una sola paginación
 * en el DOM, sin landmarks repetidos.
 */
@Component({
  selector: 'ap-pantalla-de-compras',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, CabeceraDePagina, Pestanas, TablaDeOrdenes, TablaDeProveedores, TablaDeFacturas, TablaDeAnulaciones, TablaDeDocumentosSinAutor, TopeDeCompraVigente],
  template: `
    <section class="pantalla">
      <ap-cabecera-de-pagina eyebrow="Contabilidad" [titulo]="t.titulo" [descripcion]="t.proposito" />
      <ap-alerta tono="info" titulo="Registrar no es pagar">{{ t.segregacionGeneral }}</ap-alerta>
      <ap-pestanas etiqueta="Compras y cuentas por pagar" [pestanas]="pestanas" [(elegida)]="pestana" />
      <div role="tabpanel" [id]="'panel-' + pestana()" [attr.aria-labelledby]="'pestana-' + pestana()">
        @if (pestana() === 'ordenes') {
          <ap-tabla-de-ordenes />
        } @else if (pestana() === 'proveedores') {
          <ap-tabla-de-proveedores />
        } @else if (pestana() === 'anulaciones') {
          <ap-tabla-de-anulaciones />
        } @else if (pestana() === 'sin-autor') {
          <ap-tabla-de-documentos-sin-autor />
        } @else if (pestana() === 'tope') {
          <ap-tope-de-compra />
        } @else {
          <ap-tabla-de-facturas />
        }
      </div>
    </section>
  `,
  styles: `
    .pantalla { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); min-width: 0; }
    [role='tabpanel'] { min-width: 0; }
  `,
})
export class PantallaDeCompras {
  constructor() {
    inject(ExplicadorDeVista).fijar(this.t.proposito)
  }

  protected readonly t = textosContabilidad.compras
  private readonly sesion = inject(Sesion)
  protected readonly pestanas = PESTANAS.filter((p) => p.requiere.some((permiso) => this.sesion.puede(permiso)))
  protected readonly pestana = signal(this.pestanas.find((p) => p.valor !== 'proveedores')?.valor ?? 'ordenes')
}

import { httpResource } from '@angular/common/http'
import { ChangeDetectionStrategy, Component, computed, signal } from '@angular/core'
import type { PaginaDeVentasDelSocio } from 'clientes/angular/publicidad'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { EstadoDePantalla } from '@aportaya/ui/estado-de-pantalla/estado-de-pantalla'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { Monto } from '@aportaya/ui/monto/monto'
import { NotaDeVista } from '@aportaya/ui/nota-de-vista/nota-de-vista'
import { SelectorSegmentado, type Segmento } from '@aportaya/ui/selector-segmentado/selector-segmentado'
import { TablaDeDatos, type Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import { crearMasPorCursor } from '../../nucleo/mas-por-cursor'
import type { Plano } from '../../nucleo/plano'
import { crearUrlDelSocio } from '../../nucleo/url-del-socio'
import { ESTADO_DE_VENTA, LIMITE_DE_LISTA, rotuloDe } from '../comun/estados'
import { ErrorDeLectura } from '../comun/error-de-lectura'
import { VerMas } from '../comun/ver-mas'

type Pagina = Plano<PaginaDeVentasDelSocio>
type Venta = Pagina['items'][number]

const FILTROS: Segmento[] = [
  { valor: '', texto: 'Todas' },
  { valor: 'RETENIDA', texto: 'Retenidas' },
  { valor: 'ENTREGA_CONFIRMADA', texto: 'Entregadas' },
  { valor: 'PAGADA', texto: 'Liberadas' },
  { valor: 'CANCELADA', texto: 'Canceladas' },
]

/**
 * CU-148 · las ventas del negocio por estado. Los importes llegan como cadena decimal con su moneda y se pintan con el
 * componente de dinero (`ap-monto`); acá no se suma nada: el saldo sale del mayor y se ve en Billetera (91.1.5).
 * ATENCIÓN no llega (guarda y menú); si llegara, el 403 AP-CU148-01 se explica sin filtrar si el recurso existe.
 */
@Component({
  selector: 'ap-vista-de-ventas',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [CabeceraDePagina, ChipEstado, EstadoDePantalla, Fecha, Monto, NotaDeVista, SelectorSegmentado, TablaDeDatos, VerMas, ErrorDeLectura],
  template: `
    <ap-cabecera-de-pagina eyebrow="Negocio" titulo="Ventas" descripcion="Cada compra de tus clientes y en qué punto está su dinero." />
    <ap-selector-segmentado etiqueta="Mostrar ventas" [segmentos]="filtros" [(elegido)]="estado" />
    <ap-estado-de-pantalla [recurso]="ventas" [vacio]="sinVentas" [motivoVacio]="estado() ? 'porFiltro' : 'sinDatos'" [mensajeVacio]="mensajeVacio()" etiquetaDeCarga="Cargando las ventas" (reintentar)="ventas.reload()">
      <ng-template #plantillaError let-e><ap-error-de-lectura [error]="e" (reintentar)="ventas.reload()" /></ng-template>
      <ap-tabla-de-datos titulo="Ventas del negocio" [tituloVisible]="false" [columnas]="columnas" [filas]="filas()" [identidad]="porId" [cabecera]="true" textoRegistros="Ventas">
        <ng-template #celda let-v let-c="columna">
          @switch (c.clave) {
            @case ('creadaEn') { <ap-fecha [iso]="v.creadaEn" /> }
            @case ('estado') { <ap-chip-estado [tono]="rotulo(v.estado).tono" [icono]="rotulo(v.estado).icono">{{ rotulo(v.estado).texto }}</ap-chip-estado> }
            @case ('monto') { <ap-monto [monto]="v.monto.monto" [moneda]="v.monto.moneda" /> }
            @case ('comprador') { {{ v.comprador || 'Cliente' }} }
            @default { <span class="ajusta">{{ v[c.clave] }}</span> }
          }
        </ng-template>
      </ap-tabla-de-datos>
      <ap-ver-mas texto="Ver más ventas" [hayMas]="mas.hayMas()" [cargando]="mas.cargando()" [error]="mas.error()" (pedir)="mas.cargar()" />
      <ap-nota-de-vista etiqueta="Qué significa cada estado">«Pago retenido»: el cliente pagó y el dinero se libera cuando confirma la entrega. «Liberada»: ya está en tu billetera.</ap-nota-de-vista>
    </ap-estado-de-pantalla>
  `,
  styles: `:host { display: grid; gap: var(--s4); }
    /* Un título válido sin espacios (hasta 120 caracteres) se parte en la celda en vez de ensanchar la página (R0-637 H3). */
    .ajusta { overflow-wrap: anywhere; min-width: 0; }
    ap-selector-segmentado { max-width: 100%; overflow-x: auto; }`,
})
export class VistaDeVentas {
  private readonly url = crearUrlDelSocio()
  protected readonly filtros = FILTROS
  protected readonly estado = signal('')
  readonly ventas = httpResource<Pagina>(() => this.url('/ventas', { estado: this.estado(), limite: LIMITE_DE_LISTA }))
  protected readonly mas = crearMasPorCursor<Venta>(this.ventas, (cursor) => this.url('/ventas', { estado: this.estado(), limite: LIMITE_DE_LISTA, cursor }))
  protected readonly filas = this.mas.items
  protected readonly sinVentas = (p: Pagina): boolean => p.items.length === 0
  protected readonly porId = (v: Venta): string => v.compraId
  protected readonly rotulo = (e: string) => rotuloDe(ESTADO_DE_VENTA, e)
  protected readonly mensajeVacio = computed(() =>
    this.estado()
      ? 'No hay ventas en este estado. Elegí «Todas» para ver el resto.'
      : 'Todavía no tenés ventas. Cuando publiques productos y un cliente compre, la vas a ver acá con el estado de su dinero.',
  )
  protected readonly columnas: Columna<Venta>[] = [
    { clave: 'creadaEn', titulo: 'Fecha' },
    { clave: 'titulo', titulo: 'Producto' },
    { clave: 'comprador', titulo: 'Cliente' },
    { clave: 'estado', titulo: 'Estado' },
    { clave: 'monto', titulo: 'Monto', numerica: true },
  ]
}

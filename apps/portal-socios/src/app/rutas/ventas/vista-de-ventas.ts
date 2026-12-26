import { httpResource } from '@angular/common/http'
import { ChangeDetectionStrategy, Component, computed, signal, inject } from '@angular/core'
import type { PaginaDeVentasDelSocio, VentaDelSocio } from 'clientes/angular/publicidad'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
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
import { ESTADO_DE_VENTA, PAGO_REVERTIDO, LIMITE_DE_LISTA, rotuloDe } from '../comun/estados'
import { ErrorDeLectura } from '../comun/error-de-lectura'
import { VerMas } from '../comun/ver-mas'
import { SocioActivo } from '../../nucleo/socio-activo'
import { ConfirmacionDeEntrega, type EntregaConfirmada } from './confirmacion-de-entrega'
import { seEntrega, vencida, type Venta } from './dominio/entrega'

type Pagina = Plano<PaginaDeVentasDelSocio>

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
 * Una venta retenida se confirma acá con el código de quien compró (CU-167): sin eso el negocio no cobra.
 * ATENCIÓN no llega (guarda y menú); si llegara, el 403 AP-CU148-01 se explica sin filtrar si el recurso existe.
 */
@Component({
  selector: 'ap-vista-de-ventas',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, CabeceraDePagina, ChipEstado, ConfirmacionDeEntrega, EstadoDePantalla, Fecha, Monto, NotaDeVista, SelectorSegmentado, TablaDeDatos, VerMas, ErrorDeLectura],
  template: `
    <ap-cabecera-de-pagina eyebrow="Negocio" titulo="Ventas" descripcion="Cada compra de tus clientes y en qué punto está su dinero." />
    <ap-selector-segmentado etiqueta="Mostrar ventas" [segmentos]="filtros" [(elegido)]="estado" />
    @if (aviso(); as a) { <ap-alerta [tono]="a.tono">{{ a.texto }}</ap-alerta> }
    <ap-estado-de-pantalla [recurso]="ventas" [vacio]="sinVentas" [motivoVacio]="estado() ? 'porFiltro' : 'sinDatos'" [mensajeVacio]="mensajeVacio()" etiquetaDeCarga="Cargando las ventas" (reintentar)="ventas.reload()">
      <ng-template #plantillaError let-e><ap-error-de-lectura [error]="e" (reintentar)="ventas.reload()" /></ng-template>
      <ap-tabla-de-datos titulo="Ventas del negocio" [tituloVisible]="false" [columnas]="columnas" [filas]="filas()" [identidad]="porId" [cabecera]="true" textoRegistros="Ventas">
        <ng-template #celda let-v let-c="columna">
          @switch (c.clave) {
            @case ('creadaEn') { <ap-fecha [iso]="v.creadaEn" /> }
            @case ('titulo') { <span class="pila"><span class="ajusta">{{ v.titulo }}</span> @if (v.sucursal) { <span class="sub">Retira en {{ v.sucursal }}</span> }</span> }
            @case ('estado') {
              <span class="pila">@let r = rotulo(v);
              <ap-chip-estado [tono]="r.tono" [icono]="r.icono">{{ r.texto }}</ap-chip-estado>
              @if (v.pagoRevertidoEn) { <span class="sub">Se descontó de tu billetera el <ap-fecha [iso]="v.pagoRevertidoEn" />. La entrega sigue registrada.</span> }
              @else if (vencida(v)) { <span class="sub">Venció el plazo: el dinero vuelve al cliente.</span> }
              @else if (seEntrega(v) && v.venceEn) { <span class="sub">Entregá antes del <ap-fecha [iso]="v.venceEn" /></span> }
              @else if (v.estado === 'ENTREGA_CONFIRMADA') { <span class="sub">El pago se está completando.</span> }
              @if (entrega() && seEntrega(v)) { <ap-boton tamano="sm" variante="primario" icono="entrega" (pulsado)="entregar(v)">Confirmar entrega<span class="oculto"> de {{ v.titulo }}</span></ap-boton> }</span>
            }
            @case ('monto') { <ap-monto [monto]="v.monto.monto" [moneda]="v.monto.moneda" /> }
            @case ('comprador') { {{ v.comprador || 'Cliente' }} }
            @default { <span class="ajusta">{{ v[c.clave] }}</span> }
          }
        </ng-template>
      </ap-tabla-de-datos>
      <ap-ver-mas texto="Ver más ventas" [hayMas]="mas.hayMas()" [cargando]="mas.cargando()" [error]="mas.error()" (pedir)="mas.cargar()" />
      <ap-nota-de-vista etiqueta="Qué significa cada estado">«Pago retenido»: el cliente pagó y el dinero se libera cuando confirmás la entrega con su código; si vence el plazo, vuelve al cliente. «Liberada»: ya está en tu billetera. «Pago revertido»: ese pago se devolvió al cliente después de la entrega.</ap-nota-de-vista>
    </ap-estado-de-pantalla>
    <ap-confirmacion-de-entrega [venta]="elegida()" [(abierto)]="confirmando" (confirmada)="alConfirmar($event)" />
  `,
  styles: `:host { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); }
    /* Un título válido sin espacios (hasta 120 caracteres) se parte en la celda en vez de ensanchar la página (R0-637 H3). */
    .ajusta { overflow-wrap: anywhere; min-width: 0; }
    .pila { display: grid; justify-items: start; text-align: start; gap: var(--s1); min-width: 0; }
    .sub { font: var(--t-ayuda); color: var(--text-3); }
    .oculto { position: absolute; width: var(--borde-fino); height: var(--borde-fino); overflow: hidden; clip: rect(0 0 0 0); white-space: nowrap; }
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
  protected readonly rotulo = (v: Plano<VentaDelSocio>) => (v.pagoRevertidoEn ? PAGO_REVERTIDO : rotuloDe(ESTADO_DE_VENTA, v.estado))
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
  protected readonly seEntrega = seEntrega
  private readonly socio = inject(SocioActivo)
  /** Ver las ventas y confirmar entregas son permisos distintos (CU-167). */
  protected readonly entrega = computed(() => this.socio.tiene('VENTAS_ENTREGAR'))
  protected readonly vencida = vencida
  protected readonly elegida = signal<Venta | null>(null)
  protected readonly confirmando = signal(false)
  protected readonly aviso = signal<{ tono: 'ok' | 'info'; texto: string } | null>(null)

  protected entregar(v: Venta): void {
    this.aviso.set(null)
    this.elegida.set(v)
    this.confirmando.set(true)
  }

  protected alConfirmar({ venta, pagada }: EntregaConfirmada): void {
    this.aviso.set(
      pagada
        ? { tono: 'ok', texto: `Entregaste «${venta.titulo}» y el pago ya está en tu billetera.` }
        : { tono: 'info', texto: `Entregaste «${venta.titulo}». El pago se está completando: lo reintentamos solos, no hace falta repetirlo.` },
    )
    this.ventas.reload()
  }
}

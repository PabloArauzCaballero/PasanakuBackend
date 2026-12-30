import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import type { ColumnaExportable } from '@aportaya/ui/exportar-listado/exportar'
import { crearListado } from '@aportaya/ui/listado/crear-listado'
import { ListadoDeDatos, type CargaDeListado } from '@aportaya/ui/listado/listado'
import type { Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { cargaDe } from '../../sistemas/compartido/carga'
import { filaDeFactura, recursoDeFacturas, situaciones, type FilaDeFactura } from '../dominio/cu114-facturas'
import { textosDeFacturas as t } from './textos-de-facturas'
import { DialogoDeCorreccion, type PedidoDeCorreccion } from './dialogo-de-correccion'

/** CU-114 · Publicidad › Facturas: las emitidas y la corrección de una que no se cobró, entre dos personas. */
@Component({
  selector: 'ap-pantalla-de-facturas',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, CabeceraDePagina, ChipEstado, DialogoDeCorreccion, ListadoDeDatos],
  template: `
    <section class="pantalla">
      <ap-cabecera-de-pagina eyebrow="Publicidad" [titulo]="t.titulo" [descripcion]="t.proposito">
        <ap-boton acciones variante="fantasma" icono="recarga" [deshabilitado]="pagina.isLoading()" (pulsado)="pagina.reload()">Volver a consultar</ap-boton>
      </ap-cabecera-de-pagina>
      @if (apagada()) { <ap-alerta tono="aviso" titulo="Aprobación apagada">{{ t.apagada }}</ap-alerta> }
      @if (aviso(); as texto) { <p class="nota" role="status">{{ texto }}</p> }
      <ap-listado [exportable]="true" [titulo]="t.titulo" [columnas]="columnas" [listado]="listado" [carga]="carga()" ayudaDeBusqueda="Busca por socio o período." [exportables]="exportables" nombreDeRegistros="facturas" [textoVacio]="t.vacio" [explicacionVacio]="t.explicacionVacio" (reintentar)="pagina.reload()">
        <ng-template #celda let-f let-c="columna">
          @switch (c.clave) {
            @case ('textoDeSituacion') { <ap-chip-estado [tono]="tono(f)">{{ f.textoDeSituacion }}</ap-chip-estado> }
            @case ('acciones') {
              @switch (f.situacion) {
                @case ('corregible') { <ap-boton variante="secundario" tamano="sm" (pulsado)="pedido.set({ factura: f, accion: 'pedir' })">Corregir<span class="solo-lector"> la factura de {{ f.razonSocial }} de {{ f.periodo }}</span></ap-boton> }
                @case ('por-resolver') {
                  <span class="dos">
                    @if (!apagada()) { <ap-boton variante="primario" tamano="sm" (pulsado)="pedido.set({ factura: f, accion: 'aprobar' })">Aprobar<span class="solo-lector"> la corrección de {{ f.razonSocial }} de {{ f.periodo }}</span></ap-boton> }
                    <ap-boton variante="fantasma" tamano="sm" (pulsado)="pedido.set({ factura: f, accion: 'rechazar' })">Rechazar<span class="solo-lector"> la corrección de {{ f.razonSocial }} de {{ f.periodo }}</span></ap-boton>
                  </span>
                }
              }
            }
            @default { {{ f[c.clave] }} }
          }
        </ng-template>
      </ap-listado>
      <div class="paginas">
        @if (cursor()) { <ap-boton variante="fantasma" (pulsado)="cursor.set(null)">Volver a las más nuevas</ap-boton> }
        @if (siguiente(); as s) { <ap-boton variante="secundario" (pulsado)="cursor.set(s)">Ver más antiguas</ap-boton> }
      </div>
      @if (pedido(); as p) { <ap-dialogo-de-correccion [pedido]="p" (hecho)="listo($event)" (desactualizada)="pagina.reload()" (cerrado)="pedido.set(null)" /> }
    </section>
  `,
  styles: `:host { display: block; min-width: 0; } .pantalla { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s5); min-width: 0; } .solo-lector { position: absolute; clip-path: inset(50%); overflow: hidden; white-space: nowrap; } .nota { margin: 0; color: var(--text-2); font: var(--t-cuerpo-chico); } ap-listado { grid-template-columns: minmax(0, 1fr); } .dos, .paginas { display: inline-flex; flex-wrap: wrap; gap: var(--s2); }`,
})
export class PantallaDeFacturas {
  constructor() {
    inject(ExplicadorDeVista).fijar(t.proposito)
  }

  protected readonly t = t
  protected readonly cursor = signal<string | null>(null)
  protected readonly pagina = recursoDeFacturas(this.cursor)
  protected readonly pedido = signal<PedidoDeCorreccion | null>(null)
  protected readonly aviso = signal<string | null>(null)
  protected readonly carga = cargaDe(this.pagina) as () => CargaDeListado
  private readonly salida = computed(() => (this.pagina.hasValue() ? this.pagina.value() : undefined))
  protected readonly siguiente = computed(() => this.salida()?.siguiente ?? null)
  private readonly filas = computed(() => this.salida()?.items.map(filaDeFactura) ?? [])
  protected readonly apagada = computed(() => this.salida()?.aprobacionHabilitada === false)
  protected readonly tono = (f: FilaDeFactura) => situaciones[f.situacion].tono
  protected readonly listado = crearListado<FilaDeFactura>({
    filas: this.filas,
    camposDeBusqueda: ['razonSocial', 'periodo'],
    filtros: [{ nombre: 'situacion', etiqueta: 'Situación', valor: (f) => f.textoDeSituacion }],
    porPagina: 20,
    valorParaOrden: (f, clave) => (clave === 'emitida' ? f.emitidaIso : f[clave as keyof FilaDeFactura]) ?? '',
  })
  protected readonly columnas: Columna<FilaDeFactura>[] = [
    { clave: 'razonSocial', titulo: 'Socio', ordenable: true },
    { clave: 'periodo', titulo: 'Período', ordenable: true },
    { clave: 'importe', titulo: 'Importe', numerica: true },
    { clave: 'emitida', titulo: 'Emitida', ordenable: true },
    { clave: 'textoDeSituacion', titulo: 'Situación' },
    { clave: 'acciones' as keyof FilaDeFactura & string, titulo: 'Acciones', fijaDerecha: true },
  ]
  protected readonly exportables: ColumnaExportable<FilaDeFactura>[] = [
    { clave: 'razonSocial', titulo: 'Socio' },
    { clave: 'periodo', titulo: 'Período' },
    { clave: 'importe', titulo: 'Importe' },
    { clave: 'emitida', titulo: 'Emitida' },
    { clave: 'textoDeSituacion', titulo: 'Situación' },
  ]

  protected listo(accion: PedidoDeCorreccion['accion']): void {
    this.pedido.set(null)
    this.aviso.set({ pedir: 'Corrección pedida: la tiene que aprobar otra persona.', aprobar: 'Corrección aprobada.', rechazar: 'Corrección rechazada.' }[accion])
    this.pagina.reload()
  }
}

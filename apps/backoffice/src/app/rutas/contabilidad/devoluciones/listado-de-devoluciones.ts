import { afterNextRender, ChangeDetectionStrategy, Component, computed, type ElementRef, inject, Injector, input, type OnInit, runInInjectionContext, signal, viewChild } from '@angular/core'
import { RouterLink } from '@angular/router'
import { Boton } from '@aportaya/ui/boton/boton'
import { BotonCopiar } from '@aportaya/ui/boton-copiar/boton-copiar'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { EstadoVacio } from '@aportaya/ui/estado-vacio/estado-vacio'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { ListaDeOpciones } from '@aportaya/ui/lista-de-opciones/lista-de-opciones'
import { Monto } from '@aportaya/ui/monto/monto'
import { TablaDeDatos, type Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import { Sesion } from '../../../nucleo/sesion'
import { textosPorAutorizar } from '../../operacion/por-autorizar/textos'
import { diasSinAviso } from '../../cumplimiento/descargos/dominio/sin-aviso'
import { devolucionesDe, type ClaseDeDevolucion, type Devolucion } from '../dominio/cu14-devoluciones'
import { EstadosDePaginas } from '../listado/estados-de-paginas'
import { crearPaginasPorNumero, type PaginasPorNumero } from '../listado/paginas-por-numero'
import { RetirarPedido } from './retirar-pedido'
import { textosDevoluciones } from './textos'

const T = textosDevoluciones
const COLUMNAS: Columna<Devolucion>[] = [
  { clave: 'monto', titulo: T.columnas.importe, numerica: true },
  { clave: 'estado', titulo: T.columnas.estado },
  // Antes de lo que ensancha: en una tablet lo último queda fuera de la vista, y el asiento es a lo que se viene.
  { clave: 'enlaces', titulo: T.columnas.libro },
  { clave: 'pedidaEn', titulo: T.columnas.pedidaEn },
  { clave: 'motivo', titulo: T.columnas.motivo },
  { clave: 'pidio', titulo: T.columnas.quienes },
]

/** Una de las dos clases, con su propia carga: si su servicio no contesta, la otra se sigue viendo. Solo muestra. */
@Component({
  selector: 'ap-listado-de-devoluciones',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Boton, BotonCopiar, ChipEstado, EstadosDePaginas, EstadoVacio, Fecha, ListaDeOpciones, Monto, RetirarPedido, RouterLink, TablaDeDatos],
  template: `
    <header><h2>{{ c().titulo }}</h2><p>{{ c().explica }}</p></header>
    <p #resultado class="listo" role="status" tabindex="-1">{{ aviso() }}</p>
    <ap-lista-de-opciones [etiqueta]="t.estado" [opciones]="opciones()" [textoVacio]="t.todos" [(valor)]="estado" />
    @if (paginas; as p) {
      <ap-estados-de-paginas [titulo]="c().titulo" [paginas]="p" [textoCargando]="c().cargando" [textoError]="c().error" [textoDenegado]="t.denegado">
        <ap-tabla-de-datos [titulo]="c().titulo" [tituloVisible]="false" [columnas]="columnas" [filas]="p.filas()" [identidad]="identidad">
          <ng-template #celda let-d let-columna="columna">
            @switch (columna.clave) {
              @case ('monto') { <ap-monto [monto]="d.monto" [moneda]="d.moneda" [etiqueta]="columna.titulo" /> }
              @case ('estado') {
                <span class="pila">
                  <ap-chip-estado [tono]="estadoDe(d).tono">{{ estadoDe(d).texto }}</ap-chip-estado>
                  @if (retirable(d)) { <ap-boton variante="fantasma" (pulsado)="aviso.set(''); retirando.set(d.id)">{{ retirar }}</ap-boton> }
                </span>
              }
              @case ('pedidaEn') {
                <span class="pila">
                  <ap-fecha [iso]="d.pedidaEn" />
                  @if (d.resueltaEn) { <small>{{ t.resuelta }}: <ap-fecha [iso]="d.resueltaEn" /></small> } @else { <small>{{ antiguedad(d) }}</small> }
                </span>
              }
              @case ('motivo') {
                <span class="pila largo">
                  <span>{{ d.motivo }}</span>
                  @if (d.detalle) { <small>{{ d.detalle }}</small> }
                  @if (d.motivoRechazo) { <small>{{ t.porQueNo }}: {{ d.motivoRechazo }}</small> }
                  @for (a of d.avisos; track a) { <small class="aviso">{{ a }}</small> }
                </span>
              }
              @case ('pidio') {
                <span class="pila">
                  <span class="quien">{{ t.pidio }}: @if (d.pidio) { <code [attr.title]="d.pidio">{{ corto(d.pidio) }}</code><ap-boton-copiar [valor]="d.pidio" etiqueta="Copiar el identificador de quien lo pidió" /> } @else { {{ t.sinRegistro }} }</span>
                  @if (d.resolvio) { <span class="quien">{{ t.resolvio }}: <code [attr.title]="d.resolvio">{{ corto(d.resolvio) }}</code><ap-boton-copiar [valor]="d.resolvio" etiqueta="Copiar el identificador de quien lo resolvió" /></span> }
                </span>
              }
              @default { <span class="pila">@for (e of d.enlaces; track e.texto) { <a class="enlace" [routerLink]="['/contabilidad/operaciones', e.clase, e.id]">{{ e.texto }}</a> }</span> }
            }
          </ng-template>
        </ap-tabla-de-datos>
        <div vacio>
          @if (estado()) { <ap-estado-vacio motivo="porFiltro" [titulo]="t.sinCoincidencias" [explicacion]="t.sinCoincidenciasAyuda" [accionPropia]="t.verTodos" (actuar)="estado.set('')" /> }
          @else { <ap-estado-vacio [titulo]="c().vacio" [explicacion]="t.vacioExplica" /> }
        </div>
      </ap-estados-de-paginas>
      @if (clase() === 'reversos') { <ap-retirar-pedido [(solicitud)]="retirando" (retirado)="trasRetirar()" (abandonado)="p.recargar()" /> }
    }
  `,
  styleUrl: '../asientos/enlace.css',
  styles: `
    :host { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s3); min-width: 0; }
    h2, p { margin: 0; }
    .listo:empty { display: none; }
    h2 { font: var(--t-titulo-3); color: var(--text); }
    header p, small { color: var(--text-2); }
    small { font: var(--t-cuerpo-chico); }
    ap-lista-de-opciones { max-width: 20rem; }
    .pila { display: grid; gap: var(--s1); justify-items: start; }
    /* Con posición propia, el aviso oculto del botón de copiar queda dentro de la tabla que se desplaza y no ensancha la página. */
    .quien { position: relative; display: inline-flex; align-items: center; gap: var(--s1); white-space: nowrap; }
    .largo { text-align: start; min-width: 16rem; max-width: 26rem; overflow-wrap: anywhere; }
    .aviso { color: var(--text); font-weight: 600; }
    code { font-family: var(--mono); font-size: .92em; }
  `,
})
export class ListadoDeDevoluciones implements OnInit {
  readonly clase = input.required<ClaseDeDevolucion>()
  private readonly inyector = inject(Injector)
  protected readonly t = T
  protected readonly columnas = COLUMNAS
  protected readonly c = computed(() => T.clases[this.clase()])
  protected readonly estado = signal('')
  private readonly filtros = computed((): Record<string, string> => (this.estado() ? { estado: this.estado() } : {}))
  protected readonly opciones = computed(() => this.c().estados.map((valor) => ({ valor, texto: T.estados[valor].texto })))
  protected paginas: PaginasPorNumero<Devolucion> | null = null
  protected readonly identidad = (d: Devolucion) => d.id
  protected readonly estadoDe = (d: Devolucion) => T.estados[d.estado]
  protected readonly antiguedad = (d: Devolucion) => T.antiguedad(diasSinAviso(d.pedidaEn, Date.now()))
  /** El final distingue; el valor entero va en el título y en el botón de copiar. */
  protected readonly corto = (id: string) => `…${id.slice(-8)}`

  private readonly sesion = inject(Sesion)
  protected readonly retirar = textosPorAutorizar.retirar
  protected readonly retirando = signal<string | null>(null)
  protected readonly aviso = signal('')
  private readonly resultado = viewChild.required<ElementRef<HTMLElement>>('resultado')

  /** Solo lo propio y sin resolver, con un permiso que el servidor acepte para retirarlo (él lo vuelve a exigir). */
  protected retirable(d: Devolucion): boolean {
    const puede = this.sesion.puede('REVERSO_SOLICITAR') || this.sesion.puede('REVERSO_AUTORIZAR')
    return this.clase() === 'reversos' && d.estado === 'SOLICITADA' && !!d.pidio && d.pidio === this.sesion.sujeto() && puede
  }

  protected trasRetirar(): void {
    this.aviso.set(textosPorAutorizar.retiro.listo)
    this.paginas?.recargar()
    // El botón que tenía el foco se va con la lista vieja: el foco pasa a lo que se acaba de decir.
    afterNextRender(() => this.resultado().nativeElement.focus(), { injector: this.inyector })
  }

  ngOnInit(): void {
    this.paginas = runInInjectionContext(this.inyector, () => crearPaginasPorNumero(devolucionesDe().listar(this.clase()), this.filtros, 10))
  }
}

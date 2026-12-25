import { afterNextRender, ChangeDetectionStrategy, Component, ElementRef, inject, Injector, signal, viewChild } from '@angular/core'
import type { Observable } from 'rxjs'
import { AccionesDeFila } from '@aportaya/ui/acciones-de-fila/acciones-de-fila'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { Icono } from '@aportaya/ui/icono/icono'
import { Monto } from '@aportaya/ui/monto/monto'
import type { Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { Sesion } from '../../../nucleo/sesion'
import { fechaComoSeVe } from '../comun/como-se-ve'
import { crearListadoPorCursor } from '../comun/listado-por-cursor'
import { ListadoPorCursorVista } from '../comun/listado-por-cursor-vista'
import { DialogoDeCierre } from './dialogo-de-cierre'
import { DialogoDeDecision } from './dialogo-de-decision'
import { crearCierres, pedidorDeSinRespuesta, rechazoDelCierre, type CierreDeOrden, type EntradaCierreDeOrden, type OrdenSinRespuesta } from './dominio/cu122-sin-respuesta'
import { textosSinRespuesta } from './textos'

const T = textosSinRespuesta
const COLUMNAS: Columna<OrdenSinRespuesta>[] = (['creadaEn', 'monto', 'productoCodigo', 'estado', 'ordenId'] as const).map((clave) => ({ clave, titulo: T.columnas[clave] }))
/** Mientras se espera, lo último que dijo el aliado dice más que el estado de la orden. */
const situacionDe = (o: OrdenSinRespuesta) =>
  ((o.estado === 'ENVIADA' || o.estado === 'INCIERTA') && T.situacionSegunElAliado[o.ultimoResultado ?? '']) || (T.situaciones[o.estado] ?? o.estado)

/**
 * CU-122 · las inversiones que el aliado no contesta y su cierre entre dos personas de Tesorería (R-INV-12). Ocultar un
 * botón no protege nada: quién puede y si son dos personas distintas lo decide el servidor.
 */
@Component({
  selector: 'ap-inversiones-sin-respuesta',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AccionesDeFila, Alerta, CabeceraDePagina, ChipEstado, DialogoDeCierre, DialogoDeDecision, Icono, ListadoPorCursorVista, Monto],
  template: `
    <section class="pantalla">
      <ap-cabecera-de-pagina eyebrow="Operación" [titulo]="t.titulo" [descripcion]="t.proposito" />
      <div #resultado class="resultado" tabindex="-1">
        @if (recibo(); as r) { <ap-alerta tono="ok" role="status">{{ r }}</ap-alerta> }
        @if (aviso(); as a) { <ap-alerta tono="error" role="alert">{{ a }}</ap-alerta> }
      </div>
      <ap-listado-por-cursor [titulo]="t.tabla" [columnas]="COLUMNAS" [fuente]="l" [exportables]="[]" [identidad]="identidad" [ayudaDeBusqueda]="t.ayudaBusqueda" [textoVacio]="t.vacio" [explicacionVacio]="t.explicacionVacio" [textoDenegado]="t.denegado" nombreDeRegistros="órdenes" nombreDeRegistro="orden">
        <ng-template #celda let-r let-columna="columna">
          @switch (columna.clave) {
            @case ('creadaEn') { <strong>{{ t.espera(r.horas) }}</strong><p class="detalle desde">{{ fecha(r.creadaEn) }}</p> }
            @case ('monto') { <ap-monto [monto]="r.monto.monto" [moneda]="r.monto.moneda" /> }
            @case ('estado') {
              <ap-chip-estado [tono]="r.estado === 'RECHAZADA' || r.ultimoResultado === 'NO_COINCIDE' ? 'error' : 'aviso'">{{ situacionDe(r) }}</ap-chip-estado>
              @if (r.cierre?.confirmadaTardeEn; as cuando) { <p class="detalle">{{ t.tarde(fecha(cuando)) }}</p> }
              @else {
                @if (r.ultimoResultado && r.estado !== 'POR_COBRAR') { <p class="detalle">{{ t.resultados[r.ultimoResultado] }}</p> }
                @if (r.proximaConsulta) { <p class="detalle">{{ t.proxima(r.consultas, fecha(r.proximaConsulta)) }}</p> }
              }
              @if (pendiente(r)) { <p class="detalle">{{ t.pedido(t.desenlaces[r.cierre!.desenlace]!, r.cierre!.comprobante) }}</p> }
            }
            @case ('ordenId') { <span class="id" [attr.title]="r.ordenId">{{ r.ordenId }}</span> }
            @default { {{ r[columna.clave] }} }
          }
        </ng-template>
        <ng-template #acciones let-r>
          @if (esperaDe(r); as dice) { <span class="espera">{{ dice }}</span> }
          @if (pendiente(r) || puedeCerrar(r)) {
            <ap-acciones-de-fila [fila]="'orden ' + r.ordenId">
              @if (!pendiente(r)) { <button apAccionDeFila type="button" [attr.aria-label]="t.cerrar + ', orden ' + r.ordenId" (click)="abrir(r, 'cierre')"><ap-icono nombre="candado" tamano="s4" /><span>{{ t.cerrar }}</span></button> }
              @else {
                @if (!esMio(r)) { <button apAccionDeFila type="button" [attr.aria-label]="t.autorizar + ', orden ' + r.ordenId" (click)="abrir(r, 'autorizar')"><ap-icono nombre="verificado" tamano="s4" /><span>{{ t.autorizar }}</span></button> }
                <button apAccionDeFila type="button" [attr.aria-label]="t.descartar + ', orden ' + r.ordenId" (click)="abrir(r, 'descartar')"><ap-icono nombre="deshacer" tamano="s4" /><span>{{ t.descartar }}</span></button>
              }
            </ap-acciones-de-fila>
          }
        </ng-template>
      </ap-listado-por-cursor>
      <ap-dialogo-de-cierre [orden]="elegida()" [cargando]="enviando()" [error]="error()" [abierto]="abierto() === 'cierre'" (abiertoChange)="$event || cerrar()" (confirmar)="pedir($event)" />
      <ap-dialogo-de-decision [orden]="elegida()" [descarta]="descarta()" [cargando]="enviando()" [error]="error()" [abierto]="abierto() === 'autorizar' || abierto() === 'descartar'" (abiertoChange)="$event || cerrar()" (confirmar)="decidir($event)" />
    </section>
  `,
  styles: `
    .pantalla { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s5); min-width: 0; }
    .resultado:empty { display: none; }
    .resultado:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); border-radius: var(--r-md); }
    .detalle { margin: var(--s1) 0 0; color: var(--text-2); overflow-wrap: anywhere; }
    .desde { min-width: 11ch; }
    .espera { color: var(--text-2); }
    .id { display: inline-block; max-width: 10ch; overflow: hidden; text-overflow: ellipsis; vertical-align: bottom; font-family: var(--mono); font-size: .92em; }
  `,
})
export class InversionesSinRespuesta {
  constructor() {
    inject(ExplicadorDeVista).fijar(T.proposito)
  }
  private readonly cierres = crearCierres()
  private readonly sesion = inject(Sesion)
  private readonly inyector = inject(Injector)
  private readonly resultado = viewChild.required<ElementRef<HTMLElement>>('resultado')
  protected readonly t = T
  protected readonly COLUMNAS = COLUMNAS
  protected readonly situacionDe = situacionDe
  protected readonly fecha = (iso: string | undefined) => fechaComoSeVe(iso)
  protected readonly identidad = (r: OrdenSinRespuesta) => r.ordenId
  protected readonly l = crearListadoPorCursor({ pedir: pedidorDeSinRespuesta(), camposDeBusqueda: ['ordenId', 'productoCodigo', situacionDe] })
  protected readonly elegida = signal<OrdenSinRespuesta | null>(null)
  /** Aparte de la elegida: el diálogo sigue montado al cerrarse y devuelve el foco al botón que lo abrió (regla 95.4.2). */
  protected readonly abierto = signal<'' | 'cierre' | 'autorizar' | 'descartar'>('')
  protected readonly descarta = signal(false)
  protected readonly enviando = signal(false)
  protected readonly recibo = signal('')
  protected readonly aviso = signal('')
  protected readonly error = signal('')
  private clave = ''

  protected readonly pendiente = (r: OrdenSinRespuesta) => r.cierre?.estado === 'SOLICITADA'
  protected readonly esMio = (r: OrdenSinRespuesta) => r.cierre?.solicitadaPor === this.sesion.sujeto()
  protected readonly puedeCerrar = (r: OrdenSinRespuesta) => r.seCierraAMano && !r.cierre

  /** Por qué esta persona no puede decidir sobre la fila; `''` si puede. */
  protected esperaDe(r: OrdenSinRespuesta): string {
    if (this.pendiente(r)) return this.esMio(r) ? T.laPediste : ''
    if (this.puedeCerrar(r)) return ''
    return r.estado === 'POR_COBRAR' ? T.soloSistema : r.estado === 'RECHAZADA' ? T.conElAliado : T.todaviaNo
  }

  protected abrir(r: OrdenSinRespuesta, cual: 'cierre' | 'autorizar' | 'descartar'): void {
    for (const s of [this.recibo, this.aviso, this.error]) s.set('')
    this.clave = crypto.randomUUID()
    this.elegida.set(r)
    this.descarta.set(cual === 'descartar')
    this.abierto.set(cual)
  }

  protected cerrar(): void {
    if (!this.enviando()) this.abierto.set('')
  }

  protected pedir(cuerpo: EntradaCierreDeOrden): void {
    const r = this.elegida()
    if (r) this.enviar(this.cierres.pedir(r.ordenId, this.clave, cuerpo), () => T.recibos['pedido']!)
  }

  protected decidir(motivo: string): void {
    const cierre = this.elegida()?.cierre
    if (!cierre) return
    if (this.descarta()) this.enviar(this.cierres.descartar(cierre.cierreId, motivo), () => T.recibos['descartado']!)
    else this.enviar(this.cierres.autorizar(cierre.cierreId), (c) => T.recibos[c.estado === 'DESCARTADA' ? 'contestoAntes' : c.desenlace]!)
  }

  private enviar(envio: Observable<CierreDeOrden>, dice: (c: CierreDeOrden) => string): void {
    if (this.enviando()) return
    this.enviando.set(true)
    this.error.set('')
    envio.subscribe({
      next: (c) => this.terminar(this.recibo, dice(c)),
      error: (e: unknown) => {
        const x = rechazoDelCierre(e as ErrorTraducido)
        if (x.cambioLaLista) return this.terminar(this.aviso, x.mensaje)
        this.enviando.set(false)
        // Otro contenido es otro pedido: si corrige los datos, la clave vieja ya no le sirve.
        if (!(e as ErrorTraducido).sinConexion && !(e as ErrorTraducido).tiempoAgotado) this.clave = crypto.randomUUID()
        this.error.set(x.mensaje)
      },
    })
  }

  /** La fila cambia o se va: el foco no puede volver a su botón, pasa a lo que se dijo (regla 95.4.2). */
  private terminar(donde: typeof this.recibo, mensaje: string): void {
    this.enviando.set(false)
    this.abierto.set('')
    donde.set(mensaje)
    this.l.recargar()
    afterNextRender(() => this.resultado().nativeElement.focus(), { injector: this.inyector })
  }
}

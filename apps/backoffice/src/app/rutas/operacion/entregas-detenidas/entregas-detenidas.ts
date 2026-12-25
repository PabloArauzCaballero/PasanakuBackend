import { afterNextRender, ChangeDetectionStrategy, Component, computed, ElementRef, inject, Injector, signal, viewChild } from '@angular/core'
import { AccionesDeFila } from '@aportaya/ui/acciones-de-fila/acciones-de-fila'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { Icono } from '@aportaya/ui/icono/icono'
import type { Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { Sesion } from '../../../nucleo/sesion'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { fechaComoSeVe } from '../comun/como-se-ve'
import { crearListadoPorCursor } from '../comun/listado-por-cursor'
import { ListadoPorCursorVista } from '../comun/listado-por-cursor-vista'
import { DialogoDeRetoma } from './dialogo-de-retoma'
import { crearRetoma, pedidorDeDetenidas, rechazoDeLaRetoma, type EntregaDetenida } from './dominio/cu22-detenidas'
import { textosDetenidas } from './textos'

const T = textosDetenidas
const COLUMNAS: Columna<EntregaDetenida>[] = (['situacion', 'motivo', 'desde', 'periodoId', 'grupoId'] as const).map((clave) => ({ clave, titulo: T.columnas[clave] }))
const motivoDe = (r: EntregaDetenida) => (r.motivo ? (T.motivos[r.motivo] ?? T.otroMotivo(r.motivo)) : T.sinMotivo)

/**
 * CU-22 · las entregas automáticas que no avanzan solas y su retoma entre dos personas: la pide quien tiene
 * ENTREGA_EJECUTAR y la confirma otra con ENTREGA_AUTORIZAR. Ocultar un botón no protege nada: lo decide el servidor.
 */
@Component({
  selector: 'ap-entregas-detenidas',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AccionesDeFila, Alerta, CabeceraDePagina, ChipEstado, DialogoDeRetoma, Icono, ListadoPorCursorVista],
  template: `
    <section class="pantalla">
      <ap-cabecera-de-pagina eyebrow="Operación" [titulo]="t.titulo" [descripcion]="t.proposito" />
      <div #resultado class="resultado" tabindex="-1">
        @if (recibo(); as r) { <ap-alerta tono="ok" role="status">{{ r }}</ap-alerta> }
        @if (aviso(); as a) { <ap-alerta tono="error" role="alert">{{ a }}</ap-alerta> }
      </div>
      <ap-listado-por-cursor [titulo]="t.tabla" [columnas]="COLUMNAS" [fuente]="l" [exportables]="[]" [identidad]="identidad" [ayudaDeBusqueda]="t.ayudaBusqueda" [textoVacio]="t.vacio" [explicacionVacio]="t.explicacionVacio" [textoDenegado]="t.denegado" nombreDeRegistros="entregas" nombreDeRegistro="entrega">
        <ng-template #celda let-r let-columna="columna">
          @switch (columna.clave) {
            @case ('situacion') { <ap-chip-estado [tono]="r.situacion === 'FALLIDA' ? 'error' : 'aviso'">{{ t.situaciones[r.situacion] ?? r.situacion }}</ap-chip-estado> }
            @case ('motivo') {
              {{ motivoDe(r) }}
              @if (r.situacion === 'ATASCADA') { <p class="detalle">{{ t.intentos(r.intentos, fecha(r.proximoIntentoEn)) }}</p> }
              @if (r.retomaPedidaEn) { <p class="detalle">{{ t.pedidaPorOtra(fecha(r.retomaPedidaEn), r.motivoDeLaRetoma ?? '') }}</p> }
            }
            @case ('desde') { {{ fecha(r.desde) }} }
            @default { <span class="id" [attr.title]="r[columna.clave]">{{ r[columna.clave] }}</span> }
          }
        </ng-template>
        <ng-template #acciones let-r>
          @if (accionDe(r); as a) {
            <ap-acciones-de-fila [fila]="'período ' + r.periodoId">
              <button apAccionDeFila type="button" [attr.aria-label]="a + ', período ' + r.periodoId" (click)="abrir(r)"><ap-icono nombre="deshacer" tamano="s4" /><span>{{ a }}</span></button>
            </ap-acciones-de-fila>
          } @else { <span class="espera">{{ esperaDe(r) }}</span> }
        </ng-template>
      </ap-listado-por-cursor>
      <ap-dialogo-de-retoma [periodoId]="elegida()?.periodoId ?? ''" [grupoId]="elegida()?.grupoId ?? ''" [motivoPedido]="motivoPedido()" [cargando]="enviando()" [error]="error()" [errorDeCampo]="errorDeCampo()" [abierto]="abierto()" (abiertoChange)="$event || cerrar()" (confirmar)="enviar($event)" />
    </section>
  `,
  styles: `
    .pantalla { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s5); min-width: 0; }
    .resultado:empty { display: none; }
    .resultado:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); border-radius: var(--r-md); }
    .detalle { margin: var(--s1) 0 0; color: var(--text-2); overflow-wrap: anywhere; }
    .espera { color: var(--text-2); }
    .id { display: inline-block; max-width: 10ch; overflow: hidden; text-overflow: ellipsis; vertical-align: bottom; font-family: var(--mono); font-size: .92em; }
  `,
})
export class EntregasDetenidas {
  constructor() {
    inject(ExplicadorDeVista).fijar(T.proposito)
  }
  private readonly retoma = crearRetoma()
  private readonly sesion = inject(Sesion)
  private readonly inyector = inject(Injector)
  private readonly resultado = viewChild.required<ElementRef<HTMLElement>>('resultado')
  protected readonly t = T
  protected readonly COLUMNAS = COLUMNAS
  protected readonly motivoDe = motivoDe
  protected readonly fecha = (iso: string | undefined) => fechaComoSeVe(iso)
  protected readonly identidad = (r: EntregaDetenida) => r.periodoId
  protected readonly l = crearListadoPorCursor({ pedir: pedidorDeDetenidas(), camposDeBusqueda: ['periodoId', 'grupoId', motivoDe] })
  protected readonly elegida = signal<EntregaDetenida | null>(null)
  /** Aparte de la elegida: el diálogo sigue montado al cerrarse y devuelve el foco al botón que lo abrió (regla 95.4.2). */
  protected readonly abierto = signal(false)
  protected readonly motivoPedido = computed(() => (this.elegida()?.retomaPedidaPor ? (this.elegida()?.motivoDeLaRetoma ?? '') : null))
  protected readonly enviando = signal(false)
  protected readonly recibo = signal('')
  protected readonly aviso = signal('')
  protected readonly error = signal('')
  protected readonly errorDeCampo = signal('')

  private readonly esMia = (r: EntregaDetenida) => r.retomaPedidaPor === this.sesion.sujeto()

  /** El botón de la fila, o `''` si a esta persona no le toca ninguno. */
  protected accionDe(r: EntregaDetenida): string {
    if (r.situacion !== 'FALLIDA') return ''
    if (!r.retomaPedidaPor) return this.sesion.puede('ENTREGA_EJECUTAR') ? T.pedir : ''
    return this.sesion.puede('ENTREGA_AUTORIZAR') && !this.esMia(r) ? T.confirmar : ''
  }

  protected esperaDe(r: EntregaDetenida): string {
    if (r.situacion !== 'FALLIDA') return T.sigueSola
    if (!r.retomaPedidaPor) return T.faltaPedirla
    return this.esMia(r) ? T.laPediste : T.esperaConfirmacion
  }

  protected abrir(r: EntregaDetenida): void {
    for (const s of [this.recibo, this.aviso, this.error, this.errorDeCampo]) s.set('')
    this.elegida.set(r)
    this.abierto.set(true)
  }

  protected cerrar(): void {
    if (!this.enviando()) this.abierto.set(false)
  }

  protected enviar(motivo: string): void {
    const r = this.elegida()
    if (!r || this.enviando()) return
    this.enviando.set(true)
    this.error.set('')
    this.errorDeCampo.set('')
    const confirma = !!r.retomaPedidaPor
    ;(confirma ? this.retoma.confirmar(r.periodoId) : this.retoma.pedir(r.periodoId, motivo)).subscribe({
      next: () => this.terminar(this.recibo, confirma ? T.reabierta : T.pedida),
      error: (e: unknown) => {
        const x = rechazoDeLaRetoma(e as ErrorTraducido)
        if (x.cambioLaLista) return this.terminar(this.aviso, x.mensaje)
        this.enviando.set(false)
        ;(x.campo ? this.errorDeCampo : this.error).set(x.mensaje)
      },
    })
  }

  /** La fila cambia o se va: el foco no puede volver a su botón, pasa a lo que se dijo (regla 95.4.2). */
  private terminar(donde: typeof this.recibo, mensaje: string): void {
    this.enviando.set(false)
    this.abierto.set(false)
    donde.set(mensaje)
    this.l.recargar()
    afterNextRender(() => this.resultado().nativeElement.focus(), { injector: this.inyector })
  }
}

import { NgTemplateOutlet } from '@angular/common'
import { afterNextRender, ChangeDetectionStrategy, Component, computed, ElementRef, inject, Injector, input, linkedSignal, signal } from '@angular/core'
import { Router } from '@angular/router'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { Campo } from '@aportaya/ui/campo/campo'
import { ErrorDeEnvio, type ErrorParaVista } from '@aportaya/ui/error-de-envio/error-de-envio'
import { EstadoDePantalla } from '@aportaya/ui/estado-de-pantalla/estado-de-pantalla'
import { SelectorSegmentado } from '@aportaya/ui/selector-segmentado/selector-segmentado'
import type { IndicadoresDisponibles } from 'clientes/angular/auditoria'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { agregar, borradorDe, conForma, faltas, mover, nombreDe, quitar, TARJETAS_POR_TABLERO, type Borrador, type Forma } from './armado'
import { enfocarDisponible, enfocarMovida, enfocarTrasQuitar, FrenoDeTecla, siguienteDisponible } from './foco-del-armador'
import { ListaDeElegidos } from './lista-de-elegidos'
import { ListaDeDisponibles } from './lista-de-disponibles'
import { errorParaVista, recursoDisponibles, recursoTableroPropio, TablerosPropios } from '../dominio/tableros-propios'
import { textosPropios } from './textos'

/**
 * CU-240 · armar un tablero nuevo o cambiar uno propio. Todo con botones: se ordena sin arrastrar, así sirve igual con el teclado, el
 * lector de pantalla y el dedo. Si guardar falla, lo armado queda.
 */
@Component({
  selector: 'ap-armador',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Boton, CabeceraDePagina, Campo, ErrorDeEnvio, EstadoDePantalla, ListaDeDisponibles, ListaDeElegidos, NgTemplateOutlet, SelectorSegmentado],
  template: `
    <section class="pantalla">
      <ap-cabecera-de-pagina eyebrow="Mis tableros" [titulo]="id() ? t.cambiar : t.nuevo" [descripcion]="t.proposito" />
      @if (!id()) {
        <ng-container [ngTemplateOutlet]="formulario" />
      } @else {
        <ap-estado-de-pantalla [recurso]="guardado" [mensajeVacio]="t.vacio" [explicacionVacio]="t.explicacionVacio" [etiquetaDeCarga]="t.abriendo" (reintentar)="guardado.reload()">
          @if (guardado.hasValue() && !guardado.value().propio) {
            <p role="status">{{ t.ajeno }}</p>
          } @else {
            <ng-container [ngTemplateOutlet]="formulario" />
          }
        </ap-estado-de-pantalla>
      }
      <ng-template #formulario>
        <form (submit)="$event.preventDefault(); guardar()" (keydown)="freno.frenar($event)" (keyup)="freno.frenar($event)">
          <ap-campo [etiqueta]="t.nombre" [ayuda]="t.ayudaNombre" [valor]="borrador().nombre" (valorChange)="cambiar({ nombre: $event })" [error]="intentado() ? falta().nombre : undefined" />
          <ap-selector-segmentado [etiqueta]="t.granularidad" [segmentos]="segmentos" [elegido]="borrador().granularidad" (elegidoChange)="cambiar({ granularidad: $any($event) })" />
          <div class="columnas">
            <ap-lista-de-elegidos [tarjetas]="borrador().tarjetas" [error]="intentado() ? falta().tarjetas : undefined" (mover)="mover($event.codigo, $event.pasos)" (quitar)="quitar($event)" (forma)="forma($event.codigo, $event.forma)" />
            <ap-estado-de-pantalla [recurso]="disponibles" [vacio]="sinDisponibles" [mensajeVacio]="t.vacio" [explicacionVacio]="t.explicacionVacio" [etiquetaDeCarga]="t.cargando" (reintentar)="disponibles.reload()">
              <ap-lista-de-disponibles [indicadores]="disponibles.hasValue() ? disponibles.value().items : []" [elegidos]="codigos()" [lleno]="lleno()" (agregar)="agregar($event)" />
            </ap-estado-de-pantalla>
          </div>
          <p class="oculto" role="status">{{ anuncio() }}</p>
          <ap-error-de-envio [error]="error()" />
          <div class="acciones">
            <ap-boton tipo="submit" variante="primario" icono="guardar" [cargando]="guardando()" [deshabilitado]="guardando()">{{ guardando() ? t.guardando : t.guardar }}</ap-boton>
            <ap-boton variante="fantasma" (pulsado)="salir()">{{ t.cancelar }}</ap-boton>
          </div>
        </form>
      </ng-template>
    </section>
  `,
  styles: `
    .pantalla, form { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s5); }
    .columnas { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(100%, 20rem), 1fr)); align-items: start; gap: var(--s5); }
    .columnas > * { min-width: 0; }
    .acciones { display: flex; flex-wrap: wrap; gap: var(--s3); }
    .oculto { position: absolute; width: var(--borde-fino); height: var(--borde-fino); margin: 0; overflow: hidden; clip-path: inset(50%); }
  `,
})
export class Armador {
  /** De la ruta; sin él, es nuevo. */
  readonly id = input<string>()
  protected readonly t = textosPropios.armar
  protected readonly segmentos = [...textosPropios.armar.segmentos]
  private readonly router = inject(Router)
  private readonly remoto = inject(TablerosPropios)
  private readonly intento = crypto.randomUUID()
  private readonly el = inject<ElementRef<HTMLElement>>(ElementRef)
  private readonly inyector = inject(Injector)
  protected readonly freno = new FrenoDeTecla()

  protected readonly disponibles = recursoDisponibles()
  protected readonly guardado = recursoTableroPropio(this.id)
  protected readonly sinDisponibles = (d: IndicadoresDisponibles) => d.items.length === 0
  protected readonly borrador = linkedSignal<Borrador>(() =>
    this.guardado.hasValue() ? borradorDe(this.guardado.value()) : { nombre: '', granularidad: 'MES', tarjetas: [] },
  )
  protected readonly codigos = computed(() => new Set(this.borrador().tarjetas.map((t) => t.codigo)))
  protected readonly lleno = computed(() => this.borrador().tarjetas.length >= TARJETAS_POR_TABLERO)
  protected readonly falta = computed(() => faltas(this.borrador()))
  protected readonly intentado = signal(false)
  protected readonly guardando = signal(false)
  protected readonly error = signal<ErrorParaVista | null>(null)
  /** Lo que cambió, dicho para el lector de pantalla: mover una fila no se nota si no se ve. */
  protected readonly anuncio = signal('')

  constructor() {
    inject(ExplicadorDeVista).fijar(this.t.proposito)
  }

  protected cambiar(parte: Partial<Borrador>): void {
    this.borrador.update((b) => ({ ...b, ...parte }))
  }

  protected agregar(codigo: string): void {
    const siguiente = siguienteDisponible(this.el.nativeElement, codigo)
    this.borrador.update((b) => agregar(b, codigo))
    this.anuncio.set(this.t.agregado(nombreDe(codigo)))
    this.pasarElFoco((raiz) => enfocarDisponible(raiz, siguiente))
  }

  protected quitar(codigo: string): void {
    const lugar = this.borrador().tarjetas.findIndex((t) => t.codigo === codigo)
    this.borrador.update((b) => quitar(b, codigo))
    this.anuncio.set(this.t.quitado(nombreDe(codigo)))
    this.pasarElFoco((raiz) => enfocarTrasQuitar(raiz, lugar))
  }

  protected mover(codigo: string, pasos: -1 | 1): void {
    this.borrador.update((b) => mover(b, codigo, pasos))
    const tarjetas = this.borrador().tarjetas
    this.anuncio.set(this.t.movido(nombreDe(codigo), tarjetas.findIndex((t) => t.codigo === codigo) + 1, tarjetas.length))
    this.pasarElFoco((raiz) => enfocarMovida(raiz, codigo, pasos < 0 ? 'subir' : 'bajar'))
  }

  protected forma(codigo: string, forma: Forma): void {
    this.borrador.update((b) => conForma(b, codigo, forma))
  }

  protected async guardar(): Promise<void> {
    this.intentado.set(true)
    if (this.falta().nombre) return this.irAlNombre()
    if (this.guardando() || this.falta().tarjetas) return
    this.guardando.set(true)
    this.error.set(null)
    try {
      const b = this.borrador()
      const t = this.guardado.hasValue() ? await this.remoto.cambiar(this.guardado.value(), b) : await this.remoto.crear(b, this.intento)
      await this.router.navigateByUrl(`/tablero/mios/${t.id}`)
    } catch (e) {
      this.error.set(errorParaVista(e))
    } finally {
      this.guardando.set(false)
    }
  }

  /** En el celular el campo queda arriba, fuera de la vista: el foco lleva hasta él y el lector dice qué falta. */
  private irAlNombre(): void {
    this.alPintar((raiz) => raiz.querySelector<HTMLInputElement>('ap-campo input')?.focus())
  }

  /** Si el foco termina en otro botón que el que se usó, la tecla que sobra no puede activarlo. */
  private pasarElFoco(enfocar: (raiz: HTMLElement) => void): void {
    const usado = document.activeElement
    this.alPintar((raiz) => {
      enfocar(raiz)
      if (document.activeElement !== usado) this.freno.armar()
    })
  }

  private alPintar(hacer: (raiz: HTMLElement) => void): void {
    afterNextRender(() => hacer(this.el.nativeElement), { injector: this.inyector })
  }

  protected salir(): void {
    void this.router.navigateByUrl(this.id() ? `/tablero/mios/${this.id()}` : '/tablero/mios')
  }
}

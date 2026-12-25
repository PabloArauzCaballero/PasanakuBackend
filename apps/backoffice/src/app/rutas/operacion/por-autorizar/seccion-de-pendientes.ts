import { ChangeDetectionStrategy, Component, type ElementRef, Injector, type OnInit, afterNextRender, computed, inject, input, runInInjectionContext, signal, viewChild } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Boton } from '@aportaya/ui/boton/boton'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { DialogoDeConfirmacion } from '@aportaya/ui/dialogo-de-confirmacion/dialogo-de-confirmacion'
import { Esqueleto } from '@aportaya/ui/esqueleto/esqueleto'
import { EstadoDeError } from '@aportaya/ui/estado-de-error/estado-de-error'
import { EstadoVacio } from '@aportaya/ui/estado-vacio/estado-vacio'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { montoComoSeVe } from '../comun/como-se-ve'
import { esMia, pendientesDe, seRetira, type Clase, type Cursor, type Pendiente } from './dominio/pendientes'
import { TarjetaDePendiente } from './tarjeta-de-pendiente'
import { textosPorAutorizar, type TextosDeClase } from './textos'

const MOTIVO_MINIMO = 20

/** Una clase, con su propia carga: si su servicio no contesta, las otras se siguen viendo. */
@Component({
  selector: 'ap-seccion-de-pendientes',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, AreaDeTexto, Boton, Dialogo, DialogoDeConfirmacion, Esqueleto, EstadoDeError, EstadoVacio, TarjetaDePendiente],
  template: `
    <header><h2>{{ c().titulo }}</h2><p>{{ c().explica }}</p></header>
    @if (items() !== null) { <ap-boton variante="fantasma" (pulsado)="actualizar()">{{ t.actualizar }} {{ c().titulo.toLowerCase() }}</ap-boton> }
    <p #resultado class="aviso" role="status" tabindex="-1">{{ aviso() }}</p>
    @if (fallo(); as e) {
      <ap-estado-de-error [titulo]="t.errorTitulo[clase()]" [mensaje]="e.mensaje" [trazaId]="e.trazaId" (reintentar)="cargar()" />
    } @else if (items() === null) {
      <ap-esqueleto forma="filas" [lineas]="3" [etiqueta]="'Cargando: ' + c().titulo" />
    } @else if (items()!.length === 0) {
      <ap-estado-vacio icono="verificado" [titulo]="c().vacio" [explicacion]="t.vacioExplica" />
    } @else {
      <ul>
        @for (p of items(); track p.id) {
          <li><ap-tarjeta-de-pendiente [pendiente]="p" [conRetiro]="seRetira()" [ocupado]="enCurso() === p.id" [error]="errorEn()?.id === p.id ? errorEn()!.mensaje : undefined" (autorizar)="abrir(p, 'firma')" (rechazar)="abrir(p, 'rechazo')" /></li>
        }
      </ul>
      @if (siguiente()) { <ap-boton [cargando]="trayendoMas()" (pulsado)="masFilas()">{{ t.mas }}</ap-boton> }
    }
    <ap-dialogo-de-confirmacion [titulo]="c().confirmar?.titulo ?? t.confirmar.titulo" [descripcion]="descripcion()" [textoDeConfirmar]="t.confirmar.boton" [cargando]="enCurso() !== null" [(abierto)]="firmando" (confirmar)="firmar()" />
    <ap-dialogo [titulo]="r().titulo" [textoDeConfirmar]="r().boton" [destructivo]="true" [cargando]="enCurso() !== null" [(abierto)]="rechazando" (confirmar)="rechazar()">
      <p class="separado">{{ c().alRechazar }}</p>
      <ap-area-de-texto [etiqueta]="r().motivo" [ayuda]="t.rechazo.ayuda" [maximo]="300" [(valor)]="motivo" [error]="faltaMotivo() ? t.rechazo.falta : undefined" />
      @if (errorEn(); as e) { <ap-alerta tono="error">{{ e.mensaje }}</ap-alerta> }
    </ap-dialogo>
  `,
  styles: `
    :host { display: grid; gap: var(--s3); align-content: start; min-width: 0; }
    h2, p { margin: 0; }
    h2 { font: var(--t-titulo-3); color: var(--text); }
    header p { color: var(--text-2); }
    .separado { margin-block-end: var(--s4); }
    .aviso:empty { display: none; }
    ul { display: grid; gap: var(--s3); margin: 0; padding: 0; list-style: none; }
    ap-boton { justify-self: start; }
  `,
})
export class SeccionDePendientes implements OnInit {
  readonly clase = input.required<Clase>()
  private readonly inyector = inject(Injector)
  private servicio!: ReturnType<typeof pendientesDe>
  protected readonly t = textosPorAutorizar
  protected readonly c = computed((): TextosDeClase => this.t.clases[this.clase()])
  protected readonly seRetira = computed(() => seRetira(this.clase()))
  protected readonly items = signal<readonly Pendiente[] | null>(null)
  protected readonly siguiente = signal<Cursor | null>(null)
  protected readonly fallo = signal<ErrorTraducido | null>(null)
  protected readonly errorEn = signal<{ id: string; mensaje: string } | null>(null)
  protected readonly enCurso = signal<string | null>(null)
  protected readonly trayendoMas = signal(false)
  protected readonly aviso = signal('')
  protected readonly firmando = signal(false)
  protected readonly rechazando = signal(false)
  protected readonly motivo = signal('')
  protected readonly faltaMotivo = signal(false)
  private readonly resultado = viewChild.required<ElementRef<HTMLElement>>('resultado')
  private readonly elegido = signal<Pendiente | null>(null)
  /** Retirar lo propio y rechazar lo ajeno son el mismo acto con otras palabras. */
  protected readonly r = computed(() => (esMia(this.elegido()) ? this.t.retiro : this.t.rechazo))
  protected readonly descripcion = computed(() => {
    const p = this.elegido()
    if (!p) return ''
    return this.c().confirmar?.texto(p.titulo ?? '') ?? this.t.confirmar.texto(montoComoSeVe({ monto: p.monto!, moneda: p.moneda! }))
  })

  ngOnInit(): void {
    this.servicio = runInInjectionContext(this.inyector, () => pendientesDe(this.clase()))
    void this.cargar()
  }

  protected async cargar(): Promise<void> {
    this.fallo.set(null)
    this.items.set(null)
    try {
      const p = await this.servicio.pedir(null)
      this.items.set(p.items)
      this.siguiente.set(p.siguiente)
    } catch (e) {
      this.fallo.set(e as ErrorTraducido)
    }
  }

  protected async actualizar(): Promise<void> {
    this.errorEn.set(null)
    this.aviso.set('')
    await this.cargar()
  }

  protected async masFilas(): Promise<void> {
    if (this.trayendoMas()) return
    this.trayendoMas.set(true)
    try {
      const p = await this.servicio.pedir(this.siguiente())
      this.items.update((i) => [...(i ?? []), ...p.items])
      this.siguiente.set(p.siguiente)
    } catch (e) {
      this.aviso.set((e as ErrorTraducido).mensaje)
    } finally {
      this.trayendoMas.set(false)
    }
  }

  protected abrir(p: Pendiente, que: 'firma' | 'rechazo'): void {
    this.elegido.set(p)
    this.errorEn.set(null)
    this.aviso.set('')
    this.faltaMotivo.set(false)
    if (que === 'firma') this.firmando.set(true)
    else {
      this.motivo.set('')
      this.rechazando.set(true)
    }
  }

  protected firmar(): Promise<void> {
    return this.resolver((p) => this.servicio.firmar(p), this.t.autorizado)
  }

  protected async rechazar(): Promise<void> {
    const motivo = this.motivo().trim()
    this.faltaMotivo.set(motivo.length < MOTIVO_MINIMO)
    if (!this.faltaMotivo()) await this.resolver((p) => this.servicio.rechazar(p, motivo), this.r().listo)
  }

  /** Un acto por vez. Si falla, se dice por qué, la tarjeta sigue y lo escrito en el rechazo no se pierde; si sale, se va de la lista. */
  private async resolver(acto: (p: Pendiente) => Promise<unknown>, listo: string): Promise<void> {
    const p = this.elegido()
    if (!p || this.enCurso()) return
    this.enCurso.set(p.id)
    this.errorEn.set(null)
    try {
      await acto(p)
      this.items.update((i) => (i ?? []).filter((x) => x.id !== p.id))
      this.aviso.set(listo)
      this.rechazando.set(false)
      // El botón que tenía el foco se fue con la tarjeta: el foco pasa a lo que se acaba de decir.
      afterNextRender(() => this.resultado().nativeElement.focus(), { injector: this.inyector })
      if (this.items()?.length === 0 && this.siguiente()) await this.cargar()
    } catch (e) {
      this.errorEn.set({ id: p.id, mensaje: (e as ErrorTraducido).mensaje })
    } finally {
      this.enCurso.set(null)
      this.firmando.set(false)
    }
  }
}

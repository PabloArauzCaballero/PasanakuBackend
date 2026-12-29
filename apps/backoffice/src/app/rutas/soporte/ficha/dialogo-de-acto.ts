import { ChangeDetectionStrategy, Component, computed, input, output, signal } from '@angular/core'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import { Esqueleto } from '@aportaya/ui/esqueleto/esqueleto'
import { ListaDeOpciones } from '@aportaya/ui/lista-de-opciones/lista-de-opciones'
import { firstValueFrom, from } from 'rxjs'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { CampoDeFirma } from '../../sistemas/compartido/campo-de-firma'
import { FirmaAtada } from '../../sistemas/dominio/firma-atada'
import type { AtaduraDeDinero } from '../../sistemas/dominio/paso-de-seguridad-v2'
import { DECISION_MAXIMA, DECISION_MINIMA, MOTIVO_MAXIMO, MOTIVO_MINIMO, TEXTO_MAXIMO, traducir, type Operador, type Prioridad, type Resolucion } from '../dominio/cu161-tickets'
import { PRIORIDADES, textosDeSoporte } from '../textos'

export type Acto = Resolucion | 'CONFIRMAR' | 'RECHAZAR' | 'reasignar' | 'prioridad' | 'resolver' | 'esperar' | 'cerrar'
/** Lo que se completó: a quién o qué prioridad (`eleccion`) y el motivo o el mensaje (`texto`). */
export type DatosDelActo = { eleccion: string; texto: string; evidenciaMfa?: string }

/**
 * CU-161 · Un acto con consecuencia, con lo que exige: motivo, mensaje para la persona o confirmación. Ante un error queda
 * abierto con lo escrito; se cierra solo tras el 2xx.
 */
@Component({
  selector: 'ap-dialogo-de-acto',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AreaDeTexto, CampoDeFirma, Dialogo, ErrorDeEnvio, Esqueleto, ListaDeOpciones],
  template: `
    <ap-dialogo [titulo]="titulo()" [textoDeConfirmar]="titulo()" [destructivo]="acto() === 'cerrar' || acto() === 'CONFIRMAR' || decide()" [(abierto)]="abierto" [cargando]="enviando()" [confirmarDeshabilitado]="esperandoEquipo() || sinCompaneros()" (confirmar)="confirmar()" (cancelar)="abierto.set(false)">
      <div class="campos">
        @switch (acto()) {
          @case ('reasignar') {
            @if (esperandoEquipo()) { <ap-esqueleto forma="lineas" [lineas]="2" etiqueta="Cargando el equipo" /> }
            @else if (sinCompaneros()) { <p>{{ t.sinCompaneros }}</p> }
            @else { <ap-lista-de-opciones [etiqueta]="t.aQuien" [opciones]="companeros()" [(valor)]="eleccion" [error]="intento() && !eleccion() ? t.faltaQuien : undefined" /> }
          }
          @case ('prioridad') { <ap-lista-de-opciones [etiqueta]="t.nuevaPrioridad" [opciones]="prioridades()" [(valor)]="eleccion" [error]="intento() && !eleccion() ? t.faltaPrioridad : undefined" /> }
          @case ('esperar') { <p>{{ t.preguntaEsperar }}</p> }
          @case ('cerrar') { <p>{{ t.preguntaCerrar }}</p> }
          @case ('NEGOCIO') { <p>{{ t.preguntaNegocio }}</p> }
          @case ('CLIENTE') { <p>{{ t.preguntaCliente }}</p> }
          @case ('CONFIRMAR') { <p>{{ t.preguntaConfirmar }}</p> }
        }
        @if (pideTexto() && !esperandoEquipo() && !sinCompaneros()) {
          <ap-area-de-texto [etiqueta]="caja().etiqueta" [ayuda]="caja().ayuda" [maximo]="caja().maximo" [(valor)]="texto" [deshabilitado]="enviando()" [error]="intento() && !textoValido() ? caja().falta : undefined" />
        }
        @if (acto() === 'CONFIRMAR' && atadura(); as a) {
          <ap-campo-de-firma [firma]="firma" [deshabilitado]="enviando()" ayuda="La firma queda atada a este reclamo y su importe." (pedir)="firma.pedir(a)" />
        }
        <ap-error-de-envio [error]="error()" />
      </div>
    </ap-dialogo>
  `,
  styles: `.campos { display: grid; gap: var(--s4); } p { margin: 0; }`,
})
export class DialogoDeActo {
  protected readonly t = textosDeSoporte.acciones
  readonly operadores = input<readonly Operador[]>([])
  readonly asignadoA = input<string | undefined>(undefined)
  readonly prioridadActual = input<Prioridad>('MEDIA')
  /** Si lo último del hilo lo escribió la persona: esperarla exige contestarle antes. */
  readonly debeRespuesta = input(true)
  readonly ejecutar = input.required<(acto: Acto, datos: DatosDelActo) => Promise<unknown>>()
  /** Trae el equipo al abrir «Reasignar», con el diálogo ya abierto: si esperara antes, el botón perdería el foco que hay que devolver. */
  readonly traerEquipo = input.required<() => Promise<unknown>>()
  /** CU-162 · lo que firma el segundo factor al confirmar: el reclamo y su importe. */
  readonly atadura = input<AtaduraDeDinero | null>(null)
  readonly hecho = output<Acto>()
  protected readonly firma = new FirmaAtada()
  protected readonly abierto = signal(false)
  protected readonly esperandoEquipo = signal(false)
  protected readonly acto = signal<Acto>('resolver')
  protected readonly eleccion = signal('')
  protected readonly texto = signal('')
  protected readonly intento = signal(false)
  protected readonly enviando = signal(false)
  protected readonly error = signal<ErrorTraducido | null>(null)
  protected readonly titulo = computed(() => this.t[this.acto()])
  /** CU-162: decide a quién le corresponde un dinero retenido. */
  protected readonly decide = computed(() => this.acto() === 'NEGOCIO' || this.acto() === 'CLIENTE')
  protected readonly pideTexto = computed(() => this.acto() !== 'cerrar' && this.acto() !== 'CONFIRMAR')
  /** Qué se escribe: un mensaje que la persona recibe, o un motivo que solo ve el equipo. */
  protected readonly caja = computed(() => {
    const t = this.t
    if (this.acto() === 'resolver') return { etiqueta: t.mensajeResolver, ayuda: t.mensajeResolverAyuda, falta: t.faltaMensaje, minimo: 1, maximo: TEXTO_MAXIMO }
    if (this.decide()) return { etiqueta: t.porQue, ayuda: t.porQueAyuda, falta: t.faltaPorQue, minimo: DECISION_MINIMA, maximo: DECISION_MAXIMA }
    if (this.acto() === 'RECHAZAR') return { etiqueta: t.porQueNo, ayuda: t.porQueNoAyuda, falta: t.faltaPorQue, minimo: DECISION_MINIMA, maximo: DECISION_MAXIMA }
    if (this.acto() !== 'esperar') return { etiqueta: t.motivo, ayuda: t.motivoAyuda, falta: t.faltaMotivo, minimo: MOTIVO_MINIMO, maximo: MOTIVO_MAXIMO }
    const debe = this.debeRespuesta()
    return { etiqueta: t.mensajeEsperar, ayuda: debe ? t.mensajeEsperarAyuda : t.mensajeEsperarOpcional, falta: t.faltaPedido, minimo: debe ? 1 : 0, maximo: TEXTO_MAXIMO }
  })
  protected readonly textoValido = computed(() => this.texto().trim().length >= this.caja().minimo)
  protected readonly companeros = computed(() =>
    this.operadores().filter((o) => o.operadorId !== this.asignadoA()).map((o) => ({ valor: o.operadorId, texto: o.soyYo ? `${o.alias} (vos)` : o.alias })),
  )
  protected readonly sinCompaneros = computed(() => this.acto() === 'reasignar' && !this.error() && this.companeros().length === 0)
  protected readonly prioridades = computed(() =>
    Object.entries(PRIORIDADES).filter(([valor]) => valor !== this.prioridadActual()).map(([valor, p]) => ({ valor, texto: p.texto })),
  )

  abrir(acto: Acto): void {
    this.acto.set(acto)
    this.eleccion.set('')
    this.texto.set('')
    this.intento.set(false)
    this.error.set(null)
    this.firma.limpiar()
    this.abierto.set(true)
    if (acto === 'reasignar') void this.esperarEquipo()
  }

  private async esperarEquipo(): Promise<void> {
    this.esperandoEquipo.set(true)
    try {
      await this.traerEquipo()()
    } catch (e) {
      this.error.set(traducir(e))
    } finally {
      this.esperandoEquipo.set(false)
    }
  }

  protected async confirmar(): Promise<void> {
    if (this.enviando()) return
    this.intento.set(true)
    const pideEleccion = this.acto() === 'reasignar' || this.acto() === 'prioridad'
    if ((pideEleccion && !this.eleccion()) || (this.pideTexto() && !this.textoValido())) return
    const firma = this.acto() === 'CONFIRMAR' ? this.atadura() : null
    if (firma && !this.firma.validar(this.t.faltaCodigo)) return
    this.enviando.set(true)
    this.error.set(null)
    const datos = { eleccion: this.eleccion(), texto: this.texto().trim() }
    try {
      if (firma) await firstValueFrom(this.firma.firmar(firma, (evidenciaMfa) => from(this.ejecutar()(this.acto(), { ...datos, evidenciaMfa }))))
      else await this.ejecutar()(this.acto(), datos)
      this.abierto.set(false)
      this.hecho.emit(this.acto())
    } catch (e) {
      // Un rechazo del segundo factor va al campo del código; lo demás, arriba.
      if (firma) this.firma.fallo(e, (t) => ({ mensaje: traducir(t).mensaje, campo: t.codigo?.startsWith('AP-CU04') ? 'codigo' : undefined }), this.t.faltaCodigo)
      this.error.set(this.firma.error() ? null : traducir(e))
    } finally {
      this.enviando.set(false)
    }
  }
}

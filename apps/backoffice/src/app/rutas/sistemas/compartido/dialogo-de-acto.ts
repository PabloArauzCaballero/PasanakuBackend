import { ChangeDetectionStrategy, Component, computed, effect, input, model, output, signal, untracked } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Boton } from '@aportaya/ui/boton/boton'
import { CampoOTP } from '@aportaya/ui/campo-otp/campo-otp'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import { of, switchMap, tap, type Observable } from 'rxjs'
import { esRechazoDefinitivo, traducirErrorDeGobierno, type CampoDeGobierno, type ErrorDeGobierno } from '../dominio/errores-de-gobierno'
import { esCodigoValido, LARGO_DEL_CODIGO } from '../dominio/paso-de-seguridad'
import { CodigoRecienEnviado, desafioEnCurso, esFactorDeMensaje, origenDelCodigo } from '../dominio/desafio-en-curso'
import { SIN_PEDIR } from '../dominio/firma-atada'
import { AtaduraInvalida, type AtaduraSinMonto } from '../dominio/paso-de-seguridad-v2'

/**
 * El marco de todo acto de gobierno sobre el personal interno (GU-11, decisión de Pablo 2026-11-24): un diálogo con lo
 * propio del acto (proyectado), el **efecto** dicho en claro, el **motivo** y el **código del segundo factor**. Al
 * confirmar abre el desafío, presenta el código, y con la evidencia llama a `accion`. Resuelve lo que cada diálogo
 * repetiría: sin doble envío, lo escrito se conserva ante un fallo, el error va al campo que le corresponde
 * (`motivo`, `codigo`) o, si es de un campo propio del acto (`rol`, `ambito`), se lo entrega a quien proyecta por
 * `error`, y nunca se muestra el texto crudo del servidor. Un fallo sin respuesta (no se sabe si se registró) conserva
 * la evidencia: reintentar manda lo mismo y la clave de idempotencia evita duplicar.
 *
 * Step-up **v2** (B-59, H5.S1.M4): el desafío se ata al acto y a lo que toca (`atadura`: acto de gobierno de
 * `identidad.yaml` 1.1.0 + el id del rol, solicitud, usuario, asignación, cuenta o expediente; sin recurso en las altas).
 * Identidad firma esa atadura en la evidencia y el servicio la compara con su pedido: la evidencia de un acto no sirve
 * para otro. `atadura` es obligatoria: un uso nuevo del diálogo no compila sin decir qué firma.
 *
 * Two-step challenge: it opens when the dialog opens, so the field says where the code comes from (authenticator app or
 * a message identity just sent) BEFORE the person types it. A message code can be resent.
 */
@Component({
  selector: 'ap-dialogo-de-acto',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, AreaDeTexto, Boton, CampoOTP, Dialogo, ErrorDeEnvio],
  template: `
    <ap-dialogo [titulo]="titulo()" [textoDeConfirmar]="enviando() ? 'Confirmando…' : textoDeConfirmar()" [destructivo]="destructivo()" [cargando]="enviando()" [confirmarDeshabilitado]="!puedeEnviar() || enviando()" [puedeDescartar]="puedeCerrar" [(abierto)]="abierto" (confirmar)="enviar()" (cancelar)="abierto.set(false)">
      <fieldset class="campos-del-acto" [disabled]="enviando() || evidenciaPendienteVisible()"><ng-content /></fieldset>
      @if (efecto(); as texto) { <ap-alerta tono="aviso" titulo="Qué va a pasar">{{ texto }}</ap-alerta> }
      <div class="campos">
        <ap-area-de-texto [etiqueta]="etiquetaDeMotivo()" [(valor)]="motivo" [maximo]="maximoDeMotivo()" [deshabilitado]="enviando() || evidenciaPendienteVisible()" [error]="errorDeCampo('motivo')" [ayuda]="'Queda en la auditoría. Mínimo ' + minimoDeMotivo() + ' caracteres.'" />
        <div class="otp">
          <span class="rotulo" aria-hidden="true">Confirmá con tu segundo factor</span>
          <fieldset class="campos-del-acto" [disabled]="enviando() || evidenciaPendienteVisible()"><ap-campo-otp [etiqueta]="origen().etiqueta" [largo]="largo" [(valor)]="codigo" [error]="errorDeCampo('codigo')" /></fieldset>
          <span class="ayuda" data-testid="origen-del-codigo">{{ origen().ayuda }}</span>
          @if (sinPedir()) {
            <span><ap-boton variante="enlace" [deshabilitado]="!valido() || enviando()" (pulsado)="reenviar()">Pedir el código</ap-boton></span>
          } @else if (reenviable()) {
            <span><ap-boton variante="enlace" [cargando]="reenviando()" [deshabilitado]="reenviando() || enviando()" (pulsado)="reenviar()">Mandarme otro código</ap-boton></span>
          }
        </div>
      </div>
      <ap-error-de-envio [error]="errorGeneral()" />
    </ap-dialogo>
  `,
  styles: `
    .campos-del-acto { margin: 0; min-width: 0; padding: 0; border: 0; }
    .campos { display: grid; gap: var(--s4); margin-top: var(--s3); }
    .otp { display: grid; gap: var(--s1); }
    .rotulo { font-weight: 600; color: var(--text-2); }
    .ayuda { font: var(--t-ayuda); color: var(--text-3); }
  `,
})
export class DialogoDeActo {
  readonly titulo = input.required<string>()
  readonly textoDeConfirmar = input.required<string>()
  readonly destructivo = input(false)
  /** Lo que el acto provoca, dicho antes de confirmar (p. ej. «revoca todos sus roles»). */
  readonly efecto = input<string>()
  readonly etiquetaDeMotivo = input('Motivo')
  readonly minimoDeMotivo = input(10)
  readonly maximoDeMotivo = input(200)
  /** Validez de los campos propios del acto (proyectados). */
  readonly valido = input(true)
  /** Lo que se hace con la evidencia del segundo factor y el motivo ya escrito. */
  readonly accion = input.required<(evidencia: string, motivo: string) => Observable<unknown>>()
  /** Qué firma el segundo factor: el acto y el id de lo que toca (sin id en las altas). */
  readonly atadura = input.required<AtaduraSinMonto>()
  /** Los campos propios que quien proyecta señala con `error`. Un error de cualquier otro campo sale arriba: nunca queda sin decir. */
  readonly camposPropios = input<readonly CampoDeGobierno[]>([])
  readonly abierto = model(false)
  /** El último rechazo, para que quien proyecta señale sus campos (`rol`, `ambito`, `vigencia`). */
  readonly error = model<ErrorDeGobierno | null>(null)
  readonly completado = output<unknown>()

  protected readonly largo = LARGO_DEL_CODIGO
  private readonly desafio = desafioEnCurso()
  protected readonly origen = computed(() => (this.sinPedir() ? SIN_PEDIR : origenDelCodigo(this.desafio.factor(), this.largo)))
  protected readonly reenviable = computed(() => esFactorDeMensaje(this.desafio.factor()) && !this.evidenciaPendienteVisible())
  protected readonly reenviando = signal(false)
  /** No challenge yet: what is signed depends on a field still empty, or opening it failed. */
  protected readonly sinPedir = computed(() => this.desafio.factor() === null && !this.reenviando() && !this.evidenciaPendienteVisible())
  protected readonly motivo = signal('')
  protected readonly codigo = signal('')
  protected readonly enviando = signal(false)
  private evidenciaPendiente: string | null = null
  protected readonly puedeCerrar = () => !this.enviando()

  protected readonly puedeEnviar = computed(() => this.valido() && this.motivo().trim().length >= this.minimoDeMotivo() && (this.evidenciaPendienteVisible() || esCodigoValido(this.codigo())))
  private readonly evidenciaPendienteVisible = signal(false)

  protected readonly errorGeneral = computed(() => {
    const e = this.error()
    return e && !(e.campo && ['motivo', 'codigo', ...this.camposPropios()].includes(e.campo)) ? e : null
  })
  protected errorDeCampo(campo: 'motivo' | 'codigo'): string | undefined {
    const e = this.error()
    return e?.campo === campo ? e.mensaje : undefined
  }

  constructor() {
    // Cada vez que se abre, parte limpio: lo escrito de un intento anterior no es de este.
    effect(() => {
      if (!this.abierto()) {
        untracked(() => this.desafio.descartar())
        return
      }
      untracked(() => {
        this.motivo.set('')
        this.codigo.set('')
        this.error.set(null)
        this.enviando.set(false)
        this.evidenciaPendiente = null
        this.evidenciaPendienteVisible.set(false)
        this.abrirDesafio()
      })
    })
  }

  /** Opens the challenge: for a message factor identity sends the code now. A failure here is retried on confirm. */
  private abrirDesafio(aviso?: string): void {
    this.reenviando.set(true)
    this.desafio.abrir(this.atadura()).subscribe({
      next: () => {
        this.reenviando.set(false)
        if (aviso) this.error.set({ mensaje: aviso, campo: 'codigo' })
      },
      error: (e: unknown) => {
        this.reenviando.set(false)
        if (!(e instanceof AtaduraInvalida)) this.error.set(traducirErrorDeGobierno(e, 'No se pudo preparar el código de confirmación. Probá de nuevo.'))
      },
    })
  }

  protected reenviar(): void {
    if (this.reenviando()) return
    this.codigo.set('')
    this.error.set(null)
    this.abrirDesafio()
  }

  protected enviar(): void {
    if (!this.puedeEnviar() || this.enviando()) return
    this.enviando.set(true)
    this.error.set(null)
    const motivo = this.motivo().trim()
    const evidencia$ = this.evidenciaPendiente ? of(this.evidenciaPendiente) : this.desafio.evidencia(this.atadura(), this.codigo())
    evidencia$
      .pipe(
        tap((e) => {
          this.evidenciaPendiente = e
        }),
        switchMap((e) => this.accion()(e, motivo)),
      )
      .subscribe({
        next: (resultado) => {
          this.enviando.set(false)
          this.evidenciaPendiente = null
          this.abierto.set(false)
          this.completado.emit(resultado)
        },
        error: (e: unknown) => {
          if (e instanceof CodigoRecienEnviado) {
            this.enviando.set(false)
            this.codigo.set('')
            this.error.set({ mensaje: 'Te enviamos un código nuevo. Escribilo y confirmá de nuevo.', campo: 'codigo' })
            return
          }
          // Una atadura fuera de contrato no llega a la red: es un defecto de la pantalla, no algo que la persona corrija.
          const traducido = e instanceof AtaduraInvalida ? { mensaje: 'No se pudo preparar la confirmación de este cambio. Recargá la página y volvé a intentarlo.' } : traducirErrorDeGobierno(e, 'No se pudo completar el cambio. Probá de nuevo.')
          this.enviando.set(false)
          // Un rechazo del servidor consume la evidencia; sin respuesta no se sabe, y reintentar lo mismo no duplica.
          if (esRechazoDefinitivo(traducido)) {
            this.evidenciaPendiente = null
            this.codigo.set('')
          }
          this.evidenciaPendienteVisible.set(this.evidenciaPendiente !== null)
          this.error.set(traducido)
          // The challenge was spent on this attempt: a message code is only valid with a new challenge, so send it now.
          if (traducido.campo === 'codigo' && esFactorDeMensaje(this.desafio.factor())) this.abrirDesafio('Ese código no sirve o ya venció. Te enviamos uno nuevo.')
        },
      })
  }
}

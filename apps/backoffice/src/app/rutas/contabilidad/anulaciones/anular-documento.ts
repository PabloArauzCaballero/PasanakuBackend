import { ChangeDetectionStrategy, Component, computed, inject, input, output, signal } from '@angular/core'
import { AccionesDeFila } from '@aportaya/ui/acciones-de-fila/acciones-de-fila'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Campo } from '@aportaya/ui/campo/campo'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import { GrupoRadio } from '@aportaya/ui/grupo-radio/grupo-radio'
import { Icono } from '@aportaya/ui/icono/icono'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { Sesion } from '../../../nucleo/sesion'
import { crearPedidoDeAnulacion, faltantes, mueveDinero, PERMISO_DE, type CasoDelDinero, type DocumentoAnulable } from '../dominio/cu210-anulaciones'
import { textosContabilidad } from '../textos'

/**
 * CU-210 · El botón «Pedir anulación» de un documento y su diálogo. No anula: lo deja esperando a otra persona. Sin el
 * permiso de ese documento no se dibuja; el servidor lo vuelve a exigir.
 */
@Component({
  selector: 'ap-anular-documento',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AccionesDeFila, AreaDeTexto, Campo, Dialogo, ErrorDeEnvio, GrupoRadio, Icono],
  template: `
    @if (puede()) {
      <ap-acciones-de-fila [fila]="nombre()">
        <button type="button" apAccionDeFila [attr.aria-label]="'Pedir anulación: ' + nombre()" (click)="abrir()"><ap-icono nombre="prohibido" tamano="s4" /><span>Pedir anulación</span></button>
      </ap-acciones-de-fila>
    }
    @if (abierto()) {
      <ap-dialogo [titulo]="'Pedir la anulación: ' + nombre()" textoDeConfirmar="Pedir anulación" [destructivo]="true" [cargando]="enviando()" [abierto]="true" [hayCambiosSinGuardar]="motivo().trim() !== '' || numero() !== ''" (abiertoChange)="cambiarApertura($event)" (confirmar)="enviar()" (cancelar)="cambiarApertura(false)">
        <p>{{ t.explicacion[tipo()] }}</p>
        <ap-error-de-envio [error]="errorDeEnvio()" />
        @if (mueveDinero(tipo())) {
          <ap-grupo-radio nombre="caso-de-anulacion" etiqueta="Qué pasó con el dinero" [opciones]="casos()" [(elegido)]="caso" />
          @if (errores().caso; as e) { <p class="error" role="alert">{{ e }}</p> }
          @if (caso() === 'DINERO_VOLVIO') { <ap-campo etiqueta="Número de la devolución" [(valor)]="numero" [error]="errores().numero" ayuda="Está en el comprobante del banco." /> }
        }
        <ap-area-de-texto etiqueta="Motivo" [(valor)]="motivo" [error]="errores().motivo" [maximo]="300" />
      </ap-dialogo>
    }
  `,
  styles: `
    ap-area-de-texto { display: block; margin-top: var(--s3); }
    .error { margin: 0; color: var(--err-texto); font: var(--t-cuerpo-chico); }
  `,
})
export class AnularDocumento {
  protected readonly t = textosContabilidad.anulaciones
  protected readonly mueveDinero = mueveDinero
  protected readonly casos = computed(() =>
    (this.tipo() === 'PAGO' ? (['NUNCA_SALIO', 'DINERO_VOLVIO'] as const) : (['NUNCA_ENTRO', 'DINERO_VOLVIO'] as const)).map((valor) => ({ valor, texto: this.t.caso(this.tipo(), valor) })),
  )
  readonly tipo = input.required<DocumentoAnulable>()
  readonly documentoId = input.required<string>()
  /** Cómo se llama el documento: «Factura F-0001», «Pago de Bs 100,00». */
  readonly nombre = input.required<string>()
  /** Solo tras el 2xx del servidor. */
  readonly pedida = output<void>()

  private readonly sesion = inject(Sesion)
  protected readonly puede = computed(() => this.sesion.puede(PERMISO_DE[this.tipo()]))
  protected readonly abierto = signal(false)
  protected readonly motivo = signal('')
  protected readonly caso = signal('')
  protected readonly numero = signal('')
  protected readonly enviando = signal(false)
  protected readonly errorDeEnvio = signal<ErrorTraducido | null>(null)
  private readonly intentado = signal(false)
  protected readonly errores = computed(() => (this.intentado() ? faltantes(this.tipo(), this.motivo(), this.caso(), this.numero()) : {}))
  private readonly pedir = crearPedidoDeAnulacion()

  protected abrir(): void {
    for (const s of [this.motivo, this.caso, this.numero]) s.set('')
    this.intentado.set(false)
    this.errorDeEnvio.set(null)
    this.abierto.set(true)
  }

  protected cambiarApertura(abierto: boolean): void {
    if (!abierto && !this.enviando()) this.abierto.set(false)
  }

  protected enviar(): void {
    this.intentado.set(true)
    if (this.enviando() || Object.keys(this.errores()).length > 0) return
    this.enviando.set(true)
    this.errorDeEnvio.set(null)
    const delDinero = mueveDinero(this.tipo()) ? { caso: this.caso() as CasoDelDinero, ...(this.caso() === 'DINERO_VOLVIO' ? { numeroDevolucion: this.numero().trim() } : {}) } : {}
    this.pedir(this.tipo(), this.documentoId(), { motivo: this.motivo().trim(), ...delDinero }).subscribe({
      next: () => {
        this.enviando.set(false)
        this.abierto.set(false)
        this.pedida.emit()
      },
      error: (e: ErrorTraducido) => {
        this.enviando.set(false)
        this.errorDeEnvio.set(e)
      },
    })
  }
}

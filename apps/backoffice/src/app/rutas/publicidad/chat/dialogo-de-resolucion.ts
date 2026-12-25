import { ChangeDetectionStrategy, Component, model, output, signal } from '@angular/core'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { MOTIVO_MAXIMO, traducirErrorDelChat, type DecisionDeDenuncia } from '../dominio/cu158-denuncias-chat'
import { textosDelChat } from './textos-del-chat'

/**
 * CU-158 · Confirmar la decisión sobre una denuncia. Pide el motivo (obligatorio, 1–500) y bloquea el botón mientras la
 * petición está en curso (sin doble envío). Ante un error del servidor —p. ej. 409 «ya resuelta»— el diálogo queda abierto con lo
 * escrito y el mensaje del dominio; solo emite `resuelta` tras el 2xx. Presentacional respecto de los datos: quien lo aloja le
 * pasa `enviar`, que llama al servicio.
 */
@Component({
  selector: 'ap-dialogo-de-resolucion',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AreaDeTexto, Dialogo, ErrorDeEnvio],
  template: `
    <ap-dialogo [titulo]="t.decision[decision()].titulo" [textoDeConfirmar]="t.decision[decision()].confirmar" [destructivo]="decision() === 'PROCEDENTE'" [(abierto)]="abierto" [cargando]="enviando()" (confirmar)="confirmar()" (cancelar)="abierto.set(false)">
      <p>{{ t.decision[decision()].pregunta }}</p>
      <ap-area-de-texto [etiqueta]="t.motivoEtiqueta" [ayuda]="t.motivoAyuda" [maximo]="maximo" [(valor)]="motivo" [deshabilitado]="enviando()" [error]="intento() && !motivo().trim() ? t.faltaMotivo : undefined" />
      <ap-error-de-envio [error]="error()" />
    </ap-dialogo>
  `,
})
export class DialogoDeResolucion {
  protected readonly t = textosDelChat
  protected readonly maximo = MOTIVO_MAXIMO
  readonly abierto = model(false)
  /** Llama al servicio; rechaza con el error del contrato. */
  readonly enviar = signal<((decision: DecisionDeDenuncia, motivo: string) => Promise<unknown>) | null>(null)
  readonly resuelta = output<DecisionDeDenuncia>()
  protected readonly decision = signal<DecisionDeDenuncia>('PROCEDENTE')
  protected readonly motivo = signal('')
  protected readonly intento = signal(false)
  protected readonly enviando = signal(false)
  protected readonly error = signal<ErrorTraducido | null>(null)

  abrir(decision: DecisionDeDenuncia, enviar: (decision: DecisionDeDenuncia, motivo: string) => Promise<unknown>): void {
    this.decision.set(decision)
    this.enviar.set(enviar)
    this.motivo.set('')
    this.intento.set(false)
    this.error.set(null)
    this.abierto.set(true)
  }

  async confirmar(): Promise<void> {
    const enviar = this.enviar()
    if (!enviar || this.enviando()) return
    this.intento.set(true)
    const motivo = this.motivo().trim()
    if (!motivo) return
    this.enviando.set(true)
    this.error.set(null)
    try {
      await enviar(this.decision(), motivo)
      this.abierto.set(false)
      this.resuelta.emit(this.decision())
    } catch (e) {
      this.error.set(traducirErrorDelChat(e))
    } finally {
      this.enviando.set(false)
    }
  }
}

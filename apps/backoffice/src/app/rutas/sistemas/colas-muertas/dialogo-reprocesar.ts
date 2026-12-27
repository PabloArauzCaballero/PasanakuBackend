import { ChangeDetectionStrategy, Component, computed, input, model, output, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import { rechazoDeReproceso, reprocesoDeColas, type Rechazo } from '../dominio/colas-muertas'

/** La confirmación del reproceso: qué va a pasar, el motivo que queda registrado y el rechazo, sin perder lo escrito. */
@Component({
  selector: 'ap-dialogo-reprocesar',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, AreaDeTexto, Dialogo, ErrorDeEnvio],
  template: `
    <ap-dialogo titulo="Reprocesar mensajes" [textoDeConfirmar]="enviando() ? 'Enviando…' : 'Reprocesar'" [cargando]="enviando()" [confirmarDeshabilitado]="!puede()" [puedeDescartar]="puedeCerrar" [abierto]="true" (confirmar)="enviar()" (cancelar)="cerrado.emit()">
      <ap-alerta tono="aviso" titulo="Qué va a pasar">Se vuelven a entregar todos los pendientes de «{{ topico() }}». Quien ya los había procesado los descarta. Corregí primero la causa: si no, vuelven a fallar, y después de tres veces quedan apartados.</ap-alerta>
      <ap-area-de-texto etiqueta="Motivo" [(valor)]="motivo" [maximo]="500" [deshabilitado]="enviando()" ayuda="Queda en el registro del sistema. Mínimo 10 caracteres." />
      <ap-error-de-envio [error]="rechazo()" />
    </ap-dialogo>
  `,
  styles: `:host { display: contents; } ap-area-de-texto { display: block; margin-top: var(--s4); }`,
})
export class DialogoReprocesar {
  readonly topico = input.required<string>()
  readonly hecho = output<{ republicados: number; estacionados: number }>()
  /** El rechazo dice que la lista quedó vieja: hay que volver a leerla. */
  readonly desactualizada = output<void>()
  readonly cerrado = output<void>()

  private readonly reprocesar = reprocesoDeColas()
  protected readonly motivo = model('')
  protected readonly enviando = signal(false)
  protected readonly rechazo = signal<Rechazo | null>(null)
  protected readonly puede = computed(() => this.motivo().trim().length >= 10 && !this.enviando())
  protected readonly puedeCerrar = () => !this.enviando()

  protected async enviar(): Promise<void> {
    if (!this.puede()) return
    this.enviando.set(true)
    this.rechazo.set(null)
    try {
      this.hecho.emit(await this.reprocesar(this.topico(), this.motivo().trim()))
    } catch (e) {
      const r = rechazoDeReproceso(e)
      this.rechazo.set(r)
      if (r.releer) this.desactualizada.emit()
    } finally {
      this.enviando.set(false)
    }
  }
}

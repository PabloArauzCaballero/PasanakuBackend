import { ChangeDetectionStrategy, Component, computed, input, output, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Boton } from '@aportaya/ui/boton/boton'
import { DialogoDeConfirmacion } from '@aportaya/ui/dialogo-de-confirmacion/dialogo-de-confirmacion'
import { GrupoRadio } from '@aportaya/ui/grupo-radio/grupo-radio'
import { validarRespuesta, type EntradaRespuestaDeDerecho, type ErroresDeRespuesta } from '../dominio/cu07-derechos'
import { textosDerechos } from './textos'

const T = textosDerechos.responder

/** Presentacional · la respuesta que cierra un pedido. Un pedido de borrar solo ofrece rechazarlo: cumplirlo lleva dos firmas. */
@Component({
  selector: 'ap-responder-derecho',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, AreaDeTexto, Boton, DialogoDeConfirmacion, GrupoRadio],
  styleUrl: './derechos.css',
  template: `
    <form novalidate (submit)="$event.preventDefault(); revisar()">
      @if (!soloRechazar()) {
        <fieldset class="bloque" [disabled]="enviando()"><ap-grupo-radio [etiqueta]="t.resultado" [opciones]="opciones" [(elegido)]="resultado" /></fieldset>
        @if (errores().resultado; as m) { <p class="error-campo" role="alert">{{ m }}</p> }
      }
      <ap-alerta tono="aviso">{{ t.reserva }}</ap-alerta>
      <ap-area-de-texto [etiqueta]="t.texto" [ayuda]="t.ayuda" [maximo]="2000" [error]="errores().respuesta" [deshabilitado]="enviando()" [(valor)]="respuesta" />
      <div class="acciones"><ap-boton [variante]="soloRechazar() ? 'secundario' : 'primario'" tipo="submit" [cargando]="enviando()" [deshabilitado]="enviando()">{{ enviando() ? t.enviando : t.enviar }}</ap-boton></div>
    </form>
    <ap-dialogo-de-confirmacion [titulo]="t.pregunta" [descripcion]="t.consecuencia" [textoDeConfirmar]="t.enviar" [cargando]="enviando()" [(abierto)]="confirmando" (confirmar)="enviar()" />
  `,
})
export class ResponderDerecho {
  readonly soloRechazar = input(false)
  readonly enviando = input(false)
  readonly responder = output<EntradaRespuestaDeDerecho>()
  protected readonly t = T
  protected readonly opciones = Object.entries(T.resultados).map(([valor, texto]) => ({ valor, texto }))
  protected readonly resultado = signal<string | null>(null)
  protected readonly respuesta = signal('')
  protected readonly errores = signal<ErroresDeRespuesta>({})
  protected readonly confirmando = signal(false)
  private readonly elegido = computed(() => (this.soloRechazar() ? 'RECHAZADA' : this.resultado()))

  protected revisar(): void {
    if (this.enviando()) return
    this.errores.set(validarRespuesta(this.elegido(), this.respuesta()))
    if (Object.keys(this.errores()).length === 0) this.confirmando.set(true)
  }

  protected enviar(): void {
    this.confirmando.set(false)
    this.responder.emit({ resultado: this.elegido() as EntradaRespuestaDeDerecho['resultado'], respuesta: this.respuesta().trim() })
  }
}

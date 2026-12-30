import { ChangeDetectionStrategy, Component, computed, input, output, signal } from '@angular/core'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Boton } from '@aportaya/ui/boton/boton'
import { DialogoDeConfirmacion } from '@aportaya/ui/dialogo-de-confirmacion/dialogo-de-confirmacion'
import { GrupoRadio } from '@aportaya/ui/grupo-radio/grupo-radio'
import type { DetalleDeDerecho } from 'clientes/angular/auditoria/model/detalleDeDerecho'
import { validarRespuesta, type EntradaRespuestaDeDerecho, type ErroresDeRespuesta } from '../dominio/cu07-derechos'
import { textosDerechos } from './textos'

const T = textosDerechos.responder

/**
 * Presentacional · la respuesta que cierra un pedido. Se elige entre las que manda el servidor: el texto que lee la persona es fijo, así
 * nadie puede contarle sin querer que la están revisando. La nota queda adentro.
 */
@Component({
  selector: 'ap-responder-derecho',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AreaDeTexto, Boton, DialogoDeConfirmacion, GrupoRadio],
  styleUrl: './derechos.css',
  template: `
    <form novalidate (submit)="$event.preventDefault(); revisar()">
      <fieldset class="bloque" [disabled]="enviando()"><ap-grupo-radio [etiqueta]="t.respuesta" [opciones]="opciones()" [(elegido)]="respuesta" /></fieldset>
      @if (errores().respuesta; as m) { <p class="error-campo" role="alert">{{ m }}</p> }
      @if (texto(); as x) { <section class="bloque" aria-live="polite"><h3>{{ t.loQueLee }}</h3><p class="texto">{{ x }}</p></section> }
      <ap-area-de-texto [etiqueta]="t.nota" [ayuda]="t.notaAyuda" [maximo]="2000" [error]="errores().nota" [deshabilitado]="enviando()" [(valor)]="nota" />
      <div class="acciones"><ap-boton [variante]="secundario() ? 'secundario' : 'primario'" tipo="submit" [cargando]="enviando()" [deshabilitado]="enviando()">{{ enviando() ? t.enviando : t.enviar }}</ap-boton></div>
    </form>
    <ap-dialogo-de-confirmacion [titulo]="t.pregunta" [descripcion]="t.consecuencia" [textoDeConfirmar]="t.enviar" [cargando]="enviando()" [(abierto)]="confirmando" (confirmar)="enviar()" />
  `,
})
export class ResponderDerecho {
  readonly posibles = input.required<DetalleDeDerecho['respuestasPosibles']>()
  /** El camino principal es otro: para un borrado, las dos firmas. */
  readonly secundario = input(false)
  readonly enviando = input(false)
  readonly responder = output<EntradaRespuestaDeDerecho>()
  protected readonly t = T
  protected readonly opciones = computed(() => this.posibles().map((p) => ({ valor: p.respuesta, texto: T.opciones[p.respuesta] ?? p.texto })))
  protected readonly respuesta = signal<string | null>(null)
  protected readonly nota = signal('')
  protected readonly errores = signal<ErroresDeRespuesta>({})
  protected readonly confirmando = signal(false)
  protected readonly texto = computed(() => this.posibles().find((p) => p.respuesta === this.respuesta())?.texto ?? '')

  protected revisar(): void {
    if (this.enviando()) return
    this.errores.set(validarRespuesta(this.respuesta(), this.nota()))
    if (Object.keys(this.errores()).length === 0) this.confirmando.set(true)
  }

  protected enviar(): void {
    this.confirmando.set(false)
    this.responder.emit({ respuesta: this.respuesta() as EntradaRespuestaDeDerecho['respuesta'], notaInterna: this.nota().trim() || null })
  }
}

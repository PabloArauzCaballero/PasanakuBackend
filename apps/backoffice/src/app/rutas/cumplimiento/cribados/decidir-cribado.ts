import { ChangeDetectionStrategy, Component, computed, input, model, output, signal } from '@angular/core'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import { GrupoRadio } from '@aportaya/ui/grupo-radio/grupo-radio'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { AreaDeTexto, opcionesDe } from '../compartido/campos'
import { traducirError } from '../compartido/errores-de-cumplimiento'
import { accionesDeCribados, MAX_FUNDAMENTO, MIN_FUNDAMENTO, type Decision } from '../dominio/cribados'
import { textosCribados } from '../textos-cribados'

export type Acto = 'resolver' | 'liberar' | 'proponer' | 'aprobar'

const T = textosCribados.acciones

/**
 * CU-06 · las cuatro decisiones del cribado, siempre con su porqué. Quien firma es la sesión y el servidor comprueba que sean
 * dos personas. Ninguna se le avisa a la persona (deber de reserva). Lo escrito se conserva si el envío falla.
 */
@Component({
  selector: 'ap-decidir-cribado',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Dialogo, AreaDeTexto, GrupoRadio, ErrorDeEnvio],
  template: `
    <ap-dialogo [titulo]="textos().titulo" [textoDeConfirmar]="textos().confirmar" [abierto]="abierto()" (abiertoChange)="abierto.set($event)" [cargando]="enviando()" (confirmar)="enviar()" (cancelar)="abierto.set(false)">
      <div class="formulario">
        <p>{{ textos().consecuencia }}</p>
        @if (acto() === 'resolver') {
          <ap-grupo-radio [etiqueta]="t.decision" [opciones]="OPCIONES" [elegido]="decision()" (elegidoChange)="decision.set($any($event))" />
          @if (faltaDecision()) { <p class="error" role="alert">{{ t.faltaDecision }}</p> }
        }
        <ap-area-de-texto [etiqueta]="t.fundamento" [(valor)]="fundamento" [ayuda]="t.fundamentoAyuda" [error]="errorDeFundamento()" [maximo]="MAX" />
        <ap-error-de-envio [error]="error()" />
      </div>
    </ap-dialogo>
  `,
  styles: `.formulario { display: grid; gap: var(--s3); } p { margin: 0; } .error { color: var(--err); }`,
})
export class DecidirCribado {
  private readonly acciones = accionesDeCribados()
  protected readonly t = T
  protected readonly OPCIONES = opcionesDe(T.decisiones)
  protected readonly MAX = MAX_FUNDAMENTO

  readonly abierto = model(false)
  readonly acto = input.required<Acto>()
  readonly cribadoId = input('')
  readonly hecho = output<string>()

  protected readonly textos = computed(() => T[this.acto()])
  protected readonly decision = signal<Decision | null>(null)
  protected readonly fundamento = signal('')
  protected readonly faltaDecision = signal(false)
  protected readonly errorDeFundamento = signal<string | undefined>(undefined)
  protected readonly enviando = signal(false)
  protected readonly error = signal<ErrorTraducido | null>(null)

  async enviar(): Promise<void> {
    if (this.enviando()) return
    const acto = this.acto()
    const porque = this.fundamento().trim()
    this.faltaDecision.set(acto === 'resolver' && !this.decision())
    this.errorDeFundamento.set(porque.length < MIN_FUNDAMENTO ? T.fundamentoCorto(MIN_FUNDAMENTO) : undefined)
    this.error.set(null)
    if (this.faltaDecision() || this.errorDeFundamento()) return
    this.enviando.set(true)
    try {
      if (acto === 'resolver') await this.acciones.resolver(this.cribadoId(), this.decision()!, porque)
      else if (acto === 'liberar') await this.acciones.liberar(this.cribadoId(), porque)
      else await this.acciones[acto](porque)
      this.decision.set(null)
      this.fundamento.set('')
      this.abierto.set(false)
      this.hecho.emit(T[acto].recibo)
    } catch (e) {
      this.error.set(traducirError(e))
    } finally {
      this.enviando.set(false)
    }
  }
}

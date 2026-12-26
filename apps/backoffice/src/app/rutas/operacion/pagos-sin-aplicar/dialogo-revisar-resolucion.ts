import { ChangeDetectionStrategy, Component, computed, inject, input, output, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { ORIGEN, type Propuesta } from './dominio/origen'
import { traducirFallo } from './textos'

const MINIMO = 10

/** CU-173 y CU-174 · segundo acto: otra persona aprueba, y se ejecuta en el momento, o rechaza y el pago sigue pendiente. */
@Component({
  selector: 'ap-dialogo-revisar-resolucion',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, AreaDeTexto, Dialogo, ErrorDeEnvio],
  template: `
    <ap-dialogo [titulo]="aprueba() ? 'Aprobar la propuesta' : 'Rechazar la propuesta'" [textoDeConfirmar]="enviando() ? 'Confirmando…' : aprueba() ? 'Aprobar y ejecutar' : 'Rechazar'" [destructivo]="!aprueba()" [cargando]="enviando()" [confirmarDeshabilitado]="!puede()" [abierto]="true" (confirmar)="enviar()" (cancelar)="cerrar.emit()">
      <p class="que">{{ t.acciones[propuesta().accion] }}</p>
      <p class="porque">Motivo de quien lo propuso: {{ propuesta().motivo }}</p>
      @if (aprueba()) {
        <ap-alerta tono="aviso" titulo="Qué va a pasar">{{ t.consecuencias[propuesta().accion] }} Se ejecuta ahora y queda registrado con tu usuario.</ap-alerta>
      } @else {
        <ap-area-de-texto etiqueta="Por qué no" [(valor)]="motivo" [maximo]="300" [deshabilitado]="enviando()" ayuda="Lo lee quien lo propuso. El pago sigue pendiente. Al menos 10 letras." />
      }
      <ap-error-de-envio [error]="error()" />
    </ap-dialogo>
  `,
  styles: `.que { margin: 0; font: var(--t-cuerpo-fuerte); } .porque { margin: var(--s1) 0 var(--s4); color: var(--text-2); overflow-wrap: anywhere; }`,
})
export class DialogoRevisarResolucion {
  readonly propuesta = input.required<Propuesta>()
  readonly aprueba = input.required<boolean>()
  readonly cerrar = output<void>()
  readonly revisado = output<void>()
  private readonly origen = inject(ORIGEN)
  protected readonly t = this.origen.textos
  protected readonly motivo = signal('')
  protected readonly enviando = signal(false)
  protected readonly error = signal<{ mensaje: string } | null>(null)
  protected readonly puede = computed(() => !this.enviando() && (this.aprueba() || this.motivo().trim().length >= MINIMO))

  protected enviar(): void {
    if (!this.puede()) return
    this.enviando.set(true)
    this.error.set(null)
    const id = this.propuesta().id
    const pedido$ = this.aprueba() ? this.origen.aprobar(id) : this.origen.rechazar(id, this.motivo().trim())
    pedido$.subscribe({
      next: () => this.revisado.emit(),
      error: (e: ErrorTraducido) => {
        this.enviando.set(false)
        this.error.set(traducirFallo(e, this.aprueba() ? 'No se pudo aprobar.' : 'No se pudo rechazar.', this.t.noSePuede))
      },
    })
  }
}

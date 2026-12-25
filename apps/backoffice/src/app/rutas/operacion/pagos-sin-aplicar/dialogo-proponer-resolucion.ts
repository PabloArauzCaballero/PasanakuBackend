import { ChangeDetectionStrategy, Component, computed, inject, input, output, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import { GrupoRadio, type OpcionDeRadio } from '@aportaya/ui/grupo-radio/grupo-radio'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { ORIGEN, type PagoSinAplicar } from './dominio/origen'
import { traducirFallo } from './textos'

const MINIMO = 20

/** CU-173 y CU-174 · primer acto: proponer. No mueve plata; la ejecuta otra persona al aprobar. */
@Component({
  selector: 'ap-dialogo-proponer-resolucion',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, AreaDeTexto, Dialogo, ErrorDeEnvio, GrupoRadio],
  template: `
    <ap-dialogo titulo="Proponer cómo resolverlo" [textoDeConfirmar]="enviando() ? 'Enviando…' : 'Enviar a revisión'" [cargando]="enviando()" [confirmarDeshabilitado]="!puede()" [hayCambiosSinGuardar]="!!motivo().trim() && !enviando()" [abierto]="true" (confirmar)="enviar()" (cancelar)="cerrar.emit()">
      <p class="que">{{ pago().motivo }}</p>
      <fieldset [disabled]="enviando()"><ap-grupo-radio etiqueta="Qué hacer" [opciones]="opciones()" [(elegido)]="accion" /></fieldset>
      @if (accion(); as a) { <ap-alerta tono="info">{{ t.consecuencias[a] }}</ap-alerta> }
      <ap-area-de-texto class="motivo" etiqueta="Por qué" [(valor)]="motivo" [maximo]="300" [deshabilitado]="enviando()" ayuda="Contá qué revisaste. Lo lee quien aprueba. Al menos 20 letras." />
      <p class="nota">{{ t.sinDestino }}</p>
      <ap-error-de-envio [error]="error()" />
    </ap-dialogo>
  `,
  styles: `.que { margin: 0 0 var(--s3); font: var(--t-cuerpo-fuerte); } fieldset { border: 0; margin: 0 0 var(--s3); padding: 0; min-width: 0; } .motivo { display: block; margin-top: var(--s4); } .nota { margin: var(--s3) 0 0; color: var(--text-2); font: var(--t-cuerpo-chico); }`,
})
export class DialogoProponerResolucion {
  readonly pago = input.required<PagoSinAplicar>()
  readonly cerrar = output<void>()
  readonly propuesto = output<void>()
  private readonly origen = inject(ORIGEN)
  protected readonly t = this.origen.textos
  protected readonly accion = signal<string | null>(null)
  protected readonly motivo = signal('')
  protected readonly enviando = signal(false)
  protected readonly error = signal<{ mensaje: string } | null>(null)
  protected readonly opciones = computed<OpcionDeRadio[]>(() => this.pago().acciones.map((a) => ({ valor: a, texto: this.t.acciones[a] ?? a })))
  protected readonly puede = computed(() => !this.enviando() && this.accion() !== null && this.motivo().trim().length >= MINIMO)

  protected enviar(): void {
    const accion = this.accion()
    if (!this.puede() || !accion) return
    this.enviando.set(true)
    this.error.set(null)
    this.origen.proponer(this.pago().id, accion, this.motivo().trim()).subscribe({
      next: () => this.propuesto.emit(),
      error: (e: ErrorTraducido) => {
        this.enviando.set(false)
        this.error.set(traducirFallo(e, 'No se pudo enviar la propuesta.', this.t.noSePuede))
      },
    })
  }
}

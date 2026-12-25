import { ChangeDetectionStrategy, Component, computed, effect, input, output, signal, untracked } from '@angular/core'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import type { DocumentoDeSocio } from './dominio/tipos'

const t = {
  titulo: 'Abrir un documento reservado',
  explicacion: 'Puede traer la cédula de una persona. Queda registrado que lo abriste, con el motivo.',
  motivo: 'Para qué lo abrís',
  ayuda: 'Por ejemplo: comparar la cédula con la lista. Sin copiar números.',
  falta: 'Escribí para qué lo abrís, entre 10 y 200 caracteres.',
  abrir: 'Abrir documento',
  cancelar: 'Volver',
}
const LARGO = { min: 10, max: 200 } as const

/** CU-143 · pide el motivo antes de abrir un documento que puede traer datos de una persona. No lo abre: avisa a quien aloja. */
@Component({
  selector: 'ap-apertura-de-documento',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AreaDeTexto, Dialogo],
  template: `
    <ap-dialogo [titulo]="t.titulo" [textoDeConfirmar]="t.abrir" [textoDeCancelar]="t.cancelar" [cargando]="abriendo()" [abierto]="!!documento()" (abiertoChange)="$event || cerrado.emit()" (confirmar)="confirmar()">
      @if (documento()) {
        <div class="cuerpo">
          <p>{{ t.explicacion }}</p>
          <ap-area-de-texto [etiqueta]="t.motivo" [ayuda]="t.ayuda" [maximo]="largo.max" [deshabilitado]="abriendo()" [valor]="motivo()" (valorChange)="motivo.set($event)" [error]="falta() ? t.falta : undefined" />
          @if (error()) { <p class="error" role="alert">{{ error() }}</p> }
        </div>
      }
    </ap-dialogo>
  `,
  styles: `
    .cuerpo { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); }
    p { margin: 0; overflow-wrap: anywhere; }
    .error { color: var(--err-texto); font: var(--t-cuerpo-chico); }
  `,
})
export class AperturaDeDocumento {
  readonly documento = input<DocumentoDeSocio | null>(null)
  readonly abriendo = input(false)
  readonly error = input('')
  readonly cerrado = output<void>()
  readonly conMotivo = output<string>()
  protected readonly t = t
  protected readonly largo = LARGO
  protected readonly motivo = signal('')
  private readonly intento = signal(false)
  private readonly valido = computed(() => this.motivo().trim().length >= LARGO.min && this.motivo().trim().length <= LARGO.max)
  protected readonly falta = computed(() => this.intento() && !this.valido())

  constructor() {
    // Cada documento pide su propio motivo.
    effect(() => {
      this.documento()
      untracked(() => {
        this.motivo.set('')
        this.intento.set(false)
      })
    })
  }

  protected confirmar(): void {
    this.intento.set(true)
    if (this.valido() && !this.abriendo()) this.conMotivo.emit(this.motivo())
  }
}

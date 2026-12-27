import { ChangeDetectionStrategy, Component, input, output, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { GrupoRadio, type OpcionDeRadio } from '@aportaya/ui/grupo-radio/grupo-radio'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { NOTA_MAXIMA, NOTA_MINIMA, tareasDeReclamo, type Decision, type TareaDeReclamo } from '../dominio/cu52-tareas'
import { textosDeTareas } from './textos-de-tareas'

const T = textosDeTareas.resolucion

/** Cerrar la tarea con una decisión y una nota. El servidor vuelve a validar; lo escrito se conserva ante un fallo. */
@Component({
  selector: 'ap-resolucion-de-tarea',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Dialogo, GrupoRadio],
  template: `
    <ap-dialogo [titulo]="T.titulo(tarea().codigo)" [textoDeConfirmar]="T.confirmar" [abierto]="true" [cargando]="enviando()" [hayCambiosSinGuardar]="!!nota().trim() && !enviando()" (confirmar)="enviar()" (cancelar)="cerrar.emit()">
      <p>{{ T.consecuencia }}</p>
      @if (aviso()) { <ap-alerta tono="error">{{ aviso() }}</ap-alerta> }
      <fieldset class="bloque" [disabled]="enviando()"><ap-grupo-radio [etiqueta]="T.decisionEtiqueta" [opciones]="opciones" [(elegido)]="decision" /></fieldset>
      @if (errorDecision()) { <p class="error-campo" role="alert">{{ errorDecision() }}</p> }
      <label for="nota-de-tarea">{{ T.notaEtiqueta }}</label>
      <p class="ayuda" id="nota-de-tarea-ayuda">{{ T.notaAyuda }}</p>
      <textarea id="nota-de-tarea" rows="4" [value]="nota()" [disabled]="enviando()" [attr.aria-invalid]="!!errorNota() || null" [attr.aria-describedby]="errorNota() ? 'nota-de-tarea-ayuda nota-de-tarea-error' : 'nota-de-tarea-ayuda'" (input)="nota.set($any($event.target).value)"></textarea>
      @if (errorNota()) { <p id="nota-de-tarea-error" class="error-campo" role="alert">{{ errorNota() }}</p> }
    </ap-dialogo>
  `,
  styles: `
    .bloque { border: 0; margin: 0; padding: 0; min-width: 0; }
    label { display: block; margin-top: var(--s3); font-weight: 600; color: var(--text-2); }
    .ayuda { margin: 0 0 var(--s1); color: var(--text-2); font: var(--t-cuerpo-chico); }
    textarea { width: 100%; min-height: 6rem; padding: var(--s3); border: var(--borde-fino) solid var(--field-border); border-radius: var(--r-md); font: inherit; background: var(--field); color: var(--text); }
    .error-campo { margin: var(--s1) 0 0; color: var(--err-texto); font-size: .875rem; }
  `,
})
export class ResolucionDeTarea {
  readonly tarea = input.required<TareaDeReclamo>()
  readonly resuelta = output<void>()
  readonly cerrar = output<void>()
  protected readonly T = T
  private readonly api = tareasDeReclamo()
  protected readonly opciones: OpcionDeRadio[] = (Object.keys(T.decisiones) as Decision[]).map((v) => ({ valor: v, texto: T.decisiones[v] }))
  protected readonly decision = signal<string | null>(null)
  protected readonly nota = signal('')
  protected readonly errorDecision = signal('')
  protected readonly errorNota = signal('')
  protected readonly aviso = signal('')
  protected readonly enviando = signal(false)

  protected async enviar(): Promise<void> {
    if (this.enviando()) return
    const decision = this.decision() as Decision | null
    const nota = this.nota().trim()
    this.errorDecision.set(decision ? '' : T.decisionRequerida)
    this.errorNota.set(nota.length < NOTA_MINIMA ? T.notaCorta : nota.length > NOTA_MAXIMA ? T.notaLarga : '')
    if (!decision || this.errorNota()) return
    this.enviando.set(true)
    this.aviso.set('')
    try {
      await this.api.resolver(this.tarea().tareaId, decision, nota)
      this.resuelta.emit()
    } catch (e) {
      this.aviso.set((e as ErrorTraducido).mensaje)
    } finally {
      this.enviando.set(false)
    }
  }
}

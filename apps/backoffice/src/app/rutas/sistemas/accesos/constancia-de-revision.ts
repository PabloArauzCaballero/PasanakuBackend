import { ChangeDetectionStrategy, Component, computed, input, signal } from '@angular/core'
import { Boton } from '@aportaya/ui/boton/boton'
import { Campo } from '@aportaya/ui/campo/campo'
import { Esqueleto } from '@aportaya/ui/esqueleto/esqueleto'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { mensajeDeError } from '../compartido/carga'
import { registroDeRevision, revisionesDeAcceso } from '../dominio/revisiones-de-acceso'

const VISIBLES = 3

/** CU-08 · quién revisó los accesos y cuándo, y el botón para dejar la constancia propia. */
@Component({
  selector: 'ap-constancia-de-revision',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Boton, Campo, Esqueleto, Fecha],
  template: `
    <h2>Constancia de revisión</h2>
    @if (recurso.isLoading()) {
      <ap-esqueleto [lineas]="2" etiqueta="Cargando las constancias de revisión" />
    } @else if (recurso.error()) {
      <p role="alert">No se pudieron cargar las constancias.</p>
      <ap-boton variante="enlace" (pulsado)="recurso.reload()">Volver a intentar</ap-boton>
    } @else if (ultimas().length === 0) {
      <p class="nota">Todavía nadie dejó constancia. Revisá las secciones de arriba y firmala.</p>
    } @else {
      <ul>
        @for (r of ultimas(); track r.id) {
          <li>
            <strong>{{ r.revisadaPorNombre ?? 'Sin nombre registrado' }}</strong> · <ap-fecha [iso]="r.revisadaEn" />
            <span class="nota">{{ r.asignacionesVivas }} accesos vivos, {{ r.asignacionesSinUso }} sin uso hace más de {{ r.diasSinUso }} días@if (r.observacion) { · {{ r.observacion }} }</span>
          </li>
        }
      </ul>
    }
    @if (puedeFirmar()) {
      <div class="firmar">
        <ap-campo etiqueta="Observación (opcional)" [(valor)]="observacion" [error]="observacion().length > 200 ? 'Hasta 200 caracteres.' : undefined" />
        <ap-boton variante="primario" [cargando]="enviando()" [deshabilitado]="enviando() || observacion().length > 200" (pulsado)="firmar()">Dejar constancia</ap-boton>
      </div>
      @if (error()) { <p class="error" role="alert">{{ error() }}</p> }
    }
  `,
  styles: `
    :host { display: grid; gap: var(--s2); padding: var(--s4); border: var(--borde-fino) solid var(--border); border-radius: var(--r-md); background: var(--surface); }
    h2 { margin: 0; font: var(--t-titulo-3); }
    p, ul { margin: 0; padding: 0; }
    ul { display: grid; gap: var(--s2); list-style: none; }
    li { overflow-wrap: anywhere; }
    .nota { display: block; color: var(--text-2); font: var(--t-cuerpo-chico); }
    .firmar { display: flex; flex-wrap: wrap; align-items: flex-end; gap: var(--s3); }
    .firmar ap-campo { flex: 1; min-width: min(100%, 16rem); }
    .error { color: var(--err-texto); font: var(--t-cuerpo-chico); }
  `,
})
export class ConstanciaDeRevision {
  readonly puedeFirmar = input(false)
  private readonly registrar = registroDeRevision()
  protected readonly recurso = revisionesDeAcceso()
  protected readonly ultimas = computed(() => (this.recurso.hasValue() ? this.recurso.value().items.slice(0, VISIBLES) : []))
  protected readonly observacion = signal('')
  protected readonly enviando = signal(false)
  protected readonly error = signal('')
  /** La misma constancia reintentada lleva la misma clave; una nueva, otra. */
  private intento = crypto.randomUUID()

  async firmar(): Promise<void> {
    if (this.enviando()) return
    this.error.set('')
    this.enviando.set(true)
    try {
      await this.registrar(this.observacion().trim(), `revision:${this.intento}`)
      this.intento = crypto.randomUUID()
      this.observacion.set('')
      this.recurso.reload()
    } catch (e) {
      this.error.set(mensajeDeError(e, 'No se pudo dejar la constancia. Probá de nuevo.').mensaje)
    } finally {
      this.enviando.set(false)
    }
  }
}

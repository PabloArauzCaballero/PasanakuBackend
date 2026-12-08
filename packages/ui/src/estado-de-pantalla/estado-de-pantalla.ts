import { NgTemplateOutlet } from '@angular/common'
import { ChangeDetectionStrategy, Component, computed, contentChild, input, output, TemplateRef } from '@angular/core'
import type { ResourceRef, ResourceStatus } from '@angular/core'
import { EstadoVacio } from '../estado-vacio/estado-vacio'
import { EstadoDeError } from '../estado-de-error/estado-de-error'
import { Esqueleto } from '../esqueleto/esqueleto'
import { Girador } from '../girador/girador'

export type MotivoVacio = 'sinDatos' | 'porFiltro' | 'porPermiso'

/** Lo que el interceptor de errores adjunta: el mensaje ya traducido y la traza. */
export type ErrorTraducido = { mensaje: string; trazaId?: string; sinConexion?: boolean; estado?: number }

export const RAMA_DE: Record<ResourceStatus, 'cargando' | 'obsoleto' | 'error' | 'vacioOListo'> = {
  idle: 'vacioOListo',
  loading: 'cargando',
  reloading: 'obsoleto',
  error: 'error',
  resolved: 'vacioOListo',
  local: 'vacioOListo',
}

/**
 * El único organismo que sabe pintar los cuatro estados sobre un `ResourceRef`.
 * Se usa con contenido proyectado para el éxito:
 *
 *   <ap-estado-de-pantalla [recurso]="saldo" [vacio]="esVacio" mensajeVacio="…" (reintentar)="saldo.reload()">
 *     …lo que se muestra cuando hay dato…
 *   </ap-estado-de-pantalla>
 */
@Component({
  selector: 'ap-estado-de-pantalla',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [NgTemplateOutlet, EstadoVacio, EstadoDeError, Esqueleto, Girador],
  host: { 'aria-live': 'polite' },
  template: `
    @switch (rama()) {
    @case ('cargando') {
      <ap-esqueleto class="esqueleto" forma="filas" [lineas]="5" [etiqueta]="etiquetaDeCarga()" />
    }
    @case ('error') {
      <section class="error" role="alert" aria-live="assertive">
        @if (plantillaError(); as tpl) {
          <ng-container *ngTemplateOutlet="tpl; context: { $implicit: error() }" />
        } @else {
          <ap-estado-de-error [anunciar]="false" [titulo]="error().mensaje" [trazaId]="error().trazaId" [conReintento]="!esNoEncontrado()" (reintentar)="reintentar.emit()" />
        }
      </section>
    }
    @default {
      <div [attr.aria-busy]="esObsoleto() ? 'true' : null" [class.obsoleto]="esObsoleto()">
      @if (esObsoleto()) {
        <div class="aviso-actualizando" role="status" aria-live="polite">
          <ap-girador tamano="s4" etiqueta="Actualizando datos" />
          <span>Actualizando…</span>
        </div>
      }
      @if (estaVacio()) {
      <section class="vacio" role="status" aria-live="polite" [class]="'vacio motivo-' + motivoVacio()">
        @if (plantillaVacio(); as tpl) {
          <ng-container *ngTemplateOutlet="tpl; context: { $implicit: motivoVacio() }" />
        } @else {
          <ap-estado-vacio [motivo]="motivoVacio()" [titulo]="mensajeVacio()" [explicacion]="explicacionVacia()" [accionPropia]="accionVacio()" (actuar)="actuarEnVacio.emit()" />
        }
      </section>
      } @else {
        <ng-content />
      }
      </div>
    }
    }
  `,
  styles: `
    :host { display: block; }
    .error { text-align: left; } .vacio { padding: var(--s5); text-align: center; }
    /* El vacío del kit ya es una tarjeta con su relleno: sin esto quedaba metida 24 px respecto del resto de la pantalla. */
    .vacio:has(> ap-estado-vacio) { padding: 0; }
    .mensaje { color: var(--text); margin: 0 0 var(--s2); }
    .traza { color: var(--text-3); font-size: 0.85em; margin: 0 0 var(--s4); }
    .vacio p { color: var(--text-2); margin: 0; }
    .obsoleto { opacity: 0.75; transition: opacity var(--mov-micro) ease; }
    .aviso-actualizando { display: inline-flex; align-items: center; gap: var(--s2); font-size: 0.85rem; color: var(--text-3); margin-bottom: var(--s2); }
    button { min-height: var(--area-tactil); padding: 0 var(--s5); border: 0; border-radius: var(--r-md); background: var(--verde-solido); color: var(--sobre-verde-solido); font: inherit; font-weight: 600; cursor: pointer; }
    button:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
  `,
})
export class EstadoDePantalla<T> {
  readonly recurso = input.required<ResourceRef<T | undefined>>()
  readonly vacio = input<(dato: T) => boolean>()
  readonly mensajeVacio = input.required<string>()
  readonly motivoVacio = input<MotivoVacio>('sinDatos')
  /** El porqué y qué hacer de este vacío en particular; sin pasarlo se deduce del motivo (nunca queda un vacío mudo, regla 95.2.2). */
  readonly explicacionVacia = input<string>()
  readonly etiquetaDeCarga = input('Cargando')
  readonly accionVacio = input<string>()
  readonly reintentar = output<void>()
  readonly actuarEnVacio = output<void>()
  /**
   * H2.S1.M1: el contenido de cada rama lo aporta el consumidor por plantilla con contexto
   * tipado. Opcional — si no se proyecta `<ng-template #plantillaVacio let-motivo>`, la rama
   * vacía sigue mostrando `mensajeVacio()` exactamente como antes (cero cambio de apariencia
   * para los 11 consumidores reales que no la usan).
   */
  readonly plantillaVacio = contentChild<TemplateRef<{ $implicit: MotivoVacio }>, TemplateRef<{ $implicit: MotivoVacio }>>('plantillaVacio', { read: TemplateRef })
  /** Ídem para la rama de error; contexto tipado = `ErrorTraducido` completo (nunca el error crudo del backend). */
  readonly plantillaError = contentChild<TemplateRef<{ $implicit: ErrorTraducido }>, TemplateRef<{ $implicit: ErrorTraducido }>>('plantillaError', { read: TemplateRef })

  readonly rama = computed(() => RAMA_DE[this.recurso().status()])
  readonly esObsoleto = computed(() => this.rama() === 'obsoleto')

  readonly estaVacio = computed(() => {
    const r = this.recurso()
    const pred = this.vacio()
    // Sin petición todavía (`idle`) la pantalla está vacía: dice qué hacer, no queda en blanco.
    if (r.status() === 'idle') return true
    // `value()` lanza en estado de error: se pregunta antes.
    if (!r.hasValue() || pred === undefined) return false
    const dato = r.value()
    return dato !== undefined && pred(dato as T)
  })

  readonly error = computed<ErrorTraducido>(() => {
    const e = this.recurso().error() as unknown
    if (e && typeof e === 'object' && 'mensaje' in e) return e as ErrorTraducido
    return { mensaje: 'Algo salió mal de nuestro lado. Probá de nuevo en un momento.' }
  })
  readonly esNoEncontrado = computed(() => this.error().estado === 404)
}

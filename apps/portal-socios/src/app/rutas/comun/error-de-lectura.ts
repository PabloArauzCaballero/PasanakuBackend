import { ChangeDetectionStrategy, Component, computed, input, output } from '@angular/core'
import { RouterLink } from '@angular/router'
import { EstadoDeError } from '@aportaya/ui/estado-de-error/estado-de-error'
import { Icono } from '@aportaya/ui/icono/icono'
import { sirveReintentar, type ErrorTraducido } from '../../nucleo/errores'

/**
 * El error de una lectura, accionable (regla 95.2.3, R0-637 H8): si repetir sirve, «Volver a intentar»; si no (403, 404,
 * 501), una salida a otra vista y qué hacer, nunca un botón que da lo mismo. Va en la plantilla `#plantillaError` de
 * `ap-estado-de-pantalla` (que no es de L4): el mensaje ya llega traducido, sin el texto crudo del servidor.
 */
@Component({
  selector: 'ap-error-de-lectura',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [EstadoDeError, Icono, RouterLink],
  template: `
    <ap-estado-de-error [anunciar]="false" [titulo]="error().mensaje" [mensaje]="pista()" [trazaId]="error().trazaId" [conReintento]="reintentable()" (reintentar)="reintentar.emit()" />
    @if (!reintentable()) { <a class="salida" [routerLink]="alternativa().ruta"><ap-icono nombre="chevronDerecha" tamano="s4" />{{ alternativa().texto }}</a> }
  `,
  styles: `
    :host { display: grid; justify-items: center; gap: var(--s3); }
    .salida { display: inline-flex; align-items: center; gap: var(--s1); min-height: var(--area-tactil); padding: 0 var(--s3); border-radius: var(--r-md); color: var(--brand-texto); font: var(--t-cuerpo-fuerte); }
    .salida:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
  `,
})
export class ErrorDeLectura {
  readonly error = input.required<ErrorTraducido>()
  readonly alternativa = input<{ ruta: string; texto: string }>({ ruta: '/analitica', texto: 'Ir a Analítica' })
  readonly reintentar = output<void>()
  protected readonly reintentable = computed(() => sirveReintentar(this.error()))
  protected readonly pista = computed(() => {
    if (this.reintentable()) return undefined
    return this.error().estado === 501
      ? 'Mientras tanto, podés seguir con el resto del portal.'
      : 'Si creés que deberías verlo, pedíselo a quien administra tu negocio.'
  })
}

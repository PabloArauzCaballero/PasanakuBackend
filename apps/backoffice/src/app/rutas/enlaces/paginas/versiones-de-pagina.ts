import { ChangeDetectionStrategy, Component, computed, input, output, signal } from '@angular/core'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDeSeccion } from '@aportaya/ui/cabecera-de-seccion/cabecera-de-seccion'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import { EstadoDeError } from '@aportaya/ui/estado-de-error/estado-de-error'
import { EstadoVacio } from '@aportaya/ui/estado-vacio/estado-vacio'
import { Esqueleto } from '@aportaya/ui/esqueleto/esqueleto'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { traducirError } from '../../publicidad/dominio/lotes-por-cursor'
import { accionesDePagina, recursoDeVersiones, type PaginaPublicable, type VersionDePagina } from '../dominio/cu186-paginas'
import { textosPaginas } from './textos-de-paginas'

/** CU-186 · Las versiones que se publicaron o se pidieron. Restaurar crea una versión nueva con ese contenido. */
@Component({
  selector: 'ap-versiones-de-pagina',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Boton, CabeceraDeSeccion, ErrorDeEnvio, EstadoDeError, EstadoVacio, Esqueleto, Fecha],
  template: `
    <ap-cabecera-de-seccion [titulo]="t.titulo" />
    @if (fallo(); as e) { <ap-estado-de-error [mensaje]="e.mensaje" [trazaId]="e.trazaId" (reintentar)="versiones.reload()" /> }
    @else if (versiones.hasValue()) {
      <ol>
        @for (v of versiones.value().items; track v.versionId) {
          <li>
            <span><strong>{{ t.version }} {{ v.numero }}</strong> · {{ t.estados[v.estado] }} · <ap-fecha [iso]="v.propuestaEn" /></span>
            @if (v.motivoDecision) { <span>«{{ v.motivoDecision }}»</span> }
            @if (puedeRestaurar() && v.estado === 'REEMPLAZADA') { <ap-boton [cargando]="enviando() === v.versionId" (pulsado)="restaurar(v)">{{ t.restaurar }}</ap-boton> }
          </li>
        } @empty { <li><ap-estado-vacio [titulo]="t.vacio" [explicacion]="t.vacio" /></li> }
      </ol>
      <ap-error-de-envio [error]="error()" />
    } @else { <ap-esqueleto [lineas]="3" etiqueta="Cargando las versiones" /> }
  `,
  styles: `
    :host { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s3); min-width: 0; }
    ol { list-style: none; margin: 0; padding: 0; display: grid; gap: var(--s3); }
    li { display: grid; justify-items: start; gap: var(--s1); overflow-wrap: anywhere; }
  `,
})
export class VersionesDePagina {
  private readonly acciones = accionesDePagina()
  readonly paginaId = input.required<string>()
  readonly version = input.required<number>()
  readonly puedeRestaurar = input(false)
  readonly restaurada = output<PaginaPublicable>()
  protected readonly t = textosPaginas.versiones
  protected readonly versiones = recursoDeVersiones(() => this.paginaId(), () => this.version())
  protected readonly fallo = computed(() => (this.versiones.error() ? traducirError(this.versiones.error()) : null))
  protected readonly enviando = signal('')
  protected readonly error = signal<ErrorTraducido | null>(null)

  protected async restaurar(v: VersionDePagina): Promise<void> {
    if (this.enviando()) return
    this.enviando.set(v.versionId)
    this.error.set(null)
    try {
      this.restaurada.emit(await this.acciones.restaurar(this.paginaId(), v.versionId, this.version()))
    } catch (e) {
      this.error.set(traducirError(e))
    } finally {
      this.enviando.set('')
    }
  }
}

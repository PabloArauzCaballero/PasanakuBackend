import { ChangeDetectionStrategy, Component, inject, input, output, signal } from '@angular/core'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDeSeccion } from '@aportaya/ui/cabecera-de-seccion/cabecera-de-seccion'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import { EntradaDecisionDeVersionDecisionEnum as Decision } from 'clientes/angular/publicidad/model/entradaDecisionDeVersion'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { Sesion } from '../../../nucleo/sesion'
import { traducirError } from '../../publicidad/dominio/lotes-por-cursor'
import { accionesDePagina, type PaginaPublicable, type VersionDePagina } from '../dominio/cu186-paginas'
import { textosPaginas } from './textos-de-paginas'
import { BloquesDePaginaVista } from '@aportaya/ui/bloques-de-pagina/bloques-de-pagina-vista'

/** CU-186 · La segunda persona ve el contenido con cada destino a la vista y aprueba o rechaza con motivo. */
@Component({
  selector: 'ap-aprobacion-de-version',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AreaDeTexto, Boton, CabeceraDeSeccion, ErrorDeEnvio, BloquesDePaginaVista],
  template: `
    <ap-cabecera-de-seccion [titulo]="t.titulo" />
    <p>{{ t.revisa }}</p>
    <ap-bloques-de-pagina-vista [bloques]="version().bloques" [conDestinos]="true" />
    @if (version().esPropia) { <p>{{ t.esTuya }}</p> }
    @else if (!puedeAprobar) { <p>{{ t.sinPermiso }}</p> }
    @else {
      <ap-area-de-texto [etiqueta]="t.motivo" [maximo]="300" [(valor)]="motivo" [error]="falta()" />
      <div class="acciones">
        <ap-boton variante="primario" [cargando]="enviando()" (pulsado)="decidir(si)">{{ t.aprobar }}</ap-boton>
        <ap-boton [deshabilitado]="enviando()" (pulsado)="decidir(no)">{{ t.rechazar }}</ap-boton>
      </div>
      <ap-error-de-envio [error]="error()" />
    }
  `,
  styles: `
    :host { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s3); min-width: 0; }
    p { margin: 0; }
    .acciones { display: flex; flex-wrap: wrap; gap: var(--s2); }
  `,
})
export class AprobacionDeVersion {
  private readonly acciones = accionesDePagina()
  readonly paginaId = input.required<string>()
  readonly version = input.required<VersionDePagina>()
  readonly decidido = output<PaginaPublicable>()
  protected readonly t = textosPaginas.aprobacion
  protected readonly si = Decision.Aprobar
  protected readonly no = Decision.Rechazar
  protected readonly puedeAprobar = inject(Sesion).puede('ENLACES_APROBAR')
  protected readonly motivo = signal('')
  protected readonly falta = signal<string | undefined>(undefined)
  protected readonly enviando = signal(false)
  protected readonly error = signal<ErrorTraducido | null>(null)

  protected async decidir(decision: Decision): Promise<void> {
    if (this.enviando()) return
    const motivo = this.motivo().trim()
    this.falta.set(decision === Decision.Rechazar && !motivo ? this.t.motivoObligatorio : undefined)
    if (this.falta()) return
    this.enviando.set(true)
    this.error.set(null)
    try {
      this.decidido.emit(await this.acciones.decidir(this.paginaId(), this.version().versionId, { decision, ...(motivo ? { motivo } : {}) }))
    } catch (e) {
      this.error.set(traducirError(e))
    } finally {
      this.enviando.set(false)
    }
  }
}

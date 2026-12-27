import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core'
import { RouterLink } from '@angular/router'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { Esqueleto } from '@aportaya/ui/esqueleto/esqueleto'
import { EstadoDeError } from '@aportaya/ui/estado-de-error/estado-de-error'
import { EstadoVacio } from '@aportaya/ui/estado-vacio/estado-vacio'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { TONO_DE_EXPEDIENTE } from '../../publicidad/socios/bandeja-de-socios'
import { recursoDeExpediente } from '../../publicidad/socios/dominio/expedientes'
import { traducirRechazo } from '../../publicidad/socios/dominio/rechazos'
import { SeccionDeCribado } from '../../publicidad/socios/seccion-de-cribado'
import { SeccionDeDocumentos } from '../../publicidad/socios/seccion-de-documentos'
import { textosSocios } from '../../publicidad/socios/textos'
import { MarcoDeCumplimiento } from '../compartido/marco'
import { textosNegocios } from './textos'

/**
 * CU-143 · un negocio visto por Cumplimiento: sus documentos, que abre con motivo, y el control en listas. Las dos secciones son
 * las del alta, en solo lectura: acá no se carga, no se criba ni se decide.
 */
@Component({
  selector: 'ap-ficha-de-negocio',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ChipEstado, Esqueleto, EstadoDeError, EstadoVacio, MarcoDeCumplimiento, RouterLink, SeccionDeCribado, SeccionDeDocumentos],
  template: `
    <a class="volver" routerLink="/cumplimiento/negocios">← {{ t.volver }}</a>
    @if (expediente.isLoading() && !expediente.hasValue()) {
      <ap-esqueleto forma="filas" [lineas]="6" [etiqueta]="t.cargando" />
    } @else if (expediente.error()) {
      @if (error()?.estado === 403) { <ap-estado-vacio motivo="porPermiso" [titulo]="t.sinPermiso" icono="candado" /> }
      @else if (error()?.estado === 404) { <ap-estado-vacio [titulo]="t.noExiste" [explicacion]="t.explicacionNoExiste" icono="sinResultados" /> }
      @else { <ap-estado-de-error [mensaje]="mensaje()" [trazaId]="error()?.trazaId" (reintentar)="expediente.reload()" /> }
    } @else if (expediente.value(); as e) {
      <ap-marco-de-cumplimiento [titulo]="e.razonSocial" [proposito]="t.propositoDeLaFicha" icono="banco">
        <ap-chip-estado acciones [tono]="tono[e.estado]">{{ estados[e.estado] }}</ap-chip-estado>
        <ap-seccion-de-documentos class="tarjeta" [socioId]="e.socioId" [documentos]="e.documentos" [editable]="false" [abreReservados]="true" />
        <ap-seccion-de-cribado class="tarjeta" [expediente]="e" [editable]="false" />
      </ap-marco-de-cumplimiento>
    }
  `,
  styles: `
    :host { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); min-width: 0; }
    .volver { color: var(--brand-texto); font: var(--t-cuerpo-fuerte); text-decoration: none; min-height: var(--area-tactil); display: inline-flex; align-items: center; justify-self: start; }
    .volver:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
    .tarjeta { padding: var(--s5); border: var(--borde-fino) solid var(--border); border-radius: var(--r-lg); background: var(--surface); }
  `,
})
export class FichaDeNegocio {
  /** De la ruta (`withComponentInputBinding`). */
  readonly socioId = input.required<string>()
  protected readonly t = textosNegocios
  protected readonly estados = textosSocios.estados
  protected readonly tono = TONO_DE_EXPEDIENTE
  protected readonly expediente = recursoDeExpediente(() => this.socioId())
  protected readonly error = computed(() => this.expediente.error() as Partial<ErrorTraducido> | undefined)
  protected readonly mensaje = computed(() => traducirRechazo(this.error()).mensaje)
}

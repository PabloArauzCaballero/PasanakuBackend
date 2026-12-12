import { ChangeDetectionStrategy, Component, computed, input, output, resource, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Boton } from '@aportaya/ui/boton/boton'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import { EstadoDePantalla } from '@aportaya/ui/estado-de-pantalla/estado-de-pantalla'
import type { Observable } from 'rxjs'
import { operacionesDePlantillas, type PlantillaEnLista, type VersionDePlantillaDetalle } from '../dominio/cu80-cu83-mensajeria'
import { leerErrorDeFormulario, type ErrorDeFormulario } from './errores-de-mensajeria'
import { TIPOS_DE_VARIABLE } from './formulario-de-version'
import { canalLegible, textosMensajeria } from './textos-mensajeria'

const t = textosMensajeria.revisar
const tipoLegible = (tipo: string) => TIPOS_DE_VARIABLE.find((x) => x.valor === tipo)?.texto ?? tipo

/**
 * L11 · Revisión de cuatro ojos de una versión PENDIENTE: lee el texto (`verVersionDePlantilla`) y la aprueba
 * (`/aprobacion`) o la rechaza con motivo (`/rechazo`). Si la propuso quien mira (`propuestaPorMi`), ambos botones quedan
 * deshabilitados con la explicación; el servidor lo valida igual (AP-CU80-10) y ese rechazo también se muestra legible.
 */
@Component({
  selector: 'ap-dialogo-revisar-version',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, AreaDeTexto, Boton, ChipEstado, Dialogo, ErrorDeEnvio, EstadoDePantalla],
  template: `
    <ap-dialogo [titulo]="t.titulo(fila().codigo, fila().version)" [textoDeConfirmar]="enviando() === 'aprobar' ? 'Aprobando…' : t.aprobar" [cargando]="enviando() === 'aprobar'" [confirmarDeshabilitado]="!sePuedeDecidir() || enviando() !== null" [puedeDescartar]="puedeCerrar" [abierto]="true" (confirmar)="aprobar()" (cancelar)="cerrar.emit()">
      <ap-estado-de-pantalla [recurso]="detalle" mensajeVacio="No encontramos esta versión." explicacionVacio="Recargá la lista de plantillas: puede que ya no exista." etiquetaDeCarga="Cargando el texto a revisar" (reintentar)="detalle.reload()">
        @if (dato(); as d) {
          <dl class="resumen">
            <div><dt>Canal</dt><dd>{{ canal(d.canal) }}</dd></div>
            <div><dt>Idioma</dt><dd>{{ d.idioma }}</dd></div>
            <div><dt>Revisión</dt><dd><ap-chip-estado [tono]="revision(d.estadoRevision).tono">{{ revision(d.estadoRevision).texto }}</ap-chip-estado></dd></div>
            <div><dt>Asunto</dt><dd>{{ d.asunto || t.sinAsunto }}</dd></div>
          </dl>
          <p class="rotulo">Cuerpo</p>
          <pre class="cuerpo">{{ d.cuerpo }}</pre>
          <p class="rotulo">Variables</p>
          @if (d.variables.length === 0) { <p class="nota">{{ t.sinVariables }}</p> }
          @else { <ul class="variables">@for (v of d.variables; track v.nombre) { <li><code>{{ v.nombre }}</code> · {{ tipo(v.tipo) }}</li> }</ul> }
          @if (d.propuestaPorMi) { <ap-alerta tono="info">{{ t.propia }}</ap-alerta> }
          @else if (d.estadoRevision !== 'PENDIENTE') { <ap-alerta tono="info">{{ t.yaRevisada(revision(d.estadoRevision).texto) }}</ap-alerta> }
          @else {
            <div class="rechazo">
              <ap-area-de-texto [etiqueta]="t.motivo" [(valor)]="motivo" [maximo]="300" [deshabilitado]="enviando() !== null" [ayuda]="t.motivoAyuda" [error]="errorDeMotivo()" />
              <ap-boton variante="peligro" [cargando]="enviando() === 'rechazar'" [deshabilitado]="!motivoValido() || enviando() !== null" (pulsado)="rechazar()">{{ enviando() === 'rechazar' ? 'Rechazando…' : t.rechazar }}</ap-boton>
            </div>
          }
        }
      </ap-estado-de-pantalla>
      <ap-error-de-envio [error]="error()" />
    </ap-dialogo>
  `,
  styles: `
    .resumen { display: grid; gap: var(--s2); margin: 0 0 var(--s3); padding: var(--s3); border: var(--borde-fino) solid var(--border); border-radius: var(--r-md); background: var(--surface-2); }
    .resumen div { display: flex; flex-wrap: wrap; align-items: center; gap: var(--s2); }
    dt { min-width: calc(var(--s7) * 2); font: var(--t-cuerpo-chico); color: var(--text-2); }
    dd { margin: 0; font: var(--t-cuerpo-chico); color: var(--text); overflow-wrap: anywhere; }
    .rotulo { margin: var(--s2) 0 var(--s1); font-weight: 600; color: var(--text-2); }
    .cuerpo { margin: 0; padding: var(--s3); max-height: calc(var(--s7) * 5); overflow: auto; white-space: pre-wrap; overflow-wrap: anywhere; border-radius: var(--r-md); background: var(--surface-2); color: var(--text); font-family: var(--f-mono); }
    .variables { margin: 0 0 var(--s3); padding-left: var(--s4); color: var(--text); }
    .nota { margin: 0 0 var(--s3); font: var(--t-cuerpo-chico); color: var(--text-3); }
    code { font-family: var(--f-mono); }
    .rechazo { display: grid; gap: var(--s2); justify-items: start; margin-top: var(--s3); padding-top: var(--s3); border-top: var(--borde-fino) solid var(--border); }
    .rechazo ap-area-de-texto { width: 100%; }
  `,
})
export class DialogoRevisarVersion {
  readonly fila = input.required<PlantillaEnLista>()
  readonly cerrar = output<void>()
  readonly revisada = output<{ codigo: string; version: number; aprobada: boolean }>()

  protected readonly t = t
  protected readonly canal = canalLegible
  protected readonly tipo = tipoLegible
  private readonly operaciones = operacionesDePlantillas()
  protected readonly detalle = resource({ params: () => this.fila().versionId, loader: ({ params }) => this.operaciones.version(params) })
  protected readonly dato = computed(() => (this.detalle.hasValue() ? this.detalle.value() : undefined))
  protected readonly motivo = signal('')
  protected readonly enviando = signal<'aprobar' | 'rechazar' | null>(null)
  protected readonly error = signal<ErrorDeFormulario | null>(null)
  protected readonly puedeCerrar = () => this.enviando() === null
  protected readonly sePuedeDecidir = computed(() => this.dato()?.estadoRevision === 'PENDIENTE' && !this.dato()?.propuestaPorMi)
  protected readonly motivoValido = computed(() => this.motivo().trim().length >= 3 && this.motivo().trim().length <= 300)
  protected readonly errorDeMotivo = computed(() => (this.motivo().trim() !== '' && !this.motivoValido() ? 'El motivo tiene que tener entre 3 y 300 caracteres.' : undefined))

  protected revision(estado: string) {
    return textosMensajeria.revision[estado] ?? { texto: estado, tono: 'neutro' as const }
  }

  protected aprobar(): void {
    if (this.enviando() !== null || !this.sePuedeDecidir()) return
    this.decidir('aprobar', this.operaciones.aprobar(this.fila().versionId))
  }

  protected rechazar(): void {
    if (this.enviando() !== null || !this.sePuedeDecidir() || !this.motivoValido()) return
    this.decidir('rechazar', this.operaciones.rechazar(this.fila().versionId, this.motivo().trim()))
  }

  private decidir(accion: 'aprobar' | 'rechazar', peticion: Observable<VersionDePlantillaDetalle>): void {
    this.enviando.set(accion)
    this.error.set(null)
    peticion.subscribe({
      next: (d) => {
        this.enviando.set(null)
        this.revisada.emit({ codigo: d.codigo ?? this.fila().codigo, version: d.version ?? this.fila().version, aprobada: accion === 'aprobar' })
      },
      error: (e: unknown) => {
        this.enviando.set(null)
        this.error.set(leerErrorDeFormulario(e, textosMensajeria.errores))
      },
    })
  }
}

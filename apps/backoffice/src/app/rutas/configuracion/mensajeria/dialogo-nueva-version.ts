import { ChangeDetectionStrategy, Component, computed, input, linkedSignal, output, resource, signal } from '@angular/core'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import { EstadoDePantalla } from '@aportaya/ui/estado-de-pantalla/estado-de-pantalla'
import { operacionesDePlantillas, type PlantillaEnLista, type VersionPropuesta } from '../dominio/cu80-cu83-mensajeria'
import { CamposDeVersion } from './campos-de-version'
import { errorDelCampo, errorGeneral, leerErrorDeFormulario, type ErrorDeFormulario } from './errores-de-mensajeria'
import { entradaDeVersion, erroresDeVersion, versionCompleta, type TipoDeVariable } from './formulario-de-version'
import { canalLegible, textosMensajeria } from './textos-mensajeria'

/**
 * L11 · Editar una plantilla = proponer una versión nueva (`proponerVersionDePlantilla`, `POST
 * /notificaciones/plantillas/{plantillaId}/versiones` con `Idempotency-Key`). Arranca con el texto de la versión de la
 * fila (`verVersionDePlantilla`) para no reescribirlo; la versión nueva nace PENDIENTE y la aprueba otra persona.
 */
@Component({
  selector: 'ap-dialogo-nueva-version',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [CamposDeVersion, Dialogo, ErrorDeEnvio, EstadoDePantalla],
  template: `
    <ap-dialogo [titulo]="'Nueva versión de ' + fila().codigo" [textoDeConfirmar]="enviando() ? 'Proponiendo…' : 'Proponer versión'" [cargando]="enviando()" [confirmarDeshabilitado]="!detalle.hasValue() || !esValida() || enviando()" [puedeDescartar]="puedeCerrar" [abierto]="true" (confirmar)="proponer()" (cancelar)="cerrar.emit()">
      <p class="nota">Canal {{ canal() }}. Parte del texto de la versión {{ fila().version }}; la nueva queda pendiente hasta que otra persona la apruebe.</p>
      <ap-estado-de-pantalla [recurso]="detalle" mensajeVacio="No encontramos el texto de esta versión." explicacionVacio="Recargá la lista de plantillas y volvé a abrir la versión." etiquetaDeCarga="Cargando el texto vigente" (reintentar)="detalle.reload()">
        <ap-campos-de-version [(idioma)]="idioma" [(asunto)]="asunto" [(cuerpo)]="cuerpo" [(tipos)]="tipos" [errores]="erroresDeCampos()" [deshabilitado]="enviando()" />
      </ap-estado-de-pantalla>
      <ap-error-de-envio [error]="general()" />
    </ap-dialogo>
  `,
  styles: `.nota { margin: 0 0 var(--s3); font: var(--t-cuerpo-chico); color: var(--text-2); }`,
})
export class DialogoNuevaVersion {
  readonly fila = input.required<PlantillaEnLista>()
  readonly cerrar = output<void>()
  readonly propuesta = output<VersionPropuesta & { codigo: string }>()

  private readonly operaciones = operacionesDePlantillas()
  protected readonly detalle = resource({ params: () => this.fila().versionId, loader: ({ params }) => this.operaciones.version(params) })
  private readonly base = computed(() => (this.detalle.hasValue() ? this.detalle.value() : undefined))
  protected readonly canal = computed(() => canalLegible(this.fila().canal))
  protected readonly idioma = linkedSignal(() => this.base()?.idioma ?? this.fila().idioma)
  protected readonly asunto = linkedSignal(() => this.base()?.asunto ?? '')
  protected readonly cuerpo = linkedSignal(() => this.base()?.cuerpo ?? '')
  protected readonly tipos = linkedSignal<Readonly<Record<string, TipoDeVariable>>>(() => Object.fromEntries((this.base()?.variables ?? []).map((v) => [v.nombre, v.tipo as TipoDeVariable])))
  protected readonly enviando = signal(false)
  protected readonly error = signal<ErrorDeFormulario | null>(null)
  private readonly textoEnviado = signal<string | null>(null)
  protected readonly puedeCerrar = () => !this.enviando()
  protected readonly general = computed(() => errorGeneral(this.error()))
  private readonly borrador = computed(() => ({ idioma: this.idioma(), asunto: this.asunto(), cuerpo: this.cuerpo(), tipos: this.tipos() }))
  protected readonly erroresDeCampos = computed(() => {
    const locales = erroresDeVersion(this.borrador())
    const igual = this.textoEnviado() === `${this.asunto()}\n${this.cuerpo()}`
    return { ...locales, variables: locales['variables'] ?? (igual ? errorDelCampo(this.error(), 'variables') : undefined) }
  })

  protected esValida(): boolean {
    return versionCompleta(this.borrador()) && !this.erroresDeCampos().variables
  }

  protected proponer(): void {
    if (this.enviando() || !this.esValida()) return
    this.enviando.set(true)
    this.error.set(null)
    this.textoEnviado.set(`${this.asunto()}\n${this.cuerpo()}`)
    const { plantillaId, codigo } = this.fila()
    this.operaciones.proponerVersion(plantillaId, entradaDeVersion(this.borrador())).subscribe({
      next: (v) => {
        this.enviando.set(false)
        this.propuesta.emit({ ...v, codigo })
      },
      error: (e: unknown) => {
        this.enviando.set(false)
        this.error.set(leerErrorDeFormulario(e, textosMensajeria.errores))
      },
    })
  }
}

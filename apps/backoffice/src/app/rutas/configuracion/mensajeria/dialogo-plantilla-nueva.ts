import { ChangeDetectionStrategy, Component, computed, output, signal } from '@angular/core'
import { Campo } from '@aportaya/ui/campo/campo'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import { ListaDeOpciones, type Opcion } from '@aportaya/ui/lista-de-opciones/lista-de-opciones'
import { operacionesDePlantillas, type EntradaPlantillaNueva, type VersionPropuesta } from '../dominio/cu80-cu83-mensajeria'
import { CamposDeVersion } from './campos-de-version'
import { errorDelCampo, errorGeneral, leerErrorDeFormulario, type ErrorDeFormulario } from './errores-de-mensajeria'
import { entradaDeVersion, erroresDeVersion, versionCompleta, type TipoDeVariable } from './formulario-de-version'
import { CANALES, textosMensajeria } from './textos-mensajeria'

const CODIGO = /^[A-Z0-9_]{3,50}$/
const CATEGORIAS: Opcion[] = [
  { valor: 'UTILITY', texto: 'Servicio (avisos de la operación)' },
  { valor: 'AUTHENTICATION', texto: 'Autenticación (códigos de acceso)' },
  { valor: 'MARKETING', texto: 'Promoción' },
]

/**
 * L11 · Proponer una plantilla nueva con su primera versión (`proponerPlantilla`, `POST /notificaciones/plantillas` con
 * `Idempotency-Key`). Nace PENDIENTE: la aprueba otra persona. Un rechazo del servidor va a su campo (código repetido,
 * evento desconocido, variables) y lo escrito queda; mientras viaja, confirmar está bloqueado (sin doble envío).
 */
@Component({
  selector: 'ap-dialogo-plantilla-nueva',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Campo, CamposDeVersion, Dialogo, ErrorDeEnvio, ListaDeOpciones],
  template: `
    <ap-dialogo titulo="Nueva plantilla" [textoDeConfirmar]="enviando() ? 'Proponiendo…' : 'Proponer plantilla'" [cargando]="enviando()" [confirmarDeshabilitado]="!esValida() || enviando()" [puedeDescartar]="puedeCerrar" [abierto]="true" (confirmar)="proponer()" (cancelar)="cerrar.emit()">
      <p class="nota">Queda pendiente hasta que otra persona la apruebe; mientras tanto no rige ningún mensaje.</p>
      <div class="fila">
        <ap-campo etiqueta="Código" [(valor)]="codigo" [deshabilitado]="enviando()" ayuda="Mayúsculas, números y _ (3 a 50), por ejemplo AVISO_DE_CUOTA." [error]="errorDe('codigo')" />
        <ap-campo etiqueta="Evento que la usa" [(valor)]="evento" [deshabilitado]="enviando()" ayuda="El tipo de evento notificable, tal como está en el catálogo." [error]="errorDe('evento')" />
        <ap-lista-de-opciones etiqueta="Canal" [opciones]="canales" [(valor)]="canal" [deshabilitado]="enviando()" />
        <ap-lista-de-opciones etiqueta="Categoría para el proveedor" [opciones]="categorias" [(valor)]="categoria" [deshabilitado]="enviando()" />
      </div>
      <ap-campo etiqueta="Descripción" [(valor)]="descripcion" [deshabilitado]="enviando()" ayuda="Para qué sirve, en una frase (hasta 200 caracteres)." [error]="errorDe('descripcion')" />
      <ap-campos-de-version [(idioma)]="idioma" [(asunto)]="asunto" [(cuerpo)]="cuerpo" [(tipos)]="tipos" [errores]="erroresDeCampos()" [deshabilitado]="enviando()" />
      <ap-error-de-envio [error]="general()" />
    </ap-dialogo>
  `,
  styles: `
    .nota { margin: 0 0 var(--s3); font: var(--t-cuerpo-chico); color: var(--text-2); }
    .fila { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(100%, 14rem), 1fr)); gap: var(--s3); margin-bottom: var(--s3); }
    ap-campo { margin-bottom: var(--s3); }
  `,
})
export class DialogoPlantillaNueva {
  readonly cerrar = output<void>()
  readonly propuesta = output<VersionPropuesta & { codigo: string }>()

  private readonly operaciones = operacionesDePlantillas()
  protected readonly canales: Opcion[] = Object.entries(CANALES).map(([valor, texto]) => ({ valor, texto }))
  protected readonly categorias = CATEGORIAS
  protected readonly codigo = signal('')
  protected readonly evento = signal('')
  protected readonly canal = signal('CORREO')
  protected readonly categoria = signal('UTILITY')
  protected readonly descripcion = signal('')
  protected readonly idioma = signal('es-BO')
  protected readonly asunto = signal('')
  protected readonly cuerpo = signal('')
  protected readonly tipos = signal<Readonly<Record<string, TipoDeVariable>>>({})
  protected readonly enviando = signal(false)
  protected readonly error = signal<ErrorDeFormulario | null>(null)
  protected readonly puedeCerrar = () => !this.enviando()
  protected readonly general = computed(() => errorGeneral(this.error()))
  private readonly borrador = computed(() => ({ idioma: this.idioma(), asunto: this.asunto(), cuerpo: this.cuerpo(), tipos: this.tipos() }))
  /** Lo que se mandó: el rechazo del servidor sigue pegado a su campo solo mientras ese campo no cambie. */
  private readonly enviado = signal<Record<string, string>>({})
  protected readonly erroresDeCampos = computed(() => {
    const locales = erroresDeVersion(this.borrador())
    const textoIgual = this.enviado()['texto'] === `${this.asunto()}\n${this.cuerpo()}`
    return { ...locales, variables: locales['variables'] ?? (textoIgual ? errorDelCampo(this.error(), 'variables') : undefined) }
  })

  protected errorDe(campo: 'codigo' | 'evento' | 'descripcion'): string | undefined {
    const v = this[campo]().trim()
    if (campo === 'codigo' && v && !CODIGO.test(v)) return 'Usá mayúsculas, números y _ (de 3 a 50), sin espacios.'
    if (campo === 'evento' && v.length > 40) return 'El evento admite hasta 40 caracteres.'
    if (campo === 'descripcion' && v.length > 200) return 'La descripción admite hasta 200 caracteres.'
    return this.enviado()[campo] === v ? errorDelCampo(this.error(), campo) : undefined
  }

  protected esValida(): boolean {
    const obligatorios = [this.codigo(), this.evento(), this.descripcion()].every((v) => v.trim() !== '')
    const formato = (['codigo', 'evento', 'descripcion'] as const).every((c) => !this.errorDe(c))
    return obligatorios && formato && !this.erroresDeCampos().variables && versionCompleta(this.borrador())
  }

  protected proponer(): void {
    if (this.enviando() || !this.esValida()) return
    this.enviando.set(true)
    this.error.set(null)
    const codigo = this.codigo().trim()
    this.enviado.set({ codigo, evento: this.evento().trim(), descripcion: this.descripcion().trim(), texto: `${this.asunto()}\n${this.cuerpo()}` })
    const entrada: EntradaPlantillaNueva = {
      codigo,
      evento: this.evento().trim(),
      canal: this.canal() as EntradaPlantillaNueva['canal'],
      descripcion: this.descripcion().trim(),
      categoriaProveedor: this.categoria() as EntradaPlantillaNueva['categoriaProveedor'],
      version: entradaDeVersion(this.borrador()),
    }
    this.operaciones.proponerPlantilla(entrada).subscribe({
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

import { ChangeDetectionStrategy, Component, computed, output, signal } from '@angular/core'
import { Campo } from '@aportaya/ui/campo/campo'
import { Casilla } from '@aportaya/ui/casilla/casilla'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import { errorDelCampo, errorGeneral, leerErrorDeFormulario, type ErrorDeFormulario, type TextosDeError } from '../../configuracion/mensajeria/errores-de-mensajeria'
import { creadorDeProveedor, type ProveedorDeMensajeriaResumen } from './dominio/alta-de-proveedor'

type CampoDeAlta = 'codigo' | 'nombre' | 'canales' | 'urlBase' | 'referenciaCredenciales' | 'limite' | 'prioridad'

const CANALES = [
  { valor: 'CORREO', texto: 'Correo' },
  { valor: 'SMS', texto: 'SMS' },
  { valor: 'WHATSAPP', texto: 'WhatsApp' },
  { valor: 'PUSH', texto: 'Notificación push' },
  { valor: 'LLAMADA_VOZ', texto: 'Llamada de voz' },
]
const CODIGO = /^[A-Z0-9_]{3,30}$/
const REFERENCIA = /^[A-Z][A-Z0-9_]{2,119}$/
const URL_HTTPS = /^https:\/\/\S+$/
const ENTERO = /^\d+$/

const ERRORES: TextosDeError = {
  porCodigo: {
    'AP-CU83-07': { mensaje: 'Ya existe un proveedor con ese código. Elegí otro.', campo: 'codigo' },
    'AP-CU83-08': { mensaje: 'Alguno de los canales no es válido. Elegí entre los de la lista.', campo: 'canales' },
  },
  sinPermiso: 'Tu rol no puede dar de alta proveedores: hace falta ADMIN_PLATAFORMA. Pedíselo a quien administra los accesos.',
  invalido: 'El servidor rechazó algún dato. Revisá los campos y probá de nuevo.',
  generico: 'No se pudo dar de alta. Probá de nuevo en un momento; lo que escribiste sigue acá.',
}

/**
 * L11 · Alta de un proveedor de mensajería (`darDeAltaProveedorDeMensajeria`). Nace INACTIVO y el formulario lo avisa.
 * Cada error va a su campo (el código repetido del servidor también); lo escrito se conserva ante un rechazo y confirmar
 * se bloquea mientras viaja. La credencial se pide por NOMBRE de secreto: el valor nunca pasa por esta pantalla.
 */
@Component({
  selector: 'ap-dialogo-alta-proveedor',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Campo, Casilla, Dialogo, ErrorDeEnvio],
  template: `
    <ap-dialogo titulo="Dar de alta un proveedor de mensajería" [textoDeConfirmar]="enviando() ? 'Dando de alta…' : 'Dar de alta'" [cargando]="enviando()" [confirmarDeshabilitado]="!esValido() || enviando()" [puedeDescartar]="puedeCerrar" [abierto]="true" (confirmar)="guardar()" (cancelar)="cerrar.emit()">
      <p class="nota">Nace <strong>inactivo</strong>: no despacha nada hasta que se active y se conecte la integración real.</p>
      <div class="campos">
        <ap-campo etiqueta="Código" [(valor)]="codigo" [deshabilitado]="enviando()" ayuda="Mayúsculas, números y _ (3 a 30), por ejemplo SMS_ANDINO." [error]="errorDe('codigo')" />
        <ap-campo etiqueta="Nombre" [(valor)]="nombre" [deshabilitado]="enviando()" ayuda="Cómo lo reconoce el equipo (hasta 80 caracteres)." [error]="errorDe('nombre')" />
        <ap-campo etiqueta="URL base de la API" tipo="text" [(valor)]="urlBase" [deshabilitado]="enviando()" ayuda="Empieza con https://" [error]="errorDe('urlBase')" />
        <ap-campo etiqueta="Nombre del secreto de credenciales" [(valor)]="referencia" [deshabilitado]="enviando()" ayuda="El NOMBRE de la variable o secreto del entorno (por ejemplo SMS_ANDINO_TOKEN), nunca el valor de la clave." [error]="errorDe('referenciaCredenciales')" />
        <ap-campo etiqueta="Límite de mensajes por segundo" tipo="number" modoDeEntrada="numeric" [(valor)]="limite" [deshabilitado]="enviando()" ayuda="Entero entre 1 y 10000." [error]="errorDe('limite')" />
        <ap-campo etiqueta="Prioridad" tipo="number" modoDeEntrada="numeric" [(valor)]="prioridad" [deshabilitado]="enviando()" ayuda="Entero entre 1 y 100: el número más bajo se prueba primero." [error]="errorDe('prioridad')" />
      </div>
      <fieldset class="canales" [attr.aria-describedby]="errorDe('canales') ? 'alta-proveedor-canales-error' : null">
        <legend>Canales que atiende</legend>
        @for (c of opciones; track c.valor) {
          <ap-casilla [marcada]="canales().includes(c.valor)" (marcadaChange)="alternar(c.valor, $event)" [deshabilitada]="enviando()">{{ c.texto }}</ap-casilla>
        }
        @if (errorDe('canales'); as e) { <p class="error" id="alta-proveedor-canales-error" role="alert">{{ e }}</p> }
      </fieldset>
      <ap-error-de-envio [error]="general()" />
    </ap-dialogo>
  `,
  styles: `
    .nota { margin: 0 0 var(--s3); font: var(--t-cuerpo-chico); color: var(--text-2); }
    .campos { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(100%, 14rem), 1fr)); gap: var(--s3); margin-bottom: var(--s3); }
    .canales { display: flex; flex-wrap: wrap; gap: var(--s1) var(--s4); margin: 0; padding: var(--s3); border: var(--borde-fino) solid var(--border); border-radius: var(--r-md); min-width: 0; }
    legend { padding: 0 var(--s1); font-weight: 600; color: var(--text-2); }
    .error { flex-basis: 100%; margin: 0; font: var(--t-cuerpo-chico); color: var(--err-texto); }
  `,
})
export class DialogoAltaProveedor {
  readonly cerrar = output<void>()
  readonly creado = output<ProveedorDeMensajeriaResumen>()

  private readonly crear = creadorDeProveedor()
  protected readonly opciones = CANALES
  protected readonly codigo = signal('')
  protected readonly nombre = signal('')
  protected readonly urlBase = signal('')
  protected readonly referencia = signal('')
  protected readonly limite = signal('10')
  protected readonly prioridad = signal('50')
  protected readonly canales = signal<string[]>([])
  protected readonly enviando = signal(false)
  protected readonly error = signal<ErrorDeFormulario | null>(null)
  /** El rechazo del servidor queda pegado a su campo solo mientras ese campo no cambie. */
  private readonly enviado = signal<Record<string, string>>({})
  protected readonly puedeCerrar = () => !this.enviando()
  protected readonly general = computed(() => errorGeneral(this.error()))

  private valorDe(campo: CampoDeAlta): string {
    if (campo === 'canales') return this.canales().join(',')
    if (campo === 'referenciaCredenciales') return this.referencia().trim()
    return this[campo]().trim()
  }

  protected errorDe(campo: CampoDeAlta): string | undefined {
    const v = this.valorDe(campo)
    const local = v === '' ? undefined : this.formato(campo, v)
    return local ?? (this.enviado()[campo] === v ? errorDelCampo(this.error(), campo) : undefined)
  }

  private formato(campo: CampoDeAlta, v: string): string | undefined {
    const rango = (min: number, max: number) => (ENTERO.test(v) && +v >= min && +v <= max ? undefined : `Tiene que ser un entero entre ${min} y ${max}.`)
    switch (campo) {
      case 'codigo': return CODIGO.test(v) ? undefined : 'Usá mayúsculas, números y _ (de 3 a 30), sin espacios.'
      case 'nombre': return v.length <= 80 ? undefined : 'El nombre admite hasta 80 caracteres.'
      case 'urlBase': return URL_HTTPS.test(v) ? undefined : 'Tiene que empezar con https:// (no se aceptan conexiones sin cifrar).'
      case 'referenciaCredenciales': return REFERENCIA.test(v) ? undefined : 'Es un nombre de secreto: empieza con mayúscula y sigue con mayúsculas, números o _ (3 a 120).'
      case 'limite': return rango(1, 10000)
      case 'prioridad': return rango(1, 100)
      default: return undefined
    }
  }

  protected alternar(canal: string, marcada: boolean): void {
    this.canales.update((cs) => (marcada ? [...cs.filter((c) => c !== canal), canal] : cs.filter((c) => c !== canal)))
  }

  protected esValido(): boolean {
    const campos: CampoDeAlta[] = ['codigo', 'nombre', 'canales', 'urlBase', 'referenciaCredenciales', 'limite', 'prioridad']
    return campos.every((c) => this.valorDe(c) !== '' && !this.errorDe(c))
  }

  protected guardar(): void {
    if (this.enviando() || !this.esValido()) return
    this.enviando.set(true)
    this.error.set(null)
    const campos: CampoDeAlta[] = ['codigo', 'nombre', 'canales', 'urlBase', 'referenciaCredenciales', 'limite', 'prioridad']
    this.enviado.set(Object.fromEntries(campos.map((c) => [c, this.valorDe(c)])))
    const alta = {
      codigo: this.valorDe('codigo'),
      nombre: this.valorDe('nombre'),
      canales: [...this.canales()],
      urlBase: this.valorDe('urlBase'),
      referenciaCredenciales: this.valorDe('referenciaCredenciales'),
      limiteMensajesPorSegundo: Number(this.valorDe('limite')),
      prioridad: Number(this.valorDe('prioridad')),
    }
    this.crear(alta).subscribe({
      next: (p) => {
        this.enviando.set(false)
        this.creado.emit(p)
      },
      error: (e: unknown) => {
        this.enviando.set(false)
        this.error.set(leerErrorDeFormulario(e, ERRORES))
      },
    })
  }
}

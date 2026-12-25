import { ChangeDetectionStrategy, Component, effect, input, model, output, signal, untracked } from '@angular/core'
import type { UsuarioDelSocio } from 'clientes/angular/publicidad'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { CajonLateral } from '@aportaya/ui/cajon-lateral/cajon-lateral'
import { Campo } from '@aportaya/ui/campo/campo'
import { ClaveDeOperacion } from '../../nucleo/clave-de-operacion'
import type { ErrorTraducido } from '../../nucleo/errores'
import { errorDeFormulario, type ErrorDeFormulario } from '../../nucleo/errores-de-campo'
import type { Plano } from '../../nucleo/plano'
import { crearApiDeUsuarios, enPalabras } from './dominio/api-de-usuarios'
import { faltaDe, type Acceso, type MiAlcance } from './dominio/permisos'
import { EditorDeAcceso } from './editor-de-acceso'

type CampoDeInvitacion = 'nombre' | 'correo' | 'telefono' | 'fechaNacimiento'
const POR_CODIGO: Partial<Record<string, CampoDeInvitacion>> = { 'AP-CU145-01': 'correo', 'AP-CU145-07': 'correo', 'AP-CU145-10': 'telefono' }

/**
 * CU-145 · invitar a una persona al portal. Identidad le manda el enlace por correo; el correo no se vuelve a mostrar después
 * (la lista lo enmascara). El teléfono y el nacimiento se piden solo si ese correo no tiene cuenta (AP-CU145-09). Lo escrito
 * se conserva ante un error y el botón se bloquea al enviar; un reintento usa la misma clave y no duplica la invitación.
 */
@Component({
  selector: 'ap-invitacion-de-usuario',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, CajonLateral, Campo, EditorDeAcceso],
  template: `
    <ap-cajon-lateral titulo="Invitar a una persona" [(abierto)]="abierto">
      <form novalidate (submit)="$event.preventDefault(); invitar()">
        <p class="intro">Le llega un correo con un enlace para crear su clave y su segundo factor. El enlace es de un solo uso y vence. Cada persona entra con su propio usuario: no compartan el mismo.</p>
        <ap-campo etiqueta="Nombre y apellido" autocompletar="off" [(valor)]="nombre" [error]="errorDe('nombre')" (valorChange)="error.set(null)" />
        <ap-campo etiqueta="Correo" tipo="email" autocompletar="off" [(valor)]="correo" [error]="errorDe('correo')" (valorChange)="error.set(null)" ayuda="El de la persona en tu negocio." />
        @if (cuentaNueva()) {
          <div role="status"><ap-alerta tono="info">Esa persona todavía no tiene cuenta. Completá estos dos datos y se la creamos con la invitación.</ap-alerta></div>
          <ap-campo etiqueta="Teléfono (con código de país)" tipo="tel" autocompletar="off" [(valor)]="telefono" [error]="errorDe('telefono')" (valorChange)="error.set(null)" ayuda="Por ejemplo, +591 seguido del número." />
          <ap-campo etiqueta="Fecha de nacimiento" tipo="date" autocompletar="off" [(valor)]="nacimiento" [error]="errorDe('fechaNacimiento')" (valorChange)="error.set(null)" />
        }
        @if (abierto()) { <ap-editor-de-acceso [(acceso)]="acceso" [miAlcance]="miAlcance()" [intento]="intentado()" /> }
        @if (error(); as e) { @if (!e.campo) { <ap-alerta tono="error">{{ e.mensaje }}</ap-alerta> } }
      </form>
      <ap-boton acciones variante="fantasma" [deshabilitado]="enviando()" (pulsado)="abierto.set(false)">Cancelar</ap-boton>
      <ap-boton acciones variante="primario" icono="enviar" [cargando]="enviando()" (pulsado)="invitar()">{{ enviando() ? 'Enviando invitación…' : 'Enviar invitación' }}</ap-boton>
    </ap-cajon-lateral>
  `,
  styles: `
    form { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); }
    .intro { margin: 0; color: var(--text-2); }
  `,
})
export class InvitacionDeUsuario {
  private readonly api = crearApiDeUsuarios()
  private readonly clave = new ClaveDeOperacion()
  readonly abierto = model(false)
  readonly miAlcance = input.required<MiAlcance>()
  readonly invitado = output<Plano<UsuarioDelSocio>>()
  protected readonly nombre = signal('')
  protected readonly correo = signal('')
  protected readonly telefono = signal('')
  protected readonly nacimiento = signal('')
  protected readonly cuentaNueva = signal(false)
  protected readonly acceso = signal<Acceso>(this.inicial(true))
  protected readonly enviando = signal(false)
  protected readonly intentado = signal(false)
  protected readonly error = signal<ErrorDeFormulario<CampoDeInvitacion> | null>(null)

  constructor() {
    effect(() => {
      if (!this.abierto()) return
      for (const c of [this.nombre, this.correo, this.telefono, this.nacimiento]) c.set('')
      this.cuentaNueva.set(false)
      this.acceso.set(untracked(() => this.inicial(this.miAlcance().todas)))
      this.intentado.set(false)
      this.error.set(null)
    })
  }

  /** Lo mínimo: «a medida» y sin nada marcado. Dar de más por omisión es el error caro. */
  private inicial(todas: boolean): Acceso {
    return { plantilla: 'A_MEDIDA', permisos: new Set(), todas, sucursales: new Set() }
  }

  private faltas(): Partial<Record<CampoDeInvitacion, string>> {
    const f: Partial<Record<CampoDeInvitacion, string>> = {}
    if (this.nombre().trim().length < 3) f.nombre = 'Escribí el nombre y apellido de la persona.'
    if (!/^\S+@\S+\.\S+$/.test(this.correo().trim())) f.correo = 'Escribí un correo válido, por ejemplo ventas@tunegocio.com.'
    if (this.cuentaNueva() && !/^\+[1-9]\d{7,14}$/.test(this.telefono().replace(/\s/g, ''))) f.telefono = 'Escribilo con el código de país, por ejemplo +59170000000.'
    if (this.cuentaNueva() && !this.nacimiento()) f.fechaNacimiento = 'Elegí la fecha de nacimiento.'
    return f
  }

  protected errorDe(campo: CampoDeInvitacion): string | undefined {
    const e = this.error()
    if (e?.campo === campo) return e.mensaje
    return this.intentado() ? this.faltas()[campo] : undefined
  }

  protected invitar(): void {
    if (this.enviando()) return
    this.intentado.set(true)
    if (Object.keys(this.faltas()).length || faltaDe(this.acceso())) return
    this.enviando.set(true)
    const deCuenta = this.cuentaNueva() ? { telefono: this.telefono().replace(/\s/g, ''), fechaNacimiento: this.nacimiento() } : {}
    this.api.invitar({ nombre: this.nombre().trim(), correo: this.correo().trim(), ...deCuenta }, this.acceso(), this.clave.valor()).subscribe({
      next: (u) => {
        this.clave.cerrar()
        this.enviando.set(false)
        this.invitado.emit(u)
        this.abierto.set(false)
      },
      error: (crudo: ErrorTraducido) => {
        const e = enPalabras(crudo)
        this.clave.cerrar(e)
        this.enviando.set(false)
        if (e.codigo === 'AP-CU145-09' && !this.cuentaNueva()) {
          this.cuentaNueva.set(true)
          this.intentado.set(false)
          return
        }
        this.error.set(errorDeFormulario(e, POR_CODIGO, ['nombre', 'correo', 'telefono', 'fechaNacimiento']))
      },
    })
  }
}

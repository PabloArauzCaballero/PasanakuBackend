import { ChangeDetectionStrategy, Component, effect, model, output, signal } from '@angular/core'
import type { UsuarioDelSocio } from 'clientes/angular/publicidad'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { CajonLateral } from '@aportaya/ui/cajon-lateral/cajon-lateral'
import { Campo } from '@aportaya/ui/campo/campo'
import { GrupoRadio } from '@aportaya/ui/grupo-radio/grupo-radio'
import { crearApiDelSocio } from '../../nucleo/api-del-socio'
import { ClaveDeOperacion } from '../../nucleo/clave-de-operacion'
import type { ErrorTraducido } from '../../nucleo/errores'
import { errorDeFormulario, type ErrorDeFormulario } from '../../nucleo/errores-de-campo'
import type { Plano } from '../../nucleo/plano'
import type { Rol } from '../../nucleo/roles'
import { OPCIONES_DE_ROL } from './dominio/usuarios'

type CampoDeInvitacion = 'nombre' | 'correo' | 'rol'
const POR_CODIGO: Partial<Record<string, CampoDeInvitacion>> = { 'AP-CU145-01': 'correo', 'AP-CU145-07': 'correo' }

/**
 * CU-145 · invitar a una persona al portal (solo ADMIN). Identidad le manda el enlace por correo; el correo no se
 * vuelve a mostrar después (la lista lo enmascara). Lo escrito se conserva ante un error y el botón se bloquea al
 * enviar; un reintento usa la misma clave y no duplica la invitación (503 AP-CU145-05).
 */
@Component({
  selector: 'ap-invitacion-de-usuario',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, CajonLateral, Campo, GrupoRadio],
  template: `
    <ap-cajon-lateral titulo="Invitar a una persona" [(abierto)]="abierto">
      <form novalidate (submit)="$event.preventDefault(); invitar()">
        <p class="intro">Le llega un correo con un enlace para crear su clave y su segundo factor. El enlace es de un solo uso y vence: si no llega a usarlo a tiempo, lo invitás de nuevo.</p>
        <ap-campo etiqueta="Nombre y apellido" autocompletar="off" [(valor)]="nombre" [error]="errorDe('nombre')" (valorChange)="error.set(null)" />
        <ap-campo etiqueta="Correo" tipo="email" autocompletar="off" [(valor)]="correo" [error]="errorDe('correo')" (valorChange)="error.set(null)" ayuda="El de la persona en tu negocio." />
        <ap-grupo-radio etiqueta="Rol" variante="tarjetas" [opciones]="opciones" [(elegido)]="rol" />
        @if (errorDe('rol'); as e) { <ap-alerta tono="error">{{ e }}</ap-alerta> }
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
  private readonly api = crearApiDelSocio()
  private readonly clave = new ClaveDeOperacion()
  readonly abierto = model(false)
  readonly invitado = output<Plano<UsuarioDelSocio>>()
  protected readonly opciones = OPCIONES_DE_ROL
  protected readonly nombre = signal('')
  protected readonly correo = signal('')
  protected readonly rol = signal<string | null>('VENTAS')
  protected readonly enviando = signal(false)
  protected readonly intentado = signal(false)
  protected readonly error = signal<ErrorDeFormulario<CampoDeInvitacion> | null>(null)

  constructor() {
    effect(() => {
      if (!this.abierto()) return
      this.nombre.set('')
      this.correo.set('')
      this.rol.set('VENTAS')
      this.intentado.set(false)
      this.error.set(null)
    })
  }

  private faltas(): Partial<Record<CampoDeInvitacion, string>> {
    const f: Partial<Record<CampoDeInvitacion, string>> = {}
    if (this.nombre().trim().length < 3) f.nombre = 'Escribí el nombre y apellido de la persona.'
    if (!/^\S+@\S+\.\S+$/.test(this.correo().trim())) f.correo = 'Escribí un correo válido, por ejemplo ventas@tunegocio.com.'
    if (!this.rol()) f.rol = 'Elegí qué rol va a tener.'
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
    if (Object.keys(this.faltas()).length) return
    this.enviando.set(true)
    this.api.invitarUsuario({ nombre: this.nombre().trim(), correo: this.correo().trim(), rol: this.rol() as Rol }, this.clave.valor()).subscribe({
      next: (u) => {
        this.clave.cerrar()
        this.enviando.set(false)
        this.invitado.emit(u)
        this.abierto.set(false)
      },
      error: (e: ErrorTraducido) => {
        this.clave.cerrar(e)
        this.enviando.set(false)
        this.error.set(errorDeFormulario(e, POR_CODIGO, ['nombre', 'correo', 'rol']))
      },
    })
  }
}

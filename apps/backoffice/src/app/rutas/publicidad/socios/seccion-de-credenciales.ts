import { ChangeDetectionStrategy, Component, computed, input, output, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { Campo } from '@aportaya/ui/campo/campo'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import { accionesDeCredenciales } from './dominio/credenciales'
import { errorDe, errorGeneral, traducirRechazo, type Rechazo } from './dominio/rechazos'
import type { UsuarioDelSocio } from './dominio/tipos'
import { textosSocios } from './textos'

const t = textosSocios.credenciales
const CORREO = /^[^\s@]+@[^\s@]+\.[^\s@]+$/
const TELEFONO = /^\+[1-9]\d{7,14}$/

/** Mayor de 18 hoy, comparando fechas ISO como texto (sin husos). */
export function esMayorDeEdad(iso: string, hoy = new Date()): boolean {
  const limite = `${hoy.getFullYear() - 18}-${String(hoy.getMonth() + 1).padStart(2, '0')}-${String(hoy.getDate()).padStart(2, '0')}`
  return /^\d{4}-\d{2}-\d{2}$/.test(iso) && iso > '1900-01-01' && iso <= limite
}

/**
 * CU-145 · Invitar a una persona administradora del socio. El rol va fijo en ADMIN: a los demás los invita ella desde el
 * portal. Doble clic → un solo pedido, y repetir lo mismo no manda otro correo. Si el correo todavía no tiene cuenta (422
 * AP-CU145-09) se piden, recién ahí, el teléfono y el nacimiento: a quien ya es cliente de la app no se le pregunta nada.
 */
@Component({
  selector: 'ap-seccion-de-credenciales',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, Campo, ErrorDeEnvio],
  template: `
    @if (enviado(); as u) { <div role="status"><ap-alerta tono="ok">{{ u.invitacionEnviada === false ? t.yaEntraba : t.enviadas(u.correoEnmascarado ?? '') }}</ap-alerta></div> }
    <form class="formulario" novalidate (submit)="$event.preventDefault(); enviar()">
      <ap-campo [etiqueta]="t.nombre" autocompletar="off" [(valor)]="nombre" [error]="errNombre()" />
      <ap-campo [etiqueta]="t.correo" tipo="email" autocompletar="off" [(valor)]="correo" [error]="errCorreo()" />
      @if (cuentaNueva()) {
        <div role="status"><ap-alerta tono="info">{{ t.cuentaNueva }}</ap-alerta></div>
        <ap-campo [etiqueta]="t.telefono" [ayuda]="t.ayudaTelefono" tipo="tel" autocompletar="off" [(valor)]="telefono" [error]="errTelefono()" />
        <ap-campo [etiqueta]="t.nacimiento" tipo="date" autocompletar="off" [(valor)]="nacimiento" [error]="errNacimiento()" />
      }
      <ap-error-de-envio [error]="general()" />
      <ap-boton tipo="submit" variante="primario" icono="enviar" [cargando]="enviando()" [deshabilitado]="enviando()">{{ t.enviar }}</ap-boton>
    </form>
  `,
  styles: `
    :host { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s3); }
    .formulario { display: grid; gap: var(--s3); max-width: 36rem; }
    ap-boton { justify-self: start; }
  `,
})
export class SeccionDeCredenciales {
  readonly socioId = input.required<string>()
  readonly enviada = output<UsuarioDelSocio>()

  private readonly acciones = accionesDeCredenciales()
  protected readonly t = t
  protected readonly nombre = signal('')
  protected readonly correo = signal('')
  protected readonly telefono = signal('')
  protected readonly nacimiento = signal('')
  protected readonly cuentaNueva = signal(false)
  protected readonly intento = signal(false)
  protected readonly intentoDeCuenta = signal(false)
  protected readonly enviando = signal(false)
  protected readonly enviado = signal<UsuarioDelSocio | null>(null)
  protected readonly rechazo = signal<Rechazo | null>(null)
  protected readonly general = computed(() => errorGeneral(this.rechazo()))
  protected readonly errNombre = computed(() => (this.intento() && this.nombre().trim().length < 2 ? textosSocios.cuenta.obligatorio : undefined))
  protected readonly errCorreo = computed(() =>
    this.intento() && !CORREO.test(this.correo().trim()) ? t.correoInvalido : errorDe(this.rechazo(), 'correo'),
  )
  protected readonly errTelefono = computed(() =>
    this.intentoDeCuenta() && !TELEFONO.test(this.telefono().replace(/\s/g, '')) ? t.telefonoInvalido : errorDe(this.rechazo(), 'telefono'),
  )
  protected readonly errNacimiento = computed(() => (this.intentoDeCuenta() && !esMayorDeEdad(this.nacimiento()) ? t.menor : undefined))

  async enviar(): Promise<void> {
    if (this.enviando()) return
    this.rechazo.set(null)
    this.intento.set(true)
    if (this.cuentaNueva()) this.intentoDeCuenta.set(true)
    if (this.errNombre() || this.errCorreo() || (this.cuentaNueva() && (this.errTelefono() || this.errNacimiento()))) return
    this.enviando.set(true)
    this.enviado.set(null)
    try {
      const deCuenta = this.cuentaNueva() ? { telefono: this.telefono().replace(/\s/g, ''), fechaNacimiento: this.nacimiento() } : {}
      const u = await this.acciones.enviar(this.socioId(), { correo: this.correo().trim(), nombre: this.nombre().trim(), rol: 'ADMIN', ...deCuenta })
      this.enviado.set(u)
      for (const c of [this.nombre, this.correo, this.telefono, this.nacimiento]) c.set('')
      for (const c of [this.cuentaNueva, this.intento, this.intentoDeCuenta]) c.set(false)
      this.enviada.emit(u)
    } catch (e) {
      const r = traducirRechazo(e)
      if (r.codigo === 'AP-CU145-09' && !this.cuentaNueva()) this.cuentaNueva.set(true)
      else this.rechazo.set(r)
    } finally {
      this.enviando.set(false)
    }
  }
}

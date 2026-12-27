import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core'
import { ActivatedRoute, Router } from '@angular/router'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { CampoContrasena } from '@aportaya/ui/campo-contrasena/campo-contrasena'
import { CampoOTP } from '@aportaya/ui/campo-otp/campo-otp'
import { Esqueleto } from '@aportaya/ui/esqueleto/esqueleto'
import { EstadoDeError } from '@aportaya/ui/estado-de-error/estado-de-error'
import { mensajeDe, sinConfirmar, type ErrorTraducido } from '../../nucleo/errores'
import { errorDeFormulario, type ErrorDeFormulario } from '../../nucleo/errores-de-campo'
import { crearAcceso, type SalidaConsultaInvitacion, type SalidaInicioEnrolamientoTotp } from './dominio/acceso'
import { EnrolamientoTotp } from './enrolamiento-totp'
import { MarcoDeAcceso } from './marco-de-acceso'

type Estado = 'consultando' | 'formulario' | 'invalida' | 'sinRespuesta' | 'lista'
type CampoDeInvitacion = 'clave' | 'confirmacion' | 'codigo' | 'factor'
const POR_CODIGO: Partial<Record<string, CampoDeInvitacion>> = { 'AP-CU09-02': 'clave', 'AP-CU09-03': 'clave', 'AP-CU04-04': 'codigo', 'AP-CU04-08': 'factor' }
const TITULOS: Record<Estado, string> = { consultando: 'Revisando tu invitación', formulario: 'Configurá tu acceso', invalida: 'Esta invitación no se puede usar', sinRespuesta: 'No pudimos revisar tu invitación', lista: 'Listo, ya podés entrar' }

/**
 * CU-145 · aceptar la invitación al portal (`/invitacion#token=…`): enlace → autenticador (TOTP) → clave. El token llega
 * en el FRAGMENTO (no viaja al servidor en la URL) y se saca de la barra antes de usarlo; vive solo en memoria.
 * Un token vencido, usado o falso responde igual (`AP-CU09-04`) y se muestra igual: no se distingue la causa.
 */
@Component({
  selector: 'ap-pantalla-de-invitacion',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, CampoContrasena, CampoOTP, Esqueleto, EstadoDeError, EnrolamientoTotp, MarcoDeAcceso],
  template: `
    <ap-marco-de-acceso ceja="Invitación al portal" [titulo]="titulo()" [bajada]="bajada()">
      @switch (estado()) {
        @case ('consultando') { <ap-esqueleto [lineas]="4" etiqueta="Revisando tu invitación" /> }
        @case ('invalida') { <ap-alerta tono="error">{{ invalida }}</ap-alerta> }
        @case ('sinRespuesta') { <ap-estado-de-error titulo="No pudimos revisar tu invitación." mensaje="Tu enlace sigue guardado en esta pantalla: probá de nuevo cuando tengas conexión." (reintentar)="consultar()" /> }
        @case ('formulario') {
          <form novalidate (submit)="$event.preventDefault(); completar()">
            @if (consulta()?.requiereFactor) {
              <ap-enrolamiento-totp [factor]="factor()" [cargando]="generando()" (iniciar)="iniciarFactor()" />
              @if (errorDe('factor'); as m) { <ap-alerta tono="error">{{ m }}</ap-alerta> }
              <ap-campo-otp etiqueta="Código de 6 dígitos de tu aplicación" [(valor)]="codigo" [error]="errorDe('codigo')" (valorChange)="error.set(null)" />
            }
            <ap-campo-contrasena etiqueta="Clave nueva" autocompletar="new-password" ayuda="Al menos 12 caracteres. Que no contenga tu teléfono ni tu documento." [(valor)]="clave" [error]="errorDe('clave')" (valorChange)="error.set(null)" />
            <ap-campo-contrasena etiqueta="Repetí la clave" autocompletar="new-password" [(valor)]="confirmacion" [error]="errorDe('confirmacion')" (valorChange)="error.set(null)" />
            @if (error(); as e) { @if (!e.campo) { <ap-alerta tono="error">{{ e.mensaje }}</ap-alerta> } }
            <ap-boton tipo="submit" variante="primario" [ancho]="true" [cargando]="enviando()" icono="aprobar">{{ enviando() ? 'Guardando…' : 'Activar mi acceso' }}</ap-boton>
          </form>
        }
        @case ('lista') {
          <ap-alerta tono="ok">Tu acceso al portal quedó activo.</ap-alerta>
          <ap-boton variante="primario" icono="flechaDerecha" [ancho]="true" (pulsado)="irAlIngreso()">Ir al ingreso</ap-boton>
        }
      }
    </ap-marco-de-acceso>
  `,
  styles: `form { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); }`,
})
export class PantallaDeInvitacion {
  private readonly api = crearAcceso()
  private readonly router = inject(Router)
  /** Solo en memoria: nunca en la URL, el almacenamiento ni un registro. */
  private readonly token: string | null
  protected readonly invalida = mensajeDe('AP-CU09-04', 422)
  protected readonly estado = signal<Estado>('consultando')
  protected readonly consulta = signal<SalidaConsultaInvitacion | null>(null)
  protected readonly factor = signal<SalidaInicioEnrolamientoTotp | null>(null)
  protected readonly generando = signal(false)
  protected readonly enviando = signal(false)
  protected readonly clave = signal('')
  protected readonly confirmacion = signal('')
  protected readonly codigo = signal('')
  protected readonly error = signal<ErrorDeFormulario<CampoDeInvitacion> | null>(null)
  protected readonly titulo = computed(() => TITULOS[this.estado()])
  protected readonly bajada = computed(() => {
    const n = this.consulta()?.nombres
    return this.estado() === 'formulario' ? `${n ? `Hola, ${n}. ` : ''}Dos pasos y entrás al portal de tu negocio.` : undefined
  })

  constructor() {
    const ruta = inject(ActivatedRoute)
    const fragmento = new URLSearchParams(ruta.snapshot.fragment ?? '')
    this.token = fragmento.get('token')?.trim() || null
    if (fragmento.has('token')) void this.router.navigate([], { relativeTo: ruta, fragment: undefined, replaceUrl: true })
    if (this.token) this.consultar()
    else this.estado.set('invalida')
  }

  protected errorDe(campo: CampoDeInvitacion): string | undefined {
    const e = this.error()
    return e?.campo === campo ? e.mensaje : undefined
  }

  protected consultar(): void {
    if (!this.token) return
    this.estado.set('consultando')
    this.api.consultarInvitacion(this.token).subscribe({
      next: (c) => { this.consulta.set(c); this.estado.set('formulario') },
      error: (e: ErrorTraducido) => this.estado.set(e.codigo === 'AP-CU09-04' || (!sinConfirmar(e) && e.estado !== 429) ? 'invalida' : 'sinRespuesta'),
    })
  }

  protected iniciarFactor(): void {
    if (!this.token || this.generando()) return
    this.generando.set(true)
    this.api.iniciarFactor(this.token).subscribe({
      next: (f) => { this.generando.set(false); this.factor.set(f); this.error.set(null) },
      error: (e: ErrorTraducido) => { this.generando.set(false); this.error.set({ ...errorDeFormulario(e, POR_CODIGO), campo: 'factor' }) },
    })
  }

  protected completar(): void {
    if (!this.token || this.enviando()) return
    const pideFactor = !!this.consulta()?.requiereFactor
    const falta = (campo: CampoDeInvitacion, mensaje: string) => this.error.set({ campo, mensaje, sinConfirmar: false })
    if (pideFactor && !this.factor()) return falta('factor', 'Primero generá tu código QR y registralo en tu aplicación.')
    if (pideFactor && !/^\d{6}$/.test(this.codigo())) return falta('codigo', 'Escribí los 6 dígitos que muestra tu aplicación.')
    if (this.clave().length < 12) return falta('clave', 'La clave tiene que tener al menos 12 caracteres.')
    if (this.clave() !== this.confirmacion()) return falta('confirmacion', 'Las dos claves no coinciden.')
    this.enviando.set(true)
    const factor = pideFactor ? { factorId: this.factor()!.factorId, codigo: this.codigo() } : {}
    this.api.completarInvitacion({ token: this.token, claveNueva: this.clave(), ...factor }).subscribe({
      next: () => { this.enviando.set(false); this.estado.set('lista') },
      error: (e: ErrorTraducido) => {
        this.enviando.set(false)
        if (e.codigo === 'AP-CU09-04') return this.estado.set('invalida')
        this.error.set(errorDeFormulario(e, POR_CODIGO))
      },
    })
  }

  protected irAlIngreso(): void {
    void this.router.navigateByUrl('/ingreso')
  }
}

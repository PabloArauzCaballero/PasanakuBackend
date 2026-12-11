import { ChangeDetectionStrategy, Component, ElementRef, Injector, afterNextRender, computed, inject, signal } from '@angular/core'
import { Router } from '@angular/router'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { Campo } from '@aportaya/ui/campo/campo'
import { CampoContrasena } from '@aportaya/ui/campo-contrasena/campo-contrasena'
import { CampoOTP } from '@aportaya/ui/campo-otp/campo-otp'
import type { ErrorTraducido } from '../../nucleo/errores'
import { errorDeFormulario, type ErrorDeFormulario } from '../../nucleo/errores-de-campo'
import { Sesion } from '../../nucleo/sesion'
import { crearAcceso, huellaDeEstaPestana } from './dominio/acceso'
import { MarcoDeAcceso } from './marco-de-acceso'

type CampoDeIngreso = 'correo' | 'clave' | 'codigo'
const POR_CODIGO: Partial<Record<string, CampoDeIngreso>> = { 'AP-CU04-01': 'clave', 'AP-CU04-04': 'codigo', 'AP-CU04-03': 'codigo' }

/**
 * CU-04 para el socio: correo y clave, después el código de 6 dígitos de la aplicación de autenticación. Cada error
 * va a su campo (95.3.1), lo escrito se conserva ante una falla (95.3.3) y el botón se bloquea mientras se envía
 * (95.3.4). El token queda en memoria (`Sesion`); el refresco, en la cookie HttpOnly.
 */
@Component({
  selector: 'ap-pantalla-de-ingreso',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, Campo, CampoContrasena, CampoOTP, MarcoDeAcceso],
  template: `
    <ap-marco-de-acceso ceja="Portal del socio" [titulo]="paso() === 'credenciales' ? 'Ingresá a tu negocio' : 'Confirmá que sos vos'" [bajada]="bajada()">
      @if (sesion.estado() === 'FALLO') { <ap-alerta tono="aviso">No pudimos revisar si ya tenías la sesión abierta. Ingresá de nuevo; si el problema sigue, probá en unos minutos.</ap-alerta> }
      <form novalidate (submit)="$event.preventDefault(); enviar()">
        @if (paso() === 'credenciales') {
          <ap-campo etiqueta="Correo" tipo="email" autocompletar="username" [(valor)]="correo" [error]="errorDe('correo')" (valorChange)="error.set(null)" />
          <ap-campo-contrasena etiqueta="Clave" autocompletar="current-password" [(valor)]="clave" [error]="errorDe('clave')" (valorChange)="error.set(null)" />
        } @else {
          <ap-campo-otp etiqueta="Código de 6 dígitos" [(valor)]="codigo" [error]="errorDe('codigo')" (valorChange)="error.set(null)" (completado)="enviar()" />
        }
        @if (error(); as e) { @if (!e.campo) { <ap-alerta tono="error">{{ e.mensaje }}</ap-alerta> } }
        <ap-boton tipo="submit" variante="primario" [ancho]="true" [cargando]="enviando()" icono="flechaDerecha">{{ enviando() ? 'Ingresando…' : paso() === 'credenciales' ? 'Continuar' : 'Ingresar' }}</ap-boton>
        @if (paso() === 'codigo') { <ap-boton variante="fantasma" [ancho]="true" [deshabilitado]="enviando()" (pulsado)="volver()">Usar otro correo</ap-boton> }
      </form>
      <p class="ayuda">¿Es tu primera vez? Abrí el enlace de invitación que te llegó por correo.</p>
    </ap-marco-de-acceso>
  `,
  styles: `
    form { display: grid; gap: var(--s4); }
    .ayuda { margin: 0; font: var(--t-cuerpo-chico); color: var(--text-2); }
  `,
})
export class PantallaDeIngreso {
  protected readonly sesion = inject(Sesion)
  private readonly api = crearAcceso()
  private readonly router = inject(Router)
  private readonly anfitrion = inject<ElementRef<HTMLElement>>(ElementRef)
  private readonly injector = inject(Injector)
  protected readonly paso = signal<'credenciales' | 'codigo'>('credenciales')
  protected readonly correo = signal('')
  protected readonly clave = signal('')
  protected readonly codigo = signal('')
  protected readonly enviando = signal(false)
  protected readonly error = signal<ErrorDeFormulario<CampoDeIngreso> | null>(null)
  protected readonly bajada = computed(() => (this.paso() === 'codigo' ? 'Escribí el código que muestra tu aplicación de autenticación.' : 'Con el correo y la clave que configuraste al aceptar la invitación.'))

  protected errorDe(campo: CampoDeIngreso): string | undefined {
    const e = this.error()
    return e?.campo === campo ? e.mensaje : undefined
  }

  protected volver(): void {
    this.paso.set('credenciales')
    this.codigo.set('')
    this.error.set(null)
    this.enfocarPrimerCampo()
  }

  /** WCAG 2.4.3: al cambiar de paso el campo que desaparece se lleva el foco; se lo damos al primero del paso nuevo. */
  private enfocarPrimerCampo(): void {
    afterNextRender(() => this.anfitrion.nativeElement.querySelector<HTMLElement>('form input')?.focus(), { injector: this.injector })
  }

  protected enviar(): void {
    if (this.enviando()) return
    const faltante = this.validar()
    if (faltante) return this.error.set(faltante)
    this.enviando.set(true)
    const factor = this.paso() === 'codigo' ? { tipo: 'TOTP' as const, valor: this.codigo() } : undefined
    this.api.autenticar({ correo: this.correo().trim(), credencial: this.clave(), huellaDispositivo: huellaDeEstaPestana(), plataforma: 'WEB', ...(factor ? { factor } : {}) }).subscribe({
      next: (r) => {
        this.enviando.set(false)
        if (r.tokenAcceso && !r.requiereFactorAdicional) {
          this.sesion.abrir(r.tokenAcceso)
          void this.router.navigateByUrl('/')
        } else { this.paso.set('codigo'); this.enfocarPrimerCampo() }
      },
      error: (e: ErrorTraducido) => {
        this.enviando.set(false)
        // AP-CU04-03: el servidor pide el factor; no es un error de la persona, es el segundo paso.
        if (e.codigo === 'AP-CU04-03' && this.paso() === 'credenciales') { this.paso.set('codigo'); return this.enfocarPrimerCampo() }
        this.error.set(errorDeFormulario(e, POR_CODIGO))
      },
    })
  }

  private validar(): ErrorDeFormulario<CampoDeIngreso> | null {
    const falta = (campo: CampoDeIngreso, mensaje: string): ErrorDeFormulario<CampoDeIngreso> => ({ campo, mensaje, sinConfirmar: false })
    if (this.paso() === 'codigo') return /^\d{6}$/.test(this.codigo()) ? null : falta('codigo', 'Escribí los 6 dígitos del código.')
    if (!/^\S+@\S+\.\S+$/.test(this.correo().trim())) return falta('correo', 'Escribí el correo con el que te invitaron.')
    return this.clave() ? null : falta('clave', 'Escribí tu clave.')
  }
}

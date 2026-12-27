import { ChangeDetectionStrategy, Component, Injector, afterNextRender, computed, inject, signal, viewChild } from '@angular/core'
import { ActivatedRoute, Router } from '@angular/router'
import { finalize } from 'rxjs'
import { Boton } from '@aportaya/ui/boton/boton'
import { CampoOTP } from '@aportaya/ui/campo-otp/campo-otp'
import { Esqueleto } from '@aportaya/ui/esqueleto/esqueleto'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { Sesion } from '../../../nucleo/sesion'
import { crearCerrarSesion } from '../../../layout/dominio/cerrar-sesion'
import { MarcoDeAcceso } from '../../acceso/compartido/marco-de-acceso'
import { crearMiCorreo, errorAlConfirmar, errorAlEnviar, EstadoDeMiCorreo, type ErrorDeMiCorreo } from './dominio/mi-correo'

type Paso = 'consultando' | 'pedir' | 'escribir'

/**
 * CU-194 · `/ingreso/correo`: adonde `requiereCorreoConfirmado()` manda a quien nunca confirmó su correo. «Seguir sin
 * confirmar» aparece recién cuando ya se intentó (o no hay correo cargado): si el correo falla nadie queda afuera, y el
 * próximo ingreso lo vuelve a pedir.
 */
@Component({
  selector: 'ap-pantalla-de-mi-correo',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Boton, CampoOTP, Esqueleto, MarcoDeAcceso],
  template: `
    <ap-marco-de-acceso #marco ceja="Seguridad de tu cuenta" titulo="Confirmá tu correo para seguir" [bajada]="bajada" [conVolver]="false">
      @switch (paso()) {
        @case ('consultando') { <ap-esqueleto [lineas]="3" etiqueta="Revisando tu correo" /> }
        @case ('pedir') {
          @if (destino(); as d) {
            <p>Te vamos a mandar un código a <strong>{{ d }}</strong>.</p>
          } @else {
            <p>Tu cuenta no tiene un correo cargado. Pedile a quien administra los accesos que lo cargue; mientras tanto podés seguir.</p>
          }
        }
        @case ('escribir') {
          <p role="status">Te mandamos un código de 6 dígitos a <strong>{{ destino() }}</strong>. Si no lo ves, revisá la carpeta de correo no deseado.</p>
          <form (submit)="$event.preventDefault(); confirmar()" novalidate>
            <span class="rotulo" aria-hidden="true">Escribí el código que te llegó</span>
            <ap-campo-otp etiqueta="Código de 6 dígitos que te llegó por correo" [(valor)]="codigo" [error]="errorDelCodigo()" />
            <ap-boton variante="primario" tipo="submit" icono="candado" [ancho]="true" [cargando]="confirmando()" [deshabilitado]="ocupado()">Confirmar mi correo</ap-boton>
          </form>
        }
      }
      @if (errorGeneral(); as e) { <p class="error" role="alert">{{ e }}</p> }
      @if (paso() !== 'consultando') {
        @if (destino()) {
          <ap-boton [variante]="paso() === 'pedir' ? 'primario' : 'secundario'" [ancho]="true" [cargando]="enviando()" [deshabilitado]="ocupado()" (pulsado)="enviarCodigo()">{{ paso() === 'pedir' ? 'Enviarme el código' : 'Enviarme otro código' }}</ap-boton>
        }
        @if (puedeSeguir()) { <ap-boton variante="enlace" [deshabilitado]="ocupado()" (pulsado)="seguir()">Seguir y confirmarlo la próxima vez</ap-boton> }
        <ap-boton variante="enlace" [cargando]="saliendo()" [deshabilitado]="ocupado()" (pulsado)="salir()">Salir</ap-boton>
      }
    </ap-marco-de-acceso>
  `,
  styles: `
    :host { display: block; }
    p { margin: 0; color: var(--text-2); overflow-wrap: anywhere; }
    strong { color: var(--text); }
    form { display: grid; gap: var(--s3); }
    .rotulo { font-weight: 600; color: var(--text-2); }
    .error { color: var(--err-texto); }
  `,
})
export class PantallaDeMiCorreo {
  private readonly api = crearMiCorreo()
  private readonly estado = inject(EstadoDeMiCorreo)
  private readonly sesion = inject(Sesion)
  private readonly cerrarSesion = crearCerrarSesion()
  private readonly router = inject(Router)
  private readonly ruta = inject(ActivatedRoute)
  private readonly injector = inject(Injector)
  private readonly marco = viewChild.required<MarcoDeAcceso>('marco')

  protected readonly bajada = 'Ahí te avisamos si alguien toca tu cuenta. Es un paso único y lleva un minuto.'
  protected readonly paso = signal<Paso>('consultando')
  protected readonly destino = signal<string | null>(null)
  protected readonly codigo = signal('')
  protected readonly enviando = signal(false)
  protected readonly confirmando = signal(false)
  protected readonly saliendo = signal(false)
  protected readonly ocupado = computed(() => this.enviando() || this.confirmando() || this.saliendo())
  private readonly error = signal<ErrorDeMiCorreo | null>(null)
  private readonly intento = signal(false)
  private verificacionId: string | null = null

  protected readonly puedeSeguir = computed(() => this.intento() || !this.destino())
  protected readonly errorDelCodigo = computed(() => (this.error()?.delCodigo ? this.error()!.mensaje : undefined))
  protected readonly errorGeneral = computed(() => (this.error()?.delCodigo ? undefined : this.error()?.mensaje))

  constructor() {
    if (!this.sesion.abierta()) void this.router.navigateByUrl('/ingreso')
    else this.consultar()
  }

  private consultar(): void {
    this.api.estado().subscribe({
      next: (e) => {
        if (e.confirmado) return this.seguir()
        this.destino.set(e.destinoEnmascarado ?? null)
        this.pasarA('pedir')
      },
      // Sin poder leerlo no hay nada que pedir: entra, y el próximo ingreso vuelve a preguntar.
      error: () => this.seguir(),
    })
  }

  protected enviarCodigo(): void {
    if (this.ocupado()) return
    this.enviando.set(true)
    this.error.set(null)
    this.api.enviarCodigo().pipe(finalize(() => { this.enviando.set(false); this.intento.set(true) })).subscribe({
      next: (r) => {
        this.verificacionId = r.verificacionId
        this.codigo.set('')
        this.pasarA('escribir')
      },
      error: (e: ErrorTraducido) => this.error.set(errorAlEnviar(e)),
    })
  }

  protected confirmar(): void {
    if (this.ocupado() || !this.verificacionId) return
    if (!/^\d{6}$/.test(this.codigo())) {
      this.error.set({ delCodigo: true, mensaje: 'El código tiene 6 dígitos: completalo para seguir.' })
      return
    }
    this.confirmando.set(true)
    this.error.set(null)
    this.api.confirmar(this.verificacionId, this.codigo()).pipe(finalize(() => this.confirmando.set(false))).subscribe({
      next: () => this.seguir(),
      error: (e: ErrorTraducido) => {
        const err = errorAlConfirmar(e)
        this.error.set(err)
        if (err.delCodigo || err.pedirOtro) this.codigo.set('')
      },
    })
  }

  protected seguir(): void {
    this.estado.resolver()
    const volverA = this.ruta.snapshot.queryParamMap.get('volverA')
    // Solo una ruta interna (regla `frontend-security`), y nunca otra vez esta pantalla.
    const destino = volverA && volverA.startsWith('/') && !volverA.startsWith('//') && !volverA.startsWith('/ingreso') ? volverA : '/tablero'
    void this.router.navigateByUrl(destino, { replaceUrl: true })
  }

  protected salir(): void {
    if (this.ocupado()) return
    this.saliendo.set(true)
    this.cerrarSesion()
      .pipe(finalize(() => { this.sesion.cerrar(); void this.router.navigateByUrl('/ingreso') }))
      .subscribe({ error: () => undefined })
  }

  /** El foco va al título para que quien usa lector de pantalla sepa que cambió. */
  private pasarA(paso: Paso): void {
    this.paso.set(paso)
    afterNextRender(() => document.getElementById(this.marco().idTitulo)?.focus(), { injector: this.injector })
  }
}

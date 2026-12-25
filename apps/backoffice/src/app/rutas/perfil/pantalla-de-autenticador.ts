import { ChangeDetectionStrategy, Component, ElementRef, Injector, afterNextRender, inject, signal, viewChild } from '@angular/core'
import { RouterLink } from '@angular/router'
import { finalize } from 'rxjs'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { Esqueleto } from '@aportaya/ui/esqueleto/esqueleto'
import { EstadoDeError } from '@aportaya/ui/estado-de-error/estado-de-error'
import type { ErrorTraducido } from '../../nucleo/errores'
import { CodigosDeRespaldo } from '../acceso/compartido/codigos-de-respaldo'
import { AltaDeAutenticador } from '../ingreso/autenticador/alta-de-autenticador'
import { errorDelAutenticador, type ErrorDelAutenticador } from '../ingreso/autenticador/dominio/errores-de-autenticador'
import { crearFactorTotp, EstadoDelAutenticador, type SalidaInicioEnrolamientoTotp } from '../ingreso/autenticador/dominio/factor-totp'
import { CodigoActual } from './codigo-actual'
import { RespaldosDeMiCuenta } from './respaldos-de-mi-cuenta'

type Estado = 'consultando' | 'sinRespuesta' | 'sinFactor' | 'activo' | 'nuevo' | 'listo'

/**
 * L2 · «Mi perfil → Autenticador» (`/perfil/autenticador`). Rotation in two steps: the current code (inline step-up,
 * `iniciarRotacionTotp`) and then the QR of the new one with its first code (`confirmarEnrolamientoTotp`). The old
 * authenticator keeps working until the new one is confirmed; the server deactivates it in the same transaction.
 */
@Component({
  selector: 'ap-pantalla-de-autenticador',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, AltaDeAutenticador, Boton, CabeceraDePagina, CodigoActual, CodigosDeRespaldo, Esqueleto, EstadoDeError, RespaldosDeMiCuenta, RouterLink],
  template: `
    <section class="pantalla">
      <ap-cabecera-de-pagina eyebrow="Mi perfil" titulo="Autenticador" descripcion="La aplicación de tu teléfono que genera el código de 6 dígitos que te pedimos al entrar y antes de las acciones sensibles." />
      <div #zona tabindex="-1" class="zona" aria-live="polite">
        @switch (estado()) {
          @case ('consultando') { <ap-esqueleto [lineas]="3" etiqueta="Revisando tu autenticador" /> }
          @case ('sinRespuesta') {
            <ap-estado-de-error titulo="No pudimos revisar tu autenticador." mensaje="Probá de nuevo cuando tengas conexión." [trazaId]="trazaId()" (reintentar)="consultar()" />
          }
          @case ('sinFactor') {
            <ap-alerta tono="aviso">Todavía no tenés un autenticador activo. Activalo ahora: lo vas a necesitar en cada ingreso.</ap-alerta>
            <ap-alta-de-autenticador [factor]="factor()" [generando]="ocupado()" [enviando]="enviando()" [error]="error()" (generar)="generarPrimero()" (confirmar)="confirmar($event)" />
          }
          @case ('activo') {
            <ap-alerta tono="ok" titulo="Tu autenticador está activo">Si cambiaste de teléfono o querés usar otra aplicación, podés reemplazarlo.</ap-alerta>
            @if (error(); as e) { @if (e.campo !== 'codigoActual') { <ap-alerta tono="error">{{ e.mensaje }}</ap-alerta> } }
            <ap-codigo-actual #actual [enviando]="ocupado()" [error]="error()?.campo === 'codigoActual' ? error()!.mensaje : undefined" (continuar)="rotar($event)" />
            <p class="perdido">¿Ya no tenés ese teléfono? <a routerLink="/acceso/recuperar">Pedí el cambio</a>: lo aprueba otra persona. Mientras tanto entrás con tus códigos de respaldo.</p>
            <ap-respaldos-de-mi-cuenta [disponibles]="disponibles()" />
          }
          @case ('nuevo') {
            <ap-alerta tono="aviso">Tu autenticador actual sigue funcionando hasta que confirmes el nuevo.</ap-alerta>
            <ap-alta-de-autenticador #alta textoConfirmar="Activar el autenticador nuevo" [factor]="factor()" [enviando]="enviando()" [error]="error()" (generar)="volverAEmpezar()" (confirmar)="confirmar($event)" />
            <ap-boton variante="enlace" (pulsado)="volverAEmpezar()">Cancelar y seguir con el actual</ap-boton>
          }
          @case ('listo') {
            <ap-alerta tono="ok" titulo="Autenticador cambiado">Desde ahora usá el código de la aplicación nueva. El autenticador anterior y sus códigos de respaldo dejaron de funcionar.</ap-alerta>
            @if (codigos().length) { <ap-codigos-de-respaldo [codigos]="codigos()" textoDeSeguir="Terminar" (seguir)="terminar()" /> }
          }
        }
      </div>
    </section>
  `,
  styles: `
    .pantalla { display: grid; gap: var(--s5); max-width: 32rem; min-width: 0; }
    .zona { display: grid; gap: var(--s4); min-width: 0; }
    .perdido { margin: 0; font: var(--t-cuerpo-chico); color: var(--text-2); }
    .perdido a { color: var(--brand-texto); font-weight: 600; }
    .zona:focus { outline: none; }
  `,
})
export class PantallaDeAutenticador {
  private readonly api = crearFactorTotp()
  private readonly autenticador = inject(EstadoDelAutenticador)
  private readonly injector = inject(Injector)
  private readonly zona = viewChild.required<ElementRef<HTMLElement>>('zona')
  private readonly actual = viewChild<CodigoActual>('actual')
  private readonly alta = viewChild<AltaDeAutenticador>('alta')

  protected readonly estado = signal<Estado>('consultando')
  protected readonly factor = signal<SalidaInicioEnrolamientoTotp | null>(null)
  protected readonly codigos = signal<readonly string[]>([])
  protected readonly disponibles = signal<number | null>(null)
  protected readonly ocupado = signal(false)
  protected readonly enviando = signal(false)
  protected readonly error = signal<ErrorDelAutenticador | null>(null)
  protected readonly trazaId = signal<string | undefined>(undefined)

  constructor() {
    this.consultar()
  }

  protected consultar(): void {
    this.estado.set('consultando')
    this.api.estado().subscribe({
      next: (e) => { this.disponibles.set(e.codigosDeRespaldoDisponibles ?? null); this.pasarA(e.confirmado ? 'activo' : 'sinFactor') },
      error: (e: ErrorTraducido) => { this.trazaId.set(e.trazaId); this.pasarA('sinRespuesta') },
    })
  }

  protected rotar(codigoActual: string): void {
    if (this.ocupado()) return
    this.ocupado.set(true)
    this.error.set(null)
    this.api.rotar(codigoActual).pipe(finalize(() => this.ocupado.set(false))).subscribe({
      next: (f) => { this.factor.set(f); this.pasarA('nuevo') },
      error: (e: ErrorTraducido) => {
        const err = errorDelAutenticador(e, 'codigoActual')
        this.error.set(err)
        if (err.campo === 'codigoActual') this.actual()?.limpiar()
      },
    })
  }

  protected generarPrimero(): void {
    if (this.ocupado()) return
    this.ocupado.set(true)
    this.error.set(null)
    this.api.iniciar().pipe(finalize(() => this.ocupado.set(false))).subscribe({
      next: (f) => this.factor.set(f),
      error: (e: ErrorTraducido) => this.alFallarAlConfirmar(e),
    })
  }

  protected confirmar(codigo: string): void {
    const factor = this.factor()
    if (!factor || this.enviando()) return
    this.enviando.set(true)
    this.error.set(null)
    this.api.confirmar(factor.factorId, codigo).pipe(finalize(() => this.enviando.set(false))).subscribe({
      next: (r) => { this.autenticador.marcarConfirmado(); this.factor.set(null); this.codigos.set(r.codigosDeRespaldo ?? []); this.pasarA('listo') },
      error: (e: ErrorTraducido) => this.alFallarAlConfirmar(e),
    })
  }

  /** The codes leave memory once the person says they are stored. */
  protected terminar(): void {
    this.codigos.set([])
    this.consultar()
  }

  /** A new QR of a rotation needs a fresh current code: back to the first step, the old factor is untouched. */
  protected volverAEmpezar(): void {
    this.factor.set(null)
    this.error.set(null)
    this.pasarA('activo')
  }

  private alFallarAlConfirmar(e: ErrorTraducido): void {
    const err = errorDelAutenticador(e, 'codigo')
    if (err.yaConfirmado) return this.pasarA('activo')
    if (err.factorPerdido) {
      this.factor.set(null)
      if (this.estado() === 'nuevo') this.pasarA('activo')
    }
    this.error.set(err)
    if (err.campo === 'codigo') this.alta()?.limpiarCodigo()
  }

  /** Moves focus to the changing area so a screen reader user learns what step they are on. */
  private pasarA(estado: Estado): void {
    this.estado.set(estado)
    afterNextRender(() => this.zona().nativeElement.focus(), { injector: this.injector })
  }
}

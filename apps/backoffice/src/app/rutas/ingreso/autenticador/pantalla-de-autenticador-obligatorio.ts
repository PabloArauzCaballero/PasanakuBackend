import { ChangeDetectionStrategy, Component, Injector, afterNextRender, computed, inject, signal, viewChild } from '@angular/core'
import { ActivatedRoute, Router } from '@angular/router'
import { finalize } from 'rxjs'
import { Boton } from '@aportaya/ui/boton/boton'
import { Esqueleto } from '@aportaya/ui/esqueleto/esqueleto'
import { EstadoDeError } from '@aportaya/ui/estado-de-error/estado-de-error'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { Sesion } from '../../../nucleo/sesion'
import { crearCerrarSesion } from '../../../layout/dominio/cerrar-sesion'
import { CodigosDeRespaldo } from '../../acceso/compartido/codigos-de-respaldo'
import { MarcoDeAcceso } from '../../acceso/compartido/marco-de-acceso'
import { AltaDeAutenticador } from './alta-de-autenticador'
import { errorDelAutenticador, type ErrorDelAutenticador } from './dominio/errores-de-autenticador'
import { crearFactorTotp, EstadoDelAutenticador, type SalidaInicioEnrolamientoTotp } from './dominio/factor-totp'

type Estado = 'consultando' | 'enrolando' | 'respaldos' | 'sinRespuesta'

/**
 * L2 · `/ingreso/autenticador`: where `requiereAutenticador()` sends an operator without a confirmed TOTP. Outside the
 * shell, so nothing else is reachable from here. Shows the QR, asks for the first code and, once the server confirms
 * it, continues to `volverA`. The only other way out is «Salir», which closes the session.
 */
@Component({
  selector: 'ap-pantalla-de-autenticador-obligatorio',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AltaDeAutenticador, Boton, CodigosDeRespaldo, Esqueleto, EstadoDeError, MarcoDeAcceso],
  template: `
    <ap-marco-de-acceso #marco ceja="Seguridad de tu cuenta" titulo="Activá tu autenticador para seguir" [bajada]="bajada" [conVolver]="false">
      @switch (estado()) {
        @case ('consultando') { <ap-esqueleto [lineas]="4" etiqueta="Revisando tu autenticador" /> }
        @case ('sinRespuesta') {
          <ap-estado-de-error titulo="No pudimos revisar tu autenticador." mensaje="Necesitamos saber si ya lo activaste antes de dejarte seguir. Probá de nuevo cuando tengas conexión." [trazaId]="trazaId()" (reintentar)="consultar()" />
        }
        @case ('respaldos') { <ap-codigos-de-respaldo [codigos]="respaldos()" textoDeSeguir="Entrar al backoffice" (seguir)="seguir()" /> }
        @case ('enrolando') {
          <ap-alta-de-autenticador #alta [factor]="factor()" [generando]="generando()" [enviando]="enviando()" [error]="error()" (generar)="generar()" (confirmar)="confirmar($event)" />
        }
      }
      @if (estado() !== 'respaldos') { <ap-boton variante="enlace" icono="flechaDerecha" [cargando]="saliendo()" [deshabilitado]="saliendo()" (pulsado)="salir()">Salir y hacerlo después</ap-boton> }
    </ap-marco-de-acceso>
  `,
  styles: `:host { display: block; }`,
})
export class PantallaDeAutenticadorObligatorio {
  private readonly api = crearFactorTotp()
  private readonly autenticador = inject(EstadoDelAutenticador)
  private readonly sesion = inject(Sesion)
  private readonly cerrarSesion = crearCerrarSesion()
  private readonly router = inject(Router)
  private readonly ruta = inject(ActivatedRoute)
  private readonly injector = inject(Injector)
  private readonly marco = viewChild.required<MarcoDeAcceso>('marco')
  private readonly alta = viewChild<AltaDeAutenticador>('alta')

  protected readonly bajada = 'Para entrar al backoffice tu cuenta necesita una aplicación de autenticación confirmada. Es un paso único: después, cada ingreso te va a pedir su código.'
  protected readonly estado = signal<Estado>('consultando')
  protected readonly respaldos = signal<readonly string[]>([])
  protected readonly factor = signal<SalidaInicioEnrolamientoTotp | null>(null)
  protected readonly generando = signal(false)
  protected readonly enviando = signal(false)
  protected readonly saliendo = signal(false)
  protected readonly error = signal<ErrorDelAutenticador | null>(null)
  protected readonly trazaId = signal<string | undefined>(undefined)
  private readonly destino = computed(() => {
    const volverA = this.ruta.snapshot.queryParamMap.get('volverA')
    // Only an internal route (rule `frontend-security`): never an external URL and never this same screen.
    return volverA && volverA.startsWith('/') && !volverA.startsWith('//') && !volverA.startsWith('/ingreso') ? volverA : '/tablero'
  })

  constructor() {
    if (!this.sesion.abierta()) void this.router.navigateByUrl('/ingreso')
    else this.consultar()
  }

  protected consultar(): void {
    this.estado.set('consultando')
    this.autenticador.consultar().subscribe({
      next: (confirmado) => (confirmado ? this.seguir() : this.pasarA('enrolando')),
      error: (e: ErrorTraducido) => { this.trazaId.set(e.trazaId); this.pasarA('sinRespuesta') },
    })
  }

  protected generar(): void {
    if (this.generando()) return
    this.generando.set(true)
    this.error.set(null)
    this.api.iniciar().pipe(finalize(() => this.generando.set(false))).subscribe({
      next: (f) => this.factor.set(f),
      error: (e: ErrorTraducido) => this.alFallar(e),
    })
  }

  protected confirmar(codigo: string): void {
    const factor = this.factor()
    if (!factor || this.enviando()) return
    this.enviando.set(true)
    this.error.set(null)
    this.api.confirmar(factor.factorId, codigo).pipe(finalize(() => this.enviando.set(false))).subscribe({
      next: (r) => {
        if (!r.codigosDeRespaldo?.length) return this.seguir()
        this.respaldos.set(r.codigosDeRespaldo)
        this.pasarA('respaldos')
      },
      error: (e: ErrorTraducido) => this.alFallar(e),
    })
  }

  protected salir(): void {
    if (this.saliendo()) return
    this.saliendo.set(true)
    this.cerrarSesion()
      .pipe(finalize(() => { this.sesion.cerrar(); void this.router.navigateByUrl('/ingreso') }))
      .subscribe({ error: () => undefined })
  }

  protected seguir(): void {
    this.respaldos.set([])
    this.autenticador.marcarConfirmado()
    this.factor.set(null)
    void this.router.navigateByUrl(this.destino(), { replaceUrl: true })
  }

  /** A server error never erases what was typed except a rejected code; it shows next to its field when it has one. */
  private alFallar(e: ErrorTraducido): void {
    const err = errorDelAutenticador(e, 'codigo')
    if (err.yaConfirmado) return this.seguir()
    if (err.factorPerdido) this.factor.set(null)
    this.error.set(err)
    if (err.campo === 'codigo') this.alta()?.limpiarCodigo()
  }

  /** Moves focus to the title so a screen reader user learns that the screen changed. */
  private pasarA(estado: Estado): void {
    this.estado.set(estado)
    afterNextRender(() => document.getElementById(this.marco().idTitulo)?.focus(), { injector: this.injector })
  }
}

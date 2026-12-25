import { ChangeDetectionStrategy, Component, computed, input, signal, viewChild } from '@angular/core'
import { finalize } from 'rxjs'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import type { ErrorTraducido } from '../../nucleo/errores'
import { CodigosDeRespaldo } from '../acceso/compartido/codigos-de-respaldo'
import { errorDelAutenticador, type ErrorDelAutenticador } from '../ingreso/autenticador/dominio/errores-de-autenticador'
import { crearFactorTotp } from '../ingreso/autenticador/dominio/factor-totp'
import { CodigoActual } from './codigo-actual'

/** Con tres o menos se avisa: queda margen para pedir otros antes de quedarse sin ninguno. */
const POCOS = 3

/**
 * CU-195 · «Códigos de respaldo» en «Mi perfil → Autenticador»: cuántos quedan y cómo pedir otros. Pedirlos exige el código
 * del autenticador, no uno de respaldo, y anula los anteriores.
 */
@Component({
  selector: 'ap-respaldos-de-mi-cuenta',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, CodigoActual, CodigosDeRespaldo],
  template: `
    <section aria-label="Códigos de respaldo">
      @if (codigos(); as c) {
        <ap-codigos-de-respaldo [codigos]="c" textoDeSeguir="Terminar" (seguir)="codigos.set(null)" />
      } @else {
        <h2>Códigos de respaldo</h2>
        <p>{{ resumen() }}</p>
        @if (pocos()) { <ap-alerta tono="aviso">Te quedan pocos. Pedí códigos nuevos antes de quedarte sin ninguno.</ap-alerta> }
        @if (pidiendo()) {
          @if (error(); as e) { @if (e.campo !== 'codigoActual') { <ap-alerta tono="error">{{ e.mensaje }}</ap-alerta> } }
          <ap-codigo-actual #actual texto="Confirmá con el código de tu aplicación. Los códigos de respaldo anteriores van a dejar de servir." accion="Generar códigos nuevos" [enviando]="enviando()" [error]="error()?.campo === 'codigoActual' ? error()!.mensaje : undefined" (continuar)="generar($event)" />
          <ap-boton variante="enlace" [deshabilitado]="enviando()" (pulsado)="cancelar()">Cancelar</ap-boton>
        } @else {
          <ap-boton variante="secundario" icono="llave" (pulsado)="pidiendo.set(true)">Pedir códigos nuevos</ap-boton>
        }
      }
    </section>
  `,
  styles: `
    section { display: grid; gap: var(--s3); justify-items: start; min-width: 0; padding-top: var(--s5); border-top: var(--borde-fino) solid var(--border); }
    section > * { max-width: 100%; }
    ap-codigos-de-respaldo, ap-alerta, ap-codigo-actual { width: 100%; }
    h2 { margin: 0; font: var(--t-titulo-3); color: var(--text); }
    p { margin: 0; font: var(--t-cuerpo); color: var(--text-2); }
  `,
})
export class RespaldosDeMiCuenta {
  private readonly api = crearFactorTotp()
  private readonly actual = viewChild<CodigoActual>('actual')
  /** `null` si el servidor no lo informó. */
  readonly disponibles = input<number | null>(null)

  protected readonly codigos = signal<readonly string[] | null>(null)
  protected readonly pidiendo = signal(false)
  protected readonly enviando = signal(false)
  protected readonly error = signal<ErrorDelAutenticador | null>(null)
  private readonly nuevos = signal<number | null>(null)
  private readonly quedan = computed(() => this.nuevos() ?? this.disponibles())
  protected readonly pocos = computed(() => {
    const n = this.quedan()
    return n !== null && n <= POCOS
  })
  protected readonly resumen = computed(() => {
    const n = this.quedan()
    if (n === null) return 'Sirven para entrar una vez cada uno si perdés el teléfono.'
    if (n === 0) return 'No te queda ninguno. Sirven para entrar si perdés el teléfono.'
    return `Te ${n === 1 ? 'queda 1 código' : `quedan ${n} códigos`} sin usar. Sirven para entrar si perdés el teléfono.`
  })

  protected generar(codigo: string): void {
    if (this.enviando()) return
    this.enviando.set(true)
    this.error.set(null)
    this.api.regenerarRespaldos(codigo).pipe(finalize(() => this.enviando.set(false))).subscribe({
      next: (r) => { this.pidiendo.set(false); this.nuevos.set(r.codigos.length); this.codigos.set(r.codigos) },
      error: (e: ErrorTraducido) => {
        this.error.set(errorDelAutenticador(e, 'codigoActual'))
        this.actual()?.limpiar()
      },
    })
  }

  protected cancelar(): void {
    this.pidiendo.set(false)
    this.error.set(null)
  }
}

import { ChangeDetectionStrategy, Component, input, output, signal, viewChild } from '@angular/core'
import { finalize } from 'rxjs'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { CodigosDeRespaldo } from '../../acceso/compartido/codigos-de-respaldo'
import { crearInvitacion } from '../../acceso/dominio/cuenta'
import { AltaDeAutenticador } from './alta-de-autenticador'
import { errorDelAutenticador, type ErrorDelAutenticador } from './dominio/errores-de-autenticador'
import type { SalidaInicioEnrolamientoTotp } from './dominio/factor-totp'

/**
 * CU-194 · Activar el primer autenticador con el permiso corto que entrega el ingreso: QR y clave a mano, el primer código
 * y los códigos de respaldo. El permiso solo sirve para esto, vive en memoria y se usa una vez. Al terminar no hay sesión:
 * la persona entra de nuevo, ya con su autenticador.
 */
@Component({
  selector: 'ap-primer-autenticador',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, AltaDeAutenticador, Boton, CodigosDeRespaldo],
  template: `
    @if (vencido()) {
      <ap-alerta tono="error">Pasó el tiempo para activar tu autenticador o ya se activó. Ingresá de nuevo con tu clave.</ap-alerta>
      <ap-boton variante="primario" icono="flechaIzquierda" [ancho]="true" (pulsado)="terminado.emit(false)">Volver a ingresar</ap-boton>
    } @else if (codigos(); as c) {
      <ap-alerta tono="ok">Tu autenticador quedó activo.</ap-alerta>
      <ap-codigos-de-respaldo [codigos]="c" textoDeSeguir="Ingresar con mi autenticador" (seguir)="terminar()" />
    } @else {
      <ap-alta-de-autenticador #alta [factor]="factor()" [generando]="generando()" [enviando]="enviando()" [error]="error()" (generar)="generar()" (confirmar)="confirmar($event)" />
    }
  `,
  styles: `:host { display: grid; gap: var(--s4); min-width: 0; }`,
})
export class PrimerAutenticador {
  private readonly api = crearInvitacion()
  private readonly alta = viewChild<AltaDeAutenticador>('alta')
  readonly permiso = input.required<string>()
  /** `true` si quedó activo; `false` si hay que empezar de nuevo. */
  readonly terminado = output<boolean>()

  protected readonly factor = signal<SalidaInicioEnrolamientoTotp | null>(null)
  protected readonly codigos = signal<readonly string[] | null>(null)
  protected readonly generando = signal(false)
  protected readonly enviando = signal(false)
  protected readonly vencido = signal(false)
  protected readonly error = signal<ErrorDelAutenticador | null>(null)

  protected generar(): void {
    if (this.generando()) return
    this.generando.set(true)
    this.error.set(null)
    this.api.iniciarFactor(this.permiso()).pipe(finalize(() => this.generando.set(false))).subscribe({
      next: (f) => this.factor.set(f),
      error: (e: ErrorTraducido) => this.alFallar(e),
    })
  }

  protected confirmar(codigo: string): void {
    const factor = this.factor()
    if (!factor || this.enviando()) return
    this.enviando.set(true)
    this.error.set(null)
    this.api.completar({ token: this.permiso(), factorId: factor.factorId, codigo }).pipe(finalize(() => this.enviando.set(false))).subscribe({
      next: (r) => {
        this.factor.set(null)
        if (r.codigosDeRespaldo?.length) this.codigos.set(r.codigosDeRespaldo)
        else this.terminar()
      },
      error: (e: ErrorTraducido) => this.alFallar(e),
    })
  }

  protected terminar(): void {
    this.codigos.set(null)
    this.terminado.emit(true)
  }

  private alFallar(e: ErrorTraducido): void {
    if (e.codigo === 'AP-CU09-04') {
      this.factor.set(null)
      return this.vencido.set(true)
    }
    const err = errorDelAutenticador(e, 'codigo')
    if (err.factorPerdido) this.factor.set(null)
    this.error.set(err)
    if (err.campo === 'codigo') this.alta()?.limpiarCodigo()
  }
}

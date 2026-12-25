import { ChangeDetectionStrategy, Component, computed, input, output, signal } from '@angular/core'
import { Boton } from '@aportaya/ui/boton/boton'
import { Campo } from '@aportaya/ui/campo/campo'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { CuentaEnmascarada } from '@aportaya/ui/cuenta-enmascarada/cuenta-enmascarada'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { accionesDeCuenta } from './dominio/cuenta-del-negocio'
import { errorDe, errorGeneral, traducirRechazo, type Rechazo } from './dominio/rechazos'
import type { CuentaDelNegocio } from './dominio/tipos'
import { textosSocios } from './textos'

const t = textosSocios.cuenta
const DIGITOS = /^\d{6,20}$/
const NIT = /^\d{5,15}$/

/**
 * CU-143 / CU-149 · La cuenta del negocio dentro del expediente: si no hay, el formulario de registro (el número viaja
 * solo en el PUT y nunca se vuelve a mostrar completo); si hay, el enmascarado, el estado (texto + tono) y el fin del
 * enfriamiento, y verificar/rechazar. Quien la registró no la verifica (403 AP-CU149-04, el servidor manda). Los
 * rechazos del servidor van a su campo; lo escrito queda si falla; los botones no admiten doble envío.
 */
@Component({
  selector: 'ap-seccion-de-cuenta',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Boton, Campo, ChipEstado, CuentaEnmascarada, ErrorDeEnvio, Fecha],
  template: `
    <h2 class="titulo">{{ t.titulo }}</h2>
    @if (cuenta(); as c) {
      <div class="cuenta">
        <ap-cuenta-enmascarada [numero]="c.enmascarado" [banco]="c.entidadFinanciera" />
        <ap-chip-estado [tono]="c.estadoVerificacion === 'VERIFICADO' ? 'ok' : c.estadoVerificacion === 'PENDIENTE' ? 'aviso' : 'error'">{{ estados[c.estadoVerificacion] }}</ap-chip-estado>
      </div>
      @if (c.bloqueadoHasta) { <p class="nota">{{ t.enfriamiento }} <ap-fecha [iso]="c.bloqueadoHasta" /></p> }
      @if (c.estadoVerificacion === 'PENDIENTE') {
        <p class="nota">{{ t.otroVerifica }}</p>
        @if (rechazando()) {
          <ap-campo [etiqueta]="t.motivoRechazo" [(valor)]="motivo" [error]="faltaMotivo() ? textosSocios.decision.motivoObligatorio : err('motivo')" />
        }
        <ap-error-de-envio [error]="general()" />
        <div class="acciones">
          @if (!rechazando()) {
            <ap-boton variante="primario" icono="verificado" [cargando]="enviando() === 'VERIFICAR'" [deshabilitado]="!!enviando()" (pulsado)="verificar('VERIFICAR')">{{ t.verificar }}</ap-boton>
          }
          <ap-boton variante="secundario" icono="rechazar" [cargando]="enviando() === 'RECHAZAR'" [deshabilitado]="!!enviando()" (pulsado)="verificar('RECHAZAR')">{{ rechazando() ? t.confirmarRechazo : t.rechazar }}</ap-boton>
          @if (rechazando()) {
            <ap-boton variante="fantasma" [deshabilitado]="!!enviando()" (pulsado)="cancelarRechazo()">{{ t.cancelar }}</ap-boton>
          }
        </div>
      }
    } @else {
      <p class="nota">{{ t.vacia }}</p>
      <div class="formulario">
        <ap-campo [etiqueta]="t.entidad" [(valor)]="entidad" [error]="err('entidadFinanciera')" />
        <ap-campo [etiqueta]="t.numero" [ayuda]="t.ayudaNumero" modoDeEntrada="numeric" autocompletar="off" [(valor)]="numero" [error]="err('numeroCuenta')" />
        <ap-campo [etiqueta]="t.titular" [(valor)]="titular" [error]="err('titularNombre')" />
        <ap-campo [etiqueta]="t.documento" modoDeEntrada="numeric" [(valor)]="documento" [error]="err('titularDocumento')" />
        <ap-error-de-envio [error]="general()" />
        <ap-boton variante="primario" icono="banco" [cargando]="enviando() === 'REGISTRAR'" [deshabilitado]="!!enviando()" (pulsado)="registrar()">{{ t.registrar }}</ap-boton>
      </div>
    }
  `,
  styles: `
    :host { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s3); }
    .titulo { font: var(--t-titulo-3); margin: 0; }
    .cuenta, .acciones { display: flex; flex-wrap: wrap; align-items: center; gap: var(--s3); }
    .nota { color: var(--text-2); margin: 0; font: var(--t-cuerpo-chico); }
    .formulario { display: grid; gap: var(--s3); max-width: 36rem; }
  `,
})
export class SeccionDeCuenta {
  readonly socioId = input.required<string>()
  readonly cuenta = input<CuentaDelNegocio | null>(null)
  /** Tras registrar o verificar: quien aloja vuelve a pedir la cuenta y el expediente. */
  readonly cambio = output<CuentaDelNegocio>()

  private readonly acciones = accionesDeCuenta()
  protected readonly t = t
  protected readonly textosSocios = textosSocios
  protected readonly estados = textosSocios.verificaciones
  protected readonly entidad = signal('')
  protected readonly numero = signal('')
  protected readonly titular = signal('')
  protected readonly documento = signal('')
  protected readonly motivo = signal('')
  protected readonly intento = signal(false)
  protected readonly faltaMotivo = signal(false)
  /** El motivo solo se pide al rechazar (R1-7): verificar no lo necesita y el campo no se muestra de más. */
  protected readonly rechazando = signal(false)
  protected readonly enviando = signal<'REGISTRAR' | 'VERIFICAR' | 'RECHAZAR' | null>(null)
  protected readonly rechazo = signal<Rechazo | null>(null)
  protected readonly general = () => errorGeneral(this.rechazo())

  private readonly locales = computed<Record<string, string | undefined>>(() => {
    if (!this.intento()) return {}
    return {
      entidadFinanciera: this.entidad().trim().length < 2 ? t.obligatorio : undefined,
      numeroCuenta: DIGITOS.test(this.numero().trim()) ? undefined : t.soloDigitos,
      titularNombre: this.titular().trim().length < 2 ? t.obligatorio : undefined,
      titularDocumento: NIT.test(this.documento().trim()) ? undefined : t.nitInvalido,
    }
  })
  protected readonly err = (campo: 'motivo' | 'entidadFinanciera' | 'numeroCuenta' | 'titularNombre' | 'titularDocumento') =>
    this.locales()[campo] ?? errorDe(this.rechazo(), campo)

  async registrar(): Promise<void> {
    if (this.enviando()) return
    this.intento.set(true)
    if (Object.values(this.locales()).some(Boolean)) return
    this.enviando.set('REGISTRAR')
    this.rechazo.set(null)
    try {
      const cuenta = await this.acciones.registrar(this.socioId(), {
        entidadFinanciera: this.entidad().trim(),
        numeroCuenta: this.numero().trim(),
        titularNombre: this.titular().trim(),
        titularDocumento: this.documento().trim(),
      })
      this.numero.set('')
      this.cambio.emit(cuenta)
    } catch (e) {
      this.rechazo.set(traducirRechazo(e))
    } finally {
      this.enviando.set(null)
    }
  }

  cancelarRechazo(): void {
    this.rechazando.set(false)
    this.faltaMotivo.set(false)
    this.rechazo.set(null)
  }

  async verificar(decision: 'VERIFICAR' | 'RECHAZAR'): Promise<void> {
    if (this.enviando()) return
    if (decision === 'RECHAZAR' && !this.rechazando()) return this.rechazando.set(true)
    this.faltaMotivo.set(decision === 'RECHAZAR' && this.motivo().trim().length < 5)
    if (this.faltaMotivo()) return
    this.enviando.set(decision)
    this.rechazo.set(null)
    try {
      this.cambio.emit(await this.acciones.verificar(this.socioId(), decision, decision === 'RECHAZAR' ? this.motivo().trim() : null))
    } catch (e) {
      this.rechazo.set(traducirRechazo(e, 'archivo', decision === 'RECHAZAR' ? 'motivo' : undefined))
    } finally {
      this.enviando.set(null)
    }
  }
}

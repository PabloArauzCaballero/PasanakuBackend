import { ChangeDetectionStrategy, Component, computed, inject, input, output, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { CajonLateral } from '@aportaya/ui/cajon-lateral/cajon-lateral'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { DialogoDeConfirmacion } from '@aportaya/ui/dialogo-de-confirmacion/dialogo-de-confirmacion'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import { EstadoDePantalla } from '@aportaya/ui/estado-de-pantalla/estado-de-pantalla'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { Sesion } from '../../../nucleo/sesion'
import { CARGAR_CUENTA, crearResolucionDeCuenta, cuentasDeProveedor, textosDeCuentas, type CuentaDeProveedor } from '../dominio/cu102-cuentas'
import { NuevaCuentaDeProveedor } from './nueva-cuenta-de-proveedor'

const TONOS = { PENDIENTE: 'aviso', EN_ESPERA: 'aviso', VIGENTE: 'ok', REEMPLAZADA: 'neutro', DESCARTADA: 'neutro' } as const

/** CU-102 · Dónde cobra un proveedor: una persona propone la cuenta, otra la confirma y hay una espera antes de pagarle (R-CTB-60). */
@Component({
  selector: 'ap-cuentas-de-proveedor',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, CajonLateral, ChipEstado, DialogoDeConfirmacion, ErrorDeEnvio, EstadoDePantalla, Fecha, NuevaCuentaDeProveedor],
  template: `
    <ap-cajon-lateral [titulo]="'Cuenta bancaria de ' + nombre()" [abierto]="true" (cerrado)="cerrada.emit()">
      <div class="todo">
        @if (hecho(); as texto) { <ap-alerta tono="ok" titulo="Listo">{{ texto }}</ap-alerta> }
        <ap-error-de-envio [error]="errorDeEnvio()" />
        @if (puede() && cuentas.hasValue() && !hayPendiente()) { <ap-boton icono="editar" (pulsado)="proponiendo.set(true)">{{ lista().length ? 'Proponer otra cuenta' : 'Cargar su cuenta' }}</ap-boton> }
        <ap-estado-de-pantalla [recurso]="cuentas" [vacio]="vacio" mensajeVacio="Todavía no tiene una cuenta cargada" [explicacionVacio]="t.sinCuenta" etiquetaDeCarga="Cargando la cuenta" (reintentar)="cuentas.reload()">
          <ul>
            @for (c of lista(); track c.cuentaId) {
              <li>
                <div class="linea"><strong>{{ c.entidadFinanciera }}</strong><ap-chip-estado [tono]="TONOS[c.estado]">{{ t.estados[c.estado] }}</ap-chip-estado></div>
                <p>{{ t.tipos[c.tipoCuenta] }} · {{ c.numeroEnmascarado }}</p>
                <p>{{ c.motivo }}</p>
                @if (c.estado === 'EN_ESPERA' && c.pagableDesde) { <p>No se le paga hasta el <ap-fecha [iso]="c.pagableDesde" />.</p> }
                @if (c.estado === 'PENDIENTE') {
                  @if (puede()) {
                    <div class="linea">
                      @if (!c.propuestaPorLaSesion) { <ap-boton tamano="sm" icono="aprobar" [cargando]="enviando()" (pulsado)="confirmar(c)">Confirmar</ap-boton> }
                      <ap-boton tamano="sm" icono="rechazar" [cargando]="enviando()" (pulsado)="resolver(c, 'DESCARTADA')">{{ c.propuestaPorLaSesion ? 'Retirar' : 'Descartar' }}</ap-boton>
                    </div>
                  }
                  @if (c.propuestaPorLaSesion) { <p>La propusiste vos: la confirma otra persona.</p> }
                }
              </li>
            }
          </ul>
        </ap-estado-de-pantalla>
      </div>
    </ap-cajon-lateral>
    @if (proponiendo()) { <ap-nueva-cuenta-de-proveedor [terceroId]="terceroId()" [nombre]="nombre()" (propuesta)="alProponer()" (cerrado)="proponiendo.set(false)" /> }
    @if (elegida(); as c) {
      <ap-dialogo-de-confirmacion [titulo]="'Confirmar la cuenta ' + c.numeroEnmascarado" [descripcion]="t.antesDeConfirmar" textoDeConfirmar="Confirmar la cuenta" [cargando]="enviando()" [(abierto)]="abierto" (confirmar)="resolver(c, 'CONFIRMADA')" (cancelar)="elegida.set(null)" />
    }
  `,
  styles: `
    .todo { display: grid; grid-template-columns: minmax(0, 1fr); justify-items: start; gap: var(--s3); }
    .todo > * { max-width: 100%; }
    ap-alerta, ap-estado-de-pantalla { justify-self: stretch; }
    ul { display: grid; gap: var(--s3); margin: 0; padding: 0; list-style: none; }
    li { display: grid; gap: var(--s2); padding: var(--s4); border: var(--borde-fino) solid var(--border); border-radius: var(--r-lg); }
    p { margin: 0; color: var(--text-2); overflow-wrap: anywhere; }
    .linea { display: flex; flex-wrap: wrap; align-items: center; gap: var(--s2) var(--s3); }
  `,
})
export class CuentasDeProveedor {
  protected readonly t = textosDeCuentas
  protected readonly TONOS = TONOS
  readonly terceroId = input.required<string>()
  readonly nombre = input.required<string>()
  readonly cerrada = output<void>()
  protected readonly cuentas = cuentasDeProveedor(this.terceroId)
  protected readonly vacio = (d: { items: CuentaDeProveedor[] }) => d.items.length === 0
  protected readonly lista = computed(() => (this.cuentas.hasValue() ? this.cuentas.value().items : []))
  protected readonly hayPendiente = computed(() => this.lista().some((c) => c.estado === 'PENDIENTE'))
  private readonly sesion = inject(Sesion)
  protected readonly puede = computed(() => CARGAR_CUENTA.some((p) => this.sesion.puede(p)))
  protected readonly proponiendo = signal(false)
  protected readonly elegida = signal<CuentaDeProveedor | null>(null)
  protected readonly abierto = signal(false)
  protected readonly enviando = signal(false)
  protected readonly hecho = signal<string | null>(null)
  protected readonly errorDeEnvio = signal<ErrorTraducido | null>(null)
  private readonly enviar = crearResolucionDeCuenta()

  protected alProponer(): void {
    this.proponiendo.set(false)
    this.terminar('Se propuso la cuenta. Vale cuando otra persona la confirme.', null)
  }

  protected confirmar(c: CuentaDeProveedor): void {
    this.elegida.set(c)
    this.abierto.set(true)
  }

  protected resolver(c: CuentaDeProveedor, resultado: 'CONFIRMADA' | 'DESCARTADA'): void {
    if (this.enviando()) return
    this.enviando.set(true)
    this.hecho.set(null)
    this.errorDeEnvio.set(null)
    this.enviar(this.terceroId(), c.cuentaId, resultado).subscribe({
      next: () => this.terminar(resultado === 'CONFIRMADA' ? 'Cuenta confirmada. Empieza la espera antes de pagarle.' : 'La cuenta propuesta no se usa.', null),
      error: (e: ErrorTraducido) => this.terminar(null, e),
    })
  }

  private terminar(hecho: string | null, error: ErrorTraducido | null): void {
    this.enviando.set(false)
    this.elegida.set(null)
    this.abierto.set(false)
    this.hecho.set(hecho)
    this.errorDeEnvio.set(error)
    this.cuentas.reload()
  }
}

import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { DialogoDeConfirmacion } from '@aportaya/ui/dialogo-de-confirmacion/dialogo-de-confirmacion'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import { EstadoDePantalla } from '@aportaya/ui/estado-de-pantalla/estado-de-pantalla'
import { formatearDia } from '@aportaya/ui/fecha/fecha'
import { formatearMonto } from '@aportaya/ui/monto/formatear'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { Sesion } from '../../../nucleo/sesion'
import { APROBAR_COMPRA_GRANDE, crearResolucionDeTope, topesDeCompra, type TopeDeCompra, type TopesDeCompra } from '../dominio/cu211-tope'
import { NuevoTope } from './nuevo-tope'

const ESTADOS = { PROVISORIO: 'Provisorio', PENDIENTE: 'Por confirmar', PROGRAMADO: 'Programado', CONFIRMADO: 'Confirmado', CANCELADO: 'Cancelado', DESCARTADO: 'Descartado' } as const

/** CU-211 · Desde qué importe una compra lleva dos aprobaciones, y sus cambios: uno propone y otro confirma (R-CTB-56). */
@Component({
  selector: 'ap-tope-de-compra',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, ChipEstado, DialogoDeConfirmacion, ErrorDeEnvio, EstadoDePantalla, NuevoTope],
  template: `
    @if (hecho(); as texto) { <ap-alerta tono="ok" titulo="Listo">{{ texto }}</ap-alerta> }
    <ap-error-de-envio [error]="errorDeEnvio()" />
    <ap-estado-de-pantalla [recurso]="topes" [vacio]="nunca" mensajeVacio="No hay un importe fijado" explicacionVacio="Hoy ninguna compra pide una segunda aprobación." etiquetaDeCarga="Cargando el importe" (reintentar)="topes.reload()">
      @if (datos(); as d) {
        @if (d.vigente) {
          <ap-alerta tono="info" [titulo]="'Desde ' + importe(d.vigente)">Una compra de ese importe o más necesita una segunda aprobación, de alguien que no la cargó, pidió ni aprobó. Hasta entonces no se paga.</ap-alerta>
        } @else {
          <ap-alerta tono="aviso" titulo="No hay un importe fijado">Hoy ninguna compra pide una segunda aprobación, sea del importe que sea.</ap-alerta>
        }
        @if (programado(); as t) {
          <ap-alerta tono="aviso" titulo="Hay un cambio programado">Desde el {{ dia(t.vigenteDesde) }} el importe pasa a {{ importe(t.monto) }}. Si antes se confirma otro, este queda cancelado.</ap-alerta>
        }
        @if (puede() && !hayPendiente()) { <ap-boton icono="editar" (pulsado)="proponiendo.set(true)">{{ d.vigente ? 'Proponer otro importe' : 'Fijar un importe' }}</ap-boton> }
        @if (d.ultimos.length > 0) {
          <h2>Cambios</h2>
          <ul>
            @for (t of d.ultimos; track t.topeId) {
              <li>
                <div class="linea"><strong>{{ importe(t.monto) }}</strong><ap-chip-estado [tono]="t.estado === 'CONFIRMADO' ? 'ok' : t.estado === 'DESCARTADO' || t.estado === 'CANCELADO' ? 'neutro' : 'aviso'">{{ ESTADOS[t.estado] }}</ap-chip-estado></div>
                <p>Desde el {{ dia(t.vigenteDesde) }}</p>
                <p>{{ t.motivo }}</p>
                @if (t.estado === 'CANCELADO') { @if (loCancelo(t); as o) { <p>Lo canceló el cambio a {{ importe(o.monto) }}: {{ o.motivo }}</p> } }
                @if (t.estado === 'PENDIENTE') {
                  @if (quedoViejo(t)) { <p>Lo programado cambió desde que se propuso: hay que descartarlo y proponer de nuevo.</p> }
                  @else if (textoDelProgramado(); as texto) { <p>Al confirmarlo se cancela {{ texto }}.</p> }
                  @if (puede()) {
                    <div class="linea">
                      @if (!t.propuestoPorLaSesion && !quedoViejo(t)) { <ap-boton tamano="sm" icono="aprobar" [cargando]="enviando()" (pulsado)="confirmar(t)">Confirmar</ap-boton> }
                      <ap-boton tamano="sm" icono="rechazar" [cargando]="enviando()" (pulsado)="resolver(t, 'DESCARTADO')">{{ t.propuestoPorLaSesion ? 'Retirar' : 'Descartar' }}</ap-boton>
                    </div>
                  }
                  @if (t.propuestoPorLaSesion) { <p>Lo propusiste vos: lo confirma otra persona.</p> }
                }
              </li>
            }
          </ul>
        }
      }
    </ap-estado-de-pantalla>
    @if (proponiendo()) { <ap-nuevo-tope [cancela]="programado()" [textoDeLoQueCancela]="textoDelProgramado()" (propuesto)="alProponer()" (cerrado)="alCerrar()" /> }
    @if (elegido(); as t) {
      <ap-dialogo-de-confirmacion [titulo]="'Confirmar: desde ' + importe(t.monto)" [descripcion]="'Las compras que lleguen a ese importe van a necesitar otra persona más. Las que ya están en curso no cambian.' + (textoDelProgramado() ? ' Esto cancela ' + textoDelProgramado() + '.' : '')" textoDeConfirmar="Confirmar el importe" [cargando]="enviando()" [(abierto)]="abierto" (confirmar)="resolver(t, 'CONFIRMADO')" (cancelar)="elegido.set(null)" />
    }
  `,
  styles: `
    :host { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); min-width: 0; }
    h2 { margin: var(--s4) 0 var(--s2); font-size: 1.05em; }
    ap-alerta + ap-alerta { margin-top: var(--s3); }
    ap-boton { display: inline-block; margin-top: var(--s2); }
    ul { display: grid; grid-template-columns: repeat(auto-fill, minmax(min(100%, 20rem), 1fr)); gap: var(--s3); margin: 0; padding: 0; list-style: none; }
    li { display: grid; align-content: start; gap: var(--s2); padding: var(--s4); border: var(--borde-fino) solid var(--border); border-radius: var(--r-lg); background: var(--surface); }
    p { margin: 0; color: var(--text-2); overflow-wrap: anywhere; }
    .linea { display: flex; flex-wrap: wrap; align-items: center; gap: var(--s2) var(--s3); }
  `,
})
export class TopeDeCompraVigente {
  protected readonly ESTADOS = ESTADOS
  protected readonly dia = formatearDia
  protected readonly topes = topesDeCompra()
  /** Sin tope no es una lista vacía: es una situación que se explica. */
  protected readonly nunca = () => false
  protected readonly datos = computed<TopesDeCompra | null>(() => (this.topes.hasValue() ? this.topes.value() : null))
  protected readonly importe = (monto: string) => formatearMonto({ monto, moneda: this.datos()?.moneda ?? 'BOB' })
  private readonly sesion = inject(Sesion)
  protected readonly puede = computed(() => this.sesion.puede(APROBAR_COMPRA_GRANDE))
  protected readonly hayPendiente = computed(() => !!this.datos()?.ultimos.some((t) => t.estado === 'PENDIENTE'))
  /** El confirmado que todavía no empezó. Hay uno solo, y es de los últimos: confirmar otro lo cancela. */
  protected readonly programado = computed(() => this.datos()?.ultimos.find((t) => t.estado === 'PROGRAMADO') ?? null)
  protected readonly textoDelProgramado = computed(() => {
    const p = this.programado()
    return p ? `el tope de ${this.importe(p.monto)} programado para el ${this.dia(p.vigenteDesde)}` : null
  })
  /** Lo que se propuso miraba otro programado: ya no se confirma, se descarta y se propone de nuevo. */
  protected readonly quedoViejo = (t: TopeDeCompra) => (t.cancelaTopeId ?? null) !== (this.programado()?.topeId ?? null)
  protected readonly loCancelo = (t: TopeDeCompra) => this.datos()?.ultimos.find((o) => o.cancelaTopeId === t.topeId && ['PROGRAMADO', 'CONFIRMADO', 'CANCELADO'].includes(o.estado))
  protected readonly proponiendo = signal(false)
  protected readonly elegido = signal<TopeDeCompra | null>(null)
  protected readonly abierto = signal(false)
  protected readonly enviando = signal(false)
  protected readonly hecho = signal<string | null>(null)
  protected readonly errorDeEnvio = signal<ErrorTraducido | null>(null)
  private readonly enviar = crearResolucionDeTope()

  protected alProponer(): void {
    this.proponiendo.set(false)
    this.hecho.set('Se propuso el importe. Rige cuando otra persona lo confirme.')
    this.topes.reload()
  }

  /** Pudo cambiar lo programado mientras se escribía: se vuelve a leer. */
  protected alCerrar(): void {
    this.proponiendo.set(false)
    this.topes.reload()
  }

  protected confirmar(t: TopeDeCompra): void {
    this.elegido.set(t)
    this.abierto.set(true)
  }

  protected resolver(t: TopeDeCompra, resultado: 'CONFIRMADO' | 'DESCARTADO'): void {
    if (this.enviando()) return
    this.enviando.set(true)
    this.errorDeEnvio.set(null)
    this.hecho.set(null)
    this.enviar(t.topeId, resultado).subscribe({
      next: () => this.terminar(resultado === 'CONFIRMADO' ? `Confirmado: desde ${this.importe(t.monto)}.` : 'El cambio no se aplica: sigue el importe de antes.', null),
      error: (e: ErrorTraducido) => this.terminar(null, e),
    })
  }

  private terminar(hecho: string | null, error: ErrorTraducido | null): void {
    this.enviando.set(false)
    this.elegido.set(null)
    this.abierto.set(false)
    this.hecho.set(hecho)
    this.errorDeEnvio.set(error)
    this.topes.reload()
  }
}

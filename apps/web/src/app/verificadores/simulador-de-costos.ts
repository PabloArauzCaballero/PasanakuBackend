import { httpResource } from '@angular/common/http'
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core'
import type { SalidaCotizacion } from 'clientes/angular/tarifas'
import { EstadoDeError } from '@aportaya/ui/estado-de-error/estado-de-error'
import { EstadoDePantalla } from '@aportaya/ui/estado-de-pantalla/estado-de-pantalla'
import { GATEWAY } from '../nucleo/gateway'
import { importeDe, OPERACIONES, type Operacion } from './operaciones-cotizables'

/**
 * CU-30 — Cotizar la comisión antes de operar, en `/tarifas`. Cotiza contra el mismo cálculo que cobran los servicios, con una
 * referencia de simulación (`referenciaId` no es una operación que exista).
 *
 * Un costo se muestra SOLO si lo contestó el tarifario. Que falte la tarifa, que la persona no tenga sesión o que el servicio no
 * responda son lo mismo para quien mira: no se pudo calcular. Nunca se deduce que algo es gratis de un error (condición 145).
 */
@Component({
  selector: 'ap-simulador-de-costos',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [EstadoDeError, EstadoDePantalla],
  template: `
    <form (submit)="$event.preventDefault(); cotizar()" novalidate>
      <label for="operacion">Qué vas a hacer</label>
      <select id="operacion" (change)="elegir($any($event.target).selectedIndex)">
        @for (o of operaciones; track o.hecho) { <option [value]="o.hecho" [selected]="o === operacion()">{{ o.etiqueta }}</option> }
      </select>
      <label for="monto">{{ operacion().monto }}</label>
      <input id="monto" type="text" inputmode="decimal" autocomplete="off" [value]="monto()" (input)="escribir($any($event.target).value)"
        [attr.aria-invalid]="montoInvalido() ? 'true' : null" [attr.aria-describedby]="montoInvalido() ? 'monto-error' : null" />
      @if (montoInvalido()) { <p id="monto-error" class="error-de-campo" role="alert">Escribí un monto mayor que cero, con hasta dos decimales.</p> }
      <button type="submit" [disabled]="cotizacion.isLoading()">Calcular el costo</button>
    </form>
    <ap-estado-de-pantalla [recurso]="cotizacion" mensajeVacio="Elegí una operación y un monto para ver cuánto cuesta." etiquetaDeCarga="Calculando el costo" (reintentar)="cotizacion.reload()">
      <ng-template #plantillaError let-error>
        <ap-estado-de-error [anunciar]="false" titulo="No pudimos calcularlo ahora" mensaje="No es que no tenga costo: no lo sabemos en este momento. Probá de nuevo en un rato."
          [trazaId]="error.trazaId" (reintentar)="cotizacion.reload()" />
      </ng-template>
      @if (cotizacion.hasValue() && cotizacion.value(); as c) {
        @if (sinCosto()) {
          <p class="resultado"><strong>{{ consultada()?.etiqueta }} no tiene costo</strong> con el tarifario de hoy.</p>
        } @else {
          <p class="resultado">Comisión: Bs {{ c.montoComision.monto }} + Bs {{ c.montoImpuesto.monto }} de impuesto = <strong>Bs {{ c.montoTotal.monto }}</strong> en total.</p>
          <ul class="desglose">
            @for (linea of c.desglose; track $index) { <li>{{ linea.concepto }}: {{ linea.detalle }} — Bs {{ linea.monto.monto }}</li> }
          </ul>
        }
        <p class="ayuda">Es orientativo: el costo final te lo muestra la app.</p>
      }
    </ap-estado-de-pantalla>
  `,
  styles: `
    form { display: grid; gap: var(--s2) var(--s3); grid-template-columns: minmax(0, 1fr); margin-bottom: var(--s5); }
    @media (min-width: 40rem) { form { grid-template-columns: auto minmax(0, 1fr); align-items: center; } }
    select, input { width: 100%; min-width: 0; min-height: var(--area-tactil); padding: 0 var(--s3); border: var(--borde-fino) solid var(--field-border); border-radius: var(--r-md); background: var(--field); color: var(--text); font: inherit; }
    input[aria-invalid='true'] { border-color: var(--err); }
    .error-de-campo { grid-column: 1 / -1; margin: 0; color: var(--err-texto); }
    button { grid-column: 1 / -1; min-height: var(--area-tactil); border: 0; border-radius: var(--r-md); background: var(--accent); color: var(--accent-ink); font: inherit; font-weight: 600; cursor: pointer; }
    button:disabled { opacity: 0.6; cursor: progress; }
    .resultado { padding: var(--s4); background: var(--okbg); color: var(--ok-texto); border-radius: var(--r-md); }
    .desglose { margin-top: var(--s3); overflow-wrap: anywhere; }
    .ayuda { color: var(--text-muted); font-size: 0.9rem; margin-top: var(--s3); }
  `,
})
export class SimuladorDeCostos {
  private readonly gateway = inject(GATEWAY)
  protected readonly operaciones = OPERACIONES
  protected readonly operacion = signal<Operacion>(OPERACIONES[0])
  protected readonly monto = signal('')
  protected readonly montoInvalido = signal(false)
  protected readonly consultada = signal<(Operacion & { importe: string }) | undefined>(undefined)

  protected readonly cotizacion = httpResource<SalidaCotizacion>(() => {
    const c = this.consultada()
    if (!c) return undefined
    return {
      url: `${this.gateway}/comisiones/cotizaciones`,
      method: 'POST',
      headers: { 'Idempotency-Key': crypto.randomUUID() },
      body: {
        codigoTarifario: 'GENERAL',
        hechoGenerador: c.hecho,
        referenciaTipo: c.referencia,
        referenciaId: crypto.randomUUID(),
        montoBase: { monto: c.importe, moneda: 'BOB' },
      },
    }
  })

  /** Lo dice el total que contestó el tarifario; se compara como texto, sin pasar por `number`. */
  protected readonly sinCosto = computed(() => this.cotizacion.hasValue() && /^0+(\.0+)?$/.test(this.cotizacion.value().montoTotal.monto))

  /** Al cambiar lo pedido se quita el resultado: el costo de una operación no puede quedar al lado de otra. */
  protected elegir(indice: number): void {
    this.operacion.set(this.operaciones[indice] ?? this.operaciones[0])
    this.consultada.set(undefined)
  }

  protected escribir(valor: string): void {
    this.monto.set(valor)
    this.montoInvalido.set(false)
    this.consultada.set(undefined)
  }

  protected cotizar(): void {
    const importe = importeDe(this.monto())
    this.montoInvalido.set(!importe)
    this.consultada.set(importe ? { ...this.operacion(), importe } : undefined)
  }
}

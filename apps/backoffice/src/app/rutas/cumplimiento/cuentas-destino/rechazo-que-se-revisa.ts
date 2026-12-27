import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core'
import type { CuentaPorVerificar } from './dominio/verificacion-de-cuenta'
import { textosCuentaDestino } from './textos'

/** In a review: why the account was rejected and what its holder changed since. */
@Component({
  selector: 'ap-rechazo-que-se-revisa',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (cuenta().rechazoPrevio; as r) {
      <div data-testid="rechazo-previo">
        <h3>{{ t.titulo }}</h3>
        <p><span>{{ t.motivo }}</span> {{ r.motivo }}</p>
        @if (!r.entidadFinanciera) {
          <p>{{ t.sinRegistro }}</p>
        } @else {
          @if (cambios().length) {
            <p>{{ t.cambio }}</p>
            <ul>
              @for (c of cambios(); track c.campo) { <li><span>{{ c.campo }}:</span> {{ t.antes(c.antes) }} {{ t.ahora(c.ahora) }}</li> }
            </ul>
          }
          @if (tapado()) { <p>{{ t.tapado }}</p> } @else if (!cambios().length) { <p>{{ t.igual }}</p> }
        }
      </div>
    }
  `,
  styleUrl: './datos-de-la-cuenta.css',
})
export class RechazoQueSeRevisa {
  readonly cuenta = input.required<CuentaPorVerificar>()
  protected readonly t = textosCuentaDestino.rechazoPrevio
  /** The server covers what looks like a number: two covered names can look equal and not be. */
  protected readonly tapado = computed(() => `${this.cuenta().entidadFinanciera} ${this.cuenta().rechazoPrevio?.entidadFinanciera}`.includes('•••'))
  protected readonly cambios = computed(() => {
    const ahora = this.cuenta()
    const antes = ahora.rechazoPrevio
    const d = textosCuentaDestino.datos
    const nombre = (nombres: Record<string, string>, v: string) => nombres[v] ?? v
    if (!antes) return []
    return [
      { campo: d.entidad, antes: antes.entidadFinanciera, ahora: ahora.entidadFinanciera },
      { campo: d.tipo, antes: antes.tipoCuenta && nombre(d.tipos, antes.tipoCuenta), ahora: nombre(d.tipos, ahora.tipoCuenta) },
      { campo: d.moneda, antes: antes.moneda && nombre(d.monedas, antes.moneda), ahora: nombre(d.monedas, ahora.moneda) },
    ].flatMap((c) => (c.antes && c.antes !== c.ahora ? [{ ...c, antes: c.antes }] : []))
  })
}

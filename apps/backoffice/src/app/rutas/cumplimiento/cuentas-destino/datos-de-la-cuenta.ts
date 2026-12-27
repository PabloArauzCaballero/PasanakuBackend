import { ChangeDetectionStrategy, Component, input } from '@angular/core'
import type { CuentaPorVerificar } from './dominio/verificacion-de-cuenta'
import { RechazoQueSeRevisa } from './rechazo-que-se-revisa'
import { textosCuentaDestino } from './textos'

/** The data the decision is about. Only the masked number: neither the holder's name nor document. */
@Component({
  selector: 'ap-datos-de-la-cuenta',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RechazoQueSeRevisa],
  template: `
    @let v = cuenta();
    <section [attr.aria-label]="t.titulo" tabindex="-1" data-testid="datos-de-la-cuenta">
      <h2>{{ t.titulo }}</h2>
      <dl>
        <div><dt>{{ t.entidad }}</dt><dd>{{ v.entidadFinanciera }}</dd></div>
        <div><dt>{{ t.tipo }}</dt><dd>{{ t.tipos[v.tipoCuenta] }}</dd></div>
        <div><dt>{{ t.moneda }}</dt><dd>{{ t.monedas[v.moneda] }}</dd></div>
        <div><dt>{{ t.numero }}</dt><dd>{{ v.numeroEnmascarado }}</dd></div>
        <div><dt>{{ t.estado }}</dt><dd>{{ t.estados[v.estado] }}</dd></div>
      </dl>
      <ap-rechazo-que-se-revisa [cuenta]="v" />
    </section>
  `,
  styleUrl: './datos-de-la-cuenta.css',
})
export class DatosDeLaCuenta {
  readonly cuenta = input.required<CuentaPorVerificar>()
  protected readonly t = textosCuentaDestino.datos
}

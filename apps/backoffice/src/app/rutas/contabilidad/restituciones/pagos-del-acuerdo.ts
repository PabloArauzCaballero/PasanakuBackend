import { ChangeDetectionStrategy, Component, model } from '@angular/core'
import { Boton } from '@aportaya/ui/boton/boton'
import { Campo } from '@aportaya/ui/campo/campo'
import { CampoMonto } from '@aportaya/ui/campo-monto/campo-monto'
import { textosRestituciones } from './textos'

/** Lo que la persona va escribiendo de cada pago; el importe, tal como lo tipeó. */
export type PagoEscrito = { readonly venceEn: string; readonly monto: string }
const MAXIMO = 36

/** Los pagos de un acuerdo, uno por renglón. No valida: solo junta lo escrito. */
@Component({
  selector: 'ap-pagos-del-acuerdo',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Boton, Campo, CampoMonto],
  template: `
    @for (p of pagos(); track $index; let i = $index) {
      <fieldset>
        <legend>{{ t.pago(i + 1) }}</legend>
        <ap-campo tipo="date" [etiqueta]="t.vence(i + 1)" [valor]="p.venceEn" (valorChange)="cambiar(i, { venceEn: $event })" />
        <ap-campo-monto [etiqueta]="t.montoDe(i + 1)" [valor]="p.monto" (valorChange)="cambiar(i, { monto: $event })" />
        @if (pagos().length > 1) { <ap-boton variante="fantasma" (pulsado)="quitar(i)">{{ t.quitar(i + 1) }}</ap-boton> }
      </fieldset>
    }
    @if (pagos().length < maximo) { <ap-boton variante="secundario" (pulsado)="agregar()">{{ t.agregar }}</ap-boton> }
  `,
  styles: `
    :host { display: grid; gap: var(--s3); min-width: 0; }
    fieldset { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(100%, 12rem), 1fr)); gap: var(--s3); margin: 0; padding: var(--s3); min-width: 0; border: var(--borde-fino) solid var(--border); border-radius: var(--r-md); }
    legend { padding-inline: var(--s1); color: var(--text-2); font: var(--t-cuerpo-chico); }
    ap-boton { justify-self: start; align-self: end; }
  `,
})
export class PagosDelAcuerdo {
  readonly pagos = model.required<readonly PagoEscrito[]>()
  protected readonly t = textosRestituciones.dialogo
  protected readonly maximo = MAXIMO

  protected cambiar(i: number, cambio: Partial<PagoEscrito>): void {
    this.pagos.update((p) => p.map((x, n) => (n === i ? { ...x, ...cambio } : x)))
  }
  protected agregar(): void {
    this.pagos.update((p) => [...p, { venceEn: '', monto: '' }])
  }
  protected quitar(i: number): void {
    this.pagos.update((p) => p.filter((_, n) => n !== i))
  }
}

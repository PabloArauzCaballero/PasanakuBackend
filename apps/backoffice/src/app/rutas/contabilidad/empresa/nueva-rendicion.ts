import { ChangeDetectionStrategy, Component, inject, output, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { Campo } from '@aportaya/ui/campo/campo'
import { crearEnvio } from './enviar'
import { ApiDeRendiciones } from '../dominio/api-de-rendiciones'

type Gasto = { fecha: string; emisor: string; descripcion: string; numeroComprobante: string; monto: string }
const vacio = (): Gasto => ({ fecha: '', emisor: '', descripcion: '', numeroComprobante: '', monto: '' })
const IMPORTE = /^\d{1,11}(\.\d{1,2})?$/

/** Carga de una rendición con sus gastos. Lo escrito se conserva si el servidor rechaza. */
@Component({
  selector: 'ap-nueva-rendicion',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, Campo],
  template: `
    <form (submit)="$event.preventDefault(); enviar()">
      <h2>Nueva rendición (en bolivianos)</h2>
      <ap-campo etiqueta="Motivo" [(valor)]="motivo" />
      @for (g of gastos(); track $index; let i = $index) {
        <fieldset>
          <legend>Gasto {{ i + 1 }}</legend>
          <ap-campo etiqueta="Fecha" tipo="date" [valor]="g.fecha" (valorChange)="cambiar(i, 'fecha', $event)" />
          <ap-campo etiqueta="Quién emitió el comprobante" [valor]="g.emisor" (valorChange)="cambiar(i, 'emisor', $event)" />
          <ap-campo etiqueta="En qué se gastó" [valor]="g.descripcion" (valorChange)="cambiar(i, 'descripcion', $event)" />
          <ap-campo etiqueta="Número de comprobante" [valor]="g.numeroComprobante" (valorChange)="cambiar(i, 'numeroComprobante', $event)" />
          <ap-campo etiqueta="Importe en Bs" modoDeEntrada="decimal" [valor]="g.monto" (valorChange)="cambiar(i, 'monto', $event)" />
        </fieldset>
      }
      @if (envio.fallo(); as f) { <ap-alerta tono="error">{{ f }}</ap-alerta> }
      <div class="acciones">
        <ap-boton (pulsado)="agregar()" [deshabilitado]="gastos().length >= 50">Agregar gasto</ap-boton>
        <ap-boton tipo="submit" variante="primario" [cargando]="envio.enviando()">Enviar rendición</ap-boton>
      </div>
    </form>
  `,
  styles: `
    form { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s3); }
    fieldset { display: grid; gap: var(--s3); grid-template-columns: repeat(auto-fit, minmax(12rem, 1fr)); min-width: 0; }
    .acciones { display: flex; flex-wrap: wrap; gap: var(--s3); }
  `,
})
export class NuevaRendicion {
  readonly registrada = output<void>()
  private readonly api = inject(ApiDeRendiciones)
  protected readonly motivo = signal('')
  protected readonly gastos = signal<Gasto[]>([vacio()])
  protected readonly envio = crearEnvio()

  protected cambiar(i: number, campo: keyof Gasto, valor: string): void {
    this.gastos.update((lista) => lista.map((g, j) => (j === i ? { ...g, [campo]: valor } : g)))
  }

  protected agregar(): void {
    this.gastos.update((lista) => [...lista, vacio()])
  }

  protected enviar(): void {
    const gastos = this.gastos().map((g) => ({ ...g, monto: g.monto.trim().replace(',', '.') }))
    const incompleto = gastos.some((g) => !g.fecha || !g.emisor.trim() || !g.descripcion.trim() || !g.numeroComprobante.trim() || !IMPORTE.test(g.monto) || !/[1-9]/.test(g.monto))
    if (!this.motivo().trim() || incompleto) {
      this.envio.rechazar('Completá el motivo y, en cada gasto, fecha, quién emitió, descripción, comprobante e importe mayor que cero.')
      return
    }
    const cuerpo = { motivo: this.motivo().trim(), moneda: 'BOB', gastos: gastos.map((g) => ({ ...g, monto: conDecimales(g.monto) })) }
    this.envio.enviar(this.api.rendir(cuerpo), () => {
      this.motivo.set('')
      this.gastos.set([vacio()])
      this.registrada.emit()
    })
  }
}

/** «12.5» → «12.50», sin pasar por Number: un importe no se redondea en el navegador. */
export function conDecimales(monto: string): string {
  const [entero, decimales = ''] = monto.split('.')
  return `${entero}.${decimales.padEnd(2, '0')}`
}

import { ChangeDetectionStrategy, Component, computed, inject, input, output, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { Campo } from '@aportaya/ui/campo/campo'
import { crearConsulta } from './consulta'
import { crearEnvio } from './enviar'
import { conDecimales } from './nueva-rendicion'
import { ApiDeContratos } from '../dominio/api-de-contratos'

/** Alta de un contrato. El proveedor se elige entre los ya dados de alta en Compras. */
@Component({
  selector: 'ap-nuevo-contrato',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, Campo],
  template: `
    <form (submit)="$event.preventDefault(); enviar()">
      <h2>Nuevo contrato</h2>
      <label>Proveedor
        <select [value]="proveedor()" (change)="proveedor.set($any($event.target).value)">
          <option value="">Elegí un proveedor</option>
          @for (p of opciones(); track p.terceroId) { <option [value]="p.terceroId">{{ p.razonSocial }}</option> }
        </select>
      </label>
      @if (proveedores.estado().tipo === 'error') { <ap-alerta tono="error">No se pudo cargar la lista de proveedores.</ap-alerta> }
      <ap-campo etiqueta="Número de contrato" [(valor)]="numero" />
      <ap-campo etiqueta="Objeto" [(valor)]="objeto" />
      <ap-campo etiqueta="Empieza" tipo="date" [(valor)]="inicio" />
      <ap-campo etiqueta="Termina" tipo="date" [(valor)]="fin" />
      <ap-campo etiqueta="Monto en Bs (opcional)" modoDeEntrada="decimal" [(valor)]="monto" />
      @if (anteriores().length > 0) {
        <label>Reemplaza a
          <select [value]="reemplaza()" (change)="reemplaza.set($any($event.target).value)">
            <option value="">Ninguno</option>
            @for (c of anteriores(); track c.contratoId) { <option [value]="c.contratoId">{{ c.numero }} · {{ c.proveedor }}</option> }
          </select>
        </label>
      }
      @if (envio.fallo(); as f) { <ap-alerta tono="error">{{ f }}</ap-alerta> }
      <div><ap-boton tipo="submit" variante="primario" [cargando]="envio.enviando()">Registrar contrato</ap-boton></div>
    </form>
  `,
  styles: `
    form { display: grid; grid-template-columns: repeat(auto-fit, minmax(14rem, 1fr)); gap: var(--s3); align-items: end; }
    h2 { grid-column: 1 / -1; }
    select { font: inherit; color: inherit; background: transparent; max-width: 100%; }
  `,
})
export class NuevoContrato {
  readonly contratos = input.required<{ contratoId: string; terceroId: string; numero: string; proveedor: string; situacion: string }[]>()
  readonly registrado = output<void>()
  private readonly api = inject(ApiDeContratos)
  protected readonly proveedor = signal('')
  protected readonly numero = signal('')
  protected readonly objeto = signal('')
  protected readonly inicio = signal('')
  protected readonly fin = signal('')
  protected readonly monto = signal('')
  protected readonly reemplaza = signal('')
  protected readonly envio = crearEnvio()
  protected readonly proveedores = crearConsulta<{ items: { terceroId: string; razonSocial: string }[] }>()
  protected readonly opciones = computed(() => {
    const e = this.proveedores.estado()
    return e.tipo === 'lista' ? e.datos.items : []
  })
  protected readonly anteriores = computed(() => this.contratos().filter((c) => c.terceroId === this.proveedor() && c.situacion !== 'REEMPLAZADO'))

  constructor() {
    this.proveedores.pedir(this.api.proveedores<{ items: { terceroId: string; razonSocial: string }[] }>())
  }

  protected enviar(): void {
    const monto = this.monto().trim().replace(',', '.')
    if (!this.proveedor() || !this.numero().trim() || !this.objeto().trim() || !this.inicio() || !this.fin() || this.fin() < this.inicio()) {
      this.envio.rechazar('Completá proveedor, número, objeto y fechas; la de fin no puede ser anterior a la de inicio.')
      return
    }
    if (monto && !/^\d{1,11}(\.\d{1,2})?$/.test(monto)) {
      this.envio.rechazar('El monto lleva números, con hasta dos decimales.')
      return
    }
    const cuerpo = {
      terceroId: this.proveedor(),
      numero: this.numero().trim(),
      objeto: this.objeto().trim(),
      fechaInicio: this.inicio(),
      fechaFin: this.fin(),
      ...(monto ? { monto: conDecimales(monto), moneda: 'BOB' } : {}),
      ...(this.reemplaza() ? { reemplazaA: this.reemplaza() } : {}),
    }
    this.envio.enviar(this.api.registrarContrato(cuerpo), () => {
      for (const campo of [this.numero, this.objeto, this.inicio, this.fin, this.monto, this.reemplaza]) campo.set('')
      this.registrado.emit()
    })
  }
}

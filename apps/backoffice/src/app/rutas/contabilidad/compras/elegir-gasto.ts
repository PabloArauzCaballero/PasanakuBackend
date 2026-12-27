import { ChangeDetectionStrategy, Component, computed, input, model } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { ListaDeOpciones } from '@aportaya/ui/lista-de-opciones/lista-de-opciones'
import { opcionesDeGasto, type OpcionDeGasto } from '../dominio/cu103-gasto'

const textos = {
  sinCentro: 'Sin centro, el gasto no se suma a ningún presupuesto.',
  sinCuenta: 'Si no elegís una, el libro usa la cuenta general de gastos.',
  libroSinCuentas: 'El libro contable no contestó. Podés cargar la factura igual: va a la cuenta general.',
  sinOpciones: 'Podés seguir sin elegirlos: el gasto queda sin asignar.',
} as const
const aOpciones = (de: readonly OpcionDeGasto[]) => de.map((o) => ({ valor: o.id, texto: `${o.codigo} · ${o.nombre}` }))

/**
 * CU-103 · A qué centro de costo y a qué cuenta de gasto va una compra. Las dos son opcionales: que el libro no conteste no
 * impide cargar la factura. Si la orden ya dice su centro, se muestra y no se elige otro.
 */
@Component({
  selector: 'ap-elegir-gasto',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, ListaDeOpciones],
  template: `
    @if (opciones.error()) {
      <ap-alerta tono="aviso" titulo="No se pudieron traer los centros ni las cuentas">{{ t.sinOpciones }} <ap-boton tamano="sm" icono="recarga" (pulsado)="opciones.reload()">Volver a intentar</ap-boton></ap-alerta>
    } @else {
      @if (centroDeLaOrden(); as nombre) {
        <p>Centro de costo: <strong>{{ nombre }}</strong>, el de la orden.</p>
      } @else {
        <ap-lista-de-opciones etiqueta="Centro de costo (opcional)" [opciones]="centros()" [(valor)]="centro" [textoVacio]="cargando() ? 'Buscando…' : 'Sin centro'" [ayuda]="t.sinCentro" />
      }
      @if (conCuenta()) {
        <ap-lista-de-opciones etiqueta="Cuenta de gasto (opcional)" [opciones]="cuentas()" [(valor)]="cuenta" [deshabilitado]="sinCuentas()" [textoVacio]="cargando() ? 'Buscando…' : 'La cuenta general'" [ayuda]="sinCuentas() ? t.libroSinCuentas : t.sinCuenta" />
      }
    }
  `,
  styles: `
    :host { display: grid; gap: var(--s3); min-width: 0; }
    p { margin: 0; color: var(--text-2); overflow-wrap: anywhere; }
  `,
})
export class ElegirGasto {
  protected readonly t = textos
  readonly centro = model('')
  readonly cuenta = model('')
  readonly conCuenta = input(false)
  /** El nombre del centro que ya trae la orden. */
  readonly centroDeLaOrden = input<string | null>()
  protected readonly opciones = opcionesDeGasto()
  protected readonly cargando = computed(() => this.opciones.isLoading())
  private readonly datos = computed(() => (this.opciones.hasValue() ? this.opciones.value() : null))
  protected readonly centros = computed(() => aOpciones(this.datos()?.centros ?? []))
  protected readonly cuentas = computed(() => aOpciones(this.datos()?.cuentas ?? []))
  protected readonly sinCuentas = computed(() => this.datos()?.cuentasDisponibles === false)
}

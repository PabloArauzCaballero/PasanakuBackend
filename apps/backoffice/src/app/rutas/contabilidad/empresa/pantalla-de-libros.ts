import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { ExportarListado } from '@aportaya/ui/exportar-listado/exportar-listado'
import type { ColumnaExportable } from '@aportaya/ui/exportar-listado/exportar'
import { TablaDeDatos, type Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { textoDeImporte, type Importe } from '../dominio/contrato-erp'
import { crearConsulta, hoyEnBolivia } from './consulta'
import { DibujarConsulta } from './dibujar-consulta'
import { ApiDeLibros } from '../dominio/api-de-libros'

export type Renglon = {
  documentoId: string
  clase: 'FACTURA_DE_PROVEEDOR' | 'CUENTA_POR_COBRAR' | 'NOTA_DE_CREDITO'
  fecha: string
  numero?: string
  contraparte?: string
  documentoDeLaContraparte?: string
  importe: Importe
  iva?: Importe
  estado: 'VIGENTE' | 'ANULADA'
}
type Libro = { renglones: Renglon[]; truncado: boolean; ventasSinFecha: number }

const CLASES = { FACTURA_DE_PROVEEDOR: 'Factura de proveedor', CUENTA_POR_COBRAR: 'Cuenta por cobrar', NOTA_DE_CREDITO: 'Nota de crédito' }
const PROPOSITO = 'Lo comprado y lo vendido por la empresa en un mes, según sus documentos. No es el formato oficial para Impuestos.'

type Fila = { id: string; fecha: string; clase: string; numero: string; contraparte: string; documento: string; importe: string; iva: string; estado: string; suma: string; moneda: string }
const COLUMNAS: Columna<Fila>[] = [
  { clave: 'fecha', titulo: 'Fecha' },
  { clave: 'clase', titulo: 'Documento' },
  { clave: 'numero', titulo: 'Número' },
  { clave: 'contraparte', titulo: 'Contraparte' },
  { clave: 'documento', titulo: 'NIT o documento' },
  { clave: 'importe', titulo: 'Importe', numerica: true },
  { clave: 'iva', titulo: 'IVA declarado', numerica: true },
  { clave: 'estado', titulo: 'Estado' },
]

const aFila = (r: Renglon): Fila => ({
  id: r.documentoId,
  fecha: r.fecha,
  clase: CLASES[r.clase],
  numero: r.numero ?? '—',
  contraparte: r.contraparte ?? '—',
  documento: r.documentoDeLaContraparte ?? '—',
  importe: textoDeImporte(r.importe),
  iva: textoDeImporte(r.iva) || '—',
  estado: r.estado === 'ANULADA' ? 'Anulada' : 'Vigente',
  // La columna que se puede sumar: las notas de crédito ya vienen en negativo y lo anulado no cuenta.
  suma: r.estado === 'ANULADA' ? '0.00' : r.importe.monto,
  moneda: r.importe.moneda,
})

/** Libro de compras y libro de ventas de un mes, con exportación de lo que se ve. */
@Component({
  selector: 'ap-pantalla-de-libros',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, CabeceraDePagina, DibujarConsulta, ExportarListado, TablaDeDatos],
  template: `
    <section class="pantalla">
      <ap-cabecera-de-pagina eyebrow="Contabilidad" titulo="Libro de compras y ventas" [descripcion]="proposito" />
      <div class="filtros">
        <label>Mes <input type="month" [value]="mes()" (change)="elegirMes($event)" /></label>
        <ap-boton [variante]="tipo() === 'COMPRAS' ? 'primario' : 'secundario'" [presionado]="tipo() === 'COMPRAS'" (pulsado)="elegirTipo('COMPRAS')">Compras</ap-boton>
        <ap-boton [variante]="tipo() === 'VENTAS' ? 'primario' : 'secundario'" [presionado]="tipo() === 'VENTAS'" (pulsado)="elegirTipo('VENTAS')">Ventas</ap-boton>
        @if (renglones().length > 0) { <ap-exportar-listado [nombre]="'Libro de ' + tipo().toLowerCase() + ' ' + mes()" [columnas]="exportables" [filas]="renglones()" /> }
      </div>
      @if (truncado()) { <ap-alerta tono="aviso">El mes tiene más renglones de los que entran: falta una parte.</ap-alerta> }
      @if (sinFecha() > 0) { <ap-alerta tono="aviso">Faltan {{ sinFecha() }} venta(s) abiertas antes de que se guardara su fecha: no figuran en ningún mes.</ap-alerta> }
      <ap-dibujar-consulta [consulta]="libro.estado()" nombre="el libro" [vacia]="renglones().length === 0" tituloVacio="No hay documentos en ese mes." explicacionVacio="Elegí otro mes." (reintentar)="pedir()">
        <ap-tabla-de-datos titulo="Libro del mes" [tituloVisible]="false" densidad="compacta" [columnas]="columnas" [filas]="renglones()" [identidad]="identidad" />
      </ap-dibujar-consulta>
    </section>
  `,
  styles: `
    .pantalla { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); min-width: 0; }
    .filtros { display: flex; flex-wrap: wrap; align-items: center; gap: var(--s3); }
    input { font: inherit; color: inherit; background: transparent; }
  `,
})
export class PantallaDeLibros {
  protected readonly proposito = PROPOSITO
  protected readonly columnas = COLUMNAS
  protected readonly exportables: ColumnaExportable<Fila>[] = [...COLUMNAS, { clave: 'suma', titulo: 'Suma en el mes' }, { clave: 'moneda', titulo: 'Moneda de la suma' }]
  protected readonly identidad = (f: Fila) => f.id
  protected readonly tipo = signal<'COMPRAS' | 'VENTAS'>('COMPRAS')
  protected readonly mes = signal(hoyEnBolivia().slice(0, 7))
  private readonly api = inject(ApiDeLibros)
  protected readonly libro = crearConsulta<Libro>()
  private readonly datos = computed(() => {
    const e = this.libro.estado()
    return e.tipo === 'lista' ? e.datos : null
  })
  protected readonly renglones = computed(() => (this.datos()?.renglones ?? []).map(aFila))
  protected readonly sinFecha = computed(() => this.datos()?.ventasSinFecha ?? 0)
  protected readonly truncado = computed(() => this.datos()?.truncado === true)

  constructor() {
    inject(ExplicadorDeVista).fijar(PROPOSITO)
    this.pedir()
  }

  protected pedir(): void {
    const [anio = 0, mes = 0] = this.mes().split('-').map(Number)
    this.libro.pedir(this.api.libro<Libro>(this.tipo(), anio, mes))
  }

  protected elegirTipo(tipo: 'COMPRAS' | 'VENTAS'): void {
    this.tipo.set(tipo)
    this.pedir()
  }

  protected elegirMes(e: Event): void {
    const valor = (e.target as HTMLInputElement).value
    if (!valor) return
    this.mes.set(valor)
    this.pedir()
  }
}

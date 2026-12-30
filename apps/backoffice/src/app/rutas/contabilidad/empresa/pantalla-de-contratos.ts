import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { TablaDeDatos, type Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { Sesion } from '../../../nucleo/sesion'
import { textoDeImporte, type Importe } from '../dominio/contrato-erp'
import { crearConsulta } from './consulta'
import { DibujarConsulta } from './dibujar-consulta'
import { NuevoContrato } from './nuevo-contrato'
import { ApiDeContratos } from '../dominio/api-de-contratos'

export type Contrato = {
  contratoId: string
  terceroId: string
  proveedor: string
  numero: string
  objeto: string
  fechaInicio: string
  fechaFin: string
  monto?: Importe
  situacion: 'VENCIDO' | 'POR_VENCER' | 'VIGENTE' | 'FUTURO' | 'REEMPLAZADO'
  diasParaVencer: number
}
type Fila = { id: string; proveedor: string; numero: string; objeto: string; vigencia: string; monto: string; situacion: string }

const PROPOSITO = 'Contratos con proveedores y los que vencen pronto. El aviso se ve acá; no se envían mensajes.'

export function situacionDe(c: Contrato): string {
  if (c.situacion === 'VENCIDO') return `Vencido hace ${-c.diasParaVencer} días`
  if (c.situacion === 'POR_VENCER') return c.diasParaVencer === 0 ? 'Vence hoy' : `Vence en ${c.diasParaVencer} días`
  return { VIGENTE: 'Vigente', FUTURO: 'Todavía no empieza', REEMPLAZADO: 'Reemplazado' }[c.situacion]
}

/** Contratos con proveedores, con aviso de vencimiento. */
@Component({
  selector: 'ap-pantalla-de-contratos',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, CabeceraDePagina, DibujarConsulta, NuevoContrato, TablaDeDatos],
  template: `
    <section class="pantalla">
      <ap-cabecera-de-pagina eyebrow="Contabilidad" titulo="Contratos con proveedores" [descripcion]="proposito" />
      @if (porAtender() > 0) { <ap-alerta tono="aviso">{{ porAtender() }} contrato(s) vencido(s) o por vencer en los próximos {{ dias() }} días (plazo provisorio).</ap-alerta> }
      @if (truncado()) { <ap-alerta tono="aviso">Hay más contratos de los que entran: se muestran solo los primeros por fecha de fin.</ap-alerta> }
      <ap-dibujar-consulta [consulta]="contratos.estado()" nombre="los contratos" [vacia]="lista().length === 0" tituloVacio="Todavía no hay contratos registrados." explicacionVacio="Se registran acá, sobre los proveedores dados de alta en Compras." (reintentar)="pedir()">
        <ap-tabla-de-datos titulo="Contratos" [tituloVisible]="false" densidad="compacta" [columnas]="columnas" [filas]="filas()" [identidad]="identidad" />
      </ap-dibujar-consulta>
      @if (puedeRegistrar) { <ap-nuevo-contrato [contratos]="lista()" (registrado)="pedir()" /> }
    </section>
  `,
  styles: `.pantalla { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); min-width: 0; }`,
})
export class PantallaDeContratos {
  protected readonly puedeRegistrar = inject(Sesion).puede('CONTABILIDAD_ERP_CONTRATOS')
  protected readonly proposito = PROPOSITO
  private readonly api = inject(ApiDeContratos)
  protected readonly contratos = crearConsulta<{ diasDeAviso: number; items: Contrato[]; truncado: boolean }>()
  private readonly datos = computed(() => {
    const e = this.contratos.estado()
    return e.tipo === 'lista' ? e.datos : null
  })
  protected readonly lista = computed(() => this.datos()?.items ?? [])
  protected readonly dias = computed(() => this.datos()?.diasDeAviso ?? 0)
  protected readonly truncado = computed(() => this.datos()?.truncado === true)
  protected readonly porAtender = computed(() => this.lista().filter((c) => c.situacion === 'VENCIDO' || c.situacion === 'POR_VENCER').length)
  protected readonly filas = computed<Fila[]>(() => this.lista().map((c) => ({ id: c.contratoId, proveedor: c.proveedor, numero: c.numero, objeto: c.objeto, vigencia: `${c.fechaInicio} a ${c.fechaFin}`, monto: textoDeImporte(c.monto) || '—', situacion: situacionDe(c) })))
  protected readonly identidad = (f: Fila) => f.id
  protected readonly columnas: Columna<Fila>[] = [
    { clave: 'situacion', titulo: 'Situación' },
    { clave: 'proveedor', titulo: 'Proveedor' },
    { clave: 'numero', titulo: 'Número' },
    { clave: 'objeto', titulo: 'Objeto' },
    { clave: 'vigencia', titulo: 'Vigencia' },
    { clave: 'monto', titulo: 'Monto', numerica: true },
  ]

  constructor() {
    inject(ExplicadorDeVista).fijar(PROPOSITO)
    this.pedir()
  }

  protected pedir(): void {
    this.contratos.pedir(this.api.contratos<{ diasDeAviso: number; items: Contrato[]; truncado: boolean }>())
  }
}

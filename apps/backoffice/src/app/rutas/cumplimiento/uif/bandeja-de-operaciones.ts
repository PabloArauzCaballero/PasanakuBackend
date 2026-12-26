import { ChangeDetectionStrategy, Component, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { Monto } from '@aportaya/ui/monto/monto'
import type { Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import type { FormularioDeOperacion } from 'clientes/angular/cumplimiento'
import { crearBandeja } from '../compartido/bandeja-por-cursor'
import { traducirError } from '../compartido/errores-de-cumplimiento'
import { ListadoDeBandeja } from '../compartido/listado-de-bandeja'
import { MarcoDeCumplimiento } from '../compartido/marco'
import { cargadorDeFormularios, cargadorDelControl, ultimosPeriodos } from '../dominio/operaciones-uif'
import { textosOperaciones } from '../textos-operaciones-uif'
import { textosUif } from '../textos-uif'
import { ControlDeOperacionesUif, type CargaDelControl } from './control-de-operaciones'

const T = textosOperaciones
const COLUMNAS: Columna<FormularioDeOperacion>[] = [
  { clave: 'fechaOperacion', titulo: T.columnas.fechaOperacion },
  { clave: 'formulario', titulo: T.columnas.formulario },
  { clave: 'concepto', titulo: T.columnas.concepto },
  { clave: 'titularEnmascarado', titulo: T.columnas.titularEnmascarado, mono: true },
  { clave: 'monto', titulo: T.columnas.monto, numerica: true },
  { clave: 'declaracion', titulo: T.columnas.declaracion },
  { clave: 'acumuladoUsd', titulo: T.columnas.acumuladoUsd, numerica: true },
  { clave: 'periodo', titulo: T.columnas.periodo, mono: true },
]
const concepto = (f: FormularioDeOperacion) => T.conceptos[f.concepto] ?? f.concepto

/**
 * CU-41 y CU-42 · los formularios generados y el control de los que faltan. Exige OPERACIONES_RELEVANTES_VER, que no se
 * hereda de reportar ni de auditar. Solo lectura, sin descarga: lo que sale para el organismo va por CU-43. El servidor
 * deja rastro de cada persona que aparece en la página, y el titular llega ya enmascarado.
 */
@Component({
  selector: 'ap-bandeja-de-operaciones',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [MarcoDeCumplimiento, ListadoDeBandeja, ControlDeOperacionesUif, Alerta, ChipEstado, Fecha, Monto],
  template: `
    <ap-marco-de-cumplimiento [titulo]="t.titulo" [proposito]="t.proposito" icono="documento">
      <ap-alerta tono="info">{{ t.reserva }}</ap-alerta>
      <ap-control-de-operaciones [carga]="control()" (actualizar)="cargarControl()" />
      <ap-listado-de-bandeja [titulo]="t.tabla" [columnas]="COLUMNAS" [bandeja]="bandeja" [identidad]="identidad" [nombreDeRegistros]="t.registros" [textoVacio]="t.vacio" [explicacionVacio]="t.explicacionVacio" [ayudaDeBusqueda]="t.busqueda">
        <ng-template #celda let-f let-columna="columna">
          @switch (columna.clave) {
            @case ('fechaOperacion') { <ap-fecha [iso]="f.fechaOperacion" /> }
            @case ('formulario') { {{ f.formulario }} <span class="detalle">inciso {{ f.inciso }}</span> }
            @case ('concepto') { {{ concepto(f) }} }
            @case ('monto') { <ap-monto [monto]="f.monto.monto" [moneda]="f.monto.moneda" /> }
            @case ('acumuladoUsd') {
              <span class="medido"><ap-monto [monto]="f.acumuladoUsd.monto" [moneda]="f.acumuladoUsd.moneda" /><span class="detalle">{{ f.acumulada ? t.acumulada : t.individual }}</span></span>
            }
            @case ('declaracion') { <ap-chip-estado [tono]="f.declaracion === 'PENDIENTE' ? 'aviso' : 'neutro'">{{ t.declaraciones[f.declaracion] }}</ap-chip-estado> }
            @default { {{ f[columna.clave] }} }
          }
        </ng-template>
      </ap-listado-de-bandeja>
    </ap-marco-de-cumplimiento>
  `,
  styles: `.detalle { color: var(--text-3); font: var(--t-cuerpo-chico); white-space: nowrap; } .medido { display: inline-grid; justify-items: end; }`,
})
export class BandejaDeOperaciones {
  protected readonly t = T
  protected readonly COLUMNAS = COLUMNAS
  protected readonly concepto = concepto
  protected readonly identidad = (f: FormularioDeOperacion) => f.registroId
  protected readonly bandeja = crearBandeja<FormularioDeOperacion>({
    cargador: cargadorDeFormularios(),
    camposDeBusqueda: ['titularEnmascarado', 'transaccionId', 'formulario', concepto],
    filtros: [
      { nombre: 'formularios', etiqueta: T.filtroFormulario, opciones: Object.keys(textosUif.formularios).map((f) => ({ valor: f, texto: f })) },
      { nombre: 'periodo', etiqueta: T.filtroPeriodo, opciones: ultimosPeriodos(new Date()).map((p) => ({ valor: p, texto: p })) },
      { nombre: 'soloSinDeclaracion', etiqueta: T.filtroDeclaracion, opciones: [{ valor: 'true', texto: T.soloPendientes }] },
    ],
  })
  protected readonly control = signal<CargaDelControl>({ tipo: 'cargando' })
  private readonly pedirControl = cargadorDelControl()

  constructor() {
    void this.cargarControl()
  }

  protected async cargarControl(): Promise<void> {
    this.control.set({ tipo: 'cargando' })
    try {
      this.control.set({ tipo: 'listo', control: await this.pedirControl() })
    } catch (e) {
      this.control.set({ tipo: 'error', error: traducirError(e) })
    }
  }
}

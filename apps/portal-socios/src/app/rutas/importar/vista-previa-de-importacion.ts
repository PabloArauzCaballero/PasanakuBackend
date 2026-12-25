import { ChangeDetectionStrategy, Component, computed, input, signal } from '@angular/core'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { EstadoVacio } from '@aportaya/ui/estado-vacio/estado-vacio'
import { Icono } from '@aportaya/ui/icono/icono'
import { Interruptor } from '@aportaya/ui/interruptor/interruptor'
import { TablaDeDatos, type Columna as ColumnaDeTabla } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import { TarjetaKPI } from '@aportaya/ui/tarjeta-kpi/tarjeta-kpi'
import { errorDe, explicarCelda, type Columna, type Fila, type Importacion } from './dominio/importacion'

const DATOS: readonly Columna[] = ['titulo', 'precio', 'categoria', 'entregaEstimadaDias', 'stock', 'imagen']

/**
 * La vista previa de una importación (CU-144), presentacional: resumen de filas y la grilla con cada celda tal como
 * vino en la planilla. Una celda con error se marca con ícono, borde y su explicación escrita (nunca solo color,
 * 95.4.6), y la fila lo dice en su estado. El interruptor deja ver solo las filas a corregir.
 */
@Component({
  selector: 'ap-vista-previa-de-importacion',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ChipEstado, EstadoVacio, Icono, Interruptor, TablaDeDatos, TarjetaKPI],
  template: `
    <div class="resumen">
      <ap-tarjeta-kpi etiqueta="Filas leídas" [valor]="'' + importacion().filasTotal" icono="lista" />
      <ap-tarjeta-kpi etiqueta="Listas para crear" [valor]="'' + importacion().filasValidas" icono="aprobar" tono="ok" />
      <ap-tarjeta-kpi etiqueta="Con errores" [valor]="'' + importacion().filasConError" icono="alerta" [tono]="importacion().filasConError ? 'error' : 'neutro'" [pista]="importacion().filasConError ? 'Corregilas en la planilla y volvé a cargarla.' : 'Nada que corregir.'" />
    </div>
    @if (importacion().filasConError) { <ap-interruptor [(activo)]="soloErrores">Ver solo las filas con errores</ap-interruptor> }
    @if (filas().length) {
      <ap-tabla-de-datos titulo="Vista previa de la planilla" [tituloVisible]="false" [columnas]="columnas" [filas]="filas()" [identidad]="porFila" densidad="compacta" [cabecera]="true" textoRegistros="Filas">
        <ng-template #celda let-f let-c="columna">
          @switch (c.clave) {
            @case ('numeroFila') { <span class="mono">{{ f.numeroFila }}</span> }
            @case ('estado') {
              @if (f.estado === 'CON_ERROR') { <ap-chip-estado tono="error" icono="alerta">{{ f.errores.length }} {{ f.errores.length === 1 ? 'error' : 'errores' }}</ap-chip-estado> }
              @else if (f.estado === 'CREADA') { <ap-chip-estado tono="ok" icono="aprobar">Creado</ap-chip-estado> }
              @else { <ap-chip-estado tono="ok" icono="aprobar">Lista</ap-chip-estado> }
            }
            @default {
              @if (error(f, c.clave); as e) {
                <span class="celda-error">
                  <span class="valor">{{ f.datos[c.clave] || '(vacío)' }}</span>
                  <span class="explica"><ap-icono nombre="alerta" tamano="s4" />{{ explicar(e) }}</span>
                </span>
              } @else { {{ f.datos[c.clave] || '—' }} }
            }
          }
        </ng-template>
      </ap-tabla-de-datos>
      @if (importacion().proximoCursor) { <p class="nota">Mostramos las primeras {{ importacion().filas.length }} filas; el resumen de arriba cuenta todas.</p> }
    } @else {
      <ap-estado-vacio titulo="La planilla no tiene filas" explicacion="Agregá al menos un producto debajo de los títulos de la plantilla y volvé a cargarla." />
    }
  `,
  styles: `
    :host { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); }
    .resumen { --columna-minima-resumen: 12rem; display: grid; grid-template-columns: repeat(auto-fit, minmax(min(100%, var(--columna-minima-resumen)), 1fr)); gap: var(--s3); }
    .mono { font-variant-numeric: tabular-nums; color: var(--text-3); }
    .celda-error { display: grid; gap: var(--s1); padding: var(--s1) var(--s2); border-left: var(--s1) solid var(--err); background: var(--err-bg); border-radius: var(--r-sm); }
    .valor { color: var(--text); }
    .explica { display: flex; align-items: flex-start; gap: var(--s1); font: var(--t-ayuda); color: var(--err-texto); }
    .nota { margin: 0; font: var(--t-ayuda); color: var(--text-3); }
  `,
})
export class VistaPreviaDeImportacion {
  readonly importacion = input.required<Importacion>()
  protected readonly soloErrores = signal(false)
  protected readonly filas = computed(() => {
    const todas = this.importacion().filas
    return this.soloErrores() ? todas.filter((f) => f.estado === 'CON_ERROR') : todas
  })
  protected readonly porFila = (f: Fila): string => String(f.numeroFila)
  protected readonly error = (f: Fila, c: string) => errorDe(f, c as Columna)
  protected readonly explicar = explicarCelda
  protected readonly columnas: ColumnaDeTabla<Fila>[] = [
    { clave: 'numeroFila', titulo: 'Fila', numerica: true },
    ...DATOS.map((c) => ({ clave: c, titulo: { titulo: 'Título', precio: 'Precio', categoria: 'Categoría', entregaEstimadaDias: 'Entrega (días)', stock: 'Stock', imagen: 'Imagen' }[c as string] ?? c })),
    { clave: 'estado', titulo: 'Estado' },
  ]
}

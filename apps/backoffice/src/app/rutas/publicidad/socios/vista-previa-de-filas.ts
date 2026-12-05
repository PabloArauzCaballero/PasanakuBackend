import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { Icono } from '@aportaya/ui/icono/icono'
import { COLUMNAS_DE_IMPORTACION, type ColumnaDeImportacion, type FilaDeImportacion } from './dominio/tipos'
import { textosSocios } from './textos'

const NOMBRES: Record<ColumnaDeImportacion, string> = {
  titulo: 'Título',
  texto: 'Descripción',
  precio: 'Precio',
  stock: 'Stock',
  entregaEstimadaDias: 'Entrega (días)',
  categoria: 'Categoría',
  imagen: 'Imagen',
  vigenteHasta: 'Vigente hasta',
}

/**
 * CU-144 · La vista previa de la planilla, POR CELDA: cada celda con error lleva ícono, borde y el texto del error
 * debajo del valor (nunca solo color), y la fila su estado escrito. La tabla se desplaza dentro de su contenedor en
 * pantallas angostas (la página no se ensancha) y la primera columna (número de fila) queda visible.
 */
@Component({
  selector: 'ap-vista-previa-de-filas',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ChipEstado, Icono],
  template: `
    <div class="contenedor" role="region" [attr.aria-label]="t.titulo" tabindex="0">
      <table>
        <caption class="solo-lectores">{{ t.titulo }}</caption>
        <thead>
          <tr>
            <th scope="col">{{ t.fila }}</th>
            <th scope="col">{{ t.estadoFila }}</th>
            @for (c of columnas; track c) { <th scope="col">{{ nombres[c] }}</th> }
          </tr>
        </thead>
        <tbody>
          @for (f of filas(); track f.numeroFila) {
            <tr>
              <th scope="row">{{ f.numeroFila }}</th>
              <td><ap-chip-estado [tono]="f.estado === 'CON_ERROR' ? 'error' : 'ok'" [icono]="f.estado === 'CON_ERROR' ? 'alerta' : 'verificado'">{{ estados[f.estado] }}</ap-chip-estado></td>
              @for (c of columnas; track c) {
                @let error = errorDe(f, c);
                <td [class.con-error]="!!error">
                  <span class="valor">{{ f.datos[c] ?? '—' }}</span>
                  @if (error) { <span class="error"><ap-icono nombre="advertencia" tamano="s4" />{{ t.errorDeCelda }}: {{ error }}</span> }
                </td>
              }
            </tr>
          }
        </tbody>
      </table>
    </div>
    <!-- La misma información sin desplazar la tabla (móvil): cada error con su fila y su columna, en texto. -->
    @if (conErrores().length) {
      <section class="resumen" aria-labelledby="errores-de-celda">
        <h3 id="errores-de-celda">{{ t.erroresPorCelda }}</h3>
        <ul>
          @for (e of conErrores(); track $index) {
            <li><ap-icono nombre="advertencia" tamano="s4" /><span><strong>{{ t.fila }} {{ e.fila }} · {{ nombres[e.columna] }}:</strong> {{ e.mensaje }}</span></li>
          }
        </ul>
      </section>
    }
  `,
  styles: `
    .contenedor { overflow-x: auto; max-width: 100%; border: var(--borde-fino) solid var(--border); border-radius: var(--r-md); }
    .contenedor:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
    table { border-collapse: collapse; width: max-content; min-width: 100%; font: var(--t-cuerpo-chico); }
    th, td { padding: var(--s2) var(--s3); text-align: left; vertical-align: top; border-bottom: var(--borde-fino) solid var(--border); max-width: 18rem; }
    thead th { background: var(--surface-2); font: var(--t-etiqueta); position: sticky; top: 0; }
    tbody th { position: sticky; left: 0; background: var(--surface); }
    .valor { display: block; overflow-wrap: anywhere; color: var(--text); }
    .con-error { box-shadow: inset 0 0 0 var(--borde-foco) var(--err); background: var(--surface); }
    .error { display: flex; gap: var(--s1); align-items: flex-start; color: var(--err-texto); margin-top: var(--s1); }
    :host { display: grid; gap: var(--s3); min-width: 0; }
    .resumen h3 { font: var(--t-cuerpo-fuerte); margin: 0 0 var(--s2); }
    .resumen ul { list-style: none; margin: 0; padding: 0; display: grid; gap: var(--s2); }
    .resumen li { display: flex; gap: var(--s2); align-items: flex-start; color: var(--err-texto); font: var(--t-cuerpo-chico); }
    .solo-lectores { position: absolute; width: 1px; height: 1px; overflow: hidden; clip: rect(0 0 0 0); white-space: nowrap; } /* permitido: patrón estándar de texto solo para lectores */
  `,
})
export class VistaPreviaDeFilas {
  readonly filas = input.required<FilaDeImportacion[]>()
  protected readonly t = textosSocios.importacion
  protected readonly columnas = COLUMNAS_DE_IMPORTACION
  protected readonly nombres = NOMBRES
  protected readonly estados: Record<FilaDeImportacion['estado'], string> = { VALIDA: 'Válida', CON_ERROR: 'Con error', CREADA: 'Creada' }
  protected readonly conErrores = computed(() => this.filas().flatMap((f) => f.errores.map((e) => ({ fila: f.numeroFila, columna: e.columna, mensaje: e.mensaje }))))
  protected readonly errorDe = (f: FilaDeImportacion, c: ColumnaDeImportacion) =>
    f.errores.filter((e) => e.columna === c).map((e) => e.mensaje).join(' · ') || null
}

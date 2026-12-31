import { ChangeDetectionStrategy, Component, HostAttributeToken, inject, signal } from '@angular/core'
import type { OrdenPorSimular } from 'clientes/angular/nucleo-financiero/model/ordenPorSimular'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { Monto } from '@aportaya/ui/monto/monto'
import type { Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { fechaComoSeVe, montoComoSeVe } from '../comun/como-se-ve'
import { crearListadoPorCursor } from '../comun/listado-por-cursor'
import { ListadoPorCursorVista } from '../comun/listado-por-cursor-vista'
import { crearTerminarOrden, pedidorDeOrdenes, type ClaseDeOrden, type FinalDeOrden } from './dominio/ordenes-simuladas'
import { textosPagosSimulados } from './textos'

const T = textosPagosSimulados.ordenes

/**
 * Las recargas o los retiros que esperan al proveedor de prueba, cada uno con lo que puede contestar: se pagan o se
 * rechazan. Mientras una orden viaja, ninguna otra acción se puede pulsar.
 */
@Component({
  selector: 'ap-ordenes-simuladas',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, Fecha, Monto, ListadoPorCursorVista],
  template: `
    <div class="ordenes">
      <div aria-live="polite">
        @if (hecho(); as h) { <ap-alerta tono="info">{{ h }}</ap-alerta> }
      </div>
      @if (fallo(); as f) { <ap-alerta tono="error">{{ f }}</ap-alerta> }
      <ap-listado-por-cursor [titulo]="t.titulo" [columnas]="COLUMNAS" [fuente]="l" [exportables]="[]" [identidad]="identidad" [ayudaDeBusqueda]="t.ayudaBusqueda" [textoVacio]="t.vacio" [explicacionVacio]="t.explicacionVacio" [textoDenegado]="t.denegado" [nombreDeRegistros]="clase" [nombreDeRegistro]="t.uno">
        <ng-template #celda let-o let-columna="columna">
          @switch (columna.clave) {
            @case ('ordenId') { <code>{{ o.ordenId.slice(0, 8) }}</code> }
            @case ('monto') { <ap-monto [monto]="o.monto.monto" [moneda]="o.monto.moneda" /> }
            @default { <ap-fecha [iso]="o.solicitadaEn" /> }
          }
        </ng-template>
        <ng-template #acciones let-o>
          <div class="acciones">
            @for (a of t.acciones; track a.final) {
              <ap-boton tamano="sm" [variante]="a.final === 'RECHAZADA' ? 'secundario' : 'primario'" [cargando]="enCurso() === o.ordenId + a.final" [deshabilitado]="!!enCurso()" (pulsado)="terminar(o, a.final)">{{ a.texto }}<span class="solo-lector"> {{ t.uno }} {{ o.ordenId.slice(0, 8) }}</span></ap-boton>
            }
          </div>
        </ng-template>
      </ap-listado-por-cursor>
    </div>
  `,
  styles: `
    .ordenes { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); min-width: 0; }
    .acciones { display: flex; flex-wrap: wrap; gap: var(--s2); }
    code { font: var(--t-cuerpo-chico); color: var(--text-2); }
    .solo-lector { position: absolute; clip-path: inset(50%); overflow: hidden; white-space: nowrap; }
  `,
})
export class OrdenesSimuladas {
  /** Atributo fijo y no `input`: el listado pide su primera página al construirse, cuando un `input` todavía no llegó. */
  protected readonly clase = inject(new HostAttributeToken('clase')) as ClaseDeOrden
  protected readonly t = T[this.clase]
  protected readonly COLUMNAS: Columna<OrdenPorSimular>[] = [
    { clave: 'ordenId', titulo: textosPagosSimulados.columnasDeOrden.orden },
    { clave: 'monto', titulo: textosPagosSimulados.columnasDeOrden.monto, numerica: true },
    { clave: 'solicitadaEn', titulo: textosPagosSimulados.columnasDeOrden.pedida },
  ]
  protected readonly identidad = (o: OrdenPorSimular) => o.ordenId
  protected readonly l = crearListadoPorCursor({
    pedir: pedidorDeOrdenes(this.clase),
    camposDeBusqueda: ['ordenId', (o: OrdenPorSimular) => montoComoSeVe(o.monto), (o: OrdenPorSimular) => fechaComoSeVe(o.solicitadaEn)],
  })
  private readonly mandar = crearTerminarOrden()
  protected readonly enCurso = signal<string | null>(null)
  protected readonly hecho = signal<string | null>(null)
  protected readonly fallo = signal<string | null>(null)

  protected async terminar(o: OrdenPorSimular, final: FinalDeOrden): Promise<void> {
    if (this.enCurso()) return // los botones ya están bloqueados; refuerzo contra el doble envío
    this.enCurso.set(o.ordenId + final)
    this.hecho.set(null)
    this.fallo.set(null)
    try {
      const r = await this.mandar(this.clase, o.ordenId, final)
      // Se dice lo que contestó el servidor, no lo que se pidió.
      const decir = this.clase === 'recargas' && r.estado === 'RECHAZADA' ? textosPagosSimulados.recargaRechazada : textosPagosSimulados.finales[r.estado]
      this.hecho.set(decir(r.ordenId.slice(0, 8), montoComoSeVe(o.monto)))
    } catch (e) {
      const { codigo, estado } = e as ErrorTraducido
      // El 404 no trae código a propósito: el servidor no confirma qué órdenes existen.
      this.fallo.set(textosPagosSimulados.rechazos[codigo ?? ''] ?? (estado === 404 ? textosPagosSimulados.ordenInexistente : textosPagosSimulados.falloDeOrden))
    } finally {
      this.enCurso.set(null)
      this.l.recargar()
    }
  }
}

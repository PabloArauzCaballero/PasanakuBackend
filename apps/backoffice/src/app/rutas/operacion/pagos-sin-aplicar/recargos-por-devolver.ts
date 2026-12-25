import { HttpClient } from '@angular/common/http'
import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core'
import { RouterLink } from '@angular/router'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { Monto } from '@aportaya/ui/monto/monto'
import type { Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import type { RecargoPorDevolver } from 'clientes/angular/aportes/model/recargoPorDevolver'
import type { RecargosPorDevolver as Lista } from 'clientes/angular/aportes/model/recargosPorDevolver'
import { firstValueFrom } from 'rxjs'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { GATEWAY } from '../../../nucleo/gateway'
import { contextoIdempotente } from '../../../nucleo/idempotencia.interceptor'
import { Sesion } from '../../../nucleo/sesion'
import { fechaComoSeVe, montoComoSeVe } from '../comun/como-se-ve'
import { crearListadoPorCursor } from '../comun/listado-por-cursor'
import { ListadoPorCursorVista } from '../comun/listado-por-cursor-vista'
import { pedirJson } from '../dominio/bandeja-por-cursor'
import { textosRecargos as T } from './textos'

const COLUMNAS: Columna<RecargoPorDevolver>[] = [
  { clave: 'pagadoEn', titulo: 'Lo pagó el' },
  { clave: 'monto', titulo: 'Falta devolver', numerica: true },
  { clave: 'pagoId', titulo: 'Pago' },
  { clave: 'pedida', titulo: 'Estado' },
]

/**
 * CU-19 · recargos por mora que se pagaron y no correspondían: a esa persona le aceptaron el descargo (CU-25). Acá solo se pide la
 * devolución; la aprueba otra persona en «Por autorizar». El importe lo pone el servidor, que vuelve a exigir todo.
 */
@Component({
  selector: 'ap-recargos-por-devolver',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, Fecha, ListadoPorCursorVista, Monto, RouterLink],
  template: `
    <div class="lista">
      <div aria-live="polite">
        @if (aviso(); as a) { <ap-alerta [tono]="a.tono">{{ a.texto }} @if (a.tono === 'ok' && puedeAutorizar()) { <a routerLink="/operacion/por-autorizar">Ver por autorizar</a> }</ap-alerta> }
      </div>
      <ap-listado-por-cursor [titulo]="t.titulo" [columnas]="COLUMNAS" [fuente]="l" [exportables]="[]" [identidad]="identidad" [ayudaDeBusqueda]="t.ayudaBusqueda" [textoVacio]="t.vacio" [explicacionVacio]="t.explicacionVacio" [textoDenegado]="t.denegado" nombreDeRegistros="recargos" nombreDeRegistro="recargo">
        <ng-template #celda let-r let-columna="columna">
          @switch (columna.clave) {
            @case ('pagadoEn') { <ap-fecha [iso]="r.pagadoEn" /> }
            @case ('monto') { <ap-monto [monto]="r.monto.monto" [moneda]="r.monto.moneda" etiqueta="Falta devolver" /> }
            @case ('pagoId') { <span class="id">{{ r.pagoId }}</span> }
            @default { {{ estadoDe(r) }} }
          }
        </ng-template>
        <ng-template #acciones let-r>
          @if (puedePedir() && r.sePuedePedir && !r.pedida) {
            <ap-boton variante="secundario" [cargando]="pidiendo() === r.pagoId" [deshabilitado]="pidiendo() !== null" (pulsado)="pedir(r)">Pedir devolución</ap-boton>
          }
        </ng-template>
      </ap-listado-por-cursor>
    </div>
  `,
  styles: `
    .lista { display: grid; grid-template-columns: minmax(0, 1fr); min-width: 0; }
    ap-alerta { display: block; margin-bottom: var(--s5); }
    .id { overflow-wrap: anywhere; }
  `,
})
export class RecargosPorDevolver {
  private readonly http = inject(HttpClient)
  private readonly ruta = `${inject(GATEWAY)}/pagos/recargos-por-devolver`
  private readonly sesion = inject(Sesion)
  protected readonly t = T
  protected readonly COLUMNAS = COLUMNAS
  protected readonly identidad = (r: RecargoPorDevolver) => r.pagoId
  protected readonly puedePedir = computed(() => this.sesion.puede('TESORERIA_OPERAR'))
  protected readonly puedeAutorizar = computed(() => this.sesion.puede('REVERSO_AUTORIZAR'))
  protected readonly pidiendo = signal<string | null>(null)
  protected readonly aviso = signal<{ tono: 'ok' | 'error'; texto: string } | null>(null)
  protected readonly l = crearListadoPorCursor<RecargoPorDevolver, string>({
    pedir: async ({ limite, cursor }) => {
      const { items } = await pedirJson<Lista>(this.http, this.ruta, { limite, despuesDe: cursor })
      return { items, siguiente: items.length === limite ? items[items.length - 1]!.pagoId : null }
    },
    camposDeBusqueda: ['pagoId', (r) => montoComoSeVe(r.monto), (r) => fechaComoSeVe(r.pagadoEn)],
  })

  protected estadoDe(r: RecargoPorDevolver): string {
    if (r.pedida) return r.pedida.pedidaPor === this.sesion.sujeto() ? T.laPediste : T.pedida
    return r.sePuedePedir ? T.sinPedir : T.otroCanal
  }

  protected async pedir(r: RecargoPorDevolver): Promise<void> {
    if (this.pidiendo()) return
    this.pidiendo.set(r.pagoId)
    this.aviso.set(null)
    try {
      await firstValueFrom(this.http.post(`${this.ruta}/${encodeURIComponent(r.pagoId)}/devolucion`, null, { context: contextoIdempotente() }))
      this.aviso.set({ tono: 'ok', texto: T.pedidaOk })
      this.l.recargar()
    } catch (e) {
      const { codigo, estado } = e as Partial<ErrorTraducido>
      const yaNo = codigo === 'AP-CU19-02' || codigo === 'AP-CU25-18'
      this.aviso.set({ tono: 'error', texto: yaNo ? T.yaPedida : estado === 403 ? T.sinPermiso : T.fallo })
      if (yaNo) this.l.recargar()
    } finally {
      this.pidiendo.set(null)
    }
  }
}

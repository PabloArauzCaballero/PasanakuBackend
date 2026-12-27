import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core'
import { AccionesDeFila } from '@aportaya/ui/acciones-de-fila/acciones-de-fila'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { DialogoDeConfirmacion } from '@aportaya/ui/dialogo-de-confirmacion/dialogo-de-confirmacion'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { Icono } from '@aportaya/ui/icono/icono'
import { formatearMonto } from '@aportaya/ui/monto/formatear'
import { Monto } from '@aportaya/ui/monto/monto'
import type { Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { Sesion } from '../../../nucleo/sesion'
import { textoDeImporte } from '../dominio/contrato-erp'
import { cargadorDeAnulaciones, crearResolucion, PERMISO_DE, type AnulacionPendiente, type Resultado } from '../dominio/cu210-anulaciones'
import { crearListadoPorCursor } from '../listado/listado-por-cursor'
import { TablaPorCursor } from '../listado/tabla-por-cursor'
import { textosContabilidad } from '../textos'

const t = textosContabilidad.anulaciones

const COLUMNAS: Columna<AnulacionPendiente>[] = [
  { clave: 'documentoTipo', titulo: 'Documento' },
  { clave: 'terceroRazonSocial', titulo: 'Tercero' },
  { clave: 'monto', titulo: 'Monto', numerica: true },
  { clave: 'motivo', titulo: 'Motivo' },
  { clave: 'solicitadaEn', titulo: 'Pedida' },
]

const documento = (a: AnulacionPendiente) => t.nombre(t.tipos[a.documentoTipo], a.numero ?? null)

const EXPORTABLES = [
  { clave: 'documento', titulo: 'Documento', valor: documento },
  { clave: 'tercero', titulo: 'Tercero', valor: (a: AnulacionPendiente) => a.terceroRazonSocial ?? '' },
  { clave: 'monto', titulo: 'Monto', valor: (a: AnulacionPendiente) => textoDeImporte(a.monto) },
  { clave: 'motivo', titulo: 'Motivo' },
  { clave: 'solicitadaEn', titulo: 'Pedida' },
]

/** CU-210 · La cola de anulaciones que esperan a otra persona. Quien la pidió la puede retirar, no confirmar. */
@Component({
  selector: 'ap-tabla-de-anulaciones',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AccionesDeFila, Alerta, DialogoDeConfirmacion, ErrorDeEnvio, Fecha, Icono, Monto, TablaPorCursor],
  template: `
    @if (hecho(); as texto) { <ap-alerta tono="ok" titulo="Listo">{{ texto }}</ap-alerta> }
    <ap-error-de-envio [error]="errorDeEnvio()" />
    <ap-tabla-por-cursor [titulo]="t.titulo" [explicacionVacio]="t.explicacionVacio" [columnas]="COLUMNAS" [listado]="listado" [identidad]="identidad" [exportables]="EXPORTABLES" nombreDeRegistros="anulaciones" [textoVacio]="t.vacio" ayudaDeBusqueda="Busca por documento, tercero o motivo en la página cargada: el servidor no busca por texto.">
      <ng-template #celda let-a let-columna="columna">
        @switch (columna.clave) {
          @case ('documentoTipo') { <span class="texto">{{ documento(a) }}</span> }
          @case ('monto') { <ap-monto [monto]="a.monto.monto" [moneda]="a.monto.moneda" etiqueta="Monto del documento" /> }
          @case ('motivo') { <span class="texto">{{ a.motivo }}@if (a.caso) { <small>{{ caso(a) }}</small> }@if (a.sinOtraPersona) { <small>La pidió quien registró el pago: dejó dicho que no hay otra persona.</small> }</span> }
          @case ('solicitadaEn') { <ap-fecha [iso]="a.solicitadaEn" [conHora]="false" /> }
          @default { <span class="texto">{{ a.terceroRazonSocial ?? 'Sin tercero' }}</span> }
        }
      </ng-template>
      <ng-template #acciones let-a>
        @if (!puede(a)) { <span class="texto">{{ t.sinPermiso }}</span> } @else {
          <ap-acciones-de-fila [fila]="documento(a)">
            @if (!a.pedidaPorLaSesion) {
              <button type="button" apAccionDeFila [attr.aria-label]="'Confirmar la anulación: ' + documento(a)" (click)="preguntar(a, 'CONFIRMADA')"><ap-icono nombre="aprobar" tamano="s4" /><span>Confirmar</span></button>
            }
            <button type="button" apAccionDeFila [attr.aria-label]="(a.pedidaPorLaSesion ? 'Retirar' : 'Descartar') + ' el pedido: ' + documento(a)" (click)="preguntar(a, 'DESCARTADA')"><ap-icono nombre="rechazar" tamano="s4" /><span>{{ a.pedidaPorLaSesion ? 'Retirar' : 'Descartar' }}</span></button>
          </ap-acciones-de-fila>
          @if (a.pedidaPorLaSesion) { <span class="texto nota">{{ t.laPediste }}</span> }
        }
      </ng-template>
    </ap-tabla-por-cursor>
    @if (elegida(); as e) {
      <ap-dialogo-de-confirmacion [titulo]="(e.resultado === 'CONFIRMADA' ? 'Anular: ' : 'No anular: ') + documento(e.a)" [descripcion]="e.resultado === 'CONFIRMADA' ? t.confirmar(importe(e.a)) : t.descartar" [textoDeConfirmar]="e.resultado === 'CONFIRMADA' ? 'Confirmar la anulación' : 'Dejarlo vigente'" [destructivo]="e.resultado === 'CONFIRMADA'" [cargando]="enviando()" [(abierto)]="abierto" (confirmar)="resolver(e.a, e.resultado)" (cancelar)="elegida.set(null)" />
    }
  `,
  styles: `
    :host { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); min-width: 0; }
    .texto { display: inline-block; min-width: 4rem; max-width: 16rem; white-space: normal; overflow-wrap: anywhere; }
    .nota, small { display: block; color: var(--text-2); font: var(--t-cuerpo-chico); }
  `,
})
export class TablaDeAnulaciones {
  protected readonly t = t
  protected readonly COLUMNAS = COLUMNAS
  protected readonly EXPORTABLES = EXPORTABLES
  protected readonly documento = documento
  protected readonly caso = (a: AnulacionPendiente) => (a.caso ? t.caso(a.documentoTipo, a.caso) : '')
  protected readonly importe = (a: AnulacionPendiente) => formatearMonto(a.monto)
  protected readonly identidad = (a: AnulacionPendiente) => a.anulacionId
  private readonly sesion = inject(Sesion)
  protected readonly puede = (a: AnulacionPendiente) => this.sesion.puede(PERMISO_DE[a.documentoTipo])
  protected readonly elegida = signal<{ a: AnulacionPendiente; resultado: Resultado } | null>(null)
  protected readonly abierto = signal(false)
  protected readonly enviando = signal(false)
  protected readonly hecho = signal<string | null>(null)
  protected readonly errorDeEnvio = signal<ErrorTraducido | null>(null)
  private readonly enviar = crearResolucion()
  protected readonly listado = crearListadoPorCursor<AnulacionPendiente>({ cargador: cargadorDeAnulaciones(), camposDeBusqueda: [documento, 'terceroRazonSocial', 'motivo'] })

  protected preguntar(a: AnulacionPendiente, resultado: Resultado): void {
    this.elegida.set({ a, resultado })
    this.abierto.set(true)
  }

  protected resolver(a: AnulacionPendiente, resultado: Resultado): void {
    if (this.enviando()) return
    this.enviando.set(true)
    this.errorDeEnvio.set(null)
    this.hecho.set(null)
    this.enviar(a, resultado).subscribe({
      next: () => {
        this.terminar()
        this.hecho.set(resultado === 'CONFIRMADA' ? t.anulado(documento(a)) : t.vigente(documento(a)))
        this.listado.recargar()
      },
      error: (e: ErrorTraducido) => {
        this.terminar()
        this.errorDeEnvio.set(e)
        // Otra persona pudo haberla respondido: la cola se vuelve a leer para no ofrecer algo que ya no existe.
        this.listado.recargar()
      },
    })
  }

  private terminar(): void {
    this.enviando.set(false)
    this.abierto.set(false)
    this.elegida.set(null)
  }
}

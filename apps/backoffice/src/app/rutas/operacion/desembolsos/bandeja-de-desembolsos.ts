import { ChangeDetectionStrategy, Component, inject, signal, viewChild } from '@angular/core'
import { AccionesDeFila } from '@aportaya/ui/acciones-de-fila/acciones-de-fila'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import type { ColumnaExportable } from '@aportaya/ui/exportar-listado/exportar'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { Icono } from '@aportaya/ui/icono/icono'
import { Monto } from '@aportaya/ui/monto/monto'
import type { Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import { EnlaceAlLibro } from '../../../nucleo/enlace-al-libro'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { Sesion } from '../../../nucleo/sesion'
import { fechaComoSeVe, montoComoSeVe } from '../comun/como-se-ve'
import { crearListadoPorCursor } from '../comun/listado-por-cursor'
import { ListadoPorCursorVista } from '../comun/listado-por-cursor-vista'
import { DialogoDeReenvio } from './dialogo-de-reenvio'
import { pedidorDeDesembolsos, type DesembolsoEnLista } from './dominio/cu28-desembolsos'
import { textosDesembolsos } from './textos'

const T = textosDesembolsos
const C = T.columnas
type Estado = keyof typeof T.estados
type Resultado = keyof typeof T.resultados
const TONO: Record<Estado, 'ok' | 'aviso' | 'error' | 'info' | 'neutro'> = {
  CREADA: 'info', ENVIADA_A_PROVEEDOR: 'info', EN_PROCESO: 'aviso', ACREDITADA: 'ok', RECHAZADA: 'error', DEVUELTA_POR_BANCO: 'error', CANCELADA: 'neutro',
}
const CLAVES = ['creadaEn', 'monto', 'estado', 'intentos', 'ultimoResultado', 'ultimoCodigoError', 'reintentableEn', 'entregaId'] as const
const COLUMNAS: Columna<DesembolsoEnLista>[] = CLAVES.map((clave) => ({ clave, titulo: C[clave], numerica: clave === 'monto' || clave === 'intentos' }))
const estadoDe = (r: DesembolsoEnLista) => T.estados[r.estado as Estado] ?? r.estado
const resultadoDe = (r: DesembolsoEnLista) => (r.ultimoResultado ? (T.resultados[r.ultimoResultado as Resultado] ?? r.ultimoResultado) : T.ninguno)
const EXPORTABLES: ColumnaExportable<DesembolsoEnLista>[] = [
  { clave: 'ordenId', titulo: C.ordenId },
  { clave: 'creadaEn', titulo: C.creadaEn, valor: (r) => fechaComoSeVe(r.creadaEn) },
  { clave: 'monto', titulo: C.monto, valor: (r) => montoComoSeVe(r.monto) },
  { clave: 'estado', titulo: C.estado, valor: estadoDe },
  { clave: 'intentos', titulo: C.intentos },
  { clave: 'ultimoResultado', titulo: C.ultimoResultado, valor: resultadoDe },
  { clave: 'ultimoCodigoError', titulo: C.ultimoCodigoError, valor: (r) => r.ultimoCodigoError ?? T.ninguno },
  { clave: 'reintentableEn', titulo: C.reintentableEn, valor: (r) => fechaComoSeVe(r.reintentableEn) || T.ninguno },
  { clave: 'entregaId', titulo: C.entregaId },
]

/**
 * CU-28 · bandeja de desembolsos; lo único que escribe es volver a enviar una orden rechazada (R-DES-11). Un desembolso es un movimiento de fondos: no se edita ni se elimina,
 * y el contrato no publica cancelación desde acá. El estado viaja al servidor; sin estado, el servidor devuelve las excepciones.
 */
@Component({
  selector: 'ap-bandeja-de-desembolsos',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AccionesDeFila, Alerta, CabeceraDePagina, ChipEstado, DialogoDeReenvio, EnlaceAlLibro, Fecha, Icono, Monto, ListadoPorCursorVista],
  template: `
    <section class="pantalla">
      <ap-cabecera-de-pagina eyebrow="Operación" [titulo]="t.titulo" [descripcion]="t.proposito" />
      @if (resultado()) { <ap-alerta tono="ok">{{ resultado() }}</ap-alerta> }
      <ap-listado-por-cursor [titulo]="t.titulo" [columnas]="COLUMNAS" [fuente]="l" [exportables]="EXPORTABLES" [identidad]="identidad" [ayudaDeBusqueda]="t.ayudaBusqueda" [textoVacio]="t.vacio" [explicacionVacio]="t.explicacionVacio" [textoDenegado]="t.denegado" nombreDeRegistros="desembolsos" nombreDeRegistro="desembolso">
        <ng-template #celda let-r let-columna="columna">
          @switch (columna.clave) {
            @case ('creadaEn') { <ap-fecha [iso]="r.creadaEn" /> }
            @case ('reintentableEn') { @if (r.reintentableEn) { <ap-fecha [iso]="r.reintentableEn" /> } @else { {{ t.ninguno }} } }
            @case ('monto') { <ap-monto [monto]="r.monto.monto" [moneda]="r.monto.moneda" [etiqueta]="t.columnas.monto" /> }
            @case ('estado') { <ap-chip-estado [tono]="tonoDe(r)">{{ estadoDe(r) }}</ap-chip-estado> @if (r.reenvio) { <ap-chip-estado [tono]="r.reenvio === 'PEDIDO' ? 'aviso' : 'neutro'">{{ reenvioDe(r) }}</ap-chip-estado> } }
            @case ('ultimoResultado') { {{ resultadoDe(r) }} }
            @default { <span class="id" [attr.title]="r[columna.clave] ?? t.ninguno">{{ r[columna.clave] ?? t.ninguno }}</span> }
          }
        </ng-template>
        <!-- Solo lo acreditado llega al libro: en los demás estados no hay asiento que buscar. -->
        <ng-template #acciones let-r>
          @if (r.estado === 'ACREDITADA') { <ap-enlace-al-libro clase="ENTREGA" [operacionId]="r.entregaId" /> }
          @if (r.estado === 'RECHAZADA' && puedeReenviar()) {
            <ap-acciones-de-fila [fila]="'orden ' + r.ordenId">
              <button apAccionDeFila type="button" [attr.aria-label]="accionDe(r) + ', orden ' + r.ordenId" (click)="reenviar(r)"><ap-icono nombre="deshacer" tamano="s4" /><span>{{ accionDe(r) }}</span></button>
            </ap-acciones-de-fila>
          }
        </ng-template>
      </ap-listado-por-cursor>
      <ap-dialogo-de-reenvio (hecho)="alTerminar($event)" />
    </section>
  `,
  styles: `
    .pantalla { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s5); min-width: 0; }
    /* Identificadores en una línea, recortados con «…»: el valor completo va en el title y en la descarga (antes se partían letra a letra y la fila medía 200 px). */
    .id { display: inline-block; max-width: 10ch; overflow: hidden; text-overflow: ellipsis; vertical-align: bottom; font-family: var(--mono); font-size: .92em; }
  `,
})
export class BandejaDeDesembolsos {
  constructor() {
    inject(ExplicadorDeVista).fijar(this.t.proposito)
  }
  protected readonly t = T
  private readonly sesion = inject(Sesion)
  private readonly dialogo = viewChild.required(DialogoDeReenvio)
  protected readonly resultado = signal('')
  protected readonly puedeReenviar = () => this.sesion.puede('ENTREGA_EJECUTAR') || this.sesion.puede('ENTREGA_AUTORIZAR')
  protected readonly accionDe = (r: DesembolsoEnLista) => (r.reenvio === 'ENVIADO' ? T.reenvio.ver : T.reenvio.accion)
  protected readonly reenvioDe = (r: DesembolsoEnLista) => (r.reenvio ? T.reenvios[r.reenvio] : '')
  protected reenviar(r: DesembolsoEnLista): void {
    this.resultado.set('')
    this.dialogo().abrir(r.ordenId)
  }
  protected alTerminar(mensaje: string): void {
    this.resultado.set(mensaje)
    this.l.recargar()
  }
  protected readonly tonoDe = (r: DesembolsoEnLista) => TONO[r.estado as Estado]
  protected readonly COLUMNAS = COLUMNAS
  protected readonly EXPORTABLES = EXPORTABLES
  protected readonly estadoDe = estadoDe
  protected readonly resultadoDe = resultadoDe
  protected readonly identidad = (r: DesembolsoEnLista) => r.ordenId
  protected readonly l = crearListadoPorCursor({
    pedir: pedidorDeDesembolsos(),
    camposDeBusqueda: ['entregaId', 'ordenId', 'ultimoCodigoError', (r) => montoComoSeVe(r.monto), estadoDe, resultadoDe],
    filtrosDeServidor: [{ nombre: 'estados', etiqueta: T.filtroEtiqueta, opciones: (Object.keys(T.estados) as Estado[]).map((valor) => ({ valor, texto: T.estados[valor] })), textoTodos: 'Las excepciones' }],
    filtrosLocales: [{ nombre: 'resultado', etiqueta: C.ultimoResultado, valor: resultadoDe }],
  })
}

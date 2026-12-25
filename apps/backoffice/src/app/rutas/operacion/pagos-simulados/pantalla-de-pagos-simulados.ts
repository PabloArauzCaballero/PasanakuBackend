import { ChangeDetectionStrategy, Component, computed, inject, input, linkedSignal, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import type { ErrorTraducido } from '@aportaya/ui/estado-de-pantalla/estado-de-pantalla'
import { EstadoDePantalla } from '@aportaya/ui/estado-de-pantalla/estado-de-pantalla'
import { EstadoVacio } from '@aportaya/ui/estado-vacio/estado-vacio'
import { ListaDeOpciones } from '@aportaya/ui/lista-de-opciones/lista-de-opciones'
import { Monto } from '@aportaya/ui/monto/monto'
import type { Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import { TablaDeDatos } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import type { Tono } from '@aportaya/ui/tono/tono'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { Sesion } from '../../../nucleo/sesion'
import { gruposDeBackoffice } from '../../grupos/dominio/consulta-de-grupos'
import { crearAvisarPagosSimulados, pagosSimuladosDelGrupo, periodosDe, type PagoSimulado, type PedidoDeAvisos, type ResultadoDeAvisoSimulado } from './dominio/pagos-simulados'
import { textosPagosSimulados } from './textos'

const T = textosPagosSimulados
const COLUMNAS: Columna<PagoSimulado>[] = [
  { clave: 'pagoId', titulo: T.columnas.pagoId },
  { clave: 'monto', titulo: T.columnas.monto, numerica: true },
  { clave: 'estadoAviso', titulo: T.columnas.estadoAviso },
]
const TONO_AVISO: Readonly<Record<string, Tono>> = { SIN_AVISO: 'aviso', PROCESADO: 'ok', DESCARTADO: 'error' }
const TONO_RESULTADO: Readonly<Record<string, Tono>> = { PROCESADO: 'ok', DUPLICADO: 'info', DESCARTADO: 'error', NO_ES_DEL_PERIODO: 'aviso' }

/**
 * EJEC-18 · «Cargar pagos simulados»: un operador con ADMIN_PLATAFORMA elige grupo y periodo y simula el aviso de la
 * pasarela para uno, varios o todos los pagos pendientes. Lo decide el SERVIDOR: si la ruta responde 404 (no hay
 * pasarela simulada en este entorno) no se muestra ninguna acción. Botón bloqueado mientras viaja el pedido; repetir no
 * duplica (DUPLICADO por pago). La guarda de ruta es comodidad: el 403 del servidor es la barrera.
 */
@Component({
  selector: 'ap-pantalla-de-pagos-simulados',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, CabeceraDePagina, ChipEstado, EstadoDePantalla, EstadoVacio, ListaDeOpciones, Monto, TablaDeDatos],
  template: `
    <section class="pantalla">
      <ap-cabecera-de-pagina eyebrow="Operación" [titulo]="t.titulo" [descripcion]="t.proposito" />
      <ap-alerta tono="aviso">{{ t.rotulo }}</ap-alerta>
      @if (!puede()) {
        <ap-alerta tono="info">{{ t.soloAdministracion }}</ap-alerta>
      } @else {
        <div class="filtros">
          <ap-lista-de-opciones [etiqueta]="t.grupo" [opciones]="opcionesDeGrupo()" [valor]="grupoId()" [textoVacio]="t.elegirGrupo" (valorChange)="grupoId.set($event)" />
          <ap-lista-de-opciones [etiqueta]="t.periodo" [opciones]="opcionesDePeriodo()" [valor]="periodoId()" [textoVacio]="t.elegirPeriodo" [deshabilitado]="!opcionesDePeriodo().length" (valorChange)="periodoId.set($event)" />
        </div>
        @if (!grupoId()) {
          <ap-alerta tono="info">{{ t.sinGrupo }}</ap-alerta>
        } @else if (noDisponible()) {
          <ap-alerta tono="info">{{ t.noDisponible }}</ap-alerta>
        } @else {
          <ap-estado-de-pantalla [recurso]="pagos" [vacio]="sinPagos" [mensajeVacio]="t.vacio" explicacionVacio="No hay pagos simulados. Se crean al probar un cobro en ensayo; generá uno para verlo acá." (reintentar)="pagos.reload()">
            <ng-template #plantillaVacio let-motivo><ap-estado-vacio [motivo]="motivo" [titulo]="t.vacio" [explicacion]="t.explicacionVacio" /></ng-template>
            <ap-tabla-de-datos [titulo]="t.tabla" [columnas]="COLUMNAS" [filas]="delPeriodo()" [identidad]="identidad" [seleccionable]="true" [elegidas]="elegidos()" (elegidasChange)="elegidos.set($event)">
              <ng-template #celda let-r let-columna="columna">
                @switch (columna.clave) {
                  @case ('pagoId') { <code>{{ r.pagoId.slice(0, 8) }}</code> }
                  @case ('monto') { <ap-monto [monto]="r.monto.monto" [moneda]="r.monto.moneda" /> }
                  @default { <ap-chip-estado [tono]="tonoAviso(r.estadoAviso)">{{ t.estados[r.estadoAviso] }}</ap-chip-estado> }
                }
              </ng-template>
            </ap-tabla-de-datos>
            <div class="acciones">
              <ap-boton variante="primario" [cargando]="enviando()" [deshabilitado]="!elegidos().length" (pulsado)="simular('SELECCION')">{{ t.simularElegidos(elegidos().length || 1) }}</ap-boton>
              <ap-boton variante="secundario" [cargando]="enviando()" [deshabilitado]="!pendientes()" (pulsado)="simular('TODOS')">{{ t.simularTodos }}</ap-boton>
            </div>
            <p class="nota">{{ pendientes() ? t.sinElegidos : t.sinPendientes }}</p>
          </ap-estado-de-pantalla>
        }
        @if (fallo(); as f) { <ap-alerta tono="error">{{ f }}</ap-alerta> }
        @if (resultados().length) {
          <section class="tarjeta" [attr.aria-label]="t.resultadoTitulo" aria-live="polite">
            <h2>{{ t.resultadoTitulo }}</h2>
            <ul>
              @for (r of resultados(); track r.pagoId) {
                <li><code>{{ r.pagoId.slice(0, 8) }}</code> <ap-chip-estado [tono]="tonoResultado(r.estado)">{{ t.resultados[r.estado] }}</ap-chip-estado></li>
              }
            </ul>
          </section>
        }
      }
    </section>
  `,
  styles: `
    .pantalla { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s5); min-width: 0; }
    .filtros { display: flex; flex-wrap: wrap; gap: var(--s3); }
    .filtros ap-lista-de-opciones { flex: 1 1 calc(var(--s7) * 4); min-width: 0; }
    .acciones { display: flex; flex-wrap: wrap; gap: var(--s3); margin-top: var(--s4); }
    .nota { color: var(--text-2); font: var(--t-cuerpo-chico); margin: var(--s2) 0 0; }
    .tarjeta { display: grid; gap: var(--s3); padding: var(--s5); border: var(--borde-fino) solid var(--border); border-radius: var(--r-lg); background: var(--surface); }
    .tarjeta h2 { margin: 0; font: var(--t-titulo-3); color: var(--text); }
    ul { display: grid; gap: var(--s2); margin: 0; padding: 0; list-style: none; }
    li { display: flex; flex-wrap: wrap; align-items: center; gap: var(--s2); }
    code { font: var(--t-cuerpo-chico); color: var(--text-2); }
  `,
})
export class PantallaDePagosSimulados {
  constructor() {
    inject(ExplicadorDeVista).fijar(this.t.proposito)
  }
  private readonly sesion = inject(Sesion)
  private readonly avisar = crearAvisarPagosSimulados()
  protected readonly t = T
  protected readonly COLUMNAS = COLUMNAS
  protected readonly identidad = (r: PagoSimulado) => r.pagoId
  protected readonly puede = computed(() => this.sesion.puede('ADMIN_PLATAFORMA'))
  /** `?grupo=` desde el detalle del grupo: llega preelegido. */
  readonly grupo = input<string>()
  protected readonly grupoId = linkedSignal(() => this.grupo() ?? '')
  private readonly grupos = gruposDeBackoffice(signal(''))
  protected readonly pagos = pagosSimuladosDelGrupo(this.grupoId)
  protected readonly opcionesDeGrupo = computed(() => (this.grupos.hasValue() ? this.grupos.value() : []).map((g) => ({ valor: g.grupoId, texto: `${g.nombre} · ${g.codigo}` })))
  private readonly todos = computed(() => (this.pagos.hasValue() ? this.pagos.value().items : []))
  protected readonly opcionesDePeriodo = computed(() => periodosDe(this.todos()).map((id) => ({ valor: id, texto: T.periodoDe(id) })))
  protected readonly periodoId = linkedSignal(() => this.opcionesDePeriodo()[0]?.valor ?? '')
  protected readonly delPeriodo = computed(() => this.todos().filter((p) => p.periodoId === this.periodoId()))
  protected readonly pendientes = computed(() => this.delPeriodo().some((p) => String(p.estadoAviso) === 'SIN_AVISO'))
  protected readonly elegidos = linkedSignal<string, string[]>({ source: this.periodoId, computation: () => [] })
  protected readonly noDisponible = computed(() => (this.pagos.error() as ErrorTraducido | undefined)?.estado === 404)
  protected readonly sinPagos = (d: { items: PagoSimulado[] }) => !d.items.length
  protected readonly enviando = signal(false)
  protected readonly resultados = signal<ResultadoDeAvisoSimulado[]>([])
  protected readonly fallo = signal<string | null>(null)
  protected readonly tonoAviso = (e: string): Tono => TONO_AVISO[e] ?? 'neutro'
  protected readonly tonoResultado = (e: string): Tono => TONO_RESULTADO[e] ?? 'neutro'

  protected simular(alcance: 'TODOS' | 'SELECCION'): void {
    if (this.enviando()) return // el botón ya está bloqueado; refuerzo contra el doble envío
    const pedido: PedidoDeAvisos = alcance === 'TODOS'
      ? { periodoId: this.periodoId(), alcance: 'TODOS' as PedidoDeAvisos['alcance'] }
      : { periodoId: this.periodoId(), alcance: 'SELECCION' as PedidoDeAvisos['alcance'], pagoIds: this.elegidos() }
    this.enviando.set(true)
    this.fallo.set(null)
    this.avisar(this.grupoId(), pedido).subscribe({
      next: (s) => {
        this.resultados.set(s.resultados)
        this.elegidos.set([])
        this.enviando.set(false)
        this.pagos.reload()
      },
      error: (e: ErrorTraducido & { codigo?: string }) => {
        this.fallo.set((e.codigo && T.rechazos[e.codigo]) || T.fallo)
        this.enviando.set(false)
        this.pagos.reload()
      },
    })
  }
}

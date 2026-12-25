import { ChangeDetectionStrategy, Component, computed, effect, inject, untracked } from '@angular/core'
import { Router, RouterLink } from '@angular/router'
import { AccionesDeFila } from '@aportaya/ui/acciones-de-fila/acciones-de-fila'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { Icono } from '@aportaya/ui/icono/icono'
import { crearListado } from '@aportaya/ui/listado/crear-listado'
import { ListadoDeDatos } from '@aportaya/ui/listado/listado'
import { TarjetaKPI } from '@aportaya/ui/tarjeta-kpi/tarjeta-kpi'
import type { Tono } from '@aportaya/ui/tono/tono'
import type { Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import type { ColumnaExportable } from '@aportaya/ui/exportar-listado/exportar'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { TAMANO_DE_LOTE_DE_EXPEDIENTES, lotesDeExpedientes, recursoSinAdministrador } from './dominio/expedientes'
import { ESTADOS_DE_EXPEDIENTE, type EstadoExpediente, type ExpedienteEnLista } from './dominio/tipos'
import { textosSocios } from './textos'

const t = textosSocios
export const TONO_DE_EXPEDIENTE: Record<EstadoExpediente, Tono> = { BORRADOR: 'neutro', EN_REVISION: 'info', OBSERVADO: 'aviso', APROBADO: 'ok', RECHAZADO: 'error' }

/**
 * CU-143 · La bandeja de expedientes KYB. El estado se filtra en el servidor (`estado`), el resto (búsqueda, orden,
 * exportación) sobre lo cargado, de a 50 por el cursor opaco del contrato. Cargando, error con reintento, vacío que
 * orienta y vacío por filtro los resuelve `ap-listado`. El chip de estado lleva texto, no solo color.
 */
@Component({
  selector: 'ap-bandeja-de-socios',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AccionesDeFila, Alerta, Boton, CabeceraDePagina, ChipEstado, Fecha, Icono, ListadoDeDatos, RouterLink, TarjetaKPI],
  template: `
    <section class="pantalla">
      <ap-cabecera-de-pagina eyebrow="Publicidad" [titulo]="t.bandeja.titulo" [descripcion]="t.bandeja.proposito">
        <a acciones class="enlace" routerLink="/publicidad/socios/paquetes">{{ t.bandeja.paquetes }}</a>
        <ap-boton acciones variante="primario" icono="mas" (pulsado)="nuevo()">{{ t.bandeja.nuevo }}</ap-boton>
      </ap-cabecera-de-pagina>
      @if (sinAdministrador.error()) { <ap-alerta tono="aviso">{{ t.bandeja.noSePudoContar }}</ap-alerta> }
      @else if (cuantosSinAdministrador(); as n) {
        <ap-alerta tono="aviso">
          <span class="aviso">{{ t.bandeja.avisoSinAdministrador(n, haySinContar()) }}
            @if (!soloSinAdministrador()) { <ap-boton tamano="sm" (pulsado)="listado.filtrar('sinAdministrador', 'true')">{{ t.bandeja.verSinAdministrador }}</ap-boton> }</span>
        </ap-alerta>
      }
      @if (lotes.carga().tipo === 'lista') {
        <div class="cifras">
          <ap-tarjeta-kpi etiqueta="Cargados" [valor]="'' + lotes.filas().length" icono="lista" [pista]="lotes.hayMas() ? 'Hay más en el servidor' : 'Todos los del filtro'" />
          <ap-tarjeta-kpi etiqueta="En revisión" [valor]="'' + cuenta('EN_REVISION')" icono="reloj" tono="neutro" pista="En lo cargado" />
          <ap-tarjeta-kpi etiqueta="Observados" [valor]="'' + cuenta('OBSERVADO')" icono="alerta" [tono]="cuenta('OBSERVADO') ? 'aviso' : 'neutro'" pista="En lo cargado" />
          <ap-tarjeta-kpi etiqueta="Aprobados" [valor]="'' + cuenta('APROBADO')" icono="verificado" tono="ok" pista="En lo cargado" />
        </div>
      }
      <ap-listado [titulo]="t.bandeja.titulo" [columnas]="columnas" [listado]="listado" [carga]="lotes.carga()" [identidad]="porId" [exportables]="exportables" nombreDeRegistros="expedientes" [ayudaDeBusqueda]="t.bandeja.ayudaBusqueda" [textoVacio]="t.bandeja.vacio" [explicacionVacio]="t.bandeja.explicacionVacio" (reintentar)="lotes.recargar()">
        <!-- Propio y no ap-barra-de-lotes: esa dice «Cargar 100 más» y este contrato pagina de a 50. -->
        @if (lotes.hayMas() || lotes.errorDeMas()) {
          <div accionesDeListado class="mas" aria-live="polite">
            @if (lotes.errorDeMas()) { <span class="error-de-mas" role="alert">{{ lotes.errorDeMas() }}</span> }
            @if (lotes.hayMas()) { <ap-boton icono="descargar" variante="fantasma" tamano="sm" [cargando]="lotes.cargandoMas()" (pulsado)="lotes.cargarMas()">Cargar {{ tamanoDeLote }} más</ap-boton> }
          </div>
        }
        <ng-template #celda let-e let-columna="columna">
          @switch (columna.clave) {
            @case ('razonSocial') { <span class="nombre"><ap-icono nombre="banco" tamano="s4" />{{ e.razonSocial }}</span> }
            @case ('estado') { <span class="chips"><ap-chip-estado [tono]="tono(e)">{{ textoDeEstado(e) }}</ap-chip-estado> @if (e.sinAdministrador) { <ap-chip-estado tono="aviso">{{ t.bandeja.sinAdministrador }}</ap-chip-estado> }</span> }
            @case ('faltantes') { <span [class.completo]="e.faltantes === 0">{{ t.bandeja.faltan(e.faltantes) }}</span> }
            @case ('creadoEn') { <ap-fecha [iso]="e.creadoEn" /> }
            @default { {{ e[columna.clave] }} }
          }
        </ng-template>
        <ng-template #acciones let-e>
          <ap-acciones-de-fila [fila]="e.razonSocial">
            <button type="button" apAccionDeFila [attr.aria-label]="t.bandeja.abrir + ' de ' + e.razonSocial" (click)="abrir(e)"><ap-icono nombre="carpeta" tamano="s4" /><span>{{ t.bandeja.abrir }}</span></button>
          </ap-acciones-de-fila>
        </ng-template>
      </ap-listado>
    </section>
  `,
  styles: `
    ap-listado { grid-template-columns: minmax(0, 1fr); }
    .pantalla { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); min-width: 0; }
    .cifras { display: grid; gap: var(--s3); grid-template-columns: repeat(auto-fit, minmax(min(100%, 11rem), 1fr)); }
    .nombre { display: inline-flex; align-items: center; gap: var(--s2); max-width: 34ch; font-weight: 600; color: var(--text); white-space: normal; overflow-wrap: anywhere; }
    .chips { display: inline-flex; flex-wrap: wrap; justify-content: inherit; gap: var(--s1); }
    .aviso { display: inline-flex; flex-wrap: wrap; align-items: center; gap: var(--s2) var(--s3); }
    .completo { color: var(--text-2); }
    .enlace { color: var(--brand-texto); font: var(--t-cuerpo-fuerte); text-decoration: none; min-height: var(--area-tactil); display: inline-flex; align-items: center; }
    .enlace:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
    .mas { display: inline-flex; flex-wrap: wrap; align-items: center; gap: var(--s2); }
    .error-de-mas { color: var(--err-texto); font: var(--t-cuerpo-chico); }
  `,
})
export class BandejaDeSocios {
  private readonly router = inject(Router)
  protected readonly t = t
  protected readonly lotes = lotesDeExpedientes()
  protected readonly sinAdministrador = recursoSinAdministrador()
  protected readonly cuantosSinAdministrador = computed(() => (this.sinAdministrador.hasValue() ? this.sinAdministrador.value().items.length : 0))
  protected readonly haySinContar = computed(() => this.sinAdministrador.hasValue() && !!this.sinAdministrador.value().proximoCursor)
  protected readonly soloSinAdministrador = computed(() => this.listado.selectores().some((s) => s.nombre === 'sinAdministrador' && s.valor === 'true'))
  protected readonly tamanoDeLote = TAMANO_DE_LOTE_DE_EXPEDIENTES
  protected readonly porId = (e: ExpedienteEnLista) => e.socioId
  protected readonly tono = (e: ExpedienteEnLista) => TONO_DE_EXPEDIENTE[e.estado]
  protected readonly textoDeEstado = (e: ExpedienteEnLista) => t.estados[e.estado]
  protected readonly cuenta = (estado: EstadoExpediente) => this.porEstado()[estado] ?? 0
  private readonly porEstado = computed(() => this.lotes.filas().reduce<Record<string, number>>((n, e) => ({ ...n, [e.estado]: (n[e.estado] ?? 0) + 1 }), {}))

  protected readonly listado = crearListado<ExpedienteEnLista>({
    filas: this.lotes.filas,
    camposDeBusqueda: ['razonSocial', (e) => t.estados[e.estado]],
    filtros: [
      { nombre: 'estado', etiqueta: 'Estado', valor: (e) => e.estado, opciones: ESTADOS_DE_EXPEDIENTE.map((v) => ({ valor: v, texto: t.estados[v] })), ayuda: 'Se consulta al servidor.' },
      { nombre: 'sinAdministrador', etiqueta: t.bandeja.filtroAdministrador, valor: (e) => String(e.sinAdministrador), opciones: [{ valor: 'true', texto: t.bandeja.sinAdministrador }], ayuda: 'Se consulta al servidor.' },
    ],
    valorParaOrden: (e, clave) => (e as Record<string, unknown>)[clave],
  })
  protected readonly columnas: Columna<ExpedienteEnLista>[] = [
    { clave: 'razonSocial', titulo: 'Razón social', ordenable: true },
    { clave: 'estado', titulo: 'Estado', ordenable: true },
    { clave: 'faltantes', titulo: 'Requisitos', ordenable: true },
    { clave: 'creadoEn', titulo: 'Abierto', ordenable: true },
  ]
  protected readonly exportables: ColumnaExportable<ExpedienteEnLista>[] = [
    { clave: 'socioId', titulo: 'Identificador' },
    { clave: 'razonSocial', titulo: 'Razón social' },
    { clave: 'estado', titulo: 'Estado', valor: (e) => t.estados[e.estado] },
    { clave: 'faltantes', titulo: 'Requisitos faltantes' },
    { clave: 'sinAdministrador', titulo: 'Sin administrador', valor: (e) => (e.sinAdministrador ? 'Sí' : 'No') },
    { clave: 'creadoEn', titulo: 'Abierto' },
  ]

  constructor() {
    inject(ExplicadorDeVista).fijar(t.bandeja.proposito)
    // Los dos filtros viajan juntos: cambiar uno no olvida el otro.
    const elegidos = computed(() => JSON.stringify(Object.fromEntries(this.listado.selectores().filter((s) => s.valor).map((s) => [s.nombre, s.valor]))))
    effect(() => {
      const filtros = JSON.parse(elegidos()) as Record<string, string>
      untracked(() => this.lotes.recargar(filtros))
    })
  }

  protected nuevo(): void {
    void this.router.navigate(['/publicidad', 'socios', 'nuevo'])
  }

  protected abrir(e: ExpedienteEnLista): void {
    void this.router.navigate(['/publicidad', 'socios', e.socioId])
  }
}

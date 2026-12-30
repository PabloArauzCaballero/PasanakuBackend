import { afterNextRender, ChangeDetectionStrategy, Component, computed, ElementRef, inject, Injector, signal, viewChild } from '@angular/core'
import { AccionesDeFila } from '@aportaya/ui/acciones-de-fila/acciones-de-fila'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { BotonCopiar } from '@aportaya/ui/boton-copiar/boton-copiar'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import type { ColumnaExportable } from '@aportaya/ui/exportar-listado/exportar'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { Icono } from '@aportaya/ui/icono/icono'
import { Monto } from '@aportaya/ui/monto/monto'
import type { Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { Sesion } from '../../../nucleo/sesion'
import { fechaComoSeVe, montoComoSeVe } from '../comun/como-se-ve'
import { crearListadoPorCursor } from '../comun/listado-por-cursor'
import { ListadoPorCursorVista } from '../comun/listado-por-cursor-vista'
import { DialogoDeLiberacion } from './dialogo-de-liberacion'
import { esperaEnPalabras, estaDemorado, estaEnfriando, pedidorDeRetirosPendientes, type RetiroPendiente } from './dominio/cu11-retiros-pendientes'
import { crearConsultaDelTitular, crearLiberacion, rechazoDeLaFirma, type Firma } from './dominio/cu149-liberar-retiros'
import { declaracionDeSinRelacion } from './declaracion-de-sin-relacion'
import { textosRetiros } from './textos'

const T = textosRetiros
const CLAVES = ['horasEsperando', 'solicitadoEn', 'de', 'estado', 'neto', 'noAntesDe', 'ordenId'] as const
const COLUMNAS: Columna<RetiroPendiente>[] = CLAVES.map((clave) => ({ clave, titulo: T.columnas[clave], numerica: clave === 'neto' }))
const estadoDe = (r: RetiroPendiente) => T.estados[r.estado] ?? r.estado
/** Qué firma le falta, si le falta alguna. */
const firmaQueFalta = (r: RetiroPendiente): Firma | null => (r.liberacion === 'FALTA_PROPONER' ? 'proponer' : r.liberacion === 'PROPUESTA' ? 'autorizar' : null)
const deQuien = (r: RetiroPendiente) => T.de[r.de] ?? r.de
/** Sin descarga: son importes de personas (`exportable` queda apagado, su valor por omisión). */
const SIN_DESCARGA: ColumnaExportable<RetiroPendiente>[] = []

/**
 * CU-11 / CU-149 · condición 133 · los retiros que todavía no salieron, para Tesorería (AUDITORIA_LEER). Los de negocio
 * que no salen solos los liberan dos personas con TESORERIA_OPERAR; que sean distintas y ajenas lo decide el servidor. El orden lo da el servidor (el que más espera, primero); la búsqueda y los filtros trabajan
 * sobre la página cargada. La demora se dice con texto, no solo con color (95.4.6).
 */
@Component({
  selector: 'ap-retiros-pendientes',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AccionesDeFila, Alerta, BotonCopiar, CabeceraDePagina, ChipEstado, DialogoDeLiberacion, Fecha, Icono, ListadoPorCursorVista, Monto],
  template: `
    <section class="pantalla">
      <ap-cabecera-de-pagina eyebrow="Operación" [titulo]="t.titulo" [descripcion]="t.proposito" />
      <div #resultado class="resultado" tabindex="-1">
        @if (recibo(); as r) { <ap-alerta tono="ok" role="status">{{ r }}</ap-alerta> }
        @if (aviso(); as a) { <ap-alerta tono="error" role="alert">{{ a }}</ap-alerta> }
      </div>
      <ap-listado-por-cursor [titulo]="t.titulo" [columnas]="COLUMNAS" [fuente]="l" [exportables]="SIN_DESCARGA" [identidad]="identidad" [ayudaDeBusqueda]="t.ayudaBusqueda" [textoVacio]="t.vacio" [explicacionVacio]="t.explicacionVacio" [textoDenegado]="t.denegado" nombreDeRegistros="retiros" nombreDeRegistro="retiro">
        <ng-template #celda let-r let-columna="columna">
          @switch (columna.clave) {
            @case ('horasEsperando') {
              <span class="espera">{{ espera(r.horasEsperando) }}
                @if (demorado(r)) { <ap-chip-estado tono="aviso">{{ t.demorado }}</ap-chip-estado> }
              </span>
            }
            @case ('solicitadoEn') { <ap-fecha [iso]="r.solicitadoEn" /> }
            @case ('de') { {{ deQuien(r) }} }
            @case ('estado') { {{ estadoDe(r) }} }
            @case ('neto') { <ap-monto [monto]="r.neto.monto" [moneda]="r.neto.moneda" [etiqueta]="columna.titulo" /> }
            @case ('noAntesDe') { @if (enfriando(r)) { <ap-fecha [iso]="r.noAntesDe" /> } @else { {{ salida(r) }} } }
            @default { <span class="id"><span class="numero">{{ r.ordenId }}</span><ap-boton-copiar [valor]="r.ordenId" [etiqueta]="'Copiar ' + r.ordenId" /></span> }
          }
        </ng-template>
        <ng-template #acciones let-r>
          @if (accionDe(r); as a) {
            <ap-acciones-de-fila [fila]="'retiro ' + r.ordenId">
              <button apAccionDeFila type="button" [attr.aria-label]="a + ', retiro ' + r.ordenId" (click)="abrir(r)"><ap-icono nombre="aprobar" tamano="s4" /><span>{{ a }}</span></button>
            </ap-acciones-de-fila>
          } @else { <span class="sin-accion">{{ liberacionDe(r) }}</span> }
        </ng-template>
      </ap-listado-por-cursor>
      <ap-dialogo-de-liberacion [firma]="firma()" [ordenId]="elegido()?.ordenId ?? ''" [titular]="titular()" [neto]="netoElegido()" [pedidoEl]="fecha(elegido()?.solicitadoEn)" [cargando]="enviando()" [error]="error()" [faltaDeclarar]="sinRelacion.falta()" [declarando]="sinRelacion.enviando()" [hecho]="sinRelacion.hecho()" (declarar)="sinRelacion.declarar()" [abierto]="abierto()" (abiertoChange)="$event || cerrar()" (confirmar)="firmar()" />
    </section>
  `,
  styles: `
    .pantalla { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s5); min-width: 0; }
    .espera { display: inline-flex; flex-wrap: wrap; align-items: center; gap: var(--s2); }
    .resultado:empty { display: none; }
    .resultado:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); border-radius: var(--r-md); }
    .sin-accion { color: var(--text-2); }
    /* El número entero, partido en renglones: con «…» no se podía leer con teclado ni al tocar. */
    .id { position: relative; display: inline-flex; align-items: center; } /* relative: el aviso oculto de «Copiado» no se escapa de la tabla. */
    .numero { width: 19ch; white-space: normal; overflow-wrap: anywhere; font-family: var(--mono); font-size: .92em; }
  `,
})
export class RetirosPendientes {
  constructor() {
    inject(ExplicadorDeVista).fijar(this.t.proposito)
  }
  private readonly liberacion = crearLiberacion()
  private readonly pedirTitular = crearConsultaDelTitular()
  private readonly sesion = inject(Sesion)
  private readonly inyector = inject(Injector)
  private readonly resultado = viewChild.required<ElementRef<HTMLElement>>('resultado')
  protected readonly t = T
  protected readonly COLUMNAS = COLUMNAS
  protected readonly SIN_DESCARGA = SIN_DESCARGA
  protected readonly espera = esperaEnPalabras
  protected readonly demorado = estaDemorado
  protected readonly enfriando = estaEnfriando
  protected readonly estadoDe = estadoDe
  protected readonly deQuien = deQuien
  protected readonly identidad = (r: RetiroPendiente) => r.ordenId
  protected readonly l = crearListadoPorCursor({
    pedir: pedidorDeRetirosPendientes(),
    camposDeBusqueda: ['ordenId', (r) => montoComoSeVe(r.neto), (r) => fechaComoSeVe(r.solicitadoEn)],
    filtrosLocales: [
      { nombre: 'espera', etiqueta: T.filtroEspera, valor: (r) => (estaDemorado(r) ? T.demorado : T.aTiempo) },
      { nombre: 'estado', etiqueta: T.columnas.estado, valor: (r) => r.estado, texto: (v) => T.estados[v as keyof typeof T.estados] ?? v },
      { nombre: 'de', etiqueta: T.columnas.de, valor: (r) => r.de, texto: (v) => T.de[v as keyof typeof T.de] ?? v },
    ],
  })
  protected readonly elegido = signal<RetiroPendiente | null>(null)
  /** Aparte del elegido: el diálogo sigue montado al cerrarse y devuelve el foco al botón que lo abrió (regla 95.4.2). */
  protected readonly abierto = signal(false)
  protected readonly enviando = signal(false)
  protected readonly recibo = signal('')
  protected readonly aviso = signal('')
  protected readonly error = signal('')
  /** `null` mientras se pide, `''` si no se pudo: sin verlo no se firma. */
  protected readonly titular = signal<string | null>(null)
  protected readonly fecha = (iso: string | undefined) => fechaComoSeVe(iso)
  protected readonly sinRelacion = declaracionDeSinRelacion(this.error)
  protected readonly netoElegido = computed(() => (this.elegido() ? montoComoSeVe(this.elegido()!.neto) : ''))
  protected readonly firma = computed<Firma>(() => (this.elegido() && firmaQueFalta(this.elegido()!)) || 'proponer')
  protected readonly liberacionDe = (r: RetiroPendiente) =>
    r.liberacion === 'PROPUESTA' && r.propuestaPropia ? T.liberacion.propuestaPropia : (T.liberacion.estados[r.liberacion] ?? r.liberacion)
  protected readonly salida = (r: RetiroPendiente) => (r.estado === 'EN_PROCESO' ? T.yaSeEnvio : firmaQueFalta(r) ? T.esperaFirmas : T.yaPuedeSalir)

  /** El botón de la fila, o `''` si a esta persona no le toca. */
  protected accionDe(r: RetiroPendiente): string {
    const firma = firmaQueFalta(r)
    const esSuya = firma === 'autorizar' && r.propuestaPropia === true
    return firma && !esSuya && this.sesion.puede('TESORERIA_OPERAR') ? T.liberacion.acciones[firma] : ''
  }

  protected abrir(r: RetiroPendiente): void {
    for (const s of [this.recibo, this.aviso, this.error]) s.set('')
    this.sinRelacion.olvidar()
    this.elegido.set(r)
    this.abierto.set(true)
    this.titular.set(null)
    const esElMismo = () => this.elegido()?.ordenId === r.ordenId
    this.pedirTitular(r.ordenId).subscribe({
      next: (t) => {
        if (!esElMismo()) return
        this.titular.set(t.titular)
        this.sinRelacion.negocio(t.socioId)
      },
      error: () => esElMismo() && this.titular.set(''),
    })
  }

  /** El navegador puede cerrar un diálogo aunque se lo frene (dos `Escape` seguidos): se toma siempre, o no se podría reabrir. */
  protected cerrar(): void {
    this.abierto.set(false)
  }

  protected firmar(): void {
    const r = this.elegido()
    if (!r || this.enviando()) return
    const firma = this.firma()
    this.enviando.set(true)
    this.error.set('')
    this.sinRelacion.olvidarAviso()
    this.liberacion[firma](r.ordenId).subscribe({
      next: () => this.terminar(this.recibo, T.liberacion.hecho[firma]),
      error: (e: unknown) => {
        const x = rechazoDeLaFirma(e as ErrorTraducido)
        if (x.cambioLaLista) return this.terminar(this.aviso, x.mensaje)
        this.enviando.set(false)
        this.sinRelacion.falta.set(!!x.faltaDeclarar)
        ;(this.abierto() ? this.error : this.aviso).set(x.mensaje)
      },
    })
  }

  /** La fila cambia o se va: el foco no puede volver a su botón, pasa a lo que se dijo (regla 95.4.2). */
  private terminar(donde: typeof this.recibo, mensaje: string): void {
    this.enviando.set(false)
    this.abierto.set(false)
    donde.set(mensaje)
    this.l.recargar()
    afterNextRender(() => this.resultado().nativeElement.focus(), { injector: this.inyector })
  }
}

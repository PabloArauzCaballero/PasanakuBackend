import { afterNextRender, ChangeDetectionStrategy, Component, computed, ElementRef, effect, inject, Injector, signal, untracked, viewChild } from '@angular/core'
import { AccionesDeFila } from '@aportaya/ui/acciones-de-fila/acciones-de-fila'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { Dialogo } from '@aportaya/ui/dialogo/dialogo'
import { formatearFecha } from '@aportaya/ui/fecha/fecha'
import { Icono } from '@aportaya/ui/icono/icono'
import { Monto } from '@aportaya/ui/monto/monto'
import type { Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { crearBandeja } from '../../cumplimiento/compartido/bandeja-por-cursor'
import { traducirError } from '../../cumplimiento/compartido/errores-de-cumplimiento'
import { ListadoDeBandeja } from '../../cumplimiento/compartido/listado-de-bandeja'
import { cargadorDeRestricciones, crearLevantarRestriccion, type RestriccionDeCobranza } from './dominio/cu27-restricciones-de-cobranza'
import { textosRestricciones as T } from './textos'

const LARGO_DEL_MOTIVO = 300
const nombreDelNivel = (codigo: string) => T.niveles[codigo] ?? codigo
const COLUMNAS: Columna<RestriccionDeCobranza>[] = [
  { clave: 'codigoExpediente', titulo: T.columnas.codigo, mono: true },
  { clave: 'usuarioId', titulo: T.columnas.persona, mono: true },
  { clave: 'nivel', titulo: T.columnas.nivel },
  { clave: 'deudaViva', titulo: T.columnas.deuda },
  { clave: 'incluidoEn', titulo: T.columnas.desde },
  { clave: 'vigenteHasta', titulo: T.columnas.hasta },
  { clave: 'motivo', titulo: T.columnas.motivo },
]

/**
 * CU-27 · las restricciones de cobranza vigentes (`listarRestriccionesDeCobranza`) y su levantamiento
 * (`levantarRestriccion`), ambos con `COBRANZA_GESTIONAR`. El motivo es obligatorio, el diálogo confirma y no deja
 * enviar dos veces; si el envío falla, lo escrito se conserva.
 */
@Component({
  selector: 'ap-restricciones-de-cobranza',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AccionesDeFila, Alerta, AreaDeTexto, CabeceraDePagina, ChipEstado, Dialogo, Icono, ListadoDeBandeja, Monto],
  styles: `
    .pantalla { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); min-width: 0; }
    .resultado:empty { display: none; }
    .resultado:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); border-radius: var(--r-md); }
    .persona { display: inline-block; max-inline-size: 14ch; white-space: normal; overflow-wrap: anywhere; }
    .deuda { display: flex; flex-wrap: wrap; gap: var(--s2); }
    .cuerpo { display: grid; gap: var(--s3); }
    p { margin: 0; overflow-wrap: anywhere; }
  `,
  template: `
    <section class="pantalla">
      <ap-cabecera-de-pagina [eyebrow]="t.eyebrow" [titulo]="t.titulo" [descripcion]="t.proposito" />
      <div #resultado class="resultado" tabindex="-1">
        @if (recibo(); as r) { <ap-alerta tono="ok" role="status">{{ r }}</ap-alerta> }
        @if (aviso(); as a) { <ap-alerta tono="aviso" role="alert">{{ a }}</ap-alerta> }
      </div>
      <ap-listado-de-bandeja [titulo]="t.tabla" [columnas]="COLUMNAS" [bandeja]="bandeja" [identidad]="identidad" nombreDeRegistros="restricciones" [textoVacio]="t.vacio" [explicacionVacio]="t.explicacionVacio" [ayudaDeBusqueda]="t.ayudaDeBusqueda">
        <ng-template #celda let-x let-columna="columna">
          @switch (columna.clave) {
            @case ('usuarioId') { <span class="persona">{{ x.usuarioId }}</span> }
            @case ('nivel') { <ap-chip-estado tono="aviso">{{ nombreDelNivel(x.nivel) }}</ap-chip-estado> }
            @case ('deudaViva') {
              <span class="deuda">
                @for (d of x.deudaViva; track d.moneda) { <ap-monto [monto]="d.monto" [moneda]="d.moneda" /> }
                @for (d of x.deudaCastigada; track d.moneda) { <span>{{ t.dadaPorPerdida }} <ap-monto [monto]="d.monto" [moneda]="d.moneda" /></span> }
                @if (x.deudaSinConfirmar) { <span>{{ t.porConfirmar }}</span> }
                @else if (!x.deudaViva.length && !x.deudaCastigada.length) { {{ t.sinDeuda }} }
              </span>
            }
            @case ('incluidoEn') { {{ fecha(x.incluidoEn) }} }
            @case ('vigenteHasta') { {{ x.vigenteHasta ? fecha(x.vigenteHasta) : t.sinVencimiento }} }
            @default { {{ x[columna.clave] }} }
          }
        </ng-template>
        <ng-template #acciones let-x>
          <ap-acciones-de-fila [fila]="'expediente ' + x.codigoExpediente">
            <button apAccionDeFila type="button" [attr.aria-label]="t.levantar + ', expediente ' + x.codigoExpediente" (click)="preguntar(x)"><ap-icono nombre="candado" tamano="s4" /><span>{{ t.levantar }}</span></button>
          </ap-acciones-de-fila>
        </ng-template>
      </ap-listado-de-bandeja>
      <ap-dialogo [titulo]="pregunta()" [textoDeConfirmar]="enviando() ? t.levantando : t.confirmar" [textoDeCancelar]="t.cancelar" [destructivo]="true" [cargando]="enviando()" [puedeDescartar]="sePuedeCerrar" [confirmarDeshabilitado]="enviando() || !motivo().trim()" [abierto]="elegido() !== null" (abiertoChange)="$event || cerrar()" (cancelar)="cerrar()" (confirmar)="levantar()">
        <div class="cuerpo">
          <p>{{ t.consecuencia }}</p>
          @if (elegido(); as x) {
            @if (x.deudaViva.length) { <ap-alerta tono="aviso">{{ t.aunDebe }}</ap-alerta> }
            @if (x.deudaCastigada.length) { <ap-alerta tono="aviso">{{ t.debeDadaPorPerdida }}</ap-alerta> }
            @if (x.deudaSinConfirmar) { <ap-alerta tono="aviso">{{ t.montoSinConfirmar }}</ap-alerta> }
          }
          @if (rechazo()) { <ap-alerta tono="error" role="alert">{{ rechazo() }}</ap-alerta> }
          <ap-area-de-texto [etiqueta]="t.motivo" [ayuda]="t.ayudaMotivo" [maximo]="largo" [deshabilitado]="enviando()" [(valor)]="motivo" />
        </div>
      </ap-dialogo>
    </section>
  `,
})
export class RestriccionesDeCobranza {
  private readonly pedirLevantamiento = crearLevantarRestriccion()
  protected readonly t = T
  protected readonly COLUMNAS = COLUMNAS
  protected readonly largo = LARGO_DEL_MOTIVO
  protected readonly nombreDelNivel = nombreDelNivel
  protected readonly bandeja = crearBandeja<RestriccionDeCobranza>({
    cargador: cargadorDeRestricciones(),
    camposDeBusqueda: ['codigoExpediente', 'usuarioId', 'motivo'],
  })
  protected readonly identidad = (x: RestriccionDeCobranza) => x.restriccionId
  protected readonly fecha = (iso: string) => formatearFecha(iso, false)
  private readonly resultado = viewChild.required<ElementRef<HTMLElement>>('resultado')
  private readonly inyector = inject(Injector)
  protected readonly elegido = signal<RestriccionDeCobranza | null>(null)
  protected readonly motivo = signal('')
  protected readonly enviando = signal(false)
  protected readonly recibo = signal('')
  protected readonly aviso = signal('')
  protected readonly rechazo = signal('')
  protected readonly pregunta = computed(() => T.pregunta(this.elegido()?.codigoExpediente ?? ''))
  /** Mientras envía, ni `Escape`, ni el fondo, ni «Cancelar»: el resultado se tiene que ver. */
  protected readonly sePuedeCerrar = () => !this.enviando()

  constructor() {
    const explicador = inject(ExplicadorDeVista)
    effect(() => explicador.fijar(T.proposito))
    // Una página que quedó vacía (se levantó su última fila) no es «no hay restricciones»: se vuelve a la anterior.
    effect(() => {
      const c = this.bandeja.carga()
      if (c.tipo === 'lista' && c.filas.length === 0 && this.bandeja.pagina() > 1) untracked(() => this.bandeja.irAPagina(this.bandeja.pagina() - 1))
    })
  }

  protected preguntar(x: RestriccionDeCobranza): void {
    if (this.enviando()) return
    this.recibo.set('')
    this.aviso.set('')
    this.rechazo.set('')
    this.motivo.set('')
    this.elegido.set(x)
  }

  protected cerrar(): void {
    if (!this.enviando()) this.elegido.set(null)
  }

  protected levantar(): void {
    const x = this.elegido()
    const motivo = this.motivo().trim()
    if (!x || !motivo || this.enviando()) return
    this.enviando.set(true)
    this.rechazo.set('')
    this.pedirLevantamiento(x.restriccionId, motivo).subscribe({
      next: ({ levantada }) => {
        this.enviando.set(false)
        this.elegido.set(null)
        if (levantada) this.recibo.set(T.hecho(x.codigoExpediente))
        else this.aviso.set(T.yaNoEstaba(x.codigoExpediente))
        // La fila se va: el foco no puede volver a su botón, pasa a lo que se dijo (regla 95.4.2).
        void this.bandeja.recargar()
        afterNextRender(() => this.resultado().nativeElement.focus(), { injector: this.inyector })
      },
      error: (e: unknown) => {
        this.enviando.set(false)
        const error = traducirError(e)
        this.rechazo.set(error.estado === 403 ? T.errores.sinPermiso : error.sinConexion || error.tiempoAgotado ? T.errores.sinConfirmar : T.errores.generico)
      },
    })
  }
}

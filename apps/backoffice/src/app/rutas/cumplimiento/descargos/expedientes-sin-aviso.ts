import { afterNextRender, ChangeDetectionStrategy, Component, computed, ElementRef, inject, Injector, signal, viewChild } from '@angular/core'
import { RouterLink } from '@angular/router'
import { AccionesDeFila } from '@aportaya/ui/acciones-de-fila/acciones-de-fila'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { DialogoDeConfirmacion } from '@aportaya/ui/dialogo-de-confirmacion/dialogo-de-confirmacion'
import { formatearFecha } from '@aportaya/ui/fecha/fecha'
import { Icono } from '@aportaya/ui/icono/icono'
import type { Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import { crearBandeja } from '../compartido/bandeja-por-cursor'
import { traducirError } from '../compartido/errores-de-cumplimiento'
import { ListadoDeBandeja } from '../compartido/listado-de-bandeja'
import { MarcoDeCumplimiento } from '../compartido/marco'
import { cargadorSinAviso, crearAvisarDeNuevo, diasSinAviso, rechazoDelAviso, type ExpedienteSinAviso } from './dominio/sin-aviso'
import { textosSinAviso } from './textos-sin-aviso'

const T = textosSinAviso
const nombreDelAviso = (codigo: string) => T.avisos[codigo] ?? codigo
const COLUMNAS: Columna<ExpedienteSinAviso>[] = [
  { clave: 'codigoExpediente', titulo: T.columnas.codigo, mono: true },
  { clave: 'avisoQueFalta', titulo: T.columnas.falta },
  { clave: 'desde', titulo: T.columnas.desde },
  { clave: 'habriaVencidoEl', titulo: T.columnas.habriaVencido },
  { clave: 'restringida', titulo: T.columnas.restringida },
]

/**
 * R-GAR-21 · los expedientes abiertos sin constancia del aviso (`listarExpedientesSinAviso`) y «Avisar de nuevo»
 * (`avisarDeNuevo`, `INCUMPLIMIENTO_RESOLVER`). Pide confirmación porque abre un plazo nuevo; el botón se bloquea mientras
 * viaja. Con el plazo frenado (R-GAR-22) dice por qué, desde cuándo y cuántas veces, y no ofrece avisar. No trae a la persona: el código alcanza para abrir el expediente.
 */
@Component({
  selector: 'ap-expedientes-sin-aviso',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AccionesDeFila, Alerta, ChipEstado, DialogoDeConfirmacion, Icono, ListadoDeBandeja, MarcoDeCumplimiento, RouterLink],
  styles: `
    .resultado:empty { display: none; }
    .freno { margin: var(--s1) 0 0; }
    .espera { color: var(--text-2); }
    a { display: inline-flex; align-items: center; min-height: var(--area-tactil); color: var(--brand-texto); }
    a:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
    .resultado:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); border-radius: var(--r-md); }
  `,
  template: `
    <ap-marco-de-cumplimiento [titulo]="t.titulo" [proposito]="t.proposito" icono="campana">
      <div #resultado class="resultado" tabindex="-1">
        @if (recibo(); as r) { <ap-alerta tono="ok" role="status">{{ r }}</ap-alerta> }
        @if (aviso(); as a) { <ap-alerta tono="error" role="alert">{{ a }}</ap-alerta> }
      </div>
      <ap-listado-de-bandeja [titulo]="t.tabla" [columnas]="COLUMNAS" [bandeja]="bandeja" [identidad]="identidad" nombreDeRegistros="expedientes" [textoVacio]="t.vacio" [explicacionVacio]="t.explicacionVacio" ayudaDeBusqueda="Busca por expediente o por el aviso que falta en la página cargada: el servidor no admite búsqueda.">
        <ng-template #celda let-x let-columna="columna">
          @switch (columna.clave) {
            @case ('avisoQueFalta') {
              {{ nombreDelAviso(x.avisoQueFalta) }}
              @if (x.frenadoDesde) { <p class="freno"><ap-chip-estado tono="aviso">{{ t.frenado }}</ap-chip-estado> {{ porQueFrenado(x) }}</p> }
            }
            @case ('desde') { {{ fecha(x.desde) }} · {{ antiguedad(x) }} }
            @case ('habriaVencidoEl') { {{ fecha(x.habriaVencidoEl) }} }
            @case ('restringida') {
              @if (x.restringida) { <ap-chip-estado tono="aviso">{{ t.restringida }}</ap-chip-estado> } @else { {{ t.sinRestriccion }} }
            }
            @case ('codigoExpediente') { <a [routerLink]="['/cumplimiento/descargos/anulaciones', x.expedienteId]" [attr.aria-label]="t.abrir(x.codigoExpediente)">{{ x.codigoExpediente }}</a> }
            @default { {{ x[columna.clave] }} }
          }
        </ng-template>
        <ng-template #acciones let-x>
          @if (x.frenadoDesde) { <span class="espera">{{ t.seAvisaAlVolver }}</span> } @else {
          <ap-acciones-de-fila [fila]="'expediente ' + x.codigoExpediente">
            <button apAccionDeFila type="button" [attr.aria-label]="t.avisar + ', expediente ' + x.codigoExpediente" (click)="preguntar(x)"><ap-icono nombre="campana" tamano="s4" /><span>{{ t.avisar }}</span></button>
          </ap-acciones-de-fila>
          }
        </ng-template>
      </ap-listado-de-bandeja>
      <ap-dialogo-de-confirmacion [titulo]="t.pregunta" [descripcion]="consecuencia()" [textoDeConfirmar]="enviando() ? t.avisando : t.avisar" [textoDeCancelar]="t.cancelar" [cargando]="enviando()" [abierto]="elegido() !== null" (abiertoChange)="$event || cerrar()" (confirmar)="avisar()" />
    </ap-marco-de-cumplimiento>
  `,
})
export class ExpedientesSinAviso {
  private readonly pedirAviso = crearAvisarDeNuevo()
  protected readonly t = T
  protected readonly COLUMNAS = COLUMNAS
  protected readonly nombreDelAviso = nombreDelAviso
  protected readonly bandeja = crearBandeja<ExpedienteSinAviso>({
    cargador: cargadorSinAviso(),
    camposDeBusqueda: ['codigoExpediente', (x) => nombreDelAviso(x.avisoQueFalta)],
  })
  protected readonly identidad = (x: ExpedienteSinAviso) => x.expedienteId
  protected readonly fecha = (iso: string) => formatearFecha(iso, false)
  protected readonly antiguedad = (x: ExpedienteSinAviso) => T.antiguedad(diasSinAviso(x.desde, Date.now()))
  protected readonly porQueFrenado = (x: ExpedienteSinAviso) =>
    x.frenadoDesde ? T.porQueFrenado(T.motivosDelFreno[x.frenadoPor ?? ''] ?? T.frenado, formatearFecha(x.frenadoDesde, false), x.vecesFrenado) : ''
  private readonly resultado = viewChild.required<ElementRef<HTMLElement>>('resultado')
  private readonly inyector = inject(Injector)
  protected readonly elegido = signal<ExpedienteSinAviso | null>(null)
  protected readonly enviando = signal(false)
  protected readonly recibo = signal('')
  protected readonly aviso = signal('')
  protected readonly consecuencia = computed(() => T.consecuencia(this.elegido()?.codigoExpediente ?? ''))

  protected preguntar(x: ExpedienteSinAviso): void {
    if (this.enviando()) return
    this.recibo.set('')
    this.aviso.set('')
    this.elegido.set(x)
  }

  protected cerrar(): void {
    if (!this.enviando()) this.elegido.set(null)
  }

  protected avisar(): void {
    const x = this.elegido()
    if (!x || this.enviando()) return
    this.enviando.set(true)
    this.pedirAviso(x.expedienteId).subscribe({
      next: ({ pedido }) => {
        this.terminar()
        this.recibo.set((pedido ? T.pedido : T.yaPedido)(x.codigoExpediente))
      },
      error: (e: unknown) => {
        this.terminar()
        const mensaje = rechazoDelAviso(traducirError(e))
        this.aviso.set(mensaje)
        if (mensaje !== T.errores.yaNoFalta && mensaje !== T.errores.frenado) return
        // La fila se va: el foco no puede volver a su botón, pasa a lo que se dijo (regla 95.4.2).
        this.bandeja.recargar()
        afterNextRender(() => this.resultado().nativeElement.focus(), { injector: this.inyector })
      },
    })
  }

  private terminar(): void {
    this.enviando.set(false)
    this.elegido.set(null)
  }
}

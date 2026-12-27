import { ChangeDetectionStrategy, Component, computed, inject, input, signal, viewChild } from '@angular/core'
import { RouterLink } from '@angular/router'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import { Esqueleto } from '@aportaya/ui/esqueleto/esqueleto'
import { EstadoDeError } from '@aportaya/ui/estado-de-error/estado-de-error'
import { EstadoVacio } from '@aportaya/ui/estado-vacio/estado-vacio'
import { formatearDia } from '@aportaya/ui/fecha/fecha'
import { EntradaEstadoDeEnlaceEstadoEnum as Estado } from 'clientes/angular/publicidad/model/entradaEstadoDeEnlace'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { Sesion } from '../../../nucleo/sesion'
import { traducirError } from '../../publicidad/dominio/lotes-por-cursor'
import { accionesDeEnlace, recursoDeEnlace, ultimoDia, type Enlace } from '../dominio/cu185-enlaces'
import { AperturasPorDia } from '../aperturas-por-dia'
import { textosEnlaces } from '../textos'
import { AprobacionDeDestino } from './aprobacion-de-destino'
import { DialogoDeCambio, type Cambio } from './dialogo-de-cambio'
import { HistorialDeEnlace } from './historial-de-enlace'
import { TONO_DE_SITUACION } from './pantalla-de-enlaces'
import { TarjetaDeQr } from './tarjeta-de-qr'

const t = textosEnlaces

/** CU-185 · Un enlace: a dónde lleva, su QR, lo que espera aprobación y quién cambió qué. */
@Component({
  selector: 'ap-ficha-de-enlace',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, AperturasPorDia, AprobacionDeDestino, Boton, CabeceraDePagina, ChipEstado, DialogoDeCambio, ErrorDeEnvio, Esqueleto, EstadoDeError, EstadoVacio, HistorialDeEnlace, RouterLink, TarjetaDeQr],
  template: `
    <section class="pantalla">
      <a class="volver" routerLink="/enlaces">← {{ t.ficha.volver }}</a>
      @if (error(); as e) {
        @if (e.estado === 404 || e.estado === 400) { <ap-estado-vacio [titulo]="t.ficha.noExiste" [explicacion]="t.ficha.explicacionNoExiste" icono="sinResultados" /> }
        @else { <ap-estado-de-error [mensaje]="e.mensaje" [trazaId]="e.trazaId" (reintentar)="recurso.reload()" /> }
      } @else if (enlace(); as e) {
        <ap-cabecera-de-pagina eyebrow="Enlace corto" [titulo]="e.nombre"><ap-chip-estado acciones [tono]="tonos[e.situacion]">{{ t.situaciones[e.situacion] }}</ap-chip-estado></ap-cabecera-de-pagina>
        <div role="status">@if (aviso(); as a) { <ap-alerta tono="ok">{{ a }}</ap-alerta> }</div>
        <div class="grilla">
          <div class="columna">
            <div class="tarjeta">
              <dl>
                <dt>{{ t.ficha.destinoVigente }}</dt><dd>{{ e.destinoVigente ?? t.ficha.sinDestino }}</dd>
                <dt>{{ t.ficha.vence }}</dt><dd>{{ vence() }}</dd>
                <dt>{{ t.ficha.sinApp }}</dt><dd>{{ e.sinApp === 'TIENDA' ? t.opcionesSinApp[1]!.texto : t.opcionesSinApp[0]!.texto }}</dd>
              </dl>
              @if (puedeGestionar) {
                <div class="acciones">
                  <ap-boton variante="primario" icono="enlace" (pulsado)="dialogo().abrir('destino')">{{ t.ficha.cambiarDestino }}</ap-boton>
                  <ap-boton icono="editar" (pulsado)="dialogo().abrir('datos')">{{ t.ficha.editar }}</ap-boton>
                  @if (e.situacion === 'PAUSADO') { <ap-boton icono="reproducir" [cargando]="reanudando()" (pulsado)="reanudar(e)">{{ t.ficha.reanudar }}</ap-boton> }
                  @else if (e.destinoVigente) { <ap-boton icono="pausa" (pulsado)="dialogo().abrir('pausa')">{{ t.ficha.pausar }}</ap-boton> }
                </div>
                <ap-error-de-envio [error]="errorAlReanudar()" />
              }
            </div>
            @if (e.propuestaPendiente; as p) { <ap-aprobacion-de-destino class="tarjeta" [enlace]="e" [propuesta]="p" (decidido)="poner($event, t.ficha.guardado)" /> }
            <ap-aperturas-por-dia class="tarjeta" recurso="enlaces" [id]="e.enlaceId" />
            <ap-historial-de-enlace class="tarjeta" [enlaceId]="e.enlaceId" [version]="e.version" />
          </div>
          <ap-tarjeta-de-qr class="tarjeta" [enlace]="e" />
        </div>
        <ap-dialogo-de-cambio [enlace]="e" (guardado)="alGuardar($event)" />
      } @else { <ap-esqueleto forma="filas" [lineas]="6" etiqueta="Cargando el enlace" /> }
    </section>
  `,
  styles: `
    .pantalla, .columna { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); min-width: 0; align-content: start; }
    .volver { color: var(--brand-texto); font: var(--t-cuerpo-fuerte); text-decoration: none; min-height: var(--area-tactil); display: inline-flex; align-items: center; justify-self: start; }
    .volver:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
    .grilla { display: grid; gap: var(--s4); grid-template-columns: repeat(auto-fit, minmax(min(100%, 22rem), 1fr)); align-items: start; }
    .tarjeta { display: grid; grid-template-columns: minmax(0, 1fr); --boton-texto-ajuste: normal; gap: var(--s3); padding: var(--s5); border: var(--borde-fino) solid var(--border); border-radius: var(--r-lg); background: var(--surface); min-width: 0; }
    dl { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s1); margin: 0; }
    dt { color: var(--text-2); font: var(--t-cuerpo-chico); }
    dd { margin: 0 0 var(--s2); overflow-wrap: anywhere; }
    .acciones { display: flex; flex-wrap: wrap; gap: var(--s2); }
  `,
})
export class FichaDeEnlace {
  private readonly acciones = accionesDeEnlace()
  protected readonly t = t
  protected readonly tonos = TONO_DE_SITUACION
  protected readonly puedeGestionar = inject(Sesion).puede('ENLACES_GESTIONAR')
  /** De la ruta (`withComponentInputBinding`). */
  readonly enlaceId = input.required<string>()
  protected readonly recurso = recursoDeEnlace(() => this.enlaceId())
  protected readonly dialogo = viewChild.required(DialogoDeCambio)
  protected readonly enlace = computed(() => (this.recurso.hasValue() ? this.recurso.value() : undefined))
  protected readonly error = computed(() => (this.recurso.error() ? traducirError(this.recurso.error()) : null))
  protected readonly vence = computed(() => {
    const dia = ultimoDia(this.enlace()?.venceEn)
    return dia ? formatearDia(dia) : t.ficha.noVence
  })
  protected readonly aviso = signal('')
  protected readonly reanudando = signal(false)
  protected readonly errorAlReanudar = signal<ErrorTraducido | null>(null)

  /** Lo que devolvió el servidor es el estado nuevo: se muestra sin volver a pedir. */
  protected poner(enlace: Enlace, aviso: string): void {
    this.recurso.set(enlace)
    this.aviso.set(aviso)
  }

  protected alGuardar({ enlace, cambio }: { enlace: Enlace; cambio: Cambio }): void {
    const quedoPendiente = cambio === 'destino' && !!enlace.propuestaPendiente
    this.poner(enlace, cambio !== 'destino' ? t.ficha.guardado : quedoPendiente ? t.ficha.destinoPendiente : t.ficha.destinoPublicado)
  }

  protected async reanudar(e: Enlace): Promise<void> {
    if (this.reanudando()) return
    this.reanudando.set(true)
    this.errorAlReanudar.set(null)
    try {
      this.poner(await this.acciones.cambiarEstado(e.enlaceId, { estado: Estado.Activo, version: e.version }), t.ficha.guardado)
    } catch (fallo) {
      this.errorAlReanudar.set(traducirError(fallo))
    } finally {
      this.reanudando.set(false)
    }
  }
}

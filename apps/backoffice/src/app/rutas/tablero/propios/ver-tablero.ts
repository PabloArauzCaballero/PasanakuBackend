import { ChangeDetectionStrategy, Component, computed, effect, inject, input, signal } from '@angular/core'
import { Router, RouterLink } from '@angular/router'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { DialogoDeConfirmacion } from '@aportaya/ui/dialogo-de-confirmacion/dialogo-de-confirmacion'
import { ErrorDeEnvio, type ErrorParaVista } from '@aportaya/ui/error-de-envio/error-de-envio'
import { EstadoDePantalla } from '@aportaya/ui/estado-de-pantalla/estado-de-pantalla'
import type { SalidaTablero, Tablero } from 'clientes/angular/auditoria'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { Sesion } from '../../../nucleo/sesion'
import { CampoDePeriodo } from '../campo-de-periodo'
import { periodoCerrado, recursoTablero, tarjetas } from '../dominio/indicadores'
import { periodoAnterior } from '../dominio/para-mirar-primero'
import { GrupoDeIndicadores } from '../grupo-de-indicadores'
import { ParaMirarPrimero } from '../para-mirar-primero'
import { comoSeArmo, GRANULARIDAD, nombreDe } from './armado'
import { CompartirTablero } from './compartir-tablero'
import { errorParaVista, recursoTableroPropio, TablerosPropios } from '../dominio/tableros-propios'
import { textosTablero } from '../textos'
import { textosPropios } from './textos'

/**
 * CU-240 · un tablero armado, propio o compartido. El armado viene de un lado y los números de `GET /indicadores`, como en los demás:
 * cada persona los ve con SUS permisos, no con los de quien lo armó.
 */
@Component({
  selector: 'ap-ver-tablero',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Boton, CabeceraDePagina, CampoDePeriodo, CompartirTablero, DialogoDeConfirmacion, ErrorDeEnvio, EstadoDePantalla, GrupoDeIndicadores, ParaMirarPrimero, RouterLink],
  template: `
    <section class="pantalla">
      <a class="volver" routerLink="/tablero/mios">{{ t.volver }}</a>
      <ap-estado-de-pantalla [recurso]="tablero" [mensajeVacio]="t.vacio" [explicacionVacio]="t.explicacionVacio" [etiquetaDeCarga]="t.cargando" (reintentar)="tablero.reload()">
        @if (tablero.hasValue()) {
          @let b = tablero.value();
          <div class="contenido">
            <ap-cabecera-de-pagina [titulo]="b.nombre" [eyebrow]="b.propio ? 'Mis tableros' : compartido" />
            <div class="barra">
              <ap-campo-de-periodo [granularidad]="granularidad()" [valor]="periodo()" [maximo]="maximo()" (elegido)="elegido.set($event)" />
              <div class="acciones">
                @if (b.propio) {
                  <ap-boton icono="editar" (pulsado)="ir('/tablero/mios/' + b.id + '/editar')">{{ t.editar }}</ap-boton>
                  @if (puedeCompartir()) { <ap-boton icono="grupo" (pulsado)="compartiendo.set(true)">{{ t.compartir }}</ap-boton> }
                } @else if (puedeCompartir()) {
                  <ap-boton icono="persona" (pulsado)="tomando.set(true)">{{ t.tomar }}</ap-boton>
                }
                <ap-boton icono="copiar" [cargando]="ocupado()" [deshabilitado]="ocupado()" (pulsado)="copiar(b)">{{ t.copiar }}</ap-boton>
                @if (b.propio) { <ap-boton variante="fantasma" icono="eliminar" (pulsado)="borrando.set(true)">{{ t.borrar }}</ap-boton> }
              </div>
            </div>
            @if (!b.propio) { <p class="de-otra">{{ t.deOtra }}</p> }
            <ap-error-de-envio [error]="error()" />
            <ap-estado-de-pantalla [recurso]="valores" [vacio]="sinValores" [mensajeVacio]="t.vacio" [explicacionVacio]="t.explicacionVacio" [etiquetaDeCarga]="t.cargandoValores" [accionVacio]="verAnterior" (actuarEnVacio)="elegido.set(anterior())" (reintentar)="valores.reload()">
              <ap-para-mirar-primero class="primero" [tarjetas]="enOrden()" />
              <ap-grupo-de-indicadores [nombre]="t.grupo" [tarjetas]="enOrden()" />
            </ap-estado-de-pantalla>
          </div>
          @if (b.propio) {
            @if (puedeCompartir()) {
              <ap-compartir-tablero [tablero]="b" [(abierto)]="compartiendo" (guardado)="tablero.set($event)" (copiado)="ir('/tablero/mios/' + $event.id)" />
            }
            <ap-dialogo-de-confirmacion [titulo]="t.confirmarBorrar.titulo" [descripcion]="t.confirmarBorrar.descripcion" [textoDeConfirmar]="t.borrar" [destructivo]="true" [cargando]="ocupado()" [(abierto)]="borrando" (confirmar)="borrar(b)" />
          } @else if (puedeCompartir()) {
            <ap-dialogo-de-confirmacion [titulo]="t.confirmarTomar.titulo" [descripcion]="t.confirmarTomar.descripcion" [textoDeConfirmar]="t.tomar" [cargando]="ocupado()" [(abierto)]="tomando" (confirmar)="tomar(b)" />
          }
        }
      </ap-estado-de-pantalla>
    </section>
  `,
  styles: `
    .pantalla, .contenido { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s5); }
    .volver { justify-self: start; display: inline-flex; align-items: center; min-height: var(--area-tactil); color: var(--text-2); }
    .volver:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
    .primero:not(:empty) { display: block; margin-bottom: var(--s5); }
    .de-otra { margin: 0; color: var(--text-2); }
    .barra { display: flex; flex-wrap: wrap; align-items: end; justify-content: space-between; gap: var(--s4); }
    .acciones { display: flex; flex-wrap: wrap; gap: var(--s2); }
  `,
})
export class VerTablero {
  readonly id = input.required<string>()
  protected readonly t = textosPropios.ver
  protected readonly compartido = textosPropios.mios.compartido
  private readonly hoy = new Date()
  private readonly router = inject(Router)
  private readonly remoto = inject(TablerosPropios)
  private readonly intento = crypto.randomUUID()
  private readonly sesion = inject(Sesion)
  /** Oculta, no protege: el servidor vuelve a pedir el permiso. */
  protected readonly puedeCompartir = computed(() => this.sesion.puede('TABLERO_COMPARTIR'))

  protected readonly tablero = recursoTableroPropio(this.id)
  private readonly armado = computed(() => (this.tablero.hasValue() ? this.tablero.value() : undefined))
  protected readonly granularidad = computed(() => GRANULARIDAD[this.armado()?.granularidad ?? 'MES'])
  protected readonly maximo = computed(() => periodoCerrado(this.hoy, this.granularidad()))
  protected readonly elegido = signal<string | undefined>(undefined)
  protected readonly periodo = computed(() => this.elegido() ?? this.maximo())
  protected readonly anterior = computed(() => periodoAnterior(this.periodo()))
  protected readonly verAnterior = textosTablero.porRol.verAnterior
  protected readonly valores = recursoTablero(this.periodo)
  protected readonly sinValores = (s: SalidaTablero) => s.indicadores.length === 0 && !s.sinValor?.length

  protected readonly enOrden = computed(() => {
    const b = this.armado()
    if (!b) return []
    const esperados = b.tarjetas.filter((t) => !t.sinPermiso).map((t) => ({ codigo: t.codigo, nombre: nombreDe(t.codigo), grupo: this.t.grupo }))
    return comoSeArmo(b, tarjetas(this.valores.hasValue() ? this.valores.value() : undefined, esperados), this.t.grupo)
  })

  protected readonly compartiendo = signal(false)
  protected readonly borrando = signal(false)
  protected readonly tomando = signal(false)
  protected readonly ocupado = signal(false)
  protected readonly error = signal<ErrorParaVista | null>(null)

  constructor() {
    const explicador = inject(ExplicadorDeVista)
    effect(() => explicador.fijar(this.armado()?.nombre ?? textosPropios.mios.proposito))
  }

  protected ir(ruta: string): void {
    void this.router.navigateByUrl(ruta)
  }

  protected copiar(b: Tablero): Promise<void> {
    return this.hacer(async () => {
      const copia = await this.remoto.copiar(b, `${this.intento}-${b.id}`)
      await this.router.navigateByUrl(`/tablero/mios/${copia.id}/editar`)
    })
  }

  protected borrar(b: Tablero): Promise<void> {
    return this.hacer(async () => {
      await this.remoto.borrar(b)
      await this.router.navigateByUrl('/tablero/mios')
    })
  }

  protected tomar(b: Tablero): Promise<void> {
    return this.hacer(async () => this.tablero.set(await this.remoto.tomar(b)))
  }

  private async hacer(que: () => Promise<void>): Promise<void> {
    if (this.ocupado()) return
    this.ocupado.set(true)
    this.error.set(null)
    try {
      await que()
    } catch (e) {
      this.error.set(errorParaVista(e))
    } finally {
      this.ocupado.set(false)
      this.borrando.set(false)
      this.tomando.set(false)
    }
  }
}

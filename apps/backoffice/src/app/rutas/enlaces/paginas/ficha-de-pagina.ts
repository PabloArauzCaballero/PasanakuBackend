import { ChangeDetectionStrategy, Component, computed, inject, input, linkedSignal, signal } from '@angular/core'
import { RouterLink } from '@angular/router'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { Campo } from '@aportaya/ui/campo/campo'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import { Esqueleto } from '@aportaya/ui/esqueleto/esqueleto'
import { EstadoDeError } from '@aportaya/ui/estado-de-error/estado-de-error'
import { EstadoVacio } from '@aportaya/ui/estado-vacio/estado-vacio'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { Sesion } from '../../../nucleo/sesion'
import { traducirError } from '../../publicidad/dominio/lotes-por-cursor'
import { AperturasPorDia } from '../aperturas-por-dia'
import { accionesDePagina, recursoDePagina, type PaginaPublicable } from '../dominio/cu186-paginas'
import { textosEnlaces } from '../textos'
import { AprobacionDeVersion } from './aprobacion-de-version'
import { EditorDeBloques } from './editor-de-bloques'
import { textosPaginas } from './textos-de-paginas'
import { VersionesDePagina } from './versiones-de-pagina'
import { BloquesDePaginaVista } from '@aportaya/ui/bloques-de-pagina/bloques-de-pagina-vista'

const t = textosPaginas

/** CU-186 · Una página: borrador con vista previa, publicar, aprobar, versiones y aperturas. */
@Component({
  selector: 'ap-ficha-de-pagina',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, AperturasPorDia, AprobacionDeVersion, Boton, CabeceraDePagina, Campo, EditorDeBloques, ErrorDeEnvio, Esqueleto, EstadoDeError, EstadoVacio, RouterLink, VersionesDePagina, BloquesDePaginaVista],
  template: `
    <section class="pantalla">
      <a class="volver" routerLink="/enlaces/paginas">← {{ t.volver }}</a>
      @if (error(); as e) {
        @if (e.estado === 404 || e.estado === 400) { <ap-estado-vacio [titulo]="t.noExiste" [explicacion]="t.explicacionNoExiste" icono="sinResultados" /> }
        @else { <ap-estado-de-error [mensaje]="e.mensaje" [trazaId]="e.trazaId" (reintentar)="recurso.reload()" /> }
      } @else if (pagina(); as p) {
        <ap-cabecera-de-pagina eyebrow="Página de enlaces" [titulo]="p.nombre" />
        <p class="direccion">@if (p.urlPublica) { {{ t.direccion }}: {{ p.urlPublica }} } @else { {{ t.sinDominio }} }</p>
        <div role="status">@if (aviso(); as a) { <ap-alerta tono="ok">{{ a }}</ap-alerta> }</div>
        <div class="grilla">
          <div class="columna">
            @if (puedeGestionar) {
              <div class="tarjeta">
                <ap-campo [etiqueta]="t.nombre" [ayuda]="t.ayudaNombre" [(valor)]="nombre" [error]="nombre().trim().length < 3 ? t.nombreCorto : undefined" />
                <ap-editor-de-bloques [(bloques)]="bloques" [errorEn]="errorDeBloque()" />
                <div class="acciones">
                  <ap-boton [cargando]="enviando() === 'guardar'" [deshabilitado]="!sucio()" (pulsado)="guardar(p)">{{ t.guardar }}</ap-boton>
                  <ap-boton variante="primario" [cargando]="enviando() === 'publicar'" [deshabilitado]="sucio() || !bloques().length" (pulsado)="publicar(p)">{{ t.publicar }}</ap-boton>
                </div>
                @if (sucio()) { <p class="nota">{{ t.sinGuardar }}</p> }
                <ap-error-de-envio [error]="rechazo()" />
              </div>
            } @else { <p>{{ t.soloLectura }}</p> }
            @if (p.pendiente; as v) { <ap-aprobacion-de-version class="tarjeta" [paginaId]="p.paginaId" [version]="v" (decidido)="poner($event, t.publicado)" /> }
            <ap-versiones-de-pagina class="tarjeta" [paginaId]="p.paginaId" [version]="p.version" [puedeRestaurar]="puedeGestionar" (restaurada)="poner($event, t.guardado)" />
          </div>
          <div class="columna">
            <div class="tarjeta"><h2>{{ t.vistaPrevia }}</h2><ap-bloques-de-pagina-vista [bloques]="bloques()" /></div>
            <ap-aperturas-por-dia class="tarjeta" recurso="paginas-de-enlaces" [id]="p.paginaId" />
          </div>
        </div>
      } @else { <ap-esqueleto forma="filas" [lineas]="6" etiqueta="Cargando la página" /> }
    </section>
  `,
  styles: `
    .pantalla, .columna { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); min-width: 0; align-content: start; }
    .volver { color: var(--brand-texto); font: var(--t-cuerpo-fuerte); text-decoration: none; min-height: var(--area-tactil); display: inline-flex; align-items: center; justify-self: start; }
    .volver:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
    .grilla { display: grid; gap: var(--s4); grid-template-columns: repeat(auto-fit, minmax(min(100%, 22rem), 1fr)); align-items: start; }
    .tarjeta { display: grid; grid-template-columns: minmax(0, 1fr); --boton-texto-ajuste: normal; gap: var(--s3); padding: var(--s5); border: var(--borde-fino) solid var(--border); border-radius: var(--r-lg); background: var(--surface); min-width: 0; }
    .direccion, .nota { margin: 0; color: var(--text-2); overflow-wrap: anywhere; }
    h2 { margin: 0; font: var(--t-cuerpo-fuerte); }
    .acciones { display: flex; flex-wrap: wrap; gap: var(--s2); }
  `,
})
export class FichaDePagina {
  private readonly acciones = accionesDePagina()
  protected readonly t = t
  protected readonly puedeGestionar = inject(Sesion).puede('ENLACES_GESTIONAR')
  /** De la ruta (`withComponentInputBinding`). */
  readonly paginaId = input.required<string>()
  protected readonly recurso = recursoDePagina(() => this.paginaId())
  protected readonly pagina = computed(() => (this.recurso.hasValue() ? this.recurso.value() : undefined))
  protected readonly error = computed(() => (this.recurso.error() ? traducirError(this.recurso.error()) : null))
  protected readonly nombre = linkedSignal(() => this.pagina()?.nombre ?? '')
  protected readonly bloques = linkedSignal(() => this.pagina()?.borrador ?? [])
  protected readonly sucio = computed(() => {
    const p = this.pagina()
    return !!p && JSON.stringify([this.nombre(), this.bloques()]) !== JSON.stringify([p.nombre, p.borrador])
  })
  protected readonly aviso = signal('')
  protected readonly enviando = signal<'' | 'guardar' | 'publicar'>('')
  protected readonly rechazo = signal<ErrorTraducido | null>(null)
  protected readonly errorDeBloque = signal<{ posicion: number; mensaje: string } | null>(null)

  protected poner(pagina: PaginaPublicable, aviso: string): void {
    this.recurso.set(pagina)
    this.aviso.set(aviso)
  }

  protected guardar(p: PaginaPublicable): Promise<void> {
    if (this.nombre().trim().length < 3) return Promise.resolve()
    return this.enviar('guardar', async () => this.poner(await this.acciones.guardar(p.paginaId, this.nombre().trim(), this.bloques(), p.version), t.guardado))
  }

  protected publicar(p: PaginaPublicable): Promise<void> {
    return this.enviar('publicar', async () => {
      const nueva = await this.acciones.publicar(p.paginaId, p.version)
      this.poner(nueva, nueva.pendiente ? t.pendiente : t.publicado)
    })
  }

  /** Un bloque rechazado se marca en su lugar; lo demás sale abajo. Lo escrito no se pierde. */
  private async enviar(cual: 'guardar' | 'publicar', accion: () => Promise<void>): Promise<void> {
    if (this.enviando()) return
    this.enviando.set(cual)
    this.aviso.set('')
    this.rechazo.set(null)
    this.errorDeBloque.set(null)
    try {
      await accion()
    } catch (e) {
      const traducido = traducirError(e)
      const { posicion } = traducido
      if (traducido.codigo === 'AP-CU186-01' && posicion !== undefined) {
        const mensaje = (traducido.razon && textosEnlaces.razones[traducido.razon]) || traducido.mensaje
        this.errorDeBloque.set({ posicion, mensaje })
      }
      this.rechazo.set(traducido)
    } finally {
      this.enviando.set('')
    }
  }
}

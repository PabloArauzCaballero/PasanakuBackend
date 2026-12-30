import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core'
import { firstValueFrom } from 'rxjs'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import type { ErrorTraducido } from '../../../nucleo/errores'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { crearDeclaracion } from '../../operacion/retiros/dominio/cu149-liberar-retiros'
import { accionesDePermiso } from './dominio/permiso-de-devolucion'
import { textosPermiso } from './textos'

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i
const T = textosPermiso

/** CU-14 · R-BIL-64 · pedir o aprobar el permiso de una sola devolución. Los datos escritos se conservan si falla. */
@Component({
  selector: 'ap-pantalla-de-permiso-de-devolucion',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, CabeceraDePagina],
  template: `
    <section class="pantalla">
      <ap-cabecera-de-pagina eyebrow="Cumplimiento" [titulo]="t.titulo" [descripcion]="t.proposito" />
      @if (hecho()) { <ap-alerta tono="ok" role="status">{{ hecho() }}</ap-alerta> }
      @if (error()) { <ap-alerta tono="error" role="alert">{{ error() }}</ap-alerta> }
      @if (faltaDeclarar()) { <ap-boton variante="fantasma" [cargando]="enviando()" (pulsado)="declarar()">{{ t.declarar }}</ap-boton> }
      <form (submit)="$event.preventDefault()">
        <label for="solicitud">{{ t.solicitud }}</label>
        <input id="solicitud" autocomplete="off" [value]="solicitud()" [attr.aria-invalid]="solicitudMal() || null" aria-describedby="ayuda-solicitud" (input)="solicitud.set($any($event.target).value.trim())" />
        <p id="ayuda-solicitud" class="ayuda">{{ solicitudMal() ? t.solicitudInvalida : t.ayudaSolicitud }}</p>
        <label for="motivo">{{ t.motivo }}</label>
        <textarea id="motivo" rows="3" maxlength="300" [value]="motivo()" [attr.aria-invalid]="motivoMal() || null" aria-describedby="ayuda-motivo" (input)="motivo.set($any($event.target).value)"></textarea>
        <p id="ayuda-motivo" class="ayuda">{{ motivoMal() ? t.motivoCorto : t.ayudaMotivo }}</p>
        <div class="acciones">
          <ap-boton variante="primario" [cargando]="enviando()" (pulsado)="pedir()">{{ t.pedir }}</ap-boton>
          <ap-boton variante="fantasma" [cargando]="enviando()" (pulsado)="aprobar()">{{ t.aprobar }}</ap-boton>
        </div>
      </form>
    </section>
  `,
  styles: `
    .pantalla { display: grid; gap: var(--s5); max-width: 40rem; }
    form { display: grid; gap: var(--s2); }
    input, textarea { width: 100%; min-height: var(--area-tactil); padding: var(--s2) var(--s3); border: var(--borde-fino) solid var(--border); border-radius: var(--r-md); background: var(--surface); color: var(--text); font: inherit; }
    input:focus-visible, textarea:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
    .ayuda { margin: 0; color: var(--text-2); }
    .acciones { display: flex; flex-wrap: wrap; gap: var(--s3); margin-top: var(--s2); }
  `,
})
export class PantallaDePermisoDeDevolucion {
  private readonly acciones = accionesDePermiso()
  protected readonly t = T
  protected readonly solicitud = signal('')
  protected readonly motivo = signal('')
  protected readonly enviando = signal(false)
  protected readonly hecho = signal('')
  protected readonly error = signal('')
  /** El negocio por el que falta declarar que no se tiene relación (AP-CU11-29); vacío si no falta. */
  protected readonly faltaDeclarar = signal('')
  private readonly enviarDeclaracion = crearDeclaracion()
  private readonly intento = signal<'pedir' | 'aprobar' | null>(null)
  protected readonly solicitudMal = computed(() => this.intento() !== null && !UUID.test(this.solicitud()))
  protected readonly motivoMal = computed(() => this.intento() === 'pedir' && this.motivo().trim().length < 20)

  constructor() {
    inject(ExplicadorDeVista).fijar(T.proposito)
  }

  protected pedir(): Promise<void> {
    this.intento.set('pedir')
    return this.enviar(!this.motivoMal(), () => this.acciones.pedir(this.solicitud(), this.motivo().trim()))
  }

  protected aprobar(): Promise<void> {
    this.intento.set('aprobar')
    return this.enviar(true, () => this.acciones.aprobar(this.solicitud()))
  }

  protected async declarar(): Promise<void> {
    if (this.enviando()) return
    this.enviando.set(true)
    this.error.set('')
    try {
      await firstValueFrom(this.enviarDeclaracion(this.faltaDeclarar()))
      this.faltaDeclarar.set('')
      this.hecho.set(T.declarado)
    } catch {
      this.error.set(T.errores['generico']!)
    } finally {
      this.enviando.set(false)
    }
  }

  private async enviar(completo: boolean, accion: () => Promise<{ estado: keyof typeof T.hecho }>): Promise<void> {
    if (this.enviando() || this.solicitudMal() || !completo) return
    this.enviando.set(true)
    this.hecho.set('')
    this.error.set('')
    this.faltaDeclarar.set('')
    try {
      this.hecho.set(T.hecho[(await accion()).estado])
    } catch (e) {
      const rechazo = e as ErrorTraducido
      if (rechazo.codigo === 'AP-CU11-29') this.faltaDeclarar.set(rechazo.socioId ?? '')
      this.error.set(T.errores[rechazo.codigo ?? ''] ?? T.errores['generico']!)
    } finally {
      this.enviando.set(false)
    }
  }
}

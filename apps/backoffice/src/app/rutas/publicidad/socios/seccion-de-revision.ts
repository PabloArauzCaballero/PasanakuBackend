import { ChangeDetectionStrategy, Component, computed, input, output, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import { accionesDeExpediente } from './dominio/expedientes'
import { faltantesDe } from './dominio/pasos'
import { traducirRechazo, type Rechazo } from './dominio/rechazos'
import type { ExpedienteDeSocio } from './dominio/tipos'
import { textosSocios } from './textos'

const t = textosSocios.revision

/** CU-143 · «Terminé de cargar»: pasa el expediente a revisión (o lo devuelve, corregido, tras una observación). */
@Component({
  selector: 'ap-seccion-de-revision',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, ErrorDeEnvio],
  template: `
    @if (faltaCarga()) { <ap-alerta tono="aviso">{{ t.faltaCarga }}</ap-alerta> }
    @else {
      <p>{{ t.explicacion }}</p>
      <ap-error-de-envio [error]="rechazo()" />
      <ap-boton variante="primario" icono="enviar" [cargando]="enviando()" [deshabilitado]="enviando()" (pulsado)="enviar()">{{ t.enviar }}</ap-boton>
    }
  `,
  styles: `
    :host { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s3); }
    p { margin: 0; color: var(--text-2); }
    ap-boton { justify-self: start; }
  `,
})
export class SeccionDeRevision {
  readonly expediente = input.required<ExpedienteDeSocio>()
  /** El expediente como quedó; vacío si hay que volver a pedirlo. */
  readonly cambio = output<ExpedienteDeSocio | undefined>()

  private readonly acciones = accionesDeExpediente()
  protected readonly t = t
  protected readonly enviando = signal(false)
  protected readonly rechazo = signal<Rechazo | null>(null)
  protected readonly faltaCarga = computed(() => faltantesDe(this.expediente(), 'documentos').length + faltantesDe(this.expediente(), 'personas').length > 0)

  async enviar(): Promise<void> {
    if (this.enviando()) return
    this.enviando.set(true)
    this.rechazo.set(null)
    try {
      this.cambio.emit(await this.acciones.enviarARevision(this.expediente().socioId, this.expediente().version ?? 0))
    } catch (e) {
      const r = traducirRechazo(e)
      this.rechazo.set(r)
      if (r.estado === 409) this.cambio.emit(undefined)
    } finally {
      this.enviando.set(false)
    }
  }
}

import { ChangeDetectionStrategy, Component, computed, input, output, signal } from '@angular/core'
import { Boton } from '@aportaya/ui/boton/boton'
import { Campo } from '@aportaya/ui/campo/campo'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import { accionesDeExpediente } from './dominio/expedientes'
import { errorDe, errorGeneral, traducirRechazo, type Rechazo } from './dominio/rechazos'
import type { ExpedienteDeSocio } from './dominio/tipos'
import { textosSocios } from './textos'

const t = textosSocios.representante
const CORREO = /^[^\s@]+@[^\s@]+\.[^\s@]+$/

/**
 * CU-143 · El representante legal, por el correo de su cuenta (nadie conoce un identificador interno). El servidor consulta su
 * identidad: sin verificar, 409 AP-CU143-04 junto al campo; si nadie tiene ese correo, se dice qué tiene que hacer la persona.
 */
@Component({
  selector: 'ap-seccion-de-representante',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Boton, Campo, ChipEstado, ErrorDeEnvio],
  template: `
    <h2 class="titulo">{{ textos.ficha.representante }}</h2>
    @if (expediente().representanteLegal; as r) {
      <p class="fila"><strong>{{ r.nombre }}</strong><ap-chip-estado [tono]="r.kycAprobado ? 'ok' : 'aviso'">{{ r.kycAprobado ? textos.ficha.kycOk : textos.ficha.kycPendiente }}</ap-chip-estado></p>
    } @else { <p class="nota">{{ textos.ficha.sinRepresentante }}</p> }
    @if (editable()) {
      <form class="formulario" novalidate (submit)="$event.preventDefault(); designar()">
        <ap-campo [etiqueta]="t.correo" [ayuda]="t.ayuda" tipo="email" autocompletar="off" [(valor)]="correo" [error]="error()" />
        @if (expediente().cribado) { <p class="nota">{{ t.invalidaCribado }}</p> }
        <ap-error-de-envio [error]="general()" />
        <ap-boton tipo="submit" [variante]="expediente().representanteLegal ? 'secundario' : 'primario'" icono="persona" [cargando]="enviando()" [deshabilitado]="enviando()">{{ expediente().representanteLegal ? t.cambiar : t.designar }}</ap-boton>
      </form>
    }
  `,
  styles: `
    :host { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s3); }
    .titulo { font: var(--t-titulo-3); margin: 0; }
    .nota { color: var(--text-2); margin: 0; font: var(--t-cuerpo-chico); }
    .fila { display: flex; flex-wrap: wrap; align-items: center; gap: var(--s3); margin: 0; }
    .formulario { display: grid; gap: var(--s3); max-width: 36rem; justify-items: start; }
    ap-campo { width: 100%; }
  `,
})
export class SeccionDeRepresentante {
  readonly expediente = input.required<ExpedienteDeSocio>()
  readonly editable = input(true)
  /** El expediente como quedó; vacío si hay que volver a pedirlo. */
  readonly cambio = output<ExpedienteDeSocio | undefined>()

  private readonly acciones = accionesDeExpediente()
  protected readonly t = t
  protected readonly textos = textosSocios
  protected readonly correo = signal('')
  protected readonly intento = signal(false)
  protected readonly enviando = signal(false)
  protected readonly rechazo = signal<Rechazo | null>(null)
  protected readonly general = computed(() => errorGeneral(this.rechazo()))
  protected readonly error = computed(() =>
    this.intento() && !CORREO.test(this.correo().trim()) ? textosSocios.credenciales.correoInvalido : errorDe(this.rechazo(), 'representante'),
  )

  async designar(): Promise<void> {
    if (this.enviando()) return
    this.intento.set(true)
    if (!CORREO.test(this.correo().trim())) return
    this.enviando.set(true)
    this.rechazo.set(null)
    try {
      const e = await this.acciones.designarRepresentante(this.expediente().socioId, this.expediente().version ?? 0, this.correo().trim())
      this.correo.set('')
      this.intento.set(false)
      this.cambio.emit(e)
    } catch (x) {
      const r = traducirRechazo(x)
      this.rechazo.set(r.estado === 404 ? { ...r, mensaje: t.noExiste, campo: 'representante' } : r)
      if (r.codigo === 'AP-CU143-13') this.cambio.emit(undefined) // otra persona cambió algo: se trae lo último
    } finally {
      this.enviando.set(false)
    }
  }
}

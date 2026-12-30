import { ChangeDetectionStrategy, Component, input, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Boton } from '@aportaya/ui/boton/boton'
import { restitucionesDe, type ReclamoDeRestitucion } from '../dominio/cu245-restituciones'
import { errorLeido } from '../listado/paginas-por-numero'
import { textosRestituciones } from './textos'

const MOTIVO_MINIMO = 20

/** CU-245 · los reclamos de quien debe: se leen a pedido y los resuelve una vez alguien sin parte (lo exige el servidor). */
@Component({
  selector: 'ap-reclamos-de-la-restitucion',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, AreaDeTexto, Boton],
  template: `
    @if (avisos(); as lista) {
      @for (a of lista; track a.avisoId) {
        @if (a.estado; as estado) {
          <p><strong>{{ t.estados[estado] }}.</strong> {{ a.motivo }}</p>
          @if (estado === 'ABIERTO') {
            <ap-area-de-texto [etiqueta]="t.motivo" [maximo]="300" [(valor)]="motivo" [error]="falta() ? t.faltaMotivo : undefined" />
            <div class="acciones">
              <ap-boton variante="secundario" [deshabilitado]="enviando()" (pulsado)="resolver(a.avisoId, true)">{{ t.aceptar }}</ap-boton>
              <ap-boton variante="secundario" [deshabilitado]="enviando()" (pulsado)="resolver(a.avisoId, false)">{{ t.rechazar }}</ap-boton>
            </div>
          }
        }
      }
      @if (!hayReclamos(lista)) { <p>{{ t.ninguno }}</p> }
    } @else {
      <ap-boton variante="fantasma" [deshabilitado]="enviando()" (pulsado)="ver()">{{ t.ver }}</ap-boton>
    }
    @if (error(); as e) { <ap-alerta tono="error">{{ e }}</ap-alerta> }
  `,
  styles: `
    :host { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s3); }
    .acciones { display: flex; flex-wrap: wrap; gap: var(--s3); }
    p { margin: 0; overflow-wrap: anywhere; }
  `,
})
export class ReclamosDeLaRestitucion {
  readonly reversoId = input.required<string>()
  protected readonly t = textosRestituciones.reclamos
  private readonly servicio = restitucionesDe()
  protected readonly avisos = signal<readonly ReclamoDeRestitucion[] | null>(null)
  protected readonly motivo = signal('')
  protected readonly falta = signal(false)
  protected readonly enviando = signal(false)
  protected readonly error = signal('')

  protected readonly hayReclamos = (lista: readonly ReclamoDeRestitucion[]) => lista.some((a) => a.estado)

  protected ver(): Promise<void> {
    return this.hacer(async () => this.avisos.set(await this.servicio.reclamos(this.reversoId())))
  }

  protected async resolver(avisoId: string, aceptado: boolean): Promise<void> {
    this.falta.set(this.motivo().trim().length < MOTIVO_MINIMO)
    if (this.falta()) return
    await this.hacer(async () => {
      await this.servicio.resolverReclamo(avisoId, aceptado, this.motivo().trim())
      this.motivo.set('')
      this.avisos.set(await this.servicio.reclamos(this.reversoId()))
    })
  }

  /** Una cosa por vez; si falla, lo escrito se conserva. */
  private async hacer(acto: () => Promise<unknown>): Promise<void> {
    if (this.enviando()) return
    this.enviando.set(true)
    this.error.set('')
    try {
      await acto()
    } catch (e) {
      this.error.set(errorLeido(e).mensaje)
    } finally {
      this.enviando.set(false)
    }
  }
}

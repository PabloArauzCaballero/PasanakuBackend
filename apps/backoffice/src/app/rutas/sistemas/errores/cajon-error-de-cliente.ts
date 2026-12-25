import { ChangeDetectionStrategy, Component, computed, input, output, signal } from '@angular/core'
import { AreaDeTexto } from '@aportaya/ui/area-de-texto/area-de-texto'
import { Boton } from '@aportaya/ui/boton/boton'
import { CajonLateral } from '@aportaya/ui/cajon-lateral/cajon-lateral'
import { ErrorDeEnvio } from '@aportaya/ui/error-de-envio/error-de-envio'
import { Esqueleto } from '@aportaya/ui/esqueleto/esqueleto'
import { EstadoDeError as EstadoConError } from '@aportaya/ui/estado-de-error/estado-de-error'
import { formatearFecha } from '@aportaya/ui/fecha/fecha'
import { SeccionClaveValor, type ClaveValor } from '@aportaya/ui/seccion-clave-valor/seccion-clave-valor'
import type { EstadoDeErrorDeCliente } from 'clientes/angular/auditoria'
import { mensajeDeError } from '../compartido/carga'
import { atencionDeErrores, CAMBIOS, ESTADO, filaDeError, recursoFichaDeError, rechazoDeCambio, type EstadoDeError, type RechazoDeCambio } from '../dominio/errores-de-clientes'

/**
 * CU-190 · La ficha de un error agrupado y el cambio de su estado. El estado que la persona vio viaja como `desde`: si
 * mientras tanto lo movió otra o el error reapareció, se vuelve a leer y la nota escrita se conserva.
 */
@Component({
  selector: 'ap-cajon-error-de-cliente',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AreaDeTexto, Boton, CajonLateral, ErrorDeEnvio, Esqueleto, EstadoConError, SeccionClaveValor],
  template: `
    <ap-cajon-lateral titulo="Detalle del error" [abierto]="true" (abiertoChange)="!$event && cerrado.emit()">
      @if (ficha(); as f) {
        <div class="cuerpo">
          <ap-seccion-clave-valor titulo="Qué pasó" [items]="datos()" />
          <section aria-labelledby="versiones">
            <h3 id="versiones">Por versión</h3>
            @if (f.versiones.length) {
              <ul>
                @for (v of f.versiones; track v.version) { <li><code>{{ v.version }}</code> · {{ v.veces }} {{ v.veces === 1 ? 'vez' : 'veces' }} en {{ v.sesiones }} {{ v.sesiones === 1 ? 'sesión' : 'sesiones' }}</li> }
              </ul>
            } @else { <p>El detalle por versión ya venció. El total se conserva.</p> }
          </section>
          <section aria-labelledby="pasos">
            <h3 id="pasos">Dónde ocurrió en el código</h3>
            @if (f.pasos.length) { <pre tabindex="0" aria-labelledby="pasos">{{ f.pasos.join('\\n') }}</pre> } @else { <p>El cliente no mandó los pasos del código.</p> }
          </section>
          @if (f.trazas.length) { <ap-seccion-clave-valor titulo="Pedidos al servidor que fallaron" [items]="trazas()" /> }
          <ap-area-de-texto etiqueta="Nota" [(valor)]="nota" [maximo]="1000" [deshabilitado]="enviando()" ayuda="Qué viste o qué se hizo. Queda en la bitácora; no escribas datos de personas. Mínimo 5 caracteres." />
          <ap-error-de-envio [error]="rechazo()" />
        </div>
      } @else if (recurso.error()) {
        <ap-estado-de-error [mensaje]="fallo().mensaje" [trazaId]="fallo().trazaId" (reintentar)="recurso.reload()" />
      } @else { <ap-esqueleto etiqueta="Cargando el detalle del error" /> }
      @for (c of cambios(); track c.hacia) {
        <ap-boton acciones [variante]="c.hacia === 'RESUELTO' ? 'primario' : 'secundario'" [deshabilitado]="!valida() || enviando()" (pulsado)="cambiar(c.hacia)">{{ c.texto }}</ap-boton>
      }
    </ap-cajon-lateral>
  `,
  styles: `
    .cuerpo { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); }
    h3 { margin: 0 0 var(--s2); font: var(--t-cuerpo-fuerte); }
    ul { display: grid; gap: var(--s1); margin: 0; padding: 0; list-style: none; }
    p, li { margin: 0; font: var(--t-cuerpo-chico); color: var(--text-2); overflow-wrap: anywhere; }
    pre { margin: 0; padding: var(--s3); overflow-x: auto; border: var(--borde-fino) solid var(--border); border-radius: var(--r-md); background: var(--surface-2); font-family: var(--f-mono); font-size: 0.8em; }
    pre:focus-visible { outline: var(--borde-foco) solid var(--g300); outline-offset: var(--borde-desfase); }
  `,
})
export class CajonErrorDeCliente {
  readonly errorId = input.required<string>()
  readonly cerrado = output<void>()
  readonly cambiado = output<void>()

  protected readonly recurso = recursoFichaDeError(this.errorId)
  protected readonly ficha = computed(() => (this.recurso.hasValue() ? this.recurso.value() : undefined))
  protected readonly fallo = computed(() => mensajeDeError(this.recurso.error()))
  protected readonly nota = signal('')
  protected readonly enviando = signal(false)
  protected readonly rechazo = signal<RechazoDeCambio | null>(null)
  protected readonly valida = computed(() => this.nota().trim().length >= 5)
  protected readonly cambios = computed(() => CAMBIOS[this.ficha()?.error.estado as EstadoDeError] ?? [])
  protected readonly datos = computed<readonly ClaveValor[]>(() => {
    const f = this.ficha()
    if (!f) return []
    const fila = filaDeError(f.error)
    return [
      { etiqueta: 'Estado', valor: ESTADO[fila.estado].texto, tono: ESTADO[fila.estado].tono },
      { etiqueta: 'Error', valor: fila.tipo },
      { etiqueta: 'Pantalla', valor: fila.pantalla },
      { etiqueta: 'Dónde', valor: fila.superficie },
      { etiqueta: 'Veces', valor: fila.veces },
      { etiqueta: 'Sesiones', valor: fila.sesiones },
      { etiqueta: 'Primera vez', valor: formatearFecha(f.error.primeraVezEn) },
      { etiqueta: 'Última vez', valor: formatearFecha(f.error.ultimaVezEn) },
      ...(f.error.resueltoEn ? [{ etiqueta: 'Resuelto el', valor: formatearFecha(f.error.resueltoEn) }] : []),
    ]
  })
  protected readonly trazas = computed<readonly ClaveValor[]>(() => (this.ficha()?.trazas ?? []).map((t, i) => ({ etiqueta: `Pedido ${i + 1}`, valor: t, mono: true })))
  private readonly atencion = atencionDeErrores()

  async cambiar(hacia: EstadoDeError): Promise<void> {
    const f = this.ficha()
    if (!f || !this.valida() || this.enviando()) return
    this.enviando.set(true)
    this.rechazo.set(null)
    try {
      const nueva = await this.atencion.cambiar(this.errorId(), { desde: f.error.estado, hacia: hacia as EstadoDeErrorDeCliente, nota: this.nota().trim() })
      this.recurso.set(nueva)
      this.nota.set('')
      this.cambiado.emit()
    } catch (e) {
      const rechazo = rechazoDeCambio(e)
      this.rechazo.set(rechazo)
      if (rechazo.cambio) {
        this.recurso.reload()
        this.cambiado.emit()
      }
    } finally {
      this.enviando.set(false)
    }
  }
}

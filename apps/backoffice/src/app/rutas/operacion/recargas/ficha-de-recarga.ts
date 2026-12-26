import { ChangeDetectionStrategy, Component, effect, inject, input, untracked } from '@angular/core'
import { Router } from '@angular/router'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import { Monto } from '@aportaya/ui/monto/monto'
import { EnlaceAlLibro } from '../../../nucleo/enlace-al-libro'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { BusquedaDeRecarga, cuadreDelAsiento } from './dominio/cu10-recargas'
import { textosRecargas } from './textos'

/** El estado nunca viaja solo por color (95.4.6): el chip lleva el texto y el tono lo refuerza. */
const tonoDe = (estado: string): 'ok' | 'aviso' | 'error' | 'neutro' =>
  estado === 'ACREDITADA' ? 'ok' : estado === 'PENDIENTE' ? 'aviso' : estado === 'RECHAZADA' ? 'error' : 'neutro'

/**
 * CU-10 · la ficha de una recarga para operación (`verRecargaParaOperacion`, exige `RECARGA_VER`). Solo lectura. Resuelve
 * los estados de una vista que depende de la red: cargando, con datos, la orden no existe, sin acceso y error. Con
 * asiento, muestra sus líneas tal como están en el mayor y la marca «balanceado» (o avisa del descuadre); que `debe = haber`
 * lo garantiza la base (restricción diferida), no esta pantalla.
 */
@Component({
  selector: 'ap-ficha-de-recarga',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, CabeceraDePagina, ChipEstado, EnlaceAlLibro, Fecha, Monto],
  template: `
    <section class="pantalla" aria-labelledby="titulo-ficha-recarga">
      <ap-cabecera-de-pagina id="titulo-ficha-recarga" eyebrow="Operación" [titulo]="t.titulo" [descripcion]="t.proposito">
        <ap-boton acciones variante="secundario" icono="flechaIzquierda" (pulsado)="volver()">{{ t.volver }}</ap-boton>
      </ap-cabecera-de-pagina>
      @switch (busqueda.estado()) {
        @case ('cargando') { <p class="tarjeta" role="status">{{ t.cargando }}</p> }
        @case ('noEsta') { <div class="tarjeta"><ap-alerta tono="aviso">{{ t.noEsta }} {{ t.noEstaAyuda }}</ap-alerta></div> }
        @case ('sinAcceso') { <div class="tarjeta"><ap-alerta tono="info">{{ t.sinAcceso }}</ap-alerta></div> }
        @case ('error') {
          <div class="tarjeta">
            <ap-alerta tono="error">
              {{ t.error }} {{ t.errorAyuda }}
              @if (busqueda.trazaId(); as traza) { <code>{{ traza }}</code> }
            </ap-alerta>
            <ap-boton variante="secundario" (pulsado)="cargar()">{{ t.reintentar }}</ap-boton>
          </div>
        }
        @case ('hallada') {
          @if (busqueda.vista(); as v) {
            <div class="cuerpo">
              <section class="tarjeta" [attr.aria-label]="t.orden">
                <h2>{{ t.orden }}</h2>
                <dl class="datos">
                  <dt>{{ c.ordenRecargaId }}</dt><dd><code>{{ v.orden.ordenRecargaId }}</code></dd>
                  <dt>{{ c.cuentaBilleteraId }}</dt><dd><code>{{ v.orden.cuentaBilleteraId }}</code></dd>
                  <dt>{{ c.estado }}</dt><dd><ap-chip-estado [tono]="tono(v.orden.estado)">{{ v.orden.estado }}</ap-chip-estado></dd>
                  <dt>{{ c.medio }}</dt><dd>{{ v.orden.medio }}</dd>
                  <dt>{{ c.bruto }}</dt><dd><ap-monto [monto]="v.orden.bruto.monto" [moneda]="v.orden.bruto.moneda" [etiqueta]="c.bruto" /></dd>
                  <dt>{{ c.acreditara }}</dt><dd><ap-monto [monto]="v.orden.acreditara.monto" [moneda]="v.orden.acreditara.moneda" [etiqueta]="c.acreditara" /></dd>
                  <dt>{{ c.solicitadaEn }}</dt><dd><ap-fecha [iso]="v.orden.solicitadaEn" /></dd>
                  <dt>{{ c.expiraEn }}</dt><dd><ap-fecha [iso]="v.orden.expiraEn" /></dd>
                  @if (v.orden.acreditadaEn) { <dt>{{ c.acreditadaEn }}</dt><dd><ap-fecha [iso]="v.orden.acreditadaEn" /></dd> }
                </dl>
              </section>
              <section class="tarjeta" [attr.aria-label]="t.asiento">
                <h2>{{ t.asiento }}</h2>
                @if (v.asientoContableId) {
                  <p class="enlace"><ap-chip-estado tono="ok">{{ t.asientoEnlazado }}</ap-chip-estado><code>{{ v.asientoContableId }}</code><ap-enlace-al-libro clase="RECARGA" [operacionId]="v.orden.ordenRecargaId" /></p>
                  @if (v.asiento; as a) {
                    @let cuadre = cuadreDe(a.lineas);
                    <table class="lineas">
                      <caption class="solo-lector">{{ t.asiento }}</caption>
                      <thead><tr><th scope="col">{{ t.lineas.cuenta }}</th><th scope="col">{{ t.lineas.debe }}</th><th scope="col">{{ t.lineas.haber }}</th></tr></thead>
                      <tbody>
                        @for (l of a.lineas; track $index) {
                          <tr>
                            <th scope="row"><code>{{ l.cuenta }}</code></th>
                            <td><ap-monto [monto]="l.debe.monto" [moneda]="l.debe.moneda" [etiqueta]="t.lineas.debe" /></td>
                            <td><ap-monto [monto]="l.haber.monto" [moneda]="l.haber.moneda" [etiqueta]="t.lineas.haber" /></td>
                          </tr>
                        }
                      </tbody>
                    </table>
                    @if (cuadre.balanceado) {
                      <ap-chip-estado tono="ok">{{ t.balanceado }}</ap-chip-estado>
                    } @else {
                      <ap-alerta tono="error">{{ t.descuadrado }}</ap-alerta>
                    }
                  }
                } @else if (v.orden.estado === 'ACREDITADA') {
                  <ap-alerta tono="error">{{ t.asientoAusenteAcreditada }}</ap-alerta>
                } @else if (v.orden.estado === 'PENDIENTE') {
                  <p class="nota">{{ t.asientoAusentePendiente }}</p>
                } @else {
                  <p class="nota">{{ t.asientoAusenteCerrada }}</p>
                }
              </section>
              <section class="tarjeta" [attr.aria-label]="t.discrepancias">
                <h2>{{ t.discrepancias }}</h2>
                @if (v.discrepancias.length === 0) {
                  <p class="nota">{{ t.sinDiscrepancias }}</p>
                } @else {
                  <p class="nota">{{ t.discrepanciasAyuda }}</p>
                  <ul class="discrepancias">
                    @for (d of v.discrepancias; track $index) {
                      <li><strong>{{ tipoLlano(d.tipo) }}</strong><span>{{ t.detectadaEl }} <ap-fecha [iso]="d.detectadaEn" /></span></li>
                    }
                  </ul>
                }
              </section>
            </div>
          }
        }
      }
    </section>
  `,
  styles: `
    .pantalla { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s5); min-width: 0; }
    .cuerpo { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(100%, 22rem), 1fr)); gap: var(--s4); align-items: start; }
    .tarjeta { display: flex; flex-direction: column; gap: var(--s3); min-width: 0; padding: var(--s4); background: var(--surface); border: var(--borde-fino) solid var(--border); border-radius: var(--r-lg); }
    h2 { margin: 0; font: var(--t-titulo-chico); }
    .datos { display: grid; grid-template-columns: auto minmax(0, 1fr); gap: var(--s2) var(--s3); margin: 0; }
    dt { color: var(--text-2); }
    dd { margin: 0; text-align: right; overflow-wrap: anywhere; }
    code { font: var(--t-cuerpo-chico); font-family: var(--mono); overflow-wrap: anywhere; }
    .enlace { display: flex; flex-wrap: wrap; align-items: center; gap: var(--s2); margin: 0; }
    .lineas { width: 100%; border-collapse: collapse; }
    .lineas th, .lineas td { padding: var(--s2); text-align: right; border-bottom: var(--borde-fino) solid var(--border); }
    .lineas th[scope='col']:first-child, .lineas th[scope='row'] { text-align: left; font-weight: inherit; }
    .solo-lector { position: absolute; clip-path: inset(50%); overflow: hidden; white-space: nowrap; }
    .nota { margin: 0; color: var(--text-2); font: var(--t-cuerpo-chico); }
    .discrepancias { display: flex; flex-direction: column; gap: var(--s3); margin: 0; padding: 0; list-style: none; }
    .discrepancias li { display: flex; flex-direction: column; gap: var(--s1); }
    .discrepancias span { color: var(--text-2); font: var(--t-cuerpo-chico); }
  `,
})
export class FichaDeRecarga {
  protected readonly t = textosRecargas.ficha
  protected readonly c = textosRecargas.ficha.campos
  protected readonly tono = tonoDe
  protected readonly cuadreDe = cuadreDelAsiento
  protected readonly busqueda = new BusquedaDeRecarga()
  private readonly router = inject(Router)
  /** `recargas/:ordenId` (fila de la bandeja o enlace profundo): la orden llega fijada por la ruta. */
  readonly ordenId = input.required<string>()

  constructor() {
    inject(ExplicadorDeVista).fijar(this.t.proposito)
    // Solo `ordenId` dispara: la búsqueda escribe señales propias y no debe re-disparar el efecto.
    effect(() => {
      const id = this.ordenId()
      untracked(() => void this.busqueda.buscar(id))
    })
  }

  protected cargar(): void {
    void this.busqueda.buscar(this.ordenId())
  }

  protected volver(): void {
    void this.router.navigateByUrl('/operacion/recargas')
  }

  protected tipoLlano(tipo: string): string {
    return (this.t.tipos as Record<string, string>)[tipo] ?? this.t.tipoDesconocido
  }
}

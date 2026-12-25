import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { EstadoDePantalla } from '@aportaya/ui/estado-de-pantalla/estado-de-pantalla'
import { Monto } from '@aportaya/ui/monto/monto'
import { recursoDeVistaPrevia, type VistaPreviaDeDisolucion } from './dominio/grupos-trabados'
import { textosGruposTrabados } from './textos'

const t = textosGruposTrabados.previa

/** CU-67 · cuánto recibiría o debería cada integrante. En móvil cada fila es una tarjeta: no se pierde ninguna cifra. */
@Component({
  selector: 'ap-vista-previa-de-disolucion',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, EstadoDePantalla, Monto],
  template: `
    <h3>{{ t.titulo }}</h3>
    <p class="nota">{{ t.aviso }}</p>
    <ap-estado-de-pantalla [recurso]="previa" [vacio]="nada" mensajeVacio="Este grupo no tiene integrantes que liquidar" explicacionVacio="Nadie aportó ni recibió nada todavía. Volvé a mirarlo cuando empiece a juntar aportes." [etiquetaDeCarga]="t.cargando" (reintentar)="previa.reload()">
      @if (previa.hasValue() && previa.value(); as p) {
        <div class="cuerpo">
          <ap-alerta [tono]="p.alcanzaConLoQueHay ? 'ok' : 'aviso'">{{ veredicto() }}</ap-alerta>
          @if (debe(p.diferencia.monto)) { <ap-alerta tono="error">{{ p.diferencia.monto.startsWith('-') ? t.falta : t.sobra }}</ap-alerta> }
          <dl>
            <div><dt>{{ t.hay }}</dt><dd><ap-monto [monto]="p.masaARepartir.monto" [moneda]="p.masaARepartir.moneda" /></dd></div>
            <div><dt>{{ t.cobrar }}</dt><dd><ap-monto [monto]="p.totalACobrar.monto" [moneda]="p.totalACobrar.moneda" /></dd></div>
            <div><dt>{{ t.devolver }}</dt><dd><ap-monto [monto]="p.totalADevolver.monto" [moneda]="p.totalADevolver.moneda" /></dd></div>
            @if (debe(p.diferencia.monto)) { <div><dt>{{ t.diferencia }}</dt><dd><ap-monto [monto]="p.diferencia.monto" [moneda]="p.diferencia.moneda" /></dd></div> }
          </dl>
          <ul>
            @for (l of p.liquidaciones; track l.participanteId; let i = $index) {
              <li>
                <strong>{{ t.integrante }} {{ i + 1 }}</strong>
                <span><small>{{ t.aporto }}</small><ap-monto [monto]="l.aportado.monto" [moneda]="l.aportado.moneda" /></span>
                <span><small>{{ t.recibio }}</small><ap-monto [monto]="l.recibido.monto" [moneda]="l.recibido.moneda" /></span>
                @if (debe(l.aCobrarle.monto)) {
                  <span class="final"><small>{{ t.deberia }}</small><ap-monto [monto]="l.aCobrarle.monto" [moneda]="l.aCobrarle.moneda" /></span>
                } @else {
                  <span class="final"><small>{{ t.recibiria }}</small><ap-monto [monto]="l.aDevolver.monto" [moneda]="l.aDevolver.moneda" /></span>
                }
              </li>
            }
          </ul>
        </div>
      }
    </ap-estado-de-pantalla>
  `,
  styles: `
    :host { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s2); padding-top: var(--s3); border-top: var(--borde-fino) solid var(--border); }
    h3 { margin: 0; font: var(--t-cuerpo-fuerte); }
    .nota, small, dt { margin: 0; color: var(--text-2); font: var(--t-cuerpo-chico); }
    .cuerpo { display: grid; gap: var(--s3); }
    dl { display: flex; flex-wrap: wrap; gap: var(--s3) var(--s6); margin: 0; }
    dd { margin: 0; font: var(--t-cuerpo-fuerte); }
    ul { list-style: none; margin: 0; padding: 0; }
    li { display: grid; grid-template-columns: repeat(auto-fit, minmax(8rem, 1fr)); gap: var(--s2) var(--s4); align-items: end; padding: var(--s3) 0; border-top: var(--borde-fino) solid var(--border); }
    li span { display: grid; }
    .final { font-weight: 600; }
  `,
})
export class VistaPreviaDeLaDisolucion {
  readonly grupoId = input.required<string>()
  protected readonly t = t
  protected readonly previa = recursoDeVistaPrevia(this.grupoId)
  protected readonly veredicto = computed(() => {
    const p = this.previa.hasValue() ? this.previa.value() : undefined
    if (!p) return ''
    return !p.alcanza ? t.noAlcanza : p.alcanzaConLoQueHay ? t.alcanza : t.faltaCobrar
  })
  /** Con plata y sin nadie que figure se muestra la cifra: eso hay que mirarlo, no es un grupo vacío. */
  protected readonly nada = (p: VistaPreviaDeDisolucion): boolean => p.liquidaciones.length === 0 && !this.debe(p.masaARepartir.monto)
  /** «0.00» es cero: se mira el texto decimal, sin pasarlo a número. */
  protected readonly debe = (monto: string): boolean => /[1-9]/.test(monto)
}

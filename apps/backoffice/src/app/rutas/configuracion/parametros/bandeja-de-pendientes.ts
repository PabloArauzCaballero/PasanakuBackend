import { CabeceraDeSeccion } from '@aportaya/ui/cabecera-de-seccion/cabecera-de-seccion'
import { ChangeDetectionStrategy, Component, input, output } from '@angular/core'
import { NgTemplateOutlet } from '@angular/common'
import { Boton } from '@aportaya/ui/boton/boton'
import { EstadoVacio } from '@aportaya/ui/estado-vacio/estado-vacio'
import { Fecha } from '@aportaya/ui/fecha/fecha'
import type { VersionDeParametro } from '../dominio/cu132-parametros'
import type { PropuestaEnBandeja } from './flujo-de-cuatro-ojos'
import { textosCuatroOjos } from './textos-cuatro-ojos'

/**
 * L10 · «Pendientes de mi aprobación»: lo que otra persona propuso y yo puedo revisar, y aparte lo mío, que espera a
 * otra persona. Presentacional: recibe la partición ya hecha y emite la intención; quien decide es el servidor.
 */
@Component({
  selector: 'ap-bandeja-de-pendientes',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [CabeceraDeSeccion, Boton, EstadoVacio, Fecha, NgTemplateOutlet],
  template: `
    <section class="bandeja" aria-labelledby="bandeja-titulo">
      <ap-cabecera-de-seccion idTitulo="bandeja-titulo" [titulo]="t.titulo + ' (' + paraMi().length + ')'">
        <p acciones class="resumen" role="status">{{ t.resumen(paraMi().length, mias().length) }}</p>
      </ap-cabecera-de-seccion>
      @for (p of paraMi(); track p.version.id) {
        <article class="item" [attr.aria-label]="p.parametro.descripcion + ' · ' + p.version.valor">
          <ng-container [ngTemplateOutlet]="ficha" [ngTemplateOutletContext]="{ $implicit: p }" />
          <div class="acciones">
            <ap-boton variante="primario" tamano="sm" icono="aprobar" [deshabilitado]="enviando()" (pulsado)="aprobar.emit(p.version)">{{ textos.aprobar }}</ap-boton>
            <ap-boton variante="secundario" tamano="sm" [deshabilitado]="enviando()" (pulsado)="rechazar.emit(p.version)">{{ textos.rechazar }}</ap-boton>
          </div>
        </article>
      } @empty {
        <ap-estado-vacio [titulo]="t.vacio" [explicacion]="t.vacioAyuda" />
      }
      <h3>{{ t.mias }} <span class="cuenta">({{ mias().length }})</span></h3>
      @for (p of mias(); track p.version.id) {
        <article class="item mia" [attr.aria-label]="p.parametro.descripcion + ' · ' + p.version.valor">
          <ng-container [ngTemplateOutlet]="ficha" [ngTemplateOutletContext]="{ $implicit: p }" />
          <p class="nota">{{ textos.mia }}</p>
        </article>
      } @empty { <p class="nota">{{ t.miasVacio }}</p> }
    </section>
    <ng-template #ficha let-p>
      <p class="titulo"><strong>{{ p.parametro.descripcion }}</strong> <code>{{ p.parametro.codigo }}</code></p>
      <p class="cifra">{{ p.version.valor }}@if (p.version.moneda) { <span class="moneda">{{ p.version.moneda }}</span> }</p>
      <dl class="detalle">
        <div><dt>{{ t.vigenteDesde }}</dt><dd><ap-fecha [iso]="p.version.vigenteDesde" /></dd></div>
        @if (p.version.nivel) { <div><dt>{{ t.nivel }}</dt><dd>{{ p.version.nivel }}</dd></div> }
        @if (p.version.propuestoPor) { <div><dt>{{ t.propuso }}</dt><dd>{{ nombreDe()(p.version.propuestoPor) }}</dd></div> }
      </dl>
    </ng-template>
  `,
  styleUrl: './bandeja-de-pendientes.scss',
})
export class BandejaDePendientes {
  protected readonly textos = textosCuatroOjos
  protected readonly t = textosCuatroOjos.bandeja
  readonly paraMi = input.required<PropuestaEnBandeja[]>()
  readonly mias = input.required<PropuestaEnBandeja[]>()
  readonly nombreDe = input.required<(id: string) => string>()
  readonly enviando = input(false)
  readonly aprobar = output<VersionDeParametro>()
  readonly rechazar = output<VersionDeParametro>()
}

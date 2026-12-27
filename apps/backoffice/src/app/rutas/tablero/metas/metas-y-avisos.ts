import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { EstadoDePantalla } from '@aportaya/ui/estado-de-pantalla/estado-de-pantalla'
import type { IndicadoresDisponibles } from 'clientes/angular/auditoria'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { recursoDisponibles } from '../dominio/tableros-propios'
import { textosPropios } from '../propios/textos'
import { nombreDe } from '../propios/armado'
import { AvisosDeUmbral } from './avisos-de-umbral'
import { MetasDeIndicadores } from './metas-de-indicadores'
import { textosMetas } from './textos'

/** CU-98 · metas y avisos de los indicadores que quien entra puede ver. */
@Component({
  selector: 'ap-metas-y-avisos',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AvisosDeUmbral, CabeceraDePagina, EstadoDePantalla, MetasDeIndicadores],
  template: `
    <div class="pantalla">
      <ap-cabecera-de-pagina eyebrow="Tableros" [titulo]="t.titulo" [descripcion]="t.proposito" />
      <ap-estado-de-pantalla [recurso]="disponibles" [vacio]="ninguno" [mensajeVacio]="sin.vacio" [explicacionVacio]="sin.explicacionVacio" [etiquetaDeCarga]="sin.cargando" (reintentar)="disponibles.reload()">
        @if (disponibles.hasValue()) {
          <div class="pantalla">
            <ap-metas-de-indicadores [indicadores]="indicadores()" />
            <ap-avisos-de-umbral [indicadores]="indicadores()" />
          </div>
        }
      </ap-estado-de-pantalla>
    </div>
  `,
  styles: `
    .pantalla { display: grid; gap: var(--s6); min-width: 0; }
    .pantalla > * { min-width: 0; }
  `,
})
export class MetasYAvisos {
  protected readonly t = textosMetas
  protected readonly sin = textosPropios.compartir
  protected readonly disponibles = recursoDisponibles()
  protected readonly ninguno = (d: IndicadoresDisponibles) => d.items.length === 0
  protected readonly indicadores = computed(() =>
    (this.disponibles.hasValue() ? this.disponibles.value().items : [])
      .map((i) => ({ valor: i.codigo, texto: nombreDe(i.codigo), descripcion: i.formula }))
      .sort((a, b) => a.texto.localeCompare(b.texto, 'es')),
  )

  constructor() {
    inject(ExplicadorDeVista).fijar(this.t.proposito)
  }
}

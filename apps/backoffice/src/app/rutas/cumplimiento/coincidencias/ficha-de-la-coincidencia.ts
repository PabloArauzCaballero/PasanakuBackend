import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { SeccionClaveValor, type ClaveValor } from '@aportaya/ui/seccion-clave-valor/seccion-clave-valor'
import { AvisoDeListasSimuladas } from '../../publicidad/socios/aviso-de-listas-simuladas'
import type { ExpedienteDeSocio } from '../../publicidad/socios/dominio/tipos'
import { SeccionDeDocumentos } from '../../publicidad/socios/seccion-de-documentos'
import { TONO_DE_ESTADO, type CoincidenciaDeSocio } from './dominio/coincidencias'
import { textosCoincidencias } from './textos'

const T = textosCoincidencias.detalle

/** CU-143 paso 6a · lo que el oficial mira antes de decidir: quién coincide y el alta del negocio, de solo lectura. */
@Component({
  selector: 'ap-ficha-de-la-coincidencia',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [AvisoDeListasSimuladas, ChipEstado, SeccionClaveValor, SeccionDeDocumentos],
  styleUrl: './coincidencias.css',
  template: `
    <ap-aviso-de-listas-simuladas [expediente]="coincidencia()" />
    <section class="tarjeta" aria-labelledby="t-quien">
      <h2 id="t-quien">{{ t.quien }}</h2>
      <p class="nota"><ap-chip-estado [tono]="tono[coincidencia().estado]">{{ estado[coincidencia().estado] }}</ap-chip-estado></p>
      <ap-seccion-clave-valor [titulo]="coincidencia().nombre" [items]="quien()" />
    </section>
    <section class="tarjeta">
      <ap-seccion-de-documentos [socioId]="expediente().socioId" [documentos]="expediente().documentos" [editable]="false" [abreReservados]="true" />
    </section>
  `,
  host: { style: 'display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4)' },
})
export class FichaDeLaCoincidencia {
  readonly coincidencia = input.required<CoincidenciaDeSocio>()
  readonly expediente = input.required<ExpedienteDeSocio>()
  protected readonly t = T
  protected readonly estado = textosCoincidencias.estado
  protected readonly tono = TONO_DE_ESTADO
  protected readonly quien = computed<ClaveValor[]>(() => {
    const c = this.coincidencia()
    const e = this.expediente()
    return [
      { etiqueta: 'Es', valor: textosCoincidencias.sobre[c.sobre] },
      { etiqueta: T.documento, valor: c.documentoEnmascarado },
      { etiqueta: T.negocio, valor: e.razonSocial },
      { etiqueta: T.nit, valor: e.nit ?? '—' },
      { etiqueta: T.representante, valor: e.representanteLegal?.nombre ?? T.sinRepresentante },
      { etiqueta: T.beneficiarios, valor: (e.beneficiarios ?? []).map((b) => b.nombre).join(', ') || '—' },
    ]
  })
}

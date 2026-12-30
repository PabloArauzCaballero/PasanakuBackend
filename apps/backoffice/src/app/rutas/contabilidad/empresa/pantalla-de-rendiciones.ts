import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { Campo } from '@aportaya/ui/campo/campo'
import { ChipEstado } from '@aportaya/ui/chip-estado/chip-estado'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { Sesion } from '../../../nucleo/sesion'
import { textoDeImporte, type Importe } from '../dominio/contrato-erp'
import { crearConsulta } from './consulta'
import { DibujarConsulta } from './dibujar-consulta'
import { crearEnvio } from './enviar'
import { NuevaRendicion } from './nueva-rendicion'
import { ApiDeRendiciones } from '../dominio/api-de-rendiciones'

export type Rendicion = {
  rendicionId: string
  motivo: string
  total: Importe
  rendidaPorLaSesion: boolean
  estado: 'PENDIENTE' | 'APROBADA' | 'RECHAZADA'
  respuesta?: string
  gastos: { fecha: string; emisor?: string; descripcion: string; numeroComprobante: string; monto: string }[]
}

const PROPOSITO = 'Gastos que alguien pagó por la empresa. Quien rinde no aprueba. Aprobar no paga ni asienta.'
const ESTADOS = { PENDIENTE: { tono: 'aviso', texto: 'Pendiente' }, APROBADA: { tono: 'ok', texto: 'Aprobada' }, RECHAZADA: { tono: 'error', texto: 'Rechazada' } } as const

/** Rendiciones de gastos: cargar, y que otra persona apruebe o rechace. */
@Component({
  selector: 'ap-pantalla-de-rendiciones',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, CabeceraDePagina, Campo, ChipEstado, DibujarConsulta, NuevaRendicion],
  template: `
    <section class="pantalla">
      <ap-cabecera-de-pagina eyebrow="Contabilidad" titulo="Rendición de gastos" [descripcion]="proposito" />
      @if (puedeRendir) { <ap-nueva-rendicion (registrada)="pedir()" /> }
      @if (envio.fallo(); as f) { <ap-alerta tono="error">{{ f }}</ap-alerta> }
      <ap-dibujar-consulta [consulta]="rendiciones.estado()" nombre="las rendiciones" [vacia]="lista().length === 0" tituloVacio="Todavía no hay rendiciones." explicacionVacio="Aparecen acá en cuanto alguien rinde un gasto." (reintentar)="pedir()">
        @for (r of lista(); track r.rendicionId) {
          <article>
            <header>
              <strong>{{ r.motivo }}</strong> <span>{{ importe(r.total) }}</span>
              <ap-chip-estado [tono]="estados[r.estado].tono">{{ estados[r.estado].texto }}</ap-chip-estado>
            </header>
            <ul>
              @for (g of r.gastos; track $index) { <li>{{ g.fecha }} · @if (g.emisor) { {{ g.emisor }} · }{{ g.descripcion }} · comprobante {{ g.numeroComprobante }} · {{ r.total.moneda }} {{ g.monto }}</li> }
            </ul>
            @if (r.respuesta) { <p>Respuesta: {{ r.respuesta }}</p> }
            @if (r.estado === 'PENDIENTE' && puedeAprobar) {
              @if (r.rendidaPorLaSesion) { <p>La rendiste vos: la tiene que resolver otra persona.</p> }
              @else {
                <div class="acciones">
                  <ap-campo etiqueta="Motivo (obligatorio para rechazar)" [valor]="motivos()[r.rendicionId] ?? ''" (valorChange)="escribir(r.rendicionId, $event)" />
                  <ap-boton variante="primario" [deshabilitado]="envio.enviando()" (pulsado)="resolver(r, 'APROBADA')">Aprobar</ap-boton>
                  <ap-boton [deshabilitado]="envio.enviando()" (pulsado)="resolver(r, 'RECHAZADA')">Rechazar</ap-boton>
                </div>
              }
            }
          </article>
        }
      </ap-dibujar-consulta>
    </section>
  `,
  styles: `
    .pantalla { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); min-width: 0; }
    header, .acciones { display: flex; flex-wrap: wrap; align-items: center; gap: var(--s3); }
    article { overflow-wrap: anywhere; }
  `,
})
export class PantallaDeRendiciones {
  private readonly sesion = inject(Sesion)
  private readonly api = inject(ApiDeRendiciones)
  protected readonly puedeRendir = this.sesion.puede('CONTABILIDAD_ERP_RENDIR_GASTOS')
  protected readonly puedeAprobar = this.sesion.puede('CONTABILIDAD_ERP_APROBAR_GASTOS')
  protected readonly proposito = PROPOSITO
  protected readonly estados = ESTADOS
  protected readonly importe = textoDeImporte
  protected readonly motivos = signal<Record<string, string>>({})
  protected readonly envio = crearEnvio()
  protected readonly rendiciones = crearConsulta<{ items: Rendicion[] }>()
  protected readonly lista = computed(() => {
    const e = this.rendiciones.estado()
    return e.tipo === 'lista' ? e.datos.items : []
  })

  constructor() {
    inject(ExplicadorDeVista).fijar(PROPOSITO)
    this.pedir()
  }

  protected pedir(): void {
    this.rendiciones.pedir(this.api.rendiciones<{ items: Rendicion[] }>())
  }

  protected escribir(id: string, valor: string): void {
    this.motivos.update((m) => ({ ...m, [id]: valor }))
  }

  protected resolver(r: Rendicion, resultado: 'APROBADA' | 'RECHAZADA'): void {
    const motivo = (this.motivos()[r.rendicionId] ?? '').trim()
    if (resultado === 'RECHAZADA' && !motivo) {
      this.envio.rechazar('Para rechazar, escribí el motivo.')
      return
    }
    this.envio.enviar(this.api.resolver(r.rendicionId, { resultado, ...(motivo ? { motivo } : {}) }), () => this.pedir())
  }
}

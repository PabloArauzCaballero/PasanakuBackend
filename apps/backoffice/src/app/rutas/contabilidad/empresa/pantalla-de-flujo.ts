import { ChangeDetectionStrategy, Component, computed, inject, signal } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { CabeceraDePagina } from '@aportaya/ui/cabecera-de-pagina/cabecera-de-pagina'
import { TablaDeDatos, type Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import { ExplicadorDeVista } from '../../../nucleo/explicador-de-vista'
import { textoDeImporte, type Importe } from '../dominio/contrato-erp'
import { crearConsulta } from './consulta'
import { DibujarConsulta } from './dibujar-consulta'
import { ApiDeFlujo } from '../dominio/api-de-flujo'

type Flujo = {
  fecha: string
  saldoHoySegunMayor: Importe
  vencidoPorCobrar: Importe
  vencidoPorPagar: Importe
  realizado: { mes: string; ingresos: Importe; egresos: Importe }[]
  previsto: { mes: string; porCobrar: Importe; porPagar: Importe; saldoProyectado: Importe }[]
}
type FilaPrevista = { mes: string; porCobrar: string; porPagar: string; saldo: string }
type FilaRealizada = { mes: string; ingresos: string; egresos: string }

const PROPOSITO = 'Lo que entró y salió del banco de la empresa, y lo que falta cobrar y pagar según sus vencimientos.'

/** Flujo de caja: el saldo sale del libro; lo previsto, de los vencimientos. */
@Component({
  selector: 'ap-pantalla-de-flujo',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, CabeceraDePagina, DibujarConsulta, TablaDeDatos],
  template: `
    <section class="pantalla">
      <ap-cabecera-de-pagina eyebrow="Contabilidad" titulo="Flujo de caja" [descripcion]="proposito" />
      <div class="monedas">
        @for (m of ['BOB', 'USD']; track m) { <ap-boton [presionado]="moneda() === m" [variante]="moneda() === m ? 'primario' : 'secundario'" (pulsado)="elegir(m)">{{ m }}</ap-boton> }
      </div>
      <ap-dibujar-consulta [consulta]="flujo.estado()" nombre="el flujo de caja" (reintentar)="pedir()">
        @if (datos(); as d) {
          <p>Saldo según el libro al {{ d.fecha }}: <strong>{{ importe(d.saldoHoySegunMayor) }}</strong></p>
          <ap-alerta tono="info">Vencido sin cobrar {{ importe(d.vencidoPorCobrar) }} · vencido sin pagar {{ importe(d.vencidoPorPagar) }}. Se cuenta en el mes en curso.</ap-alerta>
          <ap-tabla-de-datos titulo="Previsto según vencimientos" densidad="compacta" [columnas]="columnasPrevistas" [filas]="previstas()" [identidad]="identidad" />
          @if (realizadas().length > 0) { <ap-tabla-de-datos titulo="Realizado según el libro" densidad="compacta" [columnas]="columnasRealizadas" [filas]="realizadas()" [identidad]="identidad" /> }
          @else { <p>Todavía no hay movimientos del banco en el libro en los últimos tres meses.</p> }
        }
      </ap-dibujar-consulta>
    </section>
  `,
  styles: `
    .pantalla { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s4); min-width: 0; }
    .monedas { display: flex; gap: var(--s3); }
  `,
})
export class PantallaDeFlujo {
  protected readonly proposito = PROPOSITO
  protected readonly importe = textoDeImporte
  protected readonly moneda = signal('BOB')
  private readonly api = inject(ApiDeFlujo)
  protected readonly flujo = crearConsulta<Flujo>()
  protected readonly datos = computed(() => {
    const e = this.flujo.estado()
    return e.tipo === 'lista' ? e.datos : null
  })
  protected readonly previstas = computed<FilaPrevista[]>(() => (this.datos()?.previsto ?? []).map((p) => ({ mes: p.mes, porCobrar: textoDeImporte(p.porCobrar), porPagar: textoDeImporte(p.porPagar), saldo: textoDeImporte(p.saldoProyectado) })))
  protected readonly realizadas = computed<FilaRealizada[]>(() => (this.datos()?.realizado ?? []).map((r) => ({ mes: r.mes, ingresos: textoDeImporte(r.ingresos), egresos: textoDeImporte(r.egresos) })))
  protected readonly identidad = (f: { mes: string }) => f.mes
  protected readonly columnasPrevistas: Columna<FilaPrevista>[] = [
    { clave: 'mes', titulo: 'Mes' },
    { clave: 'porCobrar', titulo: 'Por cobrar', numerica: true },
    { clave: 'porPagar', titulo: 'Por pagar', numerica: true },
    { clave: 'saldo', titulo: 'Saldo proyectado', numerica: true },
  ]
  protected readonly columnasRealizadas: Columna<FilaRealizada>[] = [
    { clave: 'mes', titulo: 'Mes' },
    { clave: 'ingresos', titulo: 'Ingresos', numerica: true },
    { clave: 'egresos', titulo: 'Egresos', numerica: true },
  ]

  constructor() {
    inject(ExplicadorDeVista).fijar(PROPOSITO)
    this.pedir()
  }

  protected pedir(): void {
    this.flujo.pedir(this.api.flujo<Flujo>(this.moneda()))
  }

  protected elegir(moneda: string): void {
    this.moneda.set(moneda)
    this.pedir()
  }
}

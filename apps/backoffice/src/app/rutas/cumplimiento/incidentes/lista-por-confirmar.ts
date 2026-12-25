import { ChangeDetectionStrategy, Component, computed, input, output } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { formatearDia, formatearFecha } from '@aportaya/ui/fecha/fecha'
import type { ListaDeAfectados } from 'clientes/angular/cumplimiento'
import { PersonasDelAviso } from './personas-del-aviso'
import { textosDeIncidente, tiposDeDato } from './textos'

/** CU-55 · la lista cargada que otra persona confirma. Confirmar y descartar los pregunta la pantalla. */
@Component({
  selector: 'ap-lista-por-confirmar',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, PersonasDelAviso],
  styleUrl: '../descargos/descargos.css',
  template: `
    <section class="tarjeta" aria-labelledby="t-lista">
      @let l = lista();
      <h2 id="t-lista">{{ t.titulo }}</h2>
      <p class="aviso">{{ t.detalle(l.cantidad, fecha(l.cargadaEn)) }}</p>
      <p class="texto">{{ alcance() }}</p>
      <ap-personas-del-aviso [incidenteId]="incidenteId()" situacion="POR_CONFIRMAR" [titulo]="t.titulo" [lectura]="lectura()" />
      @if (!l.laPuedeConfirmar) { <ap-alerta tono="info">{{ t.propia }}</ap-alerta> }
      <div class="acciones">
        @if (l.laPuedeConfirmar) { <ap-boton variante="primario" icono="enviar" [deshabilitado]="ocupado()" (pulsado)="decidir.emit('CONFIRMAR')">{{ t.confirmar }}</ap-boton> }
        <ap-boton [deshabilitado]="ocupado()" (pulsado)="decidir.emit('DESCARTAR')">{{ t.descartar }}</ap-boton>
      </div>
    </section>
  `,
})
export class ListaPorConfirmar {
  readonly incidenteId = input.required<string>()
  readonly lista = input.required<ListaDeAfectados>()
  readonly lectura = input(0)
  readonly ocupado = input(false)
  readonly decidir = output<'CONFIRMAR' | 'DESCARTAR'>()
  protected readonly t = textosDeIncidente.lista
  protected readonly fecha = (iso: string) => formatearFecha(iso)
  /** Lo que va a leer cada persona: quien confirma lo ve antes de avisar. */
  protected readonly alcance = computed(() => {
    const l = this.lista()
    return this.t.datos(
      tiposDeDato.filter((d) => l.datos.includes(d.valor)).map((d) => d.texto.toLowerCase()).join(', '),
      l.desde ? this.t.desde(formatearDia(l.desde)) : this.t.sinFecha,
    )
  })
}

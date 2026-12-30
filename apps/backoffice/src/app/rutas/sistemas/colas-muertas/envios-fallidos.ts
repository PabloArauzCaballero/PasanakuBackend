import { ChangeDetectionStrategy, Component, computed } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { TablaDeDatos, type Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import { filaDeEnvio, recursoEnviosFallidos, type FilaDeEnvio } from '../dominio/envios-fallidos'

/** Sistemas › Mensajes sin procesar: los que ni siquiera salieron del servicio. Solo lectura; los reintenta el relevo. */
@Component({
  selector: 'ap-envios-fallidos',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, TablaDeDatos],
  template: `
    <section class="envios" aria-labelledby="titulo-envios">
      <h2 id="titulo-envios">Envíos que no salieron</h2>
      @if (recurso.error()) {
        <ap-alerta tono="error">No pudimos consultar los envíos. <ap-boton variante="secundario" tamano="sm" (pulsado)="recurso.reload()">Volver a intentar</ap-boton></ap-alerta>
      } @else if (recurso.isLoading()) {
        <p role="status">Cargando los envíos…</p>
      } @else if (filas().length === 0) {
        <p>No hay envíos fallidos.</p>
      } @else {
        <ap-tabla-de-datos titulo="Envíos que no salieron" [tituloVisible]="false" densidad="compacta" [columnas]="columnas" [filas]="filas()" [identidad]="identidad" />
      }
      <div class="paginas">
        @if (marcas().length > 0) { <ap-boton variante="secundario" tamano="sm" (pulsado)="anterior()">Anteriores</ap-boton> }
        @if (hayMas()) { <ap-boton variante="secundario" tamano="sm" (pulsado)="siguiente()">Siguientes</ap-boton> }
      </div>
    </section>
  `,
  styles: `.envios { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s3); min-width: 0; } h2 { margin: 0; font: var(--t-cuerpo-fuerte); } .paginas { display: flex; gap: var(--s3); }`,
})
export class EnviosFallidos {
  private readonly consulta = recursoEnviosFallidos()
  protected readonly recurso = this.consulta.recurso
  protected readonly marcas = this.consulta.marcas
  private readonly salida = computed(() => (this.recurso.hasValue() ? this.recurso.value() : undefined))
  protected readonly filas = computed(() => this.salida()?.envios.map(filaDeEnvio) ?? [])
  protected readonly hayMas = computed(() => this.salida()?.hayMas === true)
  protected readonly identidad = (f: FilaDeEnvio) => f.id
  protected readonly columnas: Columna<FilaDeEnvio>[] = [
    { clave: 'servicio', titulo: 'Servicio' },
    { clave: 'tipo', titulo: 'Aviso', mono: true },
    { clave: 'situacion', titulo: 'Situación' },
    { clave: 'motivo', titulo: 'Por qué falló' },
    { clave: 'ocurrido', titulo: 'Ocurrió' },
    { clave: 'intentos', titulo: 'Intentos', numerica: true },
    { clave: 'id', titulo: 'Evento', mono: true },
  ]

  protected siguiente(): void {
    const ultimo = this.salida()?.envios.at(-1)
    if (ultimo) this.marcas.update((m) => [...m, { despuesDe: ultimo.ocurridoEn, despuesDeId: ultimo.eventoId }])
  }

  protected anterior(): void {
    this.marcas.update((m) => m.slice(0, -1))
  }
}

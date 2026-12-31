import { ChangeDetectionStrategy, Component, computed } from '@angular/core'
import { Alerta } from '@aportaya/ui/alerta/alerta'
import { Boton } from '@aportaya/ui/boton/boton'
import { TablaDeDatos, type Columna } from '@aportaya/ui/tabla-de-datos/tabla-de-datos'
import { consultaDeEnvios, type FilaDeEnvio } from '../dominio/envios-fallidos'

/** Sistemas › Mensajes sin procesar: los que ni siquiera salieron del servicio. Solo lectura; los reintenta el relevo. */
@Component({
  selector: 'ap-envios-fallidos',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [Alerta, Boton, TablaDeDatos],
  template: `
    <section class="envios" aria-labelledby="titulo-envios">
      <h2 id="titulo-envios">Envíos que no salieron</h2>
      @if (c.nadieContesta()) {
        <ap-alerta tono="error">No pudimos consultar los envíos en ningún servicio. No es lo mismo que «no hay envíos fallidos». <ap-boton variante="secundario" tamano="sm" (pulsado)="c.reintentar()">Volver a intentar</ap-boton></ap-alerta>
      } @else {
        @if (c.faltan().length > 0) {
          <ap-alerta tono="aviso" titulo="Falta la respuesta de algunos servicios">No contestaron: {{ c.faltan().join(', ') }}. <ap-boton variante="secundario" tamano="sm" [deshabilitado]="c.cargando()" (pulsado)="c.reintentar()">Volver a pedirlos</ap-boton></ap-alerta>
        }
        @if (c.filas().length > 0) {
          <ap-tabla-de-datos titulo="Envíos que no salieron" [tituloVisible]="false" densidad="compacta" [columnas]="columnas" [filas]="filas()" [identidad]="identidad" />
        } @else if (!c.cargando()) {
          <p>{{ c.faltan().length > 0 ? 'No hay envíos fallidos en los servicios que contestaron.' : 'No hay envíos fallidos.' }}</p>
        }
        @if (c.cargando()) { <p role="status">Cargando los envíos…</p> }
        @if (c.hayMas()) { <div><ap-boton variante="secundario" tamano="sm" [deshabilitado]="c.cargando()" (pulsado)="c.verMas()">Ver más</ap-boton></div> }
      }
    </section>
  `,
  styles: `.envios { display: grid; grid-template-columns: minmax(0, 1fr); gap: var(--s3); min-width: 0; } h2 { margin: 0; font: var(--t-cuerpo-fuerte); }`,
})
export class EnviosFallidos {
  protected readonly c = consultaDeEnvios()
  protected readonly filas = computed(() => [...this.c.filas()])
  recargar = () => this.c.recargar()
  protected readonly identidad = (f: FilaDeEnvio) => `${f.servicio}:${f.id}`
  protected readonly columnas: Columna<FilaDeEnvio>[] = [
    { clave: 'servicio', titulo: 'Servicio' },
    { clave: 'tipo', titulo: 'Aviso', mono: true },
    { clave: 'motivo', titulo: 'Por qué falló' },
    { clave: 'ocurrido', titulo: 'Ocurrió' },
    { clave: 'intentos', titulo: 'Intentos', numerica: true },
    { clave: 'id', titulo: 'Evento', mono: true },
  ]
}

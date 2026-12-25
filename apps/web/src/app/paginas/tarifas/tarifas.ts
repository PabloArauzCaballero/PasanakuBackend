import { CabeceraDePagina } from '../../layout/cabecera-de-pagina'
import { ChangeDetectionStrategy, Component } from '@angular/core'

/**
 * CU-30/CU-34 — Dónde se ve lo que cuesta cada operación.
 *
 * **Sin cotizador a propósito (condición 145):** `POST /comisiones/cotizaciones` exige una sesión que este sitio no tiene, así
 * que a un visitante siempre le fallaba. `verificadores/simulador-de-costos.ts` ya está corregido y probado; vuelve a esta
 * página cuando `tarifas` tenga la simulación pública de solo lectura (condición 146).
 *
 * Acá no se escriben importes: el tarifario tampoco tiene un `GET` público con su detalle, y un número copiado a mano queda
 * viejo sin que nadie se entere. Cada frase describe algo que la app ya hace: `pantalla_recargar.dart` y
 * `pantalla_retirar_flujo.dart` no dejan confirmar sin el costo a la vista, y `tarjeta_de_entrega.dart` muestra el pozo, cada
 * descuento y el neto.
 */
@Component({
  selector: 'ap-tarifas',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { class: 'pagina' },
  imports: [CabeceraDePagina],
  template: `
    <main id="contenido">
      <ap-cabecera-de-pagina etiqueta="Tarifas" titulo="Tarifas y comisiones" />
      <div class="contenedor contenedor--angosto cuerpo-pagina">
        <article class="prosa" data-tutorial-id="tarifas-en-la-app">
          <h2>Cuando cargás o retirás saldo</h2>
          <p>La app te muestra el costo exacto, con impuestos incluidos, antes de que confirmes. Si no te sirve, no confirmás y no se mueve nada.</p>
          <h2>Cuando llega tu turno</h2>
          <p>La app te muestra el pozo de tu turno, cada descuento en su propia línea y cuánto te llega.</p>
          <h2>Si una tarifa cambia</h2>
          <p data-tutorial-id="tarifas-preaviso">Todo aumento se avisa con anticipación y con la fecha desde la que rige.</p>
        </article>
      </div>
    </main>
  `,
})
export class Tarifas {}

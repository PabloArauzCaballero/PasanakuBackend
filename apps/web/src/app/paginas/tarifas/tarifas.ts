import { CabeceraDePagina } from '../../layout/cabecera-de-pagina'
import { SimuladorDeCostos } from '../../verificadores/simulador-de-costos'
import { ChangeDetectionStrategy, Component } from '@angular/core'

/**
 * CU-30/CU-34 — Dónde se ve lo que cuesta cada operación.
 *
 * El simulador pregunta a la consulta pública de solo lectura (condición 146): un costo se ve solo si lo contestó el tarifario.
 *
 * Acá no se escriben importes: un número copiado a mano queda viejo sin que nadie se entere. Cada frase describe algo que la app
 * ya hace: `pantalla_recargar.dart` y `pantalla_retirar_flujo.dart` no dejan confirmar sin el costo a la vista, y
 * `tarjeta_de_entrega.dart` muestra el pozo, cada descuento y el neto.
 */
@Component({
  selector: 'ap-tarifas',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: { class: 'pagina' },
  imports: [CabeceraDePagina, SimuladorDeCostos],
  template: `
    <main id="contenido">
      <ap-cabecera-de-pagina etiqueta="Tarifas" titulo="Tarifas y comisiones" />
      <div class="contenedor contenedor--angosto cuerpo-pagina">
        <section aria-labelledby="simular">
          <h2 id="simular">Cuánto cuesta cargar o retirar saldo</h2>
          <ap-simulador-de-costos />
        </section>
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
  styles: 'section { display: grid; gap: var(--s4); margin-bottom: var(--s5); } section h2 { margin: 0; }',
})
export class Tarifas {}

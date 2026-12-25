import { ChangeDetectionStrategy, Component } from '@angular/core'
import { RouterLink } from '@angular/router'

/** Lo que hay debajo, las preguntas y el llamado final. */
@Component({
  selector: 'ap-cierre',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterLink],
  host: { style: 'display: contents' },
  template: `
    <section class="seccion seccion--oscura grano" aria-labelledby="titulo-debajo">
      <div class="orbe orbe--verde orbe--oscura-verde" aria-hidden="true"></div>
      <div class="orbe orbe--naranja orbe--oscura-naranja" aria-hidden="true"></div>
      <div class="contenedor sobre-orbes">
        <div class="cabecera cabecera--centrada">
          <span class="etiqueta">Lo que hay debajo</span>
          <h2 id="titulo-debajo">Esto no se diseñó a ojo.</h2>
          <p>Antes de la primera pantalla se escribió la especificación completa: cada flujo, cada regla y cada dato, con las restricciones que hacen imposible violarlas desde la base.</p>
        </div>
        <dl class="rejilla rejilla--4">
          @for (c of cifras; track c.clave) {
            <div class="cifra cifra--oscura"><dt class="k">{{ c.clave }}</dt><dd class="v">{{ c.valor }}</dd></div>
          }
        </dl>
      </div>
    </section>

    <section class="seccion seccion--tenue" id="preguntas" aria-labelledby="titulo-preguntas">
      <div class="contenedor contenedor--angosto">
        <div class="cabecera cabecera--centrada">
          <span class="etiqueta">Preguntas frecuentes</span>
          <h2 id="titulo-preguntas">Lo que todos preguntan primero.</h2>
        </div>
        @for (p of preguntas; track p.q) {
          <details class="pregunta">
            <summary>{{ p.q }}</summary>
            <div class="respuesta"><p>{{ p.a }}</p></div>
          </details>
        }
        <p class="ver-mas"><a routerLink="/preguntas">Ver todas las preguntas</a></p>
      </div>
    </section>

    <section class="seccion" id="empezar" aria-labelledby="titulo-empezar">
      <div class="contenedor">
        <div class="banda">
          <h2 id="titulo-empezar">Estamos armando AportaYa.</h2>
          <p>Todavía no está abierto al público: para operar con dinero real hace falta la autorización de ASFI.</p>
          <div class="acciones">
            <a class="boton boton--principal" routerLink="/preguntas">Preguntas frecuentes</a>
          </div>
          <p class="nota">Juntos ahorramos mejor.</p>
        </div>
      </div>
    </section>
  `,
})
export class Cierre {
  // Contadas en el repositorio el 2026-12-25 y redondeadas hacia abajo, las mismas que landing/README.md:
  // docs/CasosDeUso, sql/10_tablas, docs/Restricciones.md y servicios/.
  protected readonly cifras = [
    { valor: '+130', clave: 'casos de uso especificados' },
    { valor: '+380', clave: 'tablas en el modelo' },
    { valor: '+220', clave: 'restricciones en la base' },
    { valor: '17', clave: 'servicios independientes' },
  ]
  protected readonly preguntas = [
    { q: '¿Qué es un pasanaku?', a: 'Es el ahorro rotativo de toda la vida: un grupo aporta la misma cantidad cada período y en cada vuelta el fondo completo va para uno, hasta que a todos les tocó.' },
    { q: '¿Puedo sacar mi plata cuando quiera?', a: 'Tu saldo disponible es tuyo y lo retirás cuando quieras a tu cuenta bancaria. Lo que ya aportaste a un grupo es del fondo de ese período y le corresponde a quien tiene el turno.' },
    { q: '¿Qué pasa si alguien no aporta?', a: 'Primero se le avisa y se le da plazo. Mientras falte su aporte, la entrega de ese turno espera, y quien tenía el turno cobra recién cuando se completa. AportaYa no pone la plata que falta. La deuda queda a nombre de quien incumplió.' },
    { q: '¿Está autorizado por ASFI?', a: 'Todavía no, y no lo vamos a disimular. Operar con dinero real exige la autorización previa de ASFI. Hasta tenerla, AportaYa no custodia fondos del público.' },
  ]
}

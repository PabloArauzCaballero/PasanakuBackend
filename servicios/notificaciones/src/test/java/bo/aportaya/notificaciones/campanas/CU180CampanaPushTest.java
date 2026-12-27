package bo.aportaya.notificaciones.campanas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.notificaciones.aplicacion.CU180GestionarCampanaPush.ResultadoDePrueba;
import bo.aportaya.notificaciones.dominio.campanas.Contenido;
import bo.aportaya.notificaciones.dominio.campanas.TextoDeCampana;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-180 · armar, probar y aprobar, con el rol {@code svc_notificaciones} y PostgreSQL real. */
class CU180CampanaPushTest extends BaseDeCampanas {

    @Test
    @DisplayName("reintento: crear dos veces con la misma clave deja una sola campana")
    void crearEsIdempotente() {
        UUID clave = UUID.randomUUID();
        var una = gestion.crear(contenido("TODOS", null), clave, autora);
        assertThat(gestion.crear(contenido("TODOS", null), clave, autora).id()).isEqualTo(una.id());
        assertThatThrownBy(() -> gestion.crear(contenido("TODOS", null), clave, revisor))
                .hasMessageContaining("otra campana");
        assertThat(gestion.listar(25, null, null, autora)).hasSize(1);
    }

    @Test
    @DisplayName(
            "Dado un aviso en revisión que creó una persona · Cuando esa misma persona lo aprueba · Entonces responde 409 REVISA_LA_MISMA_PERSONA y sigue en revisión")
    void quienLaCreoNoLaAprueba() {
        // R-SEG-04: quien autoriza no ejecuta.
        var c = gestion.crear(contenido("TODOS", null), UUID.randomUUID(), autora);
        gestion.pedirAprobacion(c.id(), autora);
        assertThatThrownBy(() -> gestion.aprobar(c.id(), 1, autora)).hasMessageContaining("otra persona");
        assertThat(gestion.ver(c.id(), autora).estado()).isEqualTo("EN_REVISION");
    }

    @Test
    @DisplayName(
            "Dado un aviso que se editó después de que lo leyeron · Cuando se aprueba la edición anterior · Entonces responde 409 LA_CAMPANA_CAMBIO")
    void seApruebaLaEdicionLeida() {
        var c = gestion.crear(contenido("TODOS", null), UUID.randomUUID(), autora);
        gestion.pedirAprobacion(c.id(), autora);
        gestion.editar(c.id(), 1, contenido("ANDROID", null), autora);
        assertThat(gestion.ver(c.id(), autora).estado()).isEqualTo("BORRADOR");
        gestion.pedirAprobacion(c.id(), autora);
        assertThatThrownBy(() -> gestion.aprobar(c.id(), 1, revisor)).hasMessageContaining("cambio");

        assertThat(gestion.aprobar(c.id(), 2, revisor).revisadaPor()).contains(revisor.usuarioId());
        assertThatThrownBy(() -> gestion.editar(c.id(), 2, contenido("TODOS", null), autora))
                .hasMessageContaining("cambio");
    }

    @Test
    @DisplayName("rechaza · sin motivo no se puede; con motivo queda y se puede corregir")
    void rechazo() {
        var c = gestion.crear(contenido("TODOS", null), UUID.randomUUID(), autora);
        gestion.pedirAprobacion(c.id(), autora);
        assertThatThrownBy(() -> gestion.rechazar(c.id(), 1, " ", revisor)).hasMessageContaining("por que");
        assertThat(gestion.rechazar(c.id(), 1, "Falta la fecha", revisor).motivoRechazo())
                .contains("Falta la fecha");
        assertThat(gestion.editar(c.id(), 1, contenido("TODOS", null), autora).motivoRechazo())
                .isEmpty();
    }

    @Test
    @DisplayName(
            "Dado un texto vacío, largo o con una variable, un destino que mueve dinero o una fecha pasada · Cuando se guarda el aviso · Entonces responde 422 TEXTO_O_FECHA_INVALIDOS y no se crea")
    void contenidoInvalido() {
        for (var texto : java.util.List.of(
                new TextoDeCampana("", "x", "/pasanaku"),
                new TextoDeCampana("a".repeat(51), "x", "/pasanaku"),
                new TextoDeCampana("a", "b".repeat(151), "/pasanaku"),
                new TextoDeCampana("Hola {{nombre}}", "x", "/pasanaku"),
                new TextoDeCampana("a", "b\nc", "/pasanaku"),
                new TextoDeCampana("a", "b", "/billetera/retirar"))) {
            assertThatThrownBy(() -> gestion.crear(
                            new Contenido("n", texto, "TODOS", "INFORMAR", null), UUID.randomUUID(), autora))
                    .as(texto.toString())
                    .isInstanceOf(RuntimeException.class);
        }
        assertThatThrownBy(() -> gestion.crear(
                        contenido("TODOS", reloj.ahora().minusSeconds(1).atOffset(ZoneOffset.UTC)),
                        UUID.randomUUID(),
                        autora))
                .hasMessageContaining("ya paso");
        assertThat(new TextoDeCampana("a".repeat(50), "b".repeat(150), "/pasanaku").problema())
                .isEmpty();
    }

    @Test
    @DisplayName(
            "Dado un aviso guardado · Cuando quien lo escribió pide una prueba · Entonces sale solo a su teléfono y no cuenta en los resultados")
    void prueba() {
        alcanzable();
        var c = gestion.crear(contenido("TODOS", null), UUID.randomUUID(), autora);
        assertThatThrownBy(() -> gestion.probar(c.id(), autora)).hasMessageContaining("entra a la app");

        String mio = telefono(autora.usuarioId(), "ANDROID");
        assertThat(gestion.probar(c.id(), autora)).isEqualTo(ResultadoDePrueba.ACEPTADA);
        assertThat(proveedor.telefonos).containsExactly(mio);
        assertThat(fixtura.fetchCount(
                        org.jooq.impl.DSL.table(org.jooq.impl.DSL.name("notificaciones", "destinatario_campana"))))
                .isZero();
    }
}

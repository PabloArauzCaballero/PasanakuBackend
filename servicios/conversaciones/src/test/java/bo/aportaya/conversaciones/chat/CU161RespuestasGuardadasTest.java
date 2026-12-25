package bo.aportaya.conversaciones.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.conversaciones.aplicacion.soporte.CU161RespuestasGuardadas.Borrador;
import bo.aportaya.conversaciones.aplicacion.soporte.VistasDeSoporte.VistaRespuesta;
import bo.aportaya.conversaciones.dominio.chat.ErroresDelChat;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Las respuestas guardadas del equipo, contra PostgreSQL real. El tope de la prueba es de 4 activas. */
class CU161RespuestasGuardadasTest extends BaseDeSoporte {

    private UUID ana;
    private UUID beto;

    @BeforeEach
    void sinRespuestas() {
        dslFixtura.execute("TRUNCATE conversaciones.respuesta_guardada CASCADE");
        ana = usuario();
        beto = usuario();
    }

    private static Borrador borrador(String titulo, long version) {
        return new Borrador(titulo, "Tu pago tarda hasta un dia habil.", "PAGOS", version);
    }

    @Test
    @DisplayName(
            "Dada una respuesta guardada por un operador · Cuando otro la cambia y el primero guarda la versión vieja"
                    + " · Entonces el primero recibe 409 AP-CU161-06 y queda el cambio del segundo")
    void nadiePisa() {
        UUID id = UUID.randomUUID();
        var creada = guardadas.guardar(id, borrador("Pago demorado", 0), como(ana));
        assertThat(guardadas.guardar(id, borrador("Pago demorado", 0), como(ana)))
                .as("reintento de la creacion")
                .isEqualTo(creada);

        var deBeto = guardadas.guardar(id, new Borrador("Pago demorado", "Texto de Beto", null, 1), como(beto));

        assertThat(deBeto.version()).isEqualTo(2);
        CU160PedirAyudaTest.rechaza(
                () -> guardadas.guardar(id, borrador("Pago demorado de Ana", 1), como(ana)), "AP-CU161-06");
        assertThat(guardadas.listar(como(ana))).singleElement().satisfies(r -> {
            assertThat(r.texto()).isEqualTo("Texto de Beto");
            assertThat(r.autor().id()).isEqualTo(beto);
            assertThat(r.autor().soyYo()).isFalse();
        });
    }

    @Test
    @DisplayName(
            "Rechaza: titulo repetido sin mirar mayusculas AP-CU161-05, tope de activas AP-CU161-07 y vacio AP-CU160-02")
    void rechazos() {
        guardadas.guardar(UUID.randomUUID(), borrador("Pago demorado", 0), como(ana));
        CU160PedirAyudaTest.rechaza(
                () -> guardadas.guardar(UUID.randomUUID(), borrador("PAGO demorado ", 0), como(beto)), "AP-CU161-05");
        for (int i = 0; i < 3; i++) {
            guardadas.guardar(UUID.randomUUID(), borrador("Otra " + i, 0), como(ana));
        }
        CU160PedirAyudaTest.rechaza(
                () -> guardadas.guardar(UUID.randomUUID(), borrador("Una mas", 0), como(ana)), "AP-CU161-07");
        CU160PedirAyudaTest.rechaza(
                () -> guardadas.guardar(UUID.randomUUID(), new Borrador("Titulo", "   ", null, 0), como(ana)),
                "AP-CU160-02");
    }

    @Test
    @DisplayName("Dada una respuesta guardada que se cambió y se archivó · Cuando la jefatura pide sus versiones"
            + " · Entonces ve cada texto con quien lo escribió, y ningún reintento agrega otra")
    void versiones() {
        UUID id = UUID.randomUUID();
        guardadas.guardar(id, borrador("Pago demorado", 0), como(ana));
        guardadas.guardar(id, borrador("Pago demorado", 0), como(ana));
        guardadas.guardar(id, new Borrador("Pago demorado", "Texto de Beto", null, 1), como(beto));
        guardadas.archivar(id, como(ana));
        guardadas.archivar(id, como(ana));

        var todas = guardadas.versiones(id, null, 20, como(ana));
        assertThat(todas.hayMas()).isFalse();
        assertThat(todas.elementos())
                .extracting(v -> v.version() + " " + v.texto() + " " + v.activa() + " "
                        + v.autor().soyYo())
                .containsExactly(
                        "3 Texto de Beto false true",
                        "2 Texto de Beto true false",
                        "1 Tu pago tarda hasta un dia habil. true true");
        var primera = guardadas.versiones(id, null, 2, como(ana));
        assertThat(primera.hayMas()).isTrue();
        assertThat(guardadas.versiones(id, 2L, 2, como(ana)).elementos()).hasSize(1);
        assertThatThrownBy(() -> guardadas.versiones(UUID.randomUUID(), null, 2, como(ana)))
                .isInstanceOf(ErroresDelChat.NoEncontrado.class);
    }

    @Test
    @DisplayName("reintento: archivar dos veces es lo mismo, libera el titulo y lo archivado ya no se edita")
    void archivar() {
        UUID id = UUID.randomUUID();
        guardadas.guardar(id, borrador("Pago demorado", 0), como(ana));

        guardadas.archivar(id, como(beto));
        guardadas.archivar(id, como(beto));

        assertThat(guardadas.listar(como(ana))).isEmpty();
        assertThat(contar("SELECT count(*) FROM conversaciones.respuesta_guardada WHERE id = ? AND version = 2", id))
                .isEqualTo(1);
        CU160PedirAyudaTest.rechaza(
                () -> guardadas.guardar(id, borrador("Pago demorado", 2), como(ana)), "AP-CU161-06");
        assertThat(guardadas
                        .guardar(UUID.randomUUID(), borrador("Pago demorado", 0), como(ana))
                        .version())
                .isEqualTo(1);
        assertThatThrownBy(() -> guardadas.archivar(UUID.randomUUID(), como(ana)))
                .isInstanceOf(ErroresDelChat.NoEncontrado.class);
    }

    @Test
    @DisplayName("Rechaza R-TKT-07: la base no admite dos activas con el mismo titulo ni saltarse una version")
    void enLaBase() {
        UUID id = UUID.randomUUID();
        guardadas.guardar(id, borrador("Pago demorado", 0), como(ana));
        guardadas.guardar(UUID.randomUUID(), borrador("Otra", 0), como(ana));

        assertThatThrownBy(() -> dslFixtura.execute(
                        "UPDATE conversaciones.respuesta_guardada SET titulo = 'OTRA', version = 2 WHERE id = ?", id))
                .hasMessageContaining("uq_respuesta_guardada_titulo_activa");
        assertThatThrownBy(() ->
                        dslFixtura.execute("UPDATE conversaciones.respuesta_guardada SET version = 5 WHERE id = ?", id))
                .hasMessageContaining("R-TKT-07");
    }

    @Test
    @DisplayName("concurrencia: dos operadores crean el mismo titulo a la vez y queda uno")
    void aLaVez() throws Exception {
        var r = CU152LimiteConcurrenteTest.enParalelo(
                2,
                i -> () ->
                        guardadas.guardar(UUID.randomUUID(), borrador("Pago demorado", 0), como(i == 0 ? ana : beto)));

        assertThat(r.stream().filter(VistaRespuesta.class::isInstance)).hasSize(1);
        assertThat(r.stream().filter(Throwable.class::isInstance).map(e -> codigo((Throwable) e)))
                .containsExactly("AP-CU161-05");
    }
}

package bo.aportaya.inversiones;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-123 · R-INV-11: lo que una persona pide correr a mano lo aprueba otra. Todo corre como {@code svc_inversiones}. */
class CU123DosPersonasTest extends BaseDeDosPersonas {

    @Test
    @DisplayName(
            "Dado un devengo pedido a mano · Cuando lo quiere aprobar quien lo pidió · Entonces AP-CU123-05 y no se devenga nada")
    void laMismaPersonaNo() {
        var corrida = pedida();

        assertThat(corrida.estado()).isEqualTo("PEDIDA");
        assertThatThrownBy(() -> aMano.aprobar(corrida.id(), quien))
                .satisfies(e -> assertThat(codigoDe(e)).isEqualTo("AP-CU123-05"));

        assertThat(devengos()).isZero();
        assertThat(deLaCorrida(corrida.clave(), "estado")).isEqualTo("PEDIDA");
    }

    @Test
    @DisplayName(
            "Dado un devengo pedido a mano · Cuando lo aprueba otra persona · Entonces corre una sola vez y queda escrito quién lo pidió y quién lo aprobó")
    void otraPersonaSi() {
        var corrida = pedida();

        var hecha = aMano.aprobar(corrida.id(), otra);
        var repetida = aMano.aprobar(corrida.id(), otra);

        assertThat(hecha.estado()).isEqualTo("OK");
        assertThat(repetida.resultado()).isEqualTo(hecha.resultado()).containsKey("devengadas");
        assertThat(devengos()).isEqualTo(1);
        assertThat(deLaCorrida(corrida.clave(), "pedida_por"))
                .isEqualTo(quien.usuarioId().toString());
        assertThat(deLaCorrida(corrida.clave(), "aprobada_por"))
                .isEqualTo(otra.usuarioId().toString());
    }

    @Test
    @DisplayName("concurrencia: cuatro aprobaciones a la vez corren el trabajo una sola vez")
    void aLaVez() throws Exception {
        var corrida = pedida();
        Callable<String> intento = () -> {
            try {
                return aMano.aprobar(corrida.id(), otra).estado();
            } catch (RuntimeException e) {
                return codigoDe(e);
            }
        };
        try (var hilos = Executors.newFixedThreadPool(4)) {
            for (var f : hilos.invokeAll(List.of(intento, intento, intento, intento))) {
                assertThat(f.get()).isIn("OK", "AP-CU123-04");
            }
        }
        assertThat(devengos()).isEqualTo(1);
        assertThat(deLaCorrida(corrida.clave(), "estado")).isEqualTo("OK");
    }

    @Test
    @DisplayName(
            "reintento: pedir con la misma clave devuelve la misma corrida; con otra fecha u otra persona, AP-CU123-03")
    void mismaClave() {
        String clave = clave();
        var primera = aMano.pedirDevengo(FECHA, MOTIVO, clave, quien);

        assertThat(aMano.pedirDevengo(FECHA, MOTIVO, clave, quien).id()).isEqualTo(primera.id());
        assertThatThrownBy(() -> aMano.pedirDevengo(FECHA.plusDays(1), MOTIVO, clave, quien))
                .satisfies(e -> assertThat(codigoDe(e)).isEqualTo("AP-CU123-03"));
        assertThatThrownBy(() -> aMano.pedirDevengo(FECHA, MOTIVO, clave, otra))
                .satisfies(e -> assertThat(codigoDe(e)).isEqualTo("AP-CU123-03"));
    }

    @Test
    @DisplayName("reintento: una corrida aprobada que se cayo se retoma cuando vence, y nunca por quien la pidio")
    void seRetoma() {
        var corrida = pedida();
        dslFixtura.execute(
                "update inversiones.corrida_trabajo set estado = 'EN_CURSO', aprobada_por = ?, iniciada_en = ?::timestamptz where id = ?",
                otra.usuarioId(),
                AHORA.get().atOffset(java.time.ZoneOffset.UTC),
                corrida.id());

        assertThatThrownBy(() -> aMano.aprobar(corrida.id(), otra))
                .satisfies(e -> assertThat(codigoDe(e)).isEqualTo("AP-CU123-04"));
        AHORA.set(AHORA.get().plus(Duration.ofMinutes(11)));
        assertThatThrownBy(() -> aMano.aprobar(corrida.id(), quien))
                .satisfies(e -> assertThat(codigoDe(e)).isEqualTo("AP-CU123-05"));

        assertThat(aMano.aprobar(corrida.id(), otra).estado()).isEqualTo("OK");
        assertThat(devengos()).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza aprobar el propio reintento de instrucciones; con otra persona corre con el limite pedido")
    void elReintentoTambien() {
        var corrida = aMano.pedirReintento(50, MOTIVO, clave(), quien);

        assertThatThrownBy(() -> aMano.aprobar(corrida.id(), quien))
                .satisfies(e -> assertThat(codigoDe(e)).isEqualTo("AP-CU123-05"));
        assertThat(aMano.aprobar(corrida.id(), otra).resultado()).containsKeys("aplicadas", "atascadas");
        assertThat(deLaCorrida(corrida.clave(), "parametro")).isEqualTo("50");
    }

    @Test
    @DisplayName("rechaza aprobar una que no existe o que corrio el reloj (AP-CU123-06)")
    void noAprobable() {
        String clave = "DEV-" + UUID.randomUUID();
        operaciones.devengar(FECHA, clave, "PROGRAMADO", sistema());
        UUID delReloj = UUID.fromString(deLaCorrida(clave, "id"));

        for (UUID id : List.of(UUID.randomUUID(), delReloj)) {
            assertThatThrownBy(() -> aMano.aprobar(id, otra))
                    .satisfies(e -> assertThat(codigoDe(e)).isEqualTo("AP-CU123-06"));
        }
    }

    private List<UUID> pendientes() {
        return aMano.pendientes(null, null, 100, otra).stream()
                .map(p -> p.corrida().id())
                .toList();
    }

    @Test
    @DisplayName(
            "Dado un devengo pedido a mano · Cuando otra persona lo rechaza con su motivo · Entonces no corre, deja de esperar y no se puede aprobar")
    void rechazada() {
        var corrida = pedida();
        assertThat(aMano.pendientes(null, null, 100, otra))
                .filteredOn(p -> p.corrida().id().equals(corrida.id()))
                .singleElement()
                .satisfies(p -> {
                    assertThat(p.alcance()).isPositive();
                    assertThat(p.motivo()).isEqualTo(MOTIVO);
                });
        assertThat(aMano.rechazar(corrida.id(), "No corresponde ese día", otra).estado())
                .isEqualTo("RECHAZADA");
        assertThat(aMano.rechazar(corrida.id(), "No corresponde ese día", otra).estado())
                .isEqualTo("RECHAZADA");

        assertThat(pendientes()).doesNotContain(corrida.id());
        assertThatThrownBy(() -> aMano.aprobar(corrida.id(), otra))
                .satisfies(e -> assertThat(codigoDe(e)).isEqualTo("AP-CU123-06"));
        assertThat(devengos()).isZero();
        assertThat(deLaCorrida(corrida.clave(), "motivo_rechazo")).isEqualTo("No corresponde ese día");
    }

    @Test
    @DisplayName(
            "Dado un devengo pedido a mano · Cuando quien lo pidió lo retira con su motivo · Entonces no corre y deja de esperar")
    void retirada() {
        var corrida = pedida();

        assertThat(aMano.rechazar(corrida.id(), "Lo pedí por error", quien).estado())
                .isEqualTo("RECHAZADA");

        assertThat(pendientes()).doesNotContain(corrida.id());
        assertThatThrownBy(() -> aMano.aprobar(corrida.id(), otra))
                .satisfies(e -> assertThat(codigoDe(e)).isEqualTo("AP-CU123-06"));
        assertThat(devengos()).isZero();
    }

    @Test
    @DisplayName("rechaza decir que no a una que ya corrio (AP-CU123-06)")
    void yaCorrio() {
        var corrida = pedida();
        aMano.aprobar(corrida.id(), otra);

        assertThatThrownBy(() -> aMano.rechazar(corrida.id(), "Tarde para decir que no", otra))
                .satisfies(e -> assertThat(codigoDe(e)).isEqualTo("AP-CU123-06"));
        assertThat(deLaCorrida(corrida.clave(), "estado")).isEqualTo("OK");
    }
}

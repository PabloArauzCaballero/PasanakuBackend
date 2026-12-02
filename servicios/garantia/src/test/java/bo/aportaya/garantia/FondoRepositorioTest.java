package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.infraestructura.FondoRepositorio;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * R1-03 (revision REV-1) · el contrato de idempotencia de {@link FondoRepositorio#registrarMovimiento}: la clave la da
 * el llamador, es obligatoria, y el resultado vacio significa "ese hecho ya estaba". Un escritor futuro no puede perder
 * un movimiento en silencio por una clave que el repositorio haya derivado por su cuenta.
 */
class FondoRepositorioTest extends BaseDeGarantia {

    private final FondoRepositorio fondos = new FondoRepositorio();

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private UUID fondo() {
        var escenario = fixtura.escenario(fixtura.usuario());
        UUID politica = fixtura.politica(escenario.grupoId(), "100.00", "50000.00", "50000.00", 3, "100000.00", 15);
        return fixtura.fondo(escenario.grupoId(), politica, "200.00");
    }

    private Optional<UUID> registrar(UUID fondo, UUID participante, String clave) {
        return transaccion.execute(t -> fondos.registrarMovimiento(
                dsl,
                fondo,
                "APORTE_PERIODICO",
                Dinero.de("10.00", Moneda.BOB),
                Dinero.de("210.00", Moneda.BOB),
                "PARTICIPANTE",
                participante,
                "Aporte al fondo",
                null,
                clave,
                OffsetDateTime.now()));
    }

    private int movimientos(UUID fondo) {
        return contar("SELECT count(*)::int FROM garantia.movimiento_fondo WHERE fondo_id = ?", fondo);
    }

    @Test
    @DisplayName("sin clave no hay movimiento: null o en blanco lanzan y no se escribe nada")
    void exigeLaClave() {
        UUID fondo = fondo();
        int antes = movimientos(fondo);

        assertThatThrownBy(() -> registrar(fondo, UUID.randomUUID(), null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("exige la clave");
        assertThatThrownBy(() -> registrar(fondo, UUID.randomUUID(), "  "))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(movimientos(fondo)).isEqualTo(antes);
    }

    @Test
    @DisplayName("la misma clave dos veces: el segundo vuelve VACIO (el hecho ya estaba) y queda un solo movimiento")
    void mismaClaveVuelveVacio() {
        UUID fondo = fondo();
        int antes = movimientos(fondo);
        UUID participante = UUID.randomUUID();

        assertThat(registrar(fondo, participante, "APORTE_PERIODICO|PERIODO-1|" + participante))
                .isPresent();
        assertThat(registrar(fondo, participante, "APORTE_PERIODICO|PERIODO-1|" + participante))
                .isEmpty();
        assertThat(movimientos(fondo)).isEqualTo(antes + 1);
    }

    @Test
    @DisplayName("la misma referencia en dos periodos con claves distintas son DOS movimientos: el repositorio no junta"
            + " hechos por su cuenta")
    void mismaReferenciaOtroHecho() {
        // Es el caso que la clave derivada dentro del repositorio (tipo|referencia) se tragaba en silencio: un
        // APORTE_PERIODICO con el participante como referencia se repite cada periodo.
        UUID fondo = fondo();
        int antes = movimientos(fondo);
        UUID participante = UUID.randomUUID();

        assertThat(registrar(fondo, participante, "APORTE_PERIODICO|PERIODO-1|" + participante))
                .isPresent();
        assertThat(registrar(fondo, participante, "APORTE_PERIODICO|PERIODO-2|" + participante))
                .isPresent();
        assertThat(movimientos(fondo)).isEqualTo(antes + 2);
    }
}

package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * F1.L2.M11 (regla 91.1.3 y 91.2.2, R-GAR-18) · contra PostgreSQL real: los importes de las tablas de garantia que
 * sobreviven al modelo A no son negativos (el signo lo da el tipo) y la clave de idempotencia es unica, con la BASE como
 * ultimo lugar donde la invariante todavia vale. Tres niveles: correcto (importe cero y positivo entran), limite (cero
 * exacto; la misma clave en OTRO fondo si entra) e invalido (negativo, clave repetida en el mismo fondo).
 */
class CU29ImportesNoNegativosTest extends BaseDeGarantia {

    private static final String INSERTAR =
            """
            INSERT INTO garantia.movimiento_fondo
                (id, fondo_id, tipo, monto, saldo_resultante, referencia_tipo, referencia_id,
                 descripcion, fecha, clave_idempotencia)
            VALUES (gen_random_uuid(), ?, 'APORTE_PERIODICO', ?, ?, 'PARTICIPANTE', ?, 'prueba', now(), ?)
            """;

    private UUID fondo(UUID usuario) {
        var escenario = fixtura.escenario(usuario);
        UUID politica = fixtura.politica(escenario.grupoId(), "100.00", "50000.00", "50000.00", 3, "100000.00", 15);
        return fixtura.fondo(escenario.grupoId(), politica, "100.00");
    }

    @Test
    @DisplayName(
            "rechaza R-GAR-18 · INVALIDO · un movimiento del fondo con monto o saldo negativo lo rechaza la base (ck_..._no_negativo)")
    void montoNegativoSeRechaza() {
        UUID fondo = fondo(fixtura.usuario());

        String porMonto = rechazaLaBase(
                INSERTAR,
                fondo,
                new BigDecimal("-0.01"),
                new BigDecimal("10.00"),
                UUID.randomUUID(),
                "k-" + UUID.randomUUID());
        String porSaldo = rechazaLaBase(
                INSERTAR,
                fondo,
                new BigDecimal("1.00"),
                new BigDecimal("-1.00"),
                UUID.randomUUID(),
                "k-" + UUID.randomUUID());

        assertThat(porMonto).contains("ck_movimiento_fondo_monto_no_negativo");
        assertThat(porSaldo).contains("ck_movimiento_fondo_saldo_resultante_no_negativo");
    }

    @Test
    @DisplayName(
            "rechaza R-GAR-14 · CORRECTO y LIMITE · cero y positivo entran; la clave repetida en el mismo fondo la rechaza el UNIQUE")
    void ceroEntraYLaClaveRepetidaNo() {
        UUID fondo = fondo(fixtura.usuario());
        UUID otroFondo = fondo(fixtura.usuario());
        String clave = "k-" + UUID.randomUUID();

        assertThat(rechazaLaBase(
                        INSERTAR, fondo, new BigDecimal("0.00"), new BigDecimal("0.00"), UUID.randomUUID(), clave))
                .as("cero exacto es un importe valido")
                .isEmpty();
        // La clave es por fondo: la misma clave en otro fondo entra.
        assertThat(rechazaLaBase(
                        INSERTAR, otroFondo, new BigDecimal("5.00"), new BigDecimal("5.00"), UUID.randomUUID(), clave))
                .isEmpty();

        transaccion.execute(estado -> {
            dsl.execute(INSERTAR, fondo, new BigDecimal("5.00"), new BigDecimal("5.00"), UUID.randomUUID(), clave);
            String repetida = rechazaLaBaseDentro(fondo, clave);
            assertThat(repetida).contains("uq_movimiento_fondo_clave");
            estado.setRollbackOnly();
            return null;
        });
    }

    private String rechazaLaBaseDentro(UUID fondo, String clave) {
        try {
            dsl.execute(INSERTAR, fondo, new BigDecimal("7.00"), new BigDecimal("7.00"), UUID.randomUUID(), clave);
            return "";
        } catch (RuntimeException e) {
            return raizDe(e);
        }
    }

    @Test
    @DisplayName(
            "rechaza R-GAR-18 · la base trae las 14 restricciones de R-GAR-18, validadas, sobre las tablas que sobreviven")
    void lasRestriccionesExisten() {
        int n = contar(
                """
                SELECT count(*) FROM pg_constraint
                WHERE connamespace = 'garantia'::regnamespace AND contype = 'c' AND convalidated
                  AND conname LIKE 'ck\\_%\\_no\\_negativo'
                """);
        assertThat(n).isEqualTo(14);
    }
}

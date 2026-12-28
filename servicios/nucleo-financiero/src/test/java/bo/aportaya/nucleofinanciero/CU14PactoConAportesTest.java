package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.aplicacion.CU14ReversarTransaccion.EntradaReverso;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** El productor contra el pacto que lee {@code aportes}: con dos pagos del mismo importe, solo el pago dice cual volvio. */
class CU14PactoConAportesTest extends BaseDeReparto {

    private static final String ARCHIVO = "contratos/pactos/nucleo-financiero-aportes-transaccion-reversada.json";

    private static JsonNode pacto() throws Exception {
        Path raiz = Path.of("").toAbsolutePath();
        while (!Files.isRegularFile(raiz.resolve(ARCHIVO))) {
            raiz = raiz.getParent();
        }
        return new ObjectMapper().readTree(Files.readString(raiz.resolve(ARCHIVO)));
    }

    private JsonNode reversarYLeerElAviso(UUID original) throws Exception {
        var pedido = conRolReal(() -> reversoCU.solicitar(
                new EntradaReverso(
                        UUID.randomUUID().toString(), original, "ERROR_OPERATIVO", "se cobro a quien no correspondia"),
                reversoCU.porComprobar(original, operadorDe(fixtura.usuario())),
                operadorDe(fixtura.usuario())));
        conRolReal(() -> reversoCU.autorizar(
                pedido.solicitudId(),
                reversoCU.porComprobar(
                        reversoCU
                                .verSolicitud(pedido.solicitudId(), operadorDe(fixtura.usuario()))
                                .transaccionOriginalId(),
                        operadorDe(fixtura.usuario())),
                operadorDe(fixtura.usuario())));
        return new ObjectMapper().readTree((String) dslFixtura.fetchValue(
                """
                        SELECT payload::text FROM nucleo_financiero.evento_dominio
                         WHERE tipo = 'nucleo_financiero.transaccion_reversada' AND payload->>'transaccionOriginalId' = ?
                        """,
                original.toString()));
    }

    private static UUID transaccion(String clave) {
        return (UUID) dslFixtura.fetchValue(
                "SELECT id FROM nucleo_financiero.transaccion_billetera WHERE clave_idempotencia = ?", clave);
    }

    @Test
    @DisplayName(
            "Dada una cuota pagada por la billetera · Cuando se reversa su aporte · Entonces el aviso a aportes dice qué pago se devolvió")
    void diceElPago() throws Exception {
        var quien = aporte("1000.00");
        var pago = cobrado(quien, "100.00");
        procesar(pago);
        procesar(cobrado(quien, "100.00"));

        var aviso = reversarYLeerElAviso(transaccion("aporte-cobrado:" + pago.pagoId()));

        assertThat(aviso.path("pagoId").asText()).isEqualTo(pago.pagoId().toString());
        pacto().path("campos").fieldNames().forEachRemaining(campo -> assertThat(aviso.has(campo))
                .as(campo)
                .isTrue());

        // Quien lo pidio y quien lo autorizo: identificadores de dos personas distintas, los mismos de la solicitud.
        var solicitud = dslFixtura.fetchOne(
                "SELECT solicitada_por, autorizada_por FROM nucleo_financiero.solicitud_reverso WHERE transaccion_original_id = ?",
                transaccion("aporte-cobrado:" + pago.pagoId()));
        assertThat(aviso.path("solicitadaPor").asText())
                .isEqualTo(solicitud.get("solicitada_por", UUID.class).toString());
        assertThat(aviso.path("autorizadaPor").asText())
                .isEqualTo(solicitud.get("autorizada_por", UUID.class).toString())
                .isNotEqualTo(aviso.path("solicitadaPor").asText());

        // La plata volvio y el mayor cuadra: el contra-asiento deja en cero cada cuenta que toco el aporte.
        assertThat(saldoDelLibro(quien.billetera())).isEqualByComparingTo("900.00");
        var cuentas = dslFixtura.fetch(
                """
                SELECT m.cuenta_id, SUM(m.debe) AS debe, SUM(m.haber) AS haber, SUM(m.debe) - SUM(m.haber) AS queda
                  FROM nucleo_financiero.movimiento_contable m
                 WHERE m.asiento_id IN (SELECT asiento_contable_id FROM nucleo_financiero.transaccion_billetera
                                         WHERE id IN (?, ?))
                 GROUP BY m.cuenta_id
                """,
                transaccion("aporte-cobrado:" + pago.pagoId()),
                UUID.fromString(aviso.path("transaccionReversoId").asText()));
        assertThat(cuentas).hasSize(2).allSatisfy(c -> {
            assertThat(c.get("debe", java.math.BigDecimal.class)).isEqualByComparingTo("100.00");
            assertThat(c.get("queda", java.math.BigDecimal.class)).isEqualByComparingTo("0.00");
        });

        // El reverso de un reembolso no es el de un pago: no inventa uno.
        var otro = cobrado(quien, "100.00");
        procesar(otro);
        var reembolso = reembolso(otro, "100.00");
        conRolReal(() -> reembolsos.procesar(reembolso));
        var delReembolso = reversarYLeerElAviso(transaccion("reembolso-ejecutado:" + reembolso.reembolsoId()));
        assertThat(delReembolso.has("pagoId")).isFalse();
        assertThat(delReembolso.path("origenId").asText())
                .isEqualTo(reembolso.reembolsoId().toString());
    }
}

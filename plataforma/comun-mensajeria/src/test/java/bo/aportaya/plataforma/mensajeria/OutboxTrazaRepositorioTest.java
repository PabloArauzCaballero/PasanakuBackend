package bo.aportaya.plataforma.mensajeria;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.UUID;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.slf4j.MDC;

/**
 * R12-03 (REV-12) · el outbox persiste (y el relevo reenvia aguas abajo) solo una traza valida. PostgreSQL real.
 */
class OutboxTrazaRepositorioTest extends BaseDePruebaMensajeria {

    @AfterEach
    void sinMdc() {
        MDC.clear();
    }

    @ParameterizedTest(name = "MDC «{0}» -> {1}")
    @CsvSource(
            value = {
                "85CBA161-E67E-4462-86DD-B7546DAE3215 | 85cba161-e67e-4462-86dd-b7546dae3215",
                "abc\\n2026 INFO linea forjada | CORRELACION",
                "sin-traza | CORRELACION"
            },
            delimiter = '|')
    @DisplayName("R12-03: una traza invalida en el MDC no se guarda en metadatos: se usa la del correlation_id")
    void soloTrazaValida(String enMdc, String esperado) {
        UUID correlacion = UUID.randomUUID();
        MDC.put("trazaId", enMdc.replace("\\n", "\n"));

        new Outbox(ESQUEMA)
                .emitir(
                        dsl,
                        new EventoDominio(
                                "nucleo_financiero.evento_de_prueba",
                                "prueba",
                                UUID.randomUUID(),
                                Map.of(),
                                correlacion));

        String guardado = dsl.select(DSL.field("metadatos->>'trace_id'", String.class))
                .from(DSL.table(DSL.name(ESQUEMA, "evento_dominio")))
                .where(DSL.field("correlation_id", UUID.class).eq(correlacion))
                .fetchOne(0, String.class);
        assertThat(guardado).isEqualTo("CORRELACION".equals(esperado) ? correlacion.toString() : esperado);
    }
}

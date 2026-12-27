package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.aportes.infraestructura.PersonasDeAportesRepositorio;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.jooq.DSLContext;
import org.jooq.ExecuteContext;
import org.jooq.ExecuteListener;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** ADR-098 · de quien es una cuota: la misma respuesta de siempre, leyendo solo lo de ese participante. */
class QuienDeLaCuotaRepositorioTest extends BaseDeAportes {

    private final PersonasDeAportesRepositorio personas = new PersonasDeAportesRepositorio();

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private Optional<UUID> quien(UUID cuota) {
        return transaccion.execute(t -> personas.deLaCuota(dsl, cuota));
    }

    private UUID cuotaDe(UUID titular) {
        UUID cuota = fixtura.obligacion(fixtura.usuario(), "500.00", -5).id();
        dslFixtura.execute("UPDATE aportes.obligacion_aporte SET titular_usuario_id = ? WHERE id = ?", titular, cuota);
        return cuota;
    }

    private void orden(UUID cuota, UUID pagador) {
        dslFixtura.execute(
                """
                INSERT INTO aportes.orden_cobro (id, obligacion_id, proveedor_id, monto_exacto, moneda, referencia_unica,
                    estado, emitida_en, expira_en, clave_idempotencia, usuario_pagador_id)
                VALUES (gen_random_uuid(), ?, ?, 500.00, 'BOB', ?, 'GENERADA', now(), now() + interval '1 hour', ?, ?)
                """,
                cuota,
                fixtura.proveedor("QR-" + cuota.toString().substring(0, 8), false, 1),
                "quien-" + cuota,
                "clave-" + cuota,
                pagador);
    }

    @Test
    @DisplayName(
            "correcto: la dice la cuota, y si no la tiene, la orden de cobro de ese participante; nadie se adivina")
    void laMismaRespuesta() {
        UUID titular = fixtura.usuario();
        UUID pagador = fixtura.usuario();

        UUID conTitular = cuotaDe(titular);
        orden(conTitular, pagador);
        UUID soloOrden = cuotaDe(null);
        orden(soloOrden, pagador);

        assertThat(quien(conTitular)).contains(titular);
        assertThat(quien(soloOrden)).contains(pagador);
        assertThat(quien(cuotaDe(null))).isEmpty();
        assertThat(quien(UUID.randomUUID())).isEmpty();
    }

    @Test
    @DisplayName("limite: con muchas cuotas de otras personas, lee solo las de esa")
    void leeSoloLasSuyas() throws Exception {
        UUID suya = cuotaDe(fixtura.usuario());
        orden(suya, fixtura.usuario());
        for (int i = 0; i < 25; i++) {
            UUID ajena = cuotaDe(fixtura.usuario());
            orden(ajena, fixtura.usuario());
        }

        // Con las estadisticas al dia, como en una base en uso: sin esto el plan depende de lo que dejaron otras
        // pruebas.
        dslFixtura.execute("ANALYZE aportes.obligacion_aporte, aportes.orden_cobro");

        JsonNode plan = plan(suya);

        assertThat(filasLeidas(plan)).as(plan.toPrettyString()).isLessThanOrEqualTo(5);
    }

    /** El plan real de la consulta que hace el repositorio, sin copiarla aca. */
    private JsonNode plan(UUID cuota) throws Exception {
        var consulta = new AtomicReference<String>();
        String json = transaccion.execute(t -> {
            DSLContext escuchada = DSL.using(dsl.configuration().deriveAppending(new ExecuteListener() {
                @Override
                public void renderEnd(ExecuteContext ctx) {
                    consulta.set(ctx.sql());
                }
            }));
            personas.deLaCuota(escuchada, cuota);
            // Con pocas filas el planificador prefiere recorrer la tabla: se le pide el plan que usaria con muchas.
            dsl.execute("SET LOCAL enable_seqscan = off");
            return dsl.fetchOne("EXPLAIN (ANALYZE, FORMAT JSON) " + consulta.get(), cuota)
                    .get(0, String.class);
        });
        return new ObjectMapper().readTree(json).get(0).get("Plan");
    }

    /** Las filas que leyo de una tabla, contando las que leyo y descarto. */
    private static double filasLeidas(JsonNode nodo) {
        double filas = nodo.has("Relation Name")
                ? (nodo.path("Actual Rows").asDouble()
                                + nodo.path("Rows Removed by Filter").asDouble())
                        * nodo.path("Actual Loops").asDouble()
                : 0;
        for (JsonNode hijo : nodo.path("Plans")) {
            filas += filasLeidas(hijo);
        }
        return filas;
    }
}

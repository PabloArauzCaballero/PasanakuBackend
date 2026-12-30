package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.cumplimiento.aplicacion.CU52AtenderReclamo.EntradaReclamo;
import bo.aportaya.cumplimiento.aplicacion.CU52AtenderReclamo.EntradaRespuesta;
import bo.aportaya.cumplimiento.aplicacion.CU52AtenderReclamo.SalidaReclamo;
import bo.aportaya.cumplimiento.dominio.DevolucionDelReclamo.Devolucion;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** CU-52 y R-CON-10 contra PostgreSQL real. Lo que sabe tarifas es un doble declarado; el pacto se prueba de los dos lados. */
class CU52DevolucionQueCorrespondeTest extends BaseDeCumplimiento {

    private final List<UUID> creadas = new ArrayList<>();
    private UUID persona;
    private UUID reclamo;
    private String punto;
    private ContextoSesion ctx;
    private ContextoSesion deLaPersona;

    @BeforeEach
    void reclamar() {
        persona = fixtura.usuario();
        punto = "APP-" + UUID.randomUUID().toString().substring(0, 8);
        gobiernoFixtura.puntoDeReclamo(punto, "APP", true);
        ctx = ContextoSesion.de(
                fixtura.usuario(), "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
        deLaPersona = ContextoSesion.de(
                persona, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
        reclamo = transaccion
                .execute(t -> reclamoCU.ingresar(
                        new EntradaReclamo(
                                persona,
                                punto,
                                "COMISION",
                                "BILLETERA",
                                new BigDecimal("18.00"),
                                "Me cobraron de mas",
                                "APP",
                                "BOB"),
                        deLaPersona))
                .reclamoId();
    }

    @AfterEach
    void levantar() {
        DEVOLUCIONES.caido = false;
        for (UUID id : creadas) {
            sinReferencias(
                    """
                    UPDATE cumplimiento.reclamo_cliente SET devolucion_comision_id = NULL, resultado = 'PARCIAL'
                     WHERE devolucion_comision_id = ?
                    """,
                    id);
            sinReferencias("DELETE FROM tarifas.devolucion_comision WHERE id = ?", id);
        }
    }

    private UUID devolucion(UUID deReclamo, UUID dePersona, String monto, String moneda, String estado) {
        var id = UUID.randomUUID();
        // La fila existe porque la base exige que la devolucion exista. Va sin su comision ni su factura, que son de
        // tarifas.
        sinReferencias(
                """
                INSERT INTO tarifas.devolucion_comision (id, devengo_id, motivo, detalle, monto_devuelto, forma, estado,
                       solicitada_en, clave_idempotencia)
                VALUES (?, ?, 'RECLAMO_PROCEDENTE', 'Dato de prueba', 18.00, 'ABONO_BILLETERA', 'SOLICITADA', now(), ?)
                """,
                id,
                UUID.randomUUID(),
                id.toString());
        creadas.add(id);
        DEVOLUCIONES.cargar(new Devolucion(id, deReclamo, dePersona, new BigDecimal(monto), moneda, estado));
        return id;
    }

    private void sinReferencias(String sql, Object... valores) {
        transaccionDelDueno.executeWithoutResult(t -> {
            dslFixtura.execute("SET LOCAL session_replication_role = replica");
            dslFixtura.execute(sql, valores);
        });
    }

    private SalidaReclamo responder(String resultado, UUID devolucionId) {
        return respuestaCU.responder(
                new EntradaRespuesta(reclamo, resultado, "Se reviso el cobro.", devolucionId), ctx);
    }

    private void sigueAbierto() {
        assertThat(contar(
                        "SELECT count(*)::int FROM cumplimiento.reclamo_cliente WHERE id = ? AND estado <> 'CERRADO'",
                        reclamo))
                .isEqualTo(1);
    }

    @ParameterizedTest(name = "{0} por {1}, {2}")
    @CsvSource({"FAVORABLE,18.00,EJECUTADA", "FAVORABLE,18.00,AUTORIZADA", "PARCIAL,10.00,EJECUTADA"})
    @DisplayName(
            "Dado un reclamo con monto y su devolución ya autorizada por el mismo monto · Cuando se responde a favor con esa devolución · Entonces el reclamo queda cerrado")
    void corresponde(String resultado, String monto, String estado) {
        assertThat(responder(resultado, devolucion(reclamo, persona, monto, "BOB", estado))
                        .estado())
                .isEqualTo("CERRADO");
    }

    @ParameterizedTest(name = "{0} {1} {2} {3}: {4}")
    @CsvSource({
        "FAVORABLE,17.99,BOB,EJECUTADA,monto reclamado",
        "FAVORABLE,18.01,BOB,EJECUTADA,monto reclamado",
        "PARCIAL,18.01,BOB,EJECUTADA,monto reclamado",
        "FAVORABLE,18.00,USD,EJECUTADA,moneda del reclamo",
        "FAVORABLE,18.00,BOB,SOLICITADA,todavia espera",
        "FAVORABLE,18.00,BOB,RECHAZADA,fue rechazada"
    })
    @DisplayName("rechaza otro monto, otra moneda y lo que nadie autorizó: el reclamo sigue abierto")
    void noCorresponde(String resultado, String monto, String moneda, String estado, String dice) {
        var id = devolucion(reclamo, persona, monto, moneda, estado);
        assertThatThrownBy(() -> responder(resultado, id))
                .hasMessageContaining(dice)
                .extracting("codigo")
                .hasToString("AP-CU52-10");
        sigueAbierto();
    }

    @Test
    @DisplayName(
            "rechaza la devolución de otro reclamo, de otra persona, sin reclamo o inexistente, con el mismo mensaje")
    void ajena() {
        for (UUID id : new UUID[] {
            devolucion(UUID.randomUUID(), persona, "18.00", "BOB", "EJECUTADA"),
            devolucion(reclamo, UUID.randomUUID(), "18.00", "BOB", "EJECUTADA"),
            devolucion(null, persona, "18.00", "BOB", "EJECUTADA"),
            UUID.randomUUID()
        }) {
            assertThatThrownBy(() -> responder("FAVORABLE", id)).hasMessageContaining("no es de este reclamo");
        }
        sigueAbierto();
    }

    @Test
    @DisplayName("rechaza cerrar si tarifas no contesta, dice que se pruebe de nuevo, y después cierra")
    void sinRespuesta() {
        var id = devolucion(reclamo, persona, "18.00", "BOB", "EJECUTADA");
        DEVOLUCIONES.caido = true;
        assertThatThrownBy(() -> responder("FAVORABLE", id))
                .hasMessageContaining("proba de nuevo")
                .extracting("codigo")
                .hasToString("AP-CU52-11");
        sigueAbierto();

        DEVOLUCIONES.caido = false;
        assertThat(responder("FAVORABLE", id).estado()).isEqualTo("CERRADO");
    }

    @Test
    @DisplayName(
            "reintento: con el reclamo ya cerrado, la misma respuesta es el mismo recibo aunque tarifas no conteste")
    void reintento() {
        var id = devolucion(reclamo, persona, "18.00", "BOB", "EJECUTADA");
        var primera = responder("FAVORABLE", id);
        DEVOLUCIONES.caido = true;
        assertThat(responder("FAVORABLE", id)).isEqualTo(primera);
    }

    @Test
    @DisplayName(
            "rechaza en la base la misma devolución en dos reclamos, aunque se escriba sin pasar por el caso de uso")
    void unaSola() {
        var id = devolucion(reclamo, persona, "18.00", "BOB", "EJECUTADA");
        responder("FAVORABLE", id);
        var otro = transaccion
                .execute(t -> reclamoCU.ingresar(
                        new EntradaReclamo(persona, punto, "COMISION", "BILLETERA", null, "Otro", "APP"), deLaPersona))
                .reclamoId();
        assertThatThrownBy(() -> dslFixtura.execute(
                        "UPDATE cumplimiento.reclamo_cliente SET devolucion_comision_id = ? WHERE id = ?", id, otro))
                .hasMessageContaining("uq_reclamo_cliente_devolucion");
    }
}

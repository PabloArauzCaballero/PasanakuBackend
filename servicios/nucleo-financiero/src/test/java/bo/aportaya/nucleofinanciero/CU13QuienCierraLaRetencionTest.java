package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.CU17BloquearPorAutoridad.EntradaBloqueo;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Traza;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** R-BIL-51: la base decide quien cierra cada retencion. Con SQL directo y el dueño del esquema: no ayuda ninguna fila oculta. */
class CU13QuienCierraLaRetencionTest extends BaseDeBilletera {

    private UUID titular;
    private UUID otraPersona;
    private UUID cuenta;

    @BeforeEach
    void preparar() {
        fixtura.tipoDeCambioDeHoy();
        titular = fixtura.usuario();
        otraPersona = fixtura.usuario();
        cuenta = fixtura.billetera(titular, "ESTANDAR", BigDecimal.ZERO);
        fixtura.acreditar(cuenta, new BigDecimal("1000.00"));
    }

    @AfterEach
    void limpiar() {
        fixtura.limpiarBilleteras();
    }

    private UUID retener(String motivo, String referencia, String vence) {
        UUID id = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO nucleo_financiero.retencion_saldo
                    (id, cuenta_billetera_id, motivo, referencia_tipo, referencia_id, monto, estado, expira_en, creada_en)
                VALUES (?, ?, ?, ?, ?, 200.00, 'VIGENTE', now() + ?::interval, now())
                """,
                id,
                cuenta,
                motivo,
                referencia,
                referencia == null ? null : UUID.randomUUID(),
                vence);
        return id;
    }

    private int cerrar(UUID retencion, String estado, UUID quien) {
        return dslFixtura.execute(
                "UPDATE nucleo_financiero.retencion_saldo SET estado = ?, liberada_por = ?, liberada_en = now() WHERE id = ?",
                estado,
                quien,
                retencion);
    }

    private String estadoDe(UUID retencion) {
        return dslFixtura
                .fetchOne("SELECT estado FROM nucleo_financiero.retencion_saldo WHERE id = ?", retencion)
                .get(0, String.class);
    }

    private UUID bloquear() {
        var bloqueo = transaccion.execute(t -> bloqueoCU.ejecutar(
                new EntradaBloqueo(
                        cuenta,
                        "JUZGADO",
                        "INMOVILIZACION",
                        "OF-" + UUID.randomUUID(),
                        Optional.of(Dinero.de("300.00", Moneda.BOB)),
                        "PARCIAL",
                        "https://oficios/x.pdf",
                        "a".repeat(64)),
                contextoDe(fixtura.usuario())));
        return bloqueo.bloqueoId();
    }

    private UUID retencionDe(UUID bloqueo) {
        return dslFixtura
                .fetchOne("SELECT retencion_id FROM nucleo_financiero.bloqueo_saldo WHERE id = ?", bloqueo)
                .get(0, UUID.class);
    }

    @ParameterizedTest(name = "{0} {1} -> {2}")
    @CsvSource({
        "ANTIFRAUDE,,LIBERADA",
        "ANTIFRAUDE,,EJECUTADA",
        "ANTIFRAUDE,,VENCIDA",
        "DISPUTA,,LIBERADA",
        "DISPUTA,,EJECUTADA",
        "INVERSION_VOLUNTARIA,ORDEN_INVERSION,LIBERADA",
        "INVERSION_VOLUNTARIA,ORDEN_INVERSION,EJECUTADA"
    })
    @DisplayName("rechaza que la cierre el titular; otra persona o el sistema, si")
    void elTitularNoCierraLoQueNoPuso(String motivo, String referencia, String estado) {
        UUID retencion = retener(motivo, referencia, "1 day");

        assertThatThrownBy(() -> cerrar(retencion, estado, titular)).hasMessageContaining("R-BIL-51");
        assertThat(estadoDe(retencion)).isEqualTo("VIGENTE");

        assertThat(cerrar(retencion, estado, otraPersona)).isEqualTo(1);
        assertThat(cerrar(retener(motivo, referencia, "1 day"), estado, null)).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"APORTE_PROGRAMADO", "COMISION_PENDIENTE"})
    @DisplayName("rechaza solo esas: las de sus propias operaciones el titular las cierra como antes")
    void lasDemasSiguenIgual(String motivo) {
        assertThat(cerrar(retener(motivo, null, "1 day"), "LIBERADA", titular)).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza cerrar la de una autoridad con el bloqueo vigente, sea quien sea y con cualquier desenlace")
    void laDeUnaAutoridadEsperaElLevantamiento() {
        UUID bloqueo = bloquear();
        UUID retencion = retencionDe(bloqueo);
        for (String estado : new String[] {"LIBERADA", "EJECUTADA", "VENCIDA"}) {
            for (UUID quien : new UUID[] {titular, otraPersona, null}) {
                assertThatThrownBy(() -> cerrar(retencion, estado, quien)).hasMessageContaining("R-BIL-51");
            }
        }
        assertThat(estadoDe(retencion)).isEqualTo("VIGENTE");

        transaccion.execute(t -> bloqueoCU.levantar(bloqueo, contextoDe(otraPersona)));
        assertThat(estadoDe(retencion)).isEqualTo("LIBERADA");
    }

    @Test
    @DisplayName("rechaza cerrar una de autoridad que no tiene ningun bloqueo: no hay prueba de que se haya levantado")
    void sinBloqueoNoSeCierra() {
        UUID retencion = retener("ORDEN_AUTORIDAD", null, "1 day");
        assertThatThrownBy(() -> cerrar(retencion, "LIBERADA", otraPersona)).hasMessageContaining("R-BIL-51");
    }

    @Test
    @DisplayName("rechaza cambiar el motivo, la referencia o la cuenta, solos o junto con el cierre")
    void noSeReetiqueta() {
        UUID disputa = retener("DISPUTA", null, "1 day");
        UUID inversion = retener("INVERSION_VOLUNTARIA", "ORDEN_INVERSION", "1 day");
        UUID otraCuenta = fixtura.billetera(otraPersona, "ESTANDAR", BigDecimal.ZERO);

        assertThatThrownBy(() -> dslFixtura.execute(
                        "UPDATE nucleo_financiero.retencion_saldo SET motivo = 'COMISION_PENDIENTE' WHERE id = ?",
                        disputa))
                .hasMessageContaining("R-BIL-51");
        assertThatThrownBy(() -> dslFixtura.execute(
                        "UPDATE nucleo_financiero.retencion_saldo SET motivo = 'COMISION_PENDIENTE', estado = 'LIBERADA', liberada_por = ? WHERE id = ?",
                        titular,
                        disputa))
                .hasMessageContaining("R-BIL-51");
        assertThatThrownBy(() -> dslFixtura.execute(
                        "UPDATE nucleo_financiero.retencion_saldo SET referencia_tipo = NULL WHERE id = ?", inversion))
                .hasMessageContaining("R-BIL-51");
        assertThatThrownBy(() -> dslFixtura.execute(
                        "UPDATE nucleo_financiero.retencion_saldo SET cuenta_billetera_id = ? WHERE id = ?",
                        otraCuenta,
                        disputa))
                .hasMessageContaining("R-BIL-51");
    }

    @Test
    @DisplayName("rechaza que una de autoridad con fecha pasada venza, y no frena el vencimiento de las demas")
    void elVencimientoSigueAndando() {
        UUID deAutoridad = retener("ORDEN_AUTORIDAD", null, "-1 hour");
        UUID[] vencidas = {
            retener("ANTIFRAUDE", null, "-1 hour"),
            retener("DISPUTA", null, "-1 hour"),
            retener("INVERSION_VOLUNTARIA", "ORDEN_INVERSION", "-1 hour")
        };
        transaccion.execute(t -> retencionCU.vencerCaducadas(ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()))));
        for (UUID vencida : vencidas) {
            assertThat(estadoDe(vencida)).isEqualTo("LIBERADA");
        }
        assertThat(estadoDe(deAutoridad)).isEqualTo("VIGENTE");
    }
}

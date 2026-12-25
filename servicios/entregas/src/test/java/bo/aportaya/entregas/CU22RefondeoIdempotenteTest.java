package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.entregas.aplicacion.CU22EntregarPozoCompleto;
import bo.aportaya.entregas.dominio.puertos.RecaudoDelPozo;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Traza;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * R10-05 (REV-10) · el refondeo es una operacion de dinero y su {@code Idempotency-Key} manda (regla 91.1.4): dos
 * disparos con la misma clave = UN refondeo, un evento, una escritura. Rol real {@code svc_entregas}; doble declarado:
 * solo {@code aportes}. Reproduce el caso de REV-10: el faltante sigue y aportes responde distinto entre los disparos.
 */
class CU22RefondeoIdempotenteTest extends BaseDeEntregas {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private static <T> T comoServicio(Supplier<T> acto) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_entregas");
            return acto.get();
        });
    }

    private static ContextoSesion operador() {
        return ContextoSesion.de(
                fixtura.usuario(), "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
    }

    private void aportesConfirma(FixturaDeEntregas.Escenario e, String confirmado) {
        aportesDoble.responde(new RecaudoDelPozo.Recaudo(
                e.periodoId(),
                e.grupoId(),
                OffsetDateTime.now(),
                Dinero.de("6000.00", Moneda.BOB),
                Dinero.de(confirmado, Moneda.BOB),
                Dinero.de("0.00", Moneda.BOB)));
    }

    private UUID conFaltante() {
        var e = fixtura.escenario(fixtura.usuario());
        aportesConfirma(e, "5000.00");
        UUID entregaId = comoServicio(() -> pozoCU.fondear(
                        new CU22EntregarPozoCompleto.Entrada(
                                e.grupoId(),
                                e.periodoId(),
                                e.turnoId(),
                                e.cupoId(),
                                e.participanteId(),
                                "TRANSFERENCIA_BANCARIA",
                                LocalDate.now(),
                                "fondeo-" + e.turnoId()),
                        operador()))
                .entregaId();
        aportesConfirma(e, "5500.00");
        return entregaId;
    }

    private int refondeos(UUID entregaId) {
        return contar(
                "SELECT count(*) FROM entregas.evento_dominio WHERE tipo = 'entregas.pozo_refondeado' AND agregado_id = ?",
                entregaId);
    }

    private BigDecimal confirmado(UUID entregaId) {
        return (BigDecimal) dslFixtura.fetchValue(
                "SELECT monto_confirmado FROM entregas.fondeo_entrega WHERE entrega_id = ?", entregaId);
    }

    @Test
    @DisplayName("rls · LIMITE · dos disparos con la MISMA clave: un refondeo, un evento, el mismo resultado")
    void mismaClave() {
        UUID entregaId = conFaltante();
        ContextoSesion tesoreria = operador();
        String clave = UUID.randomUUID().toString();

        var primera = comoServicio(() -> pozoCU.refondear(entregaId, clave, tesoreria));
        aportesConfirma(fixturaDe(entregaId), "5800.00"); // aportes ya diria otra cosa: el reintento NO vuelve a medir
        var segunda = comoServicio(() -> pozoCU.refondear(entregaId, clave, tesoreria));

        assertThat(refondeos(entregaId)).isEqualTo(1);
        assertThat(confirmado(entregaId)).isEqualByComparingTo("5500.00");
        assertThat(segunda.fondeoId()).isEqualTo(primera.fondeoId());
        assertThat(segunda.cifras().confirmado().monto()).isEqualByComparingTo("5500.00");
        assertThat(contar("SELECT count(*) FROM entregas.pedido_refondeo WHERE entrega_id = ?", entregaId))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("rls · CORRECTO · otra clave es otro pedido: vuelve a medir y deja su propio evento")
    void otraClave() {
        UUID entregaId = conFaltante();
        ContextoSesion tesoreria = operador();
        comoServicio(() -> pozoCU.refondear(entregaId, UUID.randomUUID().toString(), tesoreria));
        aportesConfirma(fixturaDe(entregaId), "6000.00");

        var segunda =
                comoServicio(() -> pozoCU.refondear(entregaId, UUID.randomUUID().toString(), tesoreria));

        assertThat(segunda.estadoDelFondeo()).isEqualTo("FONDEADO");
        assertThat(refondeos(entregaId)).isEqualTo(2);
    }

    @Test
    @DisplayName("rls · INVALIDO · la misma clave sobre OTRA entrega: AP-CU22-21 y nada se escribe")
    void mismaClaveOtraEntrega() {
        UUID primera = conFaltante();
        UUID otra = conFaltante();
        ContextoSesion tesoreria = operador();
        String clave = UUID.randomUUID().toString();
        aportesConfirma(fixturaDe(primera), "5500.00");
        comoServicio(() -> pozoCU.refondear(primera, clave, tesoreria));
        aportesConfirma(fixturaDe(otra), "5500.00");

        assertThatThrownBy(() -> comoServicio(() -> pozoCU.refondear(otra, clave, tesoreria)))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU22-21"));
        assertThat(refondeos(otra)).isZero();
        assertThat(confirmado(otra)).isEqualByComparingTo("5000.00");
    }

    /** El escenario de una entrega, para volver a contestar por su periodo. */
    private static FixturaDeEntregas.Escenario fixturaDe(UUID entregaId) {
        var r = dslFixtura.fetchOne(
                "SELECT grupo_id, periodo_id, turno_id, cupo_id, beneficiario_participante_id FROM entregas.entrega_fondo WHERE id = ?",
                entregaId);
        return new FixturaDeEntregas.Escenario(
                r.get(0, UUID.class),
                r.get(1, UUID.class),
                r.get(3, UUID.class),
                r.get(2, UUID.class),
                r.get(4, UUID.class));
    }
}

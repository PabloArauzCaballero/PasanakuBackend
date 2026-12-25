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
 * R4-17 (EJEC10) · Repetir el pedido de fondeo es una LECTURA de lo guardado y no reescribe cifras de dinero; volver a
 * medir el pozo es {@code refondear}, una escritura explicita con su rastro, que se rechaza despues de autorizar. Rol
 * real {@code svc_entregas}; doble declarado: solo {@code aportes}.
 */
class CU22RefondeoTest extends BaseDeEntregas {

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

    private UUID fondear(FixturaDeEntregas.Escenario e, ContextoSesion quien) {
        return comoServicio(() -> pozoCU.fondear(
                        new CU22EntregarPozoCompleto.Entrada(
                                e.grupoId(),
                                e.periodoId(),
                                e.turnoId(),
                                e.cupoId(),
                                e.participanteId(),
                                "TRANSFERENCIA_BANCARIA",
                                LocalDate.now(),
                                "fondeo-" + e.turnoId()),
                        quien))
                .entregaId();
    }

    private String estado(UUID entregaId) {
        return dslFixtura
                .fetchValue("SELECT estado FROM entregas.entrega_fondo WHERE id = ?", entregaId)
                .toString();
    }

    private BigDecimal confirmado(UUID entregaId) {
        return (BigDecimal) dslFixtura.fetchValue(
                "SELECT monto_confirmado FROM entregas.fondeo_entrega WHERE entrega_id = ?", entregaId);
    }

    private int refondeos(UUID entregaId) {
        return contar(
                "SELECT count(*) FROM entregas.evento_dominio WHERE tipo = 'entregas.pozo_refondeado' AND agregado_id = ?",
                entregaId);
    }

    @Test
    @DisplayName(
            "Dado un turno fondeado con faltante · Cuando se repite el pedido de fondeo · Entonces las cifras no se reescriben y la entrega sigue bloqueada")
    void repetirNoReescribe() {
        var e = fixtura.escenario(fixtura.usuario());
        aportesConfirma(e, "5000.00");
        UUID entregaId = fondear(e, operador());
        aportesConfirma(e, "6000.00"); // llegaron los aportes, pero nadie pidio refondear

        UUID otraVez = fondear(e, operador());

        assertThat(otraVez).isEqualTo(entregaId);
        assertThat(confirmado(entregaId)).isEqualByComparingTo("5000.00");
        assertThat(estado(entregaId)).isEqualTo("BLOQUEADA_POR_FONDO_INCOMPLETO");
        assertThat(refondeos(entregaId)).isZero();
    }

    @Test
    @DisplayName(
            "Dado un turno bloqueado al que ya le llegaron los aportes que faltaban · Cuando un operador pide el refondeo · Entonces la entrega se destraba con el pozo completo · Y queda registrado quién lo pidió")
    void refondeoExplicito() {
        var e = fixtura.escenario(fixtura.usuario());
        aportesConfirma(e, "5000.00");
        UUID entregaId = fondear(e, operador());
        aportesConfirma(e, "6000.00");
        ContextoSesion tesoreria = operador();

        var salida =
                comoServicio(() -> pozoCU.refondear(entregaId, UUID.randomUUID().toString(), tesoreria));

        assertThat(salida.estadoDelFondeo()).isEqualTo("FONDEADO");
        assertThat(confirmado(entregaId)).isEqualByComparingTo("6000.00");
        assertThat(estado(entregaId)).isEqualTo("PROGRAMADA");
        assertThat(refondeos(entregaId)).isEqualTo(1);
        assertThat(dslFixtura.fetchValue(
                        """
                        SELECT ejecutado_por FROM entregas.historial_estado_entrega
                         WHERE entrega_id = ? AND estado_nuevo = 'PROGRAMADA'""",
                        entregaId))
                .isEqualTo(tesoreria.usuarioId());
        assertThat(dslFixtura.fetchValue(
                        "SELECT fondeada_por FROM entregas.fondeo_entrega WHERE entrega_id = ?", entregaId))
                .isEqualTo(tesoreria.usuarioId());
    }

    @Test
    @DisplayName("rls · R4-17 · refondear de nuevo un fondeo completo devuelve el mismo y no escribe otra vez")
    void refondeoIdempotente() {
        var e = fixtura.escenario(fixtura.usuario());
        aportesConfirma(e, "5000.00");
        UUID entregaId = fondear(e, operador());
        aportesConfirma(e, "6000.00");
        var primera =
                comoServicio(() -> pozoCU.refondear(entregaId, UUID.randomUUID().toString(), operador()));

        var segunda =
                comoServicio(() -> pozoCU.refondear(entregaId, UUID.randomUUID().toString(), operador()));

        assertThat(segunda.fondeoId()).isEqualTo(primera.fondeoId());
        assertThat(segunda.estadoDelFondeo()).isEqualTo("FONDEADO");
        assertThat(refondeos(entregaId)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dada una entrega ya autorizada · Cuando se pide el refondeo · Entonces se rechaza con AP-CU22-17 y el monto autorizado no cambia")
    void despuesDeAutorizarSeRechaza() {
        var e = fixtura.escenario(fixtura.usuario());
        aportesConfirma(e, "6000.00");
        UUID entregaId = fondear(e, operador());
        comoServicio(() -> entregaCU.autorizar(entregaId, null, operador()));
        aportesConfirma(e, "5500.00"); // aportes cambio de opinion despues de la firma

        assertThatThrownBy(() -> comoServicio(
                        () -> pozoCU.refondear(entregaId, UUID.randomUUID().toString(), operador())))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        x -> assertThat(x.codigo().valor()).isEqualTo("AP-CU22-17"));
        assertThat(confirmado(entregaId)).isEqualByComparingTo("6000.00");
        assertThat(estado(entregaId)).isEqualTo("AUTORIZADA");
    }

    @Test
    @DisplayName("rls · R4-17 · refondear una entrega que no existe: AP-CU22-16")
    void entregaInexistente() {
        assertThatThrownBy(() -> comoServicio(() ->
                        pozoCU.refondear(UUID.randomUUID(), UUID.randomUUID().toString(), operador())))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        x -> assertThat(x.codigo().valor()).isEqualTo("AP-CU22-16"));
    }
}

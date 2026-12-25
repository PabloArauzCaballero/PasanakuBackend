package bo.aportaya.nucleofinanciero;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import bo.aportaya.nucleofinanciero.aplicacion.CU13RetenerSaldo;
import bo.aportaya.nucleofinanciero.aplicacion.CU13RetenerSaldo.EntradaRetencion;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Lo comun de CU-13 / CU-139 · el reclamo de entrega de una compra (R-BIL-40), por HTTP y con el rol real de la base. {@code tarifas}
 * es un doble que responde comision cero.
 */
abstract class BaseDeReclamoDeCompra extends BaseConRolReal {

    @Autowired
    CU13RetenerSaldo vencimiento;

    UUID compra;
    UUID retencion;
    UUID reclamo;

    @BeforeEach
    void compraRetenida() {
        new FixturaDeSistema(dslFixtura, fixtura).obligacionConAliados("BOB");
        nuevaCompra();
    }

    void nuevaCompra() {
        compra = UUID.randomUUID();
        reclamo = UUID.randomUUID();
        // Apartar el saldo pide el segundo factor y se prueba aparte (CU13CompraConfirmadaTest): aca ya esta apartado.
        retencion = transaccion
                .execute(t -> retencionCU.retener(
                        new EntradaRetencion(
                                billetera,
                                Dinero.de("40.00", Moneda.BOB),
                                "COMPRA_A_ALIADO",
                                Optional.empty(),
                                Optional.of("COMPRA_A_ALIADO"),
                                Optional.of(compra),
                                Optional.of(OffsetDateTime.now(ZoneOffset.UTC).plusDays(7))),
                        "ret-" + compra,
                        contextoDe(persona)))
                .retencionId();
    }

    Http congelar(UUID de, UUID conReclamo) {
        return enviar(
                UUID.randomUUID(),
                post("/billetera/retenciones/" + de + "/reclamo"),
                UUID.randomUUID(),
                "{\"reclamoId\":\"" + conReclamo + "\"}",
                "SERVICIO_PUBLICIDAD");
    }

    Http resolver(UUID de, UUID conReclamo, String aFavorDe) {
        return enviar(
                UUID.randomUUID(),
                post("/billetera/retenciones/" + de + "/reclamo/resolucion"),
                UUID.randomUUID(),
                "{\"reclamoId\":\"" + conReclamo + "\",\"aFavorDe\":\"" + aFavorDe + "\"}",
                "SERVICIO_PUBLICIDAD");
    }

    /** Lo que hace publicidad cuando el cliente muestra su codigo: marca y paga. */
    Http entregarConCodigo(UUID de) {
        var marca = enviar(
                UUID.randomUUID(),
                post("/billetera/retenciones/" + de + "/ejecucion-pendiente"),
                UUID.randomUUID(),
                "",
                "SERVICIO_PUBLICIDAD");
        return marca.estado() == 204
                ? enviar(
                        UUID.randomUUID(),
                        post("/billetera/retenciones/" + de + "/pago-a-aliado"),
                        UUID.randomUUID(),
                        "",
                        "SERVICIO_PUBLICIDAD")
                : marca;
    }

    void vencer() {
        vencimiento.vencerCaducadas(ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString())));
    }

    void yaPasoElPlazo(UUID de) {
        dslFixtura.execute(
                "UPDATE nucleo_financiero.retencion_saldo SET expira_en = now() - interval '1 hour' WHERE id = ?", de);
    }

    String estado(UUID de) {
        return dslFixtura
                .fetchOne("SELECT estado FROM nucleo_financiero.retencion_saldo WHERE id = ?", de)
                .get(0, String.class);
    }

    int pagos(UUID de) {
        return contar(
                "SELECT count(*)::int FROM nucleo_financiero.transaccion_billetera WHERE tipo = 'COMPRA_A_ALIADO' AND origen_id = ?",
                de);
    }

    List<String> liberaciones(UUID de) {
        return dslFixtura
                .fetch(
                        "SELECT payload->>'motivo' FROM nucleo_financiero.evento_dominio WHERE tipo = 'nucleo_financiero.retencion_liberada' AND agregado_id = ?",
                        de)
                .getValues(0, String.class);
    }
}

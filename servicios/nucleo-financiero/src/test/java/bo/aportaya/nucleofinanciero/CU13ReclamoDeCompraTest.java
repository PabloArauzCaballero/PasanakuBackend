package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import bo.aportaya.nucleofinanciero.aplicacion.CU13RetenerSaldo;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * CU-13 / CU-139 · el reclamo de entrega de una compra (R-BIL-40), por HTTP y con el rol real de la base. {@code tarifas}
 * es un doble que responde comision cero.
 */
class CU13ReclamoDeCompraTest extends BaseConRolReal {

    private static final int RONDAS = 10;

    @Autowired
    private CU13RetenerSaldo vencimiento;

    private UUID compra;
    private UUID retencion;
    private UUID reclamo;

    @BeforeEach
    void compraRetenida() {
        new FixturaDeSistema(dslFixtura, fixtura).obligacionConAliados("BOB");
        nuevaCompra();
    }

    private void nuevaCompra() {
        compra = UUID.randomUUID();
        reclamo = UUID.randomUUID();
        var r = enviar(
                persona,
                post("/billetera/retenciones"),
                UUID.randomUUID(),
                """
                {"cuentaBilleteraId":"%s","monto":{"monto":"40.00","moneda":"BOB"},"motivo":"COMPRA_A_ALIADO",
                 "referenciaTipo":"COMPRA_A_ALIADO","referenciaId":"%s"}"""
                        .formatted(billetera, compra));
        assertThat(r.estado()).as(r.crudo()).isEqualTo(201);
        retencion = UUID.fromString(r.json().path("retencionId").asText());
    }

    private Http congelar(UUID de, UUID conReclamo) {
        return enviar(
                UUID.randomUUID(),
                post("/billetera/retenciones/" + de + "/reclamo"),
                UUID.randomUUID(),
                "{\"reclamoId\":\"" + conReclamo + "\"}",
                "SERVICIO_PUBLICIDAD");
    }

    private Http resolver(UUID de, UUID conReclamo, String aFavorDe) {
        return enviar(
                UUID.randomUUID(),
                post("/billetera/retenciones/" + de + "/reclamo/resolucion"),
                UUID.randomUUID(),
                "{\"reclamoId\":\"" + conReclamo + "\",\"aFavorDe\":\"" + aFavorDe + "\"}",
                "SERVICIO_PUBLICIDAD");
    }

    /** Lo que hace publicidad cuando el cliente muestra su codigo: marca y paga. */
    private Http entregarConCodigo(UUID de) {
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

    private void vencer() {
        vencimiento.vencerCaducadas(ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString())));
    }

    private void yaPasoElPlazo(UUID de) {
        dslFixtura.execute(
                "UPDATE nucleo_financiero.retencion_saldo SET expira_en = now() - interval '1 hour' WHERE id = ?", de);
    }

    private String estado(UUID de) {
        return dslFixtura
                .fetchOne("SELECT estado FROM nucleo_financiero.retencion_saldo WHERE id = ?", de)
                .get(0, String.class);
    }

    private int pagos(UUID de) {
        return contar(
                "SELECT count(*)::int FROM nucleo_financiero.transaccion_billetera WHERE tipo = 'COMPRA_A_ALIADO' AND origen_id = ?",
                de);
    }

    private List<String> liberaciones(UUID de) {
        return dslFixtura
                .fetch(
                        "SELECT payload->>'motivo' FROM nucleo_financiero.evento_dominio WHERE tipo = 'nucleo_financiero.retencion_liberada' AND agregado_id = ?",
                        de)
                .getValues(0, String.class);
    }

    @Test
    @DisplayName(
            "Dada una compra con un reclamo de entrega abierto · Cuando pasa el vencimiento · Entonces la retención sigue vigente y la plata no vuelve sola")
    void congeladaNoVence() {
        UUID sinReclamo = retencion;
        nuevaCompra();
        assertThat(congelar(retencion, reclamo).estado()).isEqualTo(200);
        yaPasoElPlazo(sinReclamo);
        yaPasoElPlazo(retencion);

        vencer();

        assertThat(estado(sinReclamo))
                .as("la que no tiene reclamo vence como siempre")
                .isEqualTo("LIBERADA");
        assertThat(estado(retencion)).isEqualTo("VIGENTE");
        assertThat(saldos(billetera)).isEqualTo("960.00/40.00");
        assertThat(congelar(retencion, reclamo).estado())
                .as("repetir el mismo reclamo responde igual, aunque el plazo ya paso")
                .isEqualTo(200);
    }

    @Test
    @DisplayName(
            "Dado un reclamo de entrega abierto · Cuando soporte decide a favor del negocio · Entonces se paga una sola vez, el asiento cuadra y la decisión contraria se rechaza con AP-CU13-03")
    void aFavorDelNegocio() {
        congelar(retencion, reclamo);
        yaPasoElPlazo(retencion);

        var una = resolver(retencion, reclamo, "NEGOCIO");
        var repetida = resolver(retencion, reclamo, "NEGOCIO");

        assertThat(una.estado()).as(una.crudo()).isEqualTo(200);
        assertThat(una.json().path("aFavorDe").asText()).isEqualTo("NEGOCIO");
        assertThat(repetida.json()).isEqualTo(una.json());
        assertThat(resolver(retencion, reclamo, "CLIENTE").codigo()).isEqualTo("AP-CU13-03");
        assertThat(pagos(retencion)).isEqualTo(1);
        assertThat(saldos(billetera)).isEqualTo("960.00/0.00");
        var lados = dslFixtura.fetchOne(
                """
                SELECT SUM(monto) FILTER (WHERE m.sentido = 'DEBITO'), SUM(monto) FILTER (WHERE m.sentido = 'CREDITO')
                  FROM nucleo_financiero.movimiento_billetera m
                  JOIN nucleo_financiero.transaccion_billetera t ON t.id = m.transaccion_id
                 WHERE t.origen_id = ? AND t.tipo = 'COMPRA_A_ALIADO'
                """,
                retencion);
        assertThat(lados.get(0, java.math.BigDecimal.class))
                .isEqualByComparingTo("40.00")
                .isEqualByComparingTo(lados.get(1, java.math.BigDecimal.class));
        assertThat(liberaciones(retencion)).isEmpty();
    }

    @Test
    @DisplayName(
            "Dado un reclamo de entrega abierto · Cuando soporte decide a favor del cliente · Entonces la plata vuelve a su disponible, el libro no cambia y la decisión contraria se rechaza con AP-CU13-03")
    void aFavorDelCliente() {
        congelar(retencion, reclamo);

        var una = resolver(retencion, reclamo, "CLIENTE");
        var repetida = resolver(retencion, reclamo, "CLIENTE");

        assertThat(una.estado()).as(una.crudo()).isEqualTo(200);
        assertThat(una.json().path("aFavorDe").asText()).isEqualTo("CLIENTE");
        assertThat(repetida.json()).isEqualTo(una.json());
        assertThat(resolver(retencion, reclamo, "NEGOCIO").codigo()).isEqualTo("AP-CU13-03");
        assertThat(pagos(retencion)).isZero();
        assertThat(saldos(billetera)).isEqualTo("1000.00/0.00");
        assertThat(liberaciones(retencion)).as("un solo aviso").containsExactly("RECLAMO_RESUELTO");
    }

    @Test
    @DisplayName(
            "si el cliente muestra su código con el reclamo abierto, se paga y el reclamo queda cerrado a favor del negocio")
    void entregaConCodigoCierraElReclamo() {
        congelar(retencion, reclamo);

        assertThat(entregarConCodigo(retencion).estado()).isEqualTo(200);

        assertThat(resolver(retencion, reclamo, "CLIENTE").codigo()).isEqualTo("AP-CU13-03");
        assertThat(resolver(retencion, reclamo, "NEGOCIO").estado()).isEqualTo(200);
        assertThat(pagos(retencion)).isEqualTo(1);
        assertThat(saldos(billetera)).isEqualTo("960.00/0.00");
    }

    @Test
    @DisplayName(
            "rechaza · congelar lo vencido, lo entregado o lo cerrado (03) y un segundo reclamo o uno de otra compra (12)")
    void congelarLoQueNoCorresponde() {
        UUID primera = retencion;
        UUID suReclamo = reclamo;
        assertThat(congelar(primera, suReclamo).estado()).isEqualTo(200);
        assertThat(congelar(primera, UUID.randomUUID()).codigo()).isEqualTo("AP-CU13-12");

        nuevaCompra();
        assertThat(congelar(retencion, suReclamo).codigo()).isEqualTo("AP-CU13-12");
        assertThat(resolver(retencion, reclamo, "CLIENTE").codigo())
                .as("sin reclamo no hay nada que resolver")
                .isEqualTo("AP-CU13-12");
        assertThat(resolver(primera, reclamo, "NEGOCIO").codigo()).isEqualTo("AP-CU13-12");
        yaPasoElPlazo(retencion);
        assertThat(congelar(retencion, reclamo).codigo())
                .as("vencida aunque el trabajo todavia no paso")
                .isEqualTo("AP-CU13-03");

        nuevaCompra();
        assertThat(entregarConCodigo(retencion).estado()).isEqualTo(200);
        assertThat(congelar(retencion, reclamo).codigo()).isEqualTo("AP-CU13-03");
        assertThat(congelar(UUID.randomUUID(), reclamo).codigo()).isEqualTo("AP-CU13-03");
    }

    @Test
    @DisplayName(
            "rechaza · cancelar una compra en reclamo (AP-CU13-13); la persona tampoco la cierra ni congela ni resuelve (403)")
    void nadieMasLaMueve() {
        congelar(retencion, reclamo);

        var cancelar = enviar(
                UUID.randomUUID(),
                post("/billetera/retenciones/" + retencion + "/liberacion-de-compra"),
                UUID.randomUUID(),
                "",
                "SERVICIO_PUBLICIDAD");
        assertThat(cancelar.codigo()).isEqualTo("AP-CU13-13");
        for (String ruta : List.of("/reclamo", "/reclamo/resolucion")) {
            var intento = enviar(
                    persona,
                    post("/billetera/retenciones/" + retencion + ruta),
                    UUID.randomUUID(),
                    "{\"reclamoId\":\"" + reclamo + "\",\"aFavorDe\":\"CLIENTE\"}");
            assertThat(intento.estado()).as(ruta).isEqualTo(403);
        }
        assertThat(saldos(billetera)).isEqualTo("960.00/40.00");
    }

    @Test
    @DisplayName(
            "rechaza por R-BIL-40: la base no cierra una retención en reclamo sin resolverlo, ni deja cambiar o quitar el reclamo")
    void laBaseLoGarantiza() {
        congelar(retencion, reclamo);

        assertThatThrownBy(() -> dslFixtura.execute(
                        "UPDATE nucleo_financiero.retencion_saldo SET estado = 'LIBERADA', liberada_en = now() WHERE id = ?",
                        retencion))
                .hasMessageContaining("ck_retencion_reclamo");
        assertThatThrownBy(() -> dslFixtura.execute(
                        "UPDATE nucleo_financiero.retencion_saldo SET reclamo_id = NULL WHERE id = ?", retencion))
                .hasMessageContaining("R-BIL-40");
        assertThat(estado(retencion)).isEqualTo("VIGENTE");
    }

    /** Dos a la vez; devuelve las respuestas en orden. */
    private List<Http> juntos(Callable<Http> una, Callable<Http> otra) throws Exception {
        try (var hilos = Executors.newFixedThreadPool(2)) {
            var r = hilos.invokeAll(List.of(una, otra));
            return List.of(r.get(0).get(), r.get(1).get());
        }
    }

    @Test
    @DisplayName("concurrencia · congelar justo cuando vence: o queda congelada, o venció y no hay reclamo")
    void congelarYVencer() throws Exception {
        for (int i = 0; i < RONDAS; i++) {
            nuevaCompra();
            UUID de = retencion;
            UUID con = reclamo;
            dslFixtura.execute(
                    "UPDATE nucleo_financiero.retencion_saldo SET expira_en = clock_timestamp() + interval '15 milliseconds' WHERE id = ?",
                    de);
            var r = juntos(() -> congelar(de, con), () -> {
                Thread.sleep(15);
                vencer();
                return new Http(200, "{}");
            });
            boolean congelada = r.get(0).estado() == 200;
            vencer();
            assertThat(estado(de)).as("ronda " + i).isEqualTo(congelada ? "VIGENTE" : "LIBERADA");
            if (!congelada) {
                assertThat(r.get(0).codigo()).isEqualTo("AP-CU13-03");
            }
        }
    }

    @Test
    @DisplayName("concurrencia · el cliente muestra el código a la vez que soporte le devuelve la plata: va a uno solo")
    void codigoYDevolucion() throws Exception {
        for (int i = 0; i < RONDAS; i++) {
            nuevaCompra();
            UUID de = retencion;
            UUID con = reclamo;
            congelar(de, con);
            var r = juntos(() -> entregarConCodigo(de), () -> resolver(de, con, "CLIENTE"));
            unoSolo(de, r.get(0), r.get(1));
        }
    }

    @Test
    @DisplayName("concurrencia · dos decisiones contrarias a la vez: gana una y la otra recibe AP-CU13-03")
    void decisionesContrarias() throws Exception {
        for (int i = 0; i < RONDAS; i++) {
            nuevaCompra();
            UUID de = retencion;
            UUID con = reclamo;
            congelar(de, con);
            var r = juntos(() -> resolver(de, con, "NEGOCIO"), () -> resolver(de, con, "CLIENTE"));
            unoSolo(de, r.get(0), r.get(1));
        }
    }

    private void unoSolo(UUID de, Http alNegocio, Http alCliente) {
        String detalle = alNegocio.crudo() + alCliente.crudo();
        boolean cobro = alNegocio.estado() == 200;
        assertThat(alCliente.estado() == 200).as(detalle).isEqualTo(!cobro);
        assertThat((cobro ? alCliente : alNegocio).codigo()).as(detalle).isEqualTo("AP-CU13-03");
        assertThat(pagos(de)).isEqualTo(cobro ? 1 : 0);
        assertThat(estado(de)).isEqualTo(cobro ? "EJECUTADA" : "LIBERADA");
        assertThat(liberaciones(de)).hasSize(cobro ? 0 : 1);
    }

    @Test
    @DisplayName("concurrencia · la misma decisión repetida a la vez se ejecuta una sola vez y las dos responden igual")
    void mismaDecisionALaVez() throws Exception {
        for (String decision : List.of("NEGOCIO", "CLIENTE")) {
            nuevaCompra();
            UUID de = retencion;
            UUID con = reclamo;
            congelar(de, con);
            var r = juntos(() -> resolver(de, con, decision), () -> resolver(de, con, decision));
            assertThat(r.get(0).estado()).as(r.get(0).crudo()).isEqualTo(200);
            assertThat(r.get(1).json()).isEqualTo(r.get(0).json());
            assertThat(pagos(de) + liberaciones(de).size()).isEqualTo(1);
        }
    }
}

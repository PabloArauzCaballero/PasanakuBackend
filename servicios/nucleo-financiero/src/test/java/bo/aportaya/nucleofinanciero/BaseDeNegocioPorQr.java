package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import bo.aportaya.nucleofinanciero.dominio.ContenidoDeQr;
import bo.aportaya.nucleofinanciero.dominio.DestinoDeConfirmacion;
import bo.aportaya.nucleofinanciero.dominio.LigaduraDeRetiro;
import bo.aportaya.nucleofinanciero.dominio.Proposito;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;

/** Un negocio sintetico verificado, su cajero y los pedidos HTTP para emitir, leer y pagar su QR. */
abstract class BaseDeNegocioPorQr extends BaseConRolReal {

    protected UUID negocio;
    protected UUID cajero;

    /** La que se le presta a la obligacion con aliados si nacio sin cuenta del plan: la base se comparte y se devuelve igual. */
    private UUID cuentaPrestada;

    @BeforeEach
    void negocioActivo() {
        UUID obligacion = new FixturaDeSistema(dslFixtura, fixtura).obligacionConAliados("BOB");
        var declarada = dslFixtura.fetchOne(
                "SELECT cuenta_contable_id FROM nucleo_financiero.cuenta_billetera WHERE id = ?", obligacion);
        if (declarada.get(0) == null) {
            cuentaPrestada = contable.cuentaDeMovimiento("RC-5-" + codigoCorto(), "PASIVO", "ACREEDORA");
            dslFixtura.execute(
                    "UPDATE nucleo_financiero.cuenta_billetera SET cuenta_contable_id = ? WHERE id = ?",
                    cuentaPrestada,
                    obligacion);
        }
        negocio = UUID.randomUUID();
        cajero = fixtura.usuario();
        activo(negocio);
        representa(negocio, cajero, "VENTAS", "ACTIVO");
    }

    /** Como {@code BaseDeMayorDelSocio}: sin esto, otras clases verian al mismo socio repartido entre dos cuentas del plan. */
    @AfterEach
    void devolverLasBilleteras() {
        if (cuentaPrestada != null) {
            // Todas las que la heredaron, tambien la del negocio de prueba.
            dslFixtura.execute(
                    "UPDATE nucleo_financiero.cuenta_billetera SET cuenta_contable_id = NULL WHERE cuenta_contable_id = ?",
                    cuentaPrestada);
        }
    }

    protected void activo(UUID socio) {
        otros.contesta(
                "/publicidad/socios/" + socio,
                200,
                "{\"socioId\":\"" + socio + "\",\"nombre\":\"Comercio Sintetico\",\"ventasConfirmadas\":0}");
        // Condicion 84: antes de devolver plata de un negocio se pregunta su freno.
        otros.contesta(
                "/socios/interno/" + socio + "/freno",
                200,
                "{\"socioId\":\"" + socio + "\",\"frenado\":false,\"version\":0}");
    }

    protected void representa(UUID socio, UUID quien, String rol, String estado) {
        otros.contesta(
                "/socios/interno/" + socio + "/representantes/" + quien,
                200,
                """
                {"socioId":"%s","usuarioId":"%s","rol":"%s","estadoSocio":"%s"}"""
                        .formatted(socio, quien, rol, estado));
    }

    protected Http emitir(UUID quien, UUID socio, String monto) {
        String cuerpo = monto == null
                ? "{\"modalidad\":\"ESTATICO\"}"
                : "{\"modalidad\":\"DINAMICO\",\"monto\":{\"monto\":\"" + monto + "\",\"moneda\":\"BOB\"}}";
        return enviar(quien, post("/billeteras-de-socio/" + socio + "/qr"), null, cuerpo, "PORTAL_SOCIO");
    }

    protected String qr(String monto) {
        var r = emitir(cajero, negocio, monto);
        assertThat(r.estado()).as(r.crudo()).isEqualTo(201);
        return r.json().path("contenido").asText();
    }

    protected Http leer(String contenido) {
        return enviar(persona, "/billetera/qr/lecturas", null, "{\"contenido\":\"" + contenido + "\"}");
    }

    /** Con el segundo factor de ESTE pago, como lo manda la app. */
    protected Http pagar(UUID quien, UUID desde, String contenido, String monto, UUID clave) {
        return pagarCon(quien, desde, contenido, monto, clave, confirmacion(quien, desde, contenido, monto, clave));
    }

    protected Http pagarCon(UUID quien, UUID desde, String contenido, String monto, UUID clave, String evidencia) {
        String mfa = evidencia == null ? "" : ",\"evidenciaMfa\":\"" + evidencia + "\"";
        return enviar(
                quien,
                "/billetera/qr/pagos",
                clave,
                """
                {"contenido":"%s","cuentaOrigenId":"%s","monto":{"monto":"%s","moneda":"BOB"}%s}"""
                        .formatted(contenido, desde, monto, mfa));
    }

    protected String confirmacion(UUID quien, UUID desde, String contenido, String monto, UUID clave) {
        return identidad.ligada(
                "PAGO_QR",
                quien,
                UUID.randomUUID(),
                new LigaduraDeRetiro(
                                Proposito.PAGO_QR,
                                desde,
                                destinoDe(contenido),
                                EscenarioDeRetiro.bob(monto),
                                clave.toString())
                        .huella());
    }

    /** El {@code destinoDeConfirmacion} que devuelve {@code leerQr}, tambien cuando ya no se puede leer (usado, suspendido). */
    protected UUID destinoDe(String contenido) {
        UUID qr = new ContenidoDeQr("clave-de-prueba-de-los-qr-internos-0001")
                .verificar(contenido)
                .orElseThrow();
        UUID cobra = dslFixtura
                .fetchOne("SELECT cuenta_billetera_id FROM nucleo_financiero.qr_transferencia WHERE id = ?", qr)
                .get(0, UUID.class);
        return DestinoDeConfirmacion.dePagoQr(qr, cobra);
    }

    protected UUID cuentaDelNegocio() {
        return dslFixtura
                .fetchOne("SELECT id FROM nucleo_financiero.cuenta_billetera WHERE socio_comercial_id = ?", negocio)
                .get(0, UUID.class);
    }

    protected int pagosDe(UUID quien) {
        return contar(
                """
                SELECT count(*)::int FROM nucleo_financiero.transaccion_billetera
                 WHERE tipo = 'COMPRA_A_ALIADO' AND iniciada_por = ?
                """,
                quien);
    }
}

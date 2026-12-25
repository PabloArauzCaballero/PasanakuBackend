package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;

/** Un negocio sintetico verificado, su cajero y los pedidos HTTP para emitir, leer y pagar su QR. */
abstract class BaseDeNegocioPorQr extends BaseConRolReal {

    protected UUID negocio;
    protected UUID cajero;

    /** La obligacion con aliados solo si nacio sin cuenta del plan: la base se comparte entre clases y se la devuelve igual. */
    private UUID obligacionPrestada;

    @BeforeEach
    void negocioActivo() {
        UUID obligacion = new FixturaDeSistema(dslFixtura, fixtura).obligacionConAliados("BOB");
        var declarada = dslFixtura.fetchOne(
                "SELECT cuenta_contable_id FROM nucleo_financiero.cuenta_billetera WHERE id = ?", obligacion);
        if (declarada.get(0) == null) {
            obligacionPrestada = obligacion;
            declarar(obligacion, contable.cuentaDeMovimiento("RC-5-" + codigoCorto(), "PASIVO", "ACREEDORA"));
        }
        negocio = UUID.randomUUID();
        cajero = fixtura.usuario();
        activo(negocio);
        representa(negocio, cajero, "VENTAS", "ACTIVO");
    }

    /** Como {@code BaseDeMayorDelSocio}: sin esto, otras clases verian al mismo socio repartido entre dos cuentas del plan. */
    @AfterEach
    void devolverLasBilleteras() {
        if (obligacionPrestada != null) {
            declarar(obligacionPrestada, null);
            dslFixtura.execute(
                    "UPDATE nucleo_financiero.cuenta_billetera SET cuenta_contable_id = NULL WHERE socio_comercial_id = ?",
                    negocio);
        }
    }

    private void declarar(UUID billeteraDeSistema, UUID cuentaDelPlan) {
        dslFixtura.execute(
                "UPDATE nucleo_financiero.cuenta_billetera SET cuenta_contable_id = ? WHERE id = ?",
                cuentaDelPlan,
                billeteraDeSistema);
    }

    protected void activo(UUID socio) {
        otros.contesta(
                "/publicidad/socios/" + socio,
                200,
                "{\"socioId\":\"" + socio + "\",\"nombre\":\"Comercio Sintetico\",\"ventasConfirmadas\":0}");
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
        return enviar(quien, "/billeteras-de-socio/" + socio + "/qr", null, cuerpo, "PORTAL_SOCIO");
    }

    protected String qr(String monto) {
        var r = emitir(cajero, negocio, monto);
        assertThat(r.estado()).as(r.crudo()).isEqualTo(201);
        return r.json().path("contenido").asText();
    }

    protected Http leer(String contenido) {
        return enviar(persona, "/billetera/qr/lecturas", null, "{\"contenido\":\"" + contenido + "\"}");
    }

    protected Http pagar(UUID quien, UUID desde, String contenido, String monto, UUID clave) {
        return enviar(
                quien,
                "/billetera/qr/pagos",
                clave,
                """
                {"contenido":"%s","cuentaOrigenId":"%s","monto":{"monto":"%s","moneda":"BOB"}}"""
                        .formatted(contenido, desde, monto));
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

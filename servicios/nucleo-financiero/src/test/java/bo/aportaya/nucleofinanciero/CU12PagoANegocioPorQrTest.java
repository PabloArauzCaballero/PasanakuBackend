package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.aplicacion.CU14ReversarTransaccion;
import bo.aportaya.nucleofinanciero.aplicacion.CU14ReversarTransaccion.EntradaReverso;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** CU-12 · el QR interno con el rol real: entre personas (D7 del plan) y a un negocio, con saldo y al instante. */
class CU12PagoANegocioPorQrTest extends BaseConRolReal {

    @Autowired
    private CU14ReversarTransaccion reversos;

    private UUID negocio;
    private UUID cajero;

    @BeforeEach
    void negocioActivo() {
        UUID obligacion = new FixturaDeSistema(dslFixtura, fixtura).obligacionConAliados("BOB");
        if (dslFixtura
                        .fetchOne(
                                "SELECT cuenta_contable_id FROM nucleo_financiero.cuenta_billetera WHERE id = ?",
                                obligacion)
                        .get(0)
                == null) {
            UUID cuenta = contable.cuentaDeMovimiento("RC-5-" + codigoCorto(), "PASIVO", "ACREEDORA");
            dslFixtura.execute(
                    "UPDATE nucleo_financiero.cuenta_billetera SET cuenta_contable_id = ? WHERE id = ?",
                    cuenta,
                    obligacion);
        }
        negocio = UUID.randomUUID();
        cajero = fixtura.usuario();
        activo(negocio);
        representa(negocio, cajero, "VENTAS", "ACTIVO");
    }

    private void activo(UUID socio) {
        otros.contesta(
                "/publicidad/socios/" + socio,
                200,
                "{\"socioId\":\"" + socio + "\",\"nombre\":\"Comercio Sintetico\",\"ventasConfirmadas\":0}");
    }

    private void representa(UUID socio, UUID quien, String rol, String estado) {
        otros.contesta(
                "/socios/interno/" + socio + "/representantes/" + quien,
                200,
                """
                {"socioId":"%s","usuarioId":"%s","rol":"%s","estadoSocio":"%s"}"""
                        .formatted(socio, quien, rol, estado));
    }

    private Http emitir(UUID quien, UUID socio, String monto) {
        String cuerpo = monto == null
                ? "{\"modalidad\":\"ESTATICO\"}"
                : "{\"modalidad\":\"DINAMICO\",\"monto\":{\"monto\":\"" + monto + "\",\"moneda\":\"BOB\"}}";
        return enviar(quien, "/billeteras-de-socio/" + socio + "/qr", null, cuerpo, "PORTAL_SOCIO");
    }

    private String qr(String monto) {
        var r = emitir(cajero, negocio, monto);
        assertThat(r.estado()).as(r.crudo()).isEqualTo(201);
        return r.json().path("contenido").asText();
    }

    private Http leer(String contenido) {
        return enviar(persona, "/billetera/qr/lecturas", null, "{\"contenido\":\"" + contenido + "\"}");
    }

    private Http pagar(UUID quien, UUID desde, String contenido, String monto, UUID clave) {
        return enviar(
                quien,
                "/billetera/qr/pagos",
                clave,
                """
                {"contenido":"%s","cuentaOrigenId":"%s","monto":{"monto":"%s","moneda":"BOB"}}"""
                        .formatted(contenido, desde, monto));
    }

    private UUID cuentaDelNegocio() {
        return dslFixtura
                .fetchOne("SELECT id FROM nucleo_financiero.cuenta_billetera WHERE socio_comercial_id = ?", negocio)
                .get(0, UUID.class);
    }

    private int pagosDe(UUID quien) {
        return contar(
                "SELECT count(*)::int FROM nucleo_financiero.transaccion_billetera"
                        + " WHERE tipo = 'COMPRA_A_ALIADO' AND iniciada_por = ?",
                quien);
    }

    private static <T> List<T> aLaVez(List<Callable<T>> tareas) throws Exception {
        try (var hilos = Executors.newFixedThreadPool(tareas.size())) {
            var salidas = new ArrayList<T>();
            for (var f : hilos.invokeAll(tareas)) {
                salidas.add(f.get());
            }
            return salidas;
        }
    }

    @Test
    @DisplayName("D7 · entre personas: emitir, leer y pagar un QR con el rol real del servicio")
    void entrePersonas() {
        UUID quienCobra = fixtura.usuario();
        UUID suBilletera = fixtura.billetera(quienCobra, "ESTANDAR", BigDecimal.ZERO);
        var emitido = enviar(
                quienCobra,
                "/billetera/qr",
                null,
                "{\"cuentaBilleteraId\":\"" + suBilletera
                        + "\",\"modalidad\":\"DINAMICO\",\"monto\":{\"monto\":\"40.00\",\"moneda\":\"BOB\"}}");
        assertThat(emitido.estado()).as(emitido.crudo()).isEqualTo(201);
        String contenido = emitido.json().path("contenido").asText();

        var leido = leer(contenido);
        assertThat(leido.estado()).as(leido.crudo()).isEqualTo(200);
        assertThat(leido.json().path("destinatario").asText())
                .startsWith("****")
                .hasSize(8);
        assertThat(leido.crudo()).doesNotContain("\"nombre\"");
        UUID clave = UUID.randomUUID();
        var pagado = pagar(persona, billetera, contenido, "40.00", clave);
        assertThat(pagado.estado()).as(pagado.crudo()).isEqualTo(201);
        var repetido = pagar(persona, billetera, contenido, "40.00", clave);
        assertThat(repetido.json().path("transaccionId"))
                .isEqualTo(pagado.json().path("transaccionId"));
        assertThat(saldos(suBilletera)).isEqualTo("40.00/0.00");
        assertThat(saldos(billetera)).isEqualTo("960.00/0.00");
        // Emitir sobre la billetera de otro sigue siendo imposible aunque la tabla la escriba el sistema.
        assertThat(enviar(
                                persona,
                                "/billetera/qr",
                                null,
                                "{\"cuentaBilleteraId\":\"" + suBilletera + "\",\"modalidad\":\"ESTATICO\"}")
                        .codigo())
                .isEqualTo("AP-CU12-02");
    }

    @Test
    @DisplayName("correcto · el negocio cobra con importe: quien paga ve su nombre y el saldo es suyo al instante")
    void pagoInmediato() {
        String contenido = qr("150.00");
        var leido = leer(contenido);
        assertThat(leido.estado()).as(leido.crudo()).isEqualTo(200);
        assertThat(leido.json().path("negocio").path("nombre").asText()).isEqualTo("Comercio Sintetico");
        assertThat(leido.json().path("monto").path("monto").asText()).isEqualTo("150.00");

        UUID clave = UUID.randomUUID();
        var pagado = pagar(persona, billetera, contenido, "150.00", clave);

        assertThat(pagado.estado()).as(pagado.crudo()).isEqualTo(201);
        assertThat(pagado.json().path("saldoDespues").path("monto").asText()).isEqualTo("850.00");
        assertThat(saldos(billetera)).isEqualTo("850.00/0.00");
        // Disponible, no «por liberar»: en el local no hay retencion.
        assertThat(saldos(cuentaDelNegocio())).isEqualTo("150.00/0.00");
        UUID transaccion = UUID.fromString(pagado.json().path("transaccionId").asText());
        assertThat(asientoDe(transaccion))
                .containsExactly("PASIVO debe=150.00 haber=0.00 BOB", "PASIVO debe=0.00 haber=150.00 BOB");
        System.out.println("E1 ASIENTO pago a negocio 150.00 " + asientoDe(transaccion));
        assertThat(contar(
                        "SELECT count(*)::int FROM nucleo_financiero.retencion_saldo WHERE cuenta_billetera_id = ?",
                        billetera))
                .isZero();
        assertThat(pagar(persona, billetera, contenido, "150.00", UUID.randomUUID())
                        .codigo())
                .isEqualTo("AP-CU12-09");
    }

    @Test
    @DisplayName("limite · el estatico del mostrador se paga varias veces, una por clave; la misma clave, una sola")
    void estatico() {
        String contenido = qr(null);
        UUID clave = UUID.randomUUID();
        var a = pagar(persona, billetera, contenido, "10.00", clave);
        // Ya pagado: el comprobante se devuelve aunque publicidad no conteste o el negocio se haya suspendido.
        otros.contesta("/publicidad/socios/" + negocio, 500, "{}");
        var otraVez = pagar(persona, billetera, contenido, "10.00", clave);
        assertThat(otraVez.estado()).as(otraVez.crudo()).isEqualTo(201);
        assertThat(otraVez.json().path("transaccionId")).isEqualTo(a.json().path("transaccionId"));
        activo(negocio);
        assertThat(pagar(persona, billetera, contenido, "11.00", clave).codigo())
                .isEqualTo("AP-CU12-06");
        assertThat(pagar(persona, billetera, contenido, "10.00", UUID.randomUUID())
                        .estado())
                .isEqualTo(201);
        assertThat(pagosDe(persona)).isEqualTo(2);
        assertThat(saldos(cuentaDelNegocio())).isEqualTo("20.00/0.00");
        System.out.println("E1 IDEMPOTENCIA pago a negocio misma clave x2 -> tx "
                + a.json().path("transaccionId").equals(otraVez.json().path("transaccionId")) + ", total cobrado "
                + saldos(cuentaDelNegocio()) + " con 2 claves de 10.00");
    }

    @Test
    @DisplayName("concurrencia · ocho reintentos a la vez de la misma clave: un solo pago")
    void reintentosALaVez() throws Exception {
        String contenido = qr(null);
        UUID clave = UUID.randomUUID();
        var tareas = new ArrayList<Callable<Http>>();
        for (int i = 0; i < 8; i++) {
            tareas.add(() -> pagar(persona, billetera, contenido, "25.00", clave));
        }

        var salidas = aLaVez(tareas);

        assertThat(salidas).allSatisfy(s -> assertThat(s.estado()).as(s.crudo()).isEqualTo(201));
        assertThat(salidas.stream().map(s -> s.json().path("transaccionId").asText()))
                .containsOnly(salidas.get(0).json().path("transaccionId").asText());
        assertThat(pagosDe(persona)).isEqualTo(1);
        assertThat(saldos(billetera)).isEqualTo("975.00/0.00");
    }

    @Test
    @DisplayName("concurrencia · dos personas a la vez sobre el mismo QR con importe: lo paga una")
    void dosPagadores() throws Exception {
        UUID otra = fixtura.usuario();
        UUID suya = fixtura.billetera(otra, "ESTANDAR", BigDecimal.ZERO);
        fixtura.acreditar(suya, new BigDecimal("1000.00"));
        String contenido = qr("70.00");

        var salidas = aLaVez(List.<Callable<Http>>of(
                () -> pagar(persona, billetera, contenido, "70.00", UUID.randomUUID()),
                () -> pagar(otra, suya, contenido, "70.00", UUID.randomUUID())));

        assertThat(salidas.stream().map(Http::estado)).containsExactlyInAnyOrder(201, 422);
        assertThat(saldos(cuentaDelNegocio())).isEqualTo("70.00/0.00");
    }

    @Test
    @DisplayName("limite · todo el disponible si, un centavo mas no; y la billetera ajena tampoco")
    void bordesDelSaldo() {
        String contenido = qr(null);
        assertThat(pagar(persona, billetera, contenido, "1000.01", UUID.randomUUID())
                        .codigo())
                .isEqualTo("AP-CU12-01");
        assertThat(pagar(cajero, billetera, contenido, "1.00", UUID.randomUUID())
                        .codigo())
                .isEqualTo("AP-CU12-02");
        assertThat(pagar(persona, billetera, contenido, "0.00", UUID.randomUUID())
                        .codigo())
                .isEqualTo("AP-CU12-11");
        assertThat(pagar(persona, billetera, contenido, "1000.00", UUID.randomUUID())
                        .estado())
                .isEqualTo(201);
        assertThat(saldos(billetera)).isEqualTo("0.00/0.00");
    }

    @Test
    @DisplayName("invalido · negocio suspendido, publicidad caida, lenta o hablando de otro: no se paga")
    void negocioNoVerificable() {
        String contenido = qr("30.00");
        String ruta = "/publicidad/socios/" + negocio;
        otros.contesta(ruta, 404, "{}");
        assertThat(leer(contenido).codigo()).isEqualTo("AP-CU12-13");
        assertThat(pagar(persona, billetera, contenido, "30.00", UUID.randomUUID())
                        .codigo())
                .isEqualTo("AP-CU12-13");
        for (int estado : new int[] {500, 401, 403}) {
            otros.contesta(ruta, estado, "{}");
            assertThat(pagar(persona, billetera, contenido, "30.00", UUID.randomUUID())
                            .codigo())
                    .isEqualTo("AP-CU12-12");
        }
        otros.contesta(ruta, 200, "{\"socioId\":\"" + UUID.randomUUID() + "\",\"nombre\":\"Otro\"}");
        assertThat(leer(contenido).codigo()).isEqualTo("AP-CU12-12");
        activo(negocio);
        otros.tarda(ruta, 900);
        assertThat(leer(contenido).codigo()).isEqualTo("AP-CU12-12");
        assertThat(saldos(billetera)).isEqualTo("1000.00/0.00");
    }

    @Test
    @DisplayName("comision · con tarifa se asienta su linea; si tarifas no contesta no se paga (AP-CU12-14)")
    void comision() {
        String contenido = qr("100.00");
        otros.contesta("/comisiones/cotizaciones", 500, "{}");
        assertThat(pagar(persona, billetera, contenido, "100.00", UUID.randomUUID())
                        .codigo())
                .isEqualTo("AP-CU12-14");
        assertThat(saldos(billetera)).isEqualTo("1000.00/0.00");

        otros.contesta(
                "/comisiones/cotizaciones",
                200,
                """
                {"cotizacionId":"%s","montoComision":{"monto":"2.50","moneda":"BOB"},
                 "montoImpuesto":{"monto":"0.00","moneda":"BOB"},"montoTotal":{"monto":"2.50","moneda":"BOB"},
                 "validaHasta":"2030-01-01T00:00:00Z"}"""
                        .formatted(UUID.randomUUID()));
        var pagado = pagar(persona, billetera, contenido, "100.00", UUID.randomUUID());
        assertThat(pagado.estado()).as(pagado.crudo()).isEqualTo(201);
        assertThat(asientoDe(UUID.fromString(pagado.json().path("transaccionId").asText())))
                .containsExactlyInAnyOrder(
                        "PASIVO debe=100.00 haber=0.00 BOB",
                        "INGRESO debe=0.00 haber=2.50 BOB",
                        "PASIVO debe=0.00 haber=97.50 BOB");
        assertThat(saldos(cuentaDelNegocio())).isEqualTo("97.50/0.00");
    }

    @Test
    @DisplayName("emitir · solo ADMIN o VENTAS de un socio ACTIVO; ATENCION 403, quien no lo representa 404")
    void quienEmite() {
        representa(negocio, cajero, "ATENCION", "ACTIVO");
        assertThat(emitir(cajero, negocio, null).estado()).isEqualTo(403);
        representa(negocio, cajero, "ADMIN", "SUSPENDIDO");
        assertThat(emitir(cajero, negocio, null).codigo()).isEqualTo("AP-CU12-13");
        otros.contesta("/socios/interno/" + negocio + "/representantes/" + persona, 404, "{}");
        assertThat(emitir(persona, negocio, null).estado()).isEqualTo(404);
        otros.contesta("/socios/interno/" + negocio + "/representantes/" + cajero, 500, "{}");
        assertThat(emitir(cajero, negocio, null).estado()).isEqualTo(503);
        representa(negocio, cajero, "ADMIN", "ACTIVO");
        assertThat(emitir(cajero, negocio, "0.00").codigo()).isEqualTo("AP-CU12-07");
        assertThat(contar("SELECT count(*)::int FROM nucleo_financiero.qr_transferencia"))
                .isZero();
    }

    @Test
    @DisplayName("simulacion · el QR del negocio de prueba se paga por el mismo camino; si no esta activo, no se emite")
    void negocioDePrueba() {
        otros.contesta("/publicidad/socios/" + NEGOCIO_DE_PRUEBA, 404, "{}");
        String ruta = "/pagos-de-prueba/qr-de-negocio";
        assertThat(enviar(persona, ruta, null, "{}").codigo()).isEqualTo("AP-CU12-13");
        activo(NEGOCIO_DE_PRUEBA);
        var emitido = enviar(persona, ruta, null, "{\"monto\":{\"monto\":\"12.00\",\"moneda\":\"BOB\"}}");
        assertThat(emitido.estado()).as(emitido.crudo()).isEqualTo(201);
        assertThat(emitido.json().path("modalidad").asText()).isEqualTo("DINAMICO");
        String contenido = emitido.json().path("contenido").asText();
        assertThat(pagar(persona, billetera, contenido, "12.00", UUID.randomUUID())
                        .estado())
                .isEqualTo(201);
        assertThat(saldos(billetera)).isEqualTo("988.00/0.00");
    }

    @Test
    @DisplayName("reversa · CU-14 devuelve el pago y escribe el contra-asiento exacto")
    void reversa() {
        String contenido = qr("80.00");
        UUID transaccion = UUID.fromString(pagar(persona, billetera, contenido, "80.00", UUID.randomUUID())
                .json()
                .path("transaccionId")
                .asText());
        var solicitud = reversos.solicitar(
                new EntradaReverso(
                        "e1-" + transaccion,
                        transaccion,
                        "ERROR_OPERATIVO",
                        "Se cobro dos veces la misma venta en el mostrador del local."),
                operadorDe(fixtura.usuario()));

        var reverso = reversos.autorizar(solicitud.solicitudId(), operadorDe(fixtura.usuario()));

        assertThat(saldos(billetera)).isEqualTo("1000.00/0.00");
        assertThat(saldos(cuentaDelNegocio())).isEqualTo("0.00/0.00");
        assertThat(asientoDe(reverso.transaccionReversoId()))
                .containsExactly("PASIVO debe=80.00 haber=0.00 BOB", "PASIVO debe=0.00 haber=80.00 BOB");
        System.out.println("E1 CONTRA-ASIENTO pago a negocio 80.00 " + asientoDe(reverso.transaccionReversoId()));
    }
}

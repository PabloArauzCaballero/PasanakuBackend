package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import bo.aportaya.nucleofinanciero.aplicacion.CU14ReversarTransaccion;
import bo.aportaya.nucleofinanciero.aplicacion.CU14ReversarTransaccion.EntradaReverso;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** CU-12 · pagar a un negocio por su QR, con saldo y al instante: el asiento, la comision, la reversa y la simulacion. */
class CU12PagoANegocioPorQrTest extends BaseDeNegocioPorQr {

    /** Lo que tarifas cobraria por una compra en la tienda: 2,50. */
    private static final String PRECIO_DE_LA_TIENDA =
            """
            {"cotizacionId":"%s","montoComision":{"monto":"2.50","moneda":"BOB"},
             "montoImpuesto":{"monto":"0.00","moneda":"BOB"},"montoTotal":{"monto":"2.50","moneda":"BOB"},
             "validaHasta":"2030-01-01T00:00:00Z"}""";

    @Autowired
    private CU14ReversarTransaccion reversos;

    @Test
    @DisplayName(
            "Dado un QR con importe emitido por un negocio verificado · Cuando la persona lo lee y lo paga con su saldo · Entonces ve el nombre del negocio, y el negocio tiene el importe disponible al instante, sin retención · Y queda un asiento: debe el saldo de la persona y haber la obligación con el negocio")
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
        Asentado.exigir(dslFixtura, transaccion);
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
    @DisplayName("reintento · el QR del mostrador se paga una vez por clave; repetir la clave devuelve el mismo pago")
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
    @DisplayName(
            "Dado un pago a un negocio por QR y una tarifa cargada para la compra en la tienda · Cuando se paga · Entonces el negocio recibe el importe entero, porque el pago en el local no cobra comisión · Y no se le pregunta el precio a nadie")
    void sinComision() {
        otros.contesta(OtrosServicios.COTIZACIONES, 201, PRECIO_DE_LA_TIENDA.formatted(UUID.randomUUID()));

        var pagado = pagar(persona, billetera, qr("100.00"), "100.00", UUID.randomUUID());

        assertThat(pagado.estado()).as(pagado.crudo()).isEqualTo(201);
        assertThat(asientoDe(UUID.fromString(pagado.json().path("transaccionId").asText())))
                .containsExactlyInAnyOrder("PASIVO debe=100.00 haber=0.00 BOB", "PASIVO debe=0.00 haber=100.00 BOB");
        assertThat(saldos(cuentaDelNegocio())).isEqualTo("100.00/0.00");
        assertThat(otros.cotizaciones).isEmpty();
    }

    @Test
    @DisplayName(
            "Dado un entorno de prueba con su negocio de prueba activo · Cuando se pide su QR · Entonces se paga por el mismo camino que el de cualquier negocio · Y si el negocio no está activo no se emite")
    void negocioDePrueba() {
        otros.contesta("/publicidad/socios/" + NEGOCIO_DE_PRUEBA, 404, "{}");
        assertThat(enviar(persona, post("/pagos-de-prueba/qr-de-negocio"), null, "{}")
                        .codigo())
                .isEqualTo("AP-CU12-13");
        activo(NEGOCIO_DE_PRUEBA);
        var emitido = enviar(
                persona,
                post("/pagos-de-prueba/qr-de-negocio"),
                null,
                "{\"monto\":{\"monto\":\"12.00\",\"moneda\":\"BOB\"}}");
        assertThat(emitido.estado()).as(emitido.crudo()).isEqualTo(201);
        assertThat(emitido.json().path("modalidad").asText()).isEqualTo("DINAMICO");
        String contenido = emitido.json().path("contenido").asText();
        assertThat(pagar(persona, billetera, contenido, "12.00", UUID.randomUUID())
                        .estado())
                .isEqualTo(201);
        assertThat(saldos(billetera)).isEqualTo("988.00/0.00");
    }

    @Test
    @DisplayName(
            "Dado un pago a un negocio que se cobró por error · Cuando dos operadores lo reversan · Entonces la persona recupera el importe, el negocio lo pierde y nace el contra-asiento exacto")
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
                reversos.porComprobar(transaccion, operadorDe(persona)),
                operadorDe(fixtura.usuario()));

        var reverso = reversos.autorizar(
                solicitud.solicitudId(),
                reversos.porComprobar(transaccion, operadorDe(persona)),
                operadorDe(fixtura.usuario()));

        assertThat(saldos(billetera)).isEqualTo("1000.00/0.00");
        assertThat(saldos(cuentaDelNegocio())).isEqualTo("0.00/0.00");
        assertThat(asientoDe(reverso.transaccionReversoId()))
                .containsExactly("PASIVO debe=80.00 haber=0.00 BOB", "PASIVO debe=0.00 haber=80.00 BOB");
        System.out.println("E1 CONTRA-ASIENTO pago a negocio 80.00 " + asientoDe(reverso.transaccionReversoId()));
    }
}

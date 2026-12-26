package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-12 · el QR interno con el rol real: entre personas (D7 del plan), en paralelo y lo que no se paga ni se emite. */
class CU12PagoPorQrRechazadoTest extends BaseDeNegocioPorQr {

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
    @DisplayName("rls · entre personas: emitir, leer y pagar un QR con el rol real del servicio")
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
    @DisplayName("rechaza · un centavo más que el disponible, importe cero o billetera ajena; todo el disponible sí")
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
    @DisplayName("rechaza · negocio suspendido, o publicidad caída, lenta o hablando de otro: no se paga")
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
    @DisplayName(
            "rechaza · emitir sin ser ADMIN o VENTAS de un negocio ACTIVO: ATENCION 403, quien no lo representa 404")
    void quienEmite() {
        representa(negocio, cajero, "ATENCION", "ACTIVO");
        assertThat(emitir(cajero, negocio, null).estado()).isEqualTo(403);
        representa(negocio, cajero, "ADMIN", "SUSPENDIDO");
        assertThat(emitir(cajero, negocio, null).codigo()).isEqualTo("AP-CU12-13");
        otros.contesta("/socios/interno/" + negocio + "/representantes/" + persona, 404, "{\"codigo\":\"AP-VAL-05\"}");
        assertThat(emitir(persona, negocio, null).estado()).isEqualTo(404);
        otros.contesta("/socios/interno/" + negocio + "/representantes/" + cajero, 500, "{}");
        assertThat(emitir(cajero, negocio, null).estado()).isEqualTo(503);
        representa(negocio, cajero, "ADMIN", "ACTIVO");
        assertThat(emitir(cajero, negocio, "0.00").codigo()).isEqualTo("AP-CU12-07");
        assertThat(contar("SELECT count(*)::int FROM nucleo_financiero.qr_transferencia"))
                .isZero();
    }
}

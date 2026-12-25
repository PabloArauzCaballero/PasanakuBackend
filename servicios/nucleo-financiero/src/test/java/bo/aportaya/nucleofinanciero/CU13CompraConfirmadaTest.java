package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import bo.aportaya.nucleofinanciero.dominio.LigaduraDeRetiro;
import bo.aportaya.nucleofinanciero.dominio.Proposito;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-13 / CU-139 · apartar el saldo de una compra pide siempre el segundo factor de quien compra. El pedido es el que manda
 * {@code publicidad} con el token de la persona (doble declarado, regla 65). Rol real y validador real.
 */
class CU13CompraConfirmadaTest extends BaseConRolReal {

    private final UUID publicacion = UUID.randomUUID();
    private final UUID socio = UUID.randomUUID();
    private final UUID compra = UUID.randomUUID();
    private final OffsetDateTime vence = OffsetDateTime.parse("2030-01-01T00:00:00Z");

    private UUID destino(UUID cual, UUID deQuien) {
        var r = enviar(
                persona,
                post("/billetera/compras/destino"),
                null,
                "{\"publicacionId\":\"" + cual + "\",\"socioComercialId\":\"" + deQuien + "\"}");
        assertThat(r.estado()).as(r.crudo()).isEqualTo(200);
        assertThat(r.json().has("destinatario")
                        && !r.json().path("destinatario").isNull())
                .isFalse();
        return UUID.fromString(r.json().path("destinoDeConfirmacion").asText());
    }

    private String evidencia(UUID destino, String monto, String claveDeCompra) {
        return identidad.ligada("COMPRA", persona, UUID.randomUUID(), huella(destino, monto, claveDeCompra));
    }

    private String huella(UUID destino, String monto, String claveDeCompra) {
        return new LigaduraDeRetiro(Proposito.COMPRA, billetera, destino, EscenarioDeRetiro.bob(monto), claveDeCompra)
                .huella();
    }

    private Http retener(String motivo, UUID clave, String monto, String confirmacion) {
        return enviar(
                persona,
                post("/billetera/retenciones"),
                clave,
                """
                {"cuentaBilleteraId":"%s","monto":{"monto":"%s","moneda":"BOB"},"motivo":"%s",
                 "referenciaTipo":"COMPRA_A_ALIADO","referenciaId":"%s","expiraEn":"%s"%s%s}"""
                        .formatted(
                                billetera,
                                monto,
                                motivo,
                                compra,
                                vence,
                                "COMPRA_A_ALIADO".equals(motivo) ? ",\"socioComercialId\":\"" + socio + "\"" : "",
                                confirmacion));
    }

    private String confirmacion(UUID cual, String claveDeCompra, String evidencia) {
        return ",\"confirmacionDeCompra\":{\"publicacionId\":\"" + cual + "\",\"claveDeCompra\":\"" + claveDeCompra
                + "\",\"evidenciaMfa\":\"" + evidencia + "\"}";
    }

    private int consumidas() {
        return contar(
                "SELECT count(*)::int FROM nucleo_financiero.evidencia_mfa_consumida WHERE usuario_id = ? AND proposito = 'COMPRA'",
                persona);
    }

    @Test
    @DisplayName(
            "Dada una compra en la tienda · Cuando quien compra la confirma con su segundo factor · Entonces su saldo queda apartado una vez y la evidencia gastada · Y repetir el pedido devuelve la misma retención sin pedir otra")
    void confirmada() {
        UUID clave = UUID.randomUUID();
        String conLoSuyo =
                confirmacion(publicacion, "compra-1", evidencia(destino(publicacion, socio), "60.00", "compra-1"));

        var apartado = retener("COMPRA_A_ALIADO", clave, "60.00", conLoSuyo);

        assertThat(apartado.estado()).as(apartado.crudo()).isEqualTo(201);
        assertThat(saldos(billetera)).isEqualTo("940.00/60.00");
        for (String otraVez : new String[] {conLoSuyo, ""}) {
            var repetido = retener("COMPRA_A_ALIADO", clave, "60.00", otraVez);
            assertThat(repetido.estado()).as(repetido.crudo()).isEqualTo(201);
            assertThat(repetido.json().path("retencionId"))
                    .isEqualTo(apartado.json().path("retencionId"));
        }
        assertThat(saldos(billetera)).isEqualTo("940.00/60.00");
        assertThat(consumidas()).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "rechaza · sin confirmar AP-CU13-12; de otra publicacion, negocio, importe, clave o vencida AP-CU13-13")
    void sinConfirmar() {
        UUID clave = UUID.randomUUID();
        UUID suyo = destino(publicacion, socio);
        assertThat(retener("COMPRA_A_ALIADO", clave, "60.00", "").codigo()).isEqualTo("AP-CU13-12");
        var malas = new LinkedHashMap<String, String>();
        malas.put("otra publicacion", evidencia(destino(UUID.randomUUID(), socio), "60.00", "compra-1"));
        malas.put("otro negocio", evidencia(destino(publicacion, UUID.randomUUID()), "60.00", "compra-1"));
        malas.put("otro importe", evidencia(suyo, "6.00", "compra-1"));
        malas.put("otra clave", evidencia(suyo, "60.00", "compra-2"));
        malas.put("vencida", identidad.ligadaVencida("COMPRA", persona, huella(suyo, "60.00", "compra-1")));
        malas.put("inventada", "inventada");
        malas.forEach((cual, mala) -> assertThat(
                        retener("COMPRA_A_ALIADO", clave, "60.00", confirmacion(publicacion, "compra-1", mala))
                                .codigo())
                .as(cual)
                .isEqualTo("AP-CU13-13"));
        assertThat(saldos(billetera)).isEqualTo("1000.00/0.00");
        assertThat(consumidas()).isZero();
    }

    @Test
    @DisplayName("rechaza · la confirmacion de compra con otro motivo (AP-CU13-05); los otros motivos no la piden")
    void otroMotivo() {
        String ajena = confirmacion(publicacion, "c", evidencia(destino(publicacion, socio), "10.00", "c"));
        assertThat(retener("DISPUTA", UUID.randomUUID(), "10.00", ajena).codigo())
                .isEqualTo("AP-CU13-05");
        assertThat(retener("DISPUTA", UUID.randomUUID(), "10.00", "").estado()).isEqualTo(201);
    }

    @Test
    @DisplayName("concurrencia · ocho pedidos de la misma compra confirmada: una sola retencion")
    void aLaVez() throws Exception {
        UUID clave = UUID.randomUUID();
        String conLoSuyo =
                confirmacion(publicacion, "compra-1", evidencia(destino(publicacion, socio), "60.00", "compra-1"));
        var tareas = new ArrayList<Callable<Http>>();
        for (int i = 0; i < 8; i++) {
            tareas.add(() -> retener("COMPRA_A_ALIADO", clave, "60.00", conLoSuyo));
        }
        try (var hilos = Executors.newFixedThreadPool(8)) {
            for (var f : hilos.invokeAll(tareas)) {
                assertThat(f.get().estado()).as(f.get().crudo()).isEqualTo(201);
            }
        }
        assertThat(saldos(billetera)).isEqualTo("940.00/60.00");
        assertThat(consumidas()).isEqualTo(1);
    }
}

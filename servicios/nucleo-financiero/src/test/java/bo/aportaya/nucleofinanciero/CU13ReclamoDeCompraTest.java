package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-13 / CU-139 · congelar y resolver el reclamo de entrega de una compra (R-BIL-40): los casos y sus rechazos. */
class CU13ReclamoDeCompraTest extends BaseDeReclamoDeCompra {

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
            "concurrencia · si el cliente muestra su código con el reclamo abierto, se paga y el reclamo queda cerrado a favor del negocio")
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
}

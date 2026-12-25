package bo.aportaya.publicidad.infraestructura;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.publicidad.dominio.BilleteraDeCompras.Apartado;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Lo que publicidad le pide a nucleo al comprar: los mismos bytes en cada reintento, y la confirmacion solo si la hay. */
class CuerpoDeLaRetencionTest extends BaseDeBilleteraPorHttp {

    @Test
    @DisplayName("reintento: el cuerpo es el mismo byte por byte, también desde otro proceso; núcleo compara la huella")
    void cuerpoEstable() throws IOException {
        var a = new Apartado(
                RETENCION,
                TRANSACCION,
                new BigDecimal("120.00"),
                "BOB",
                VENCE.withOffsetSameInstant(ZoneOffset.ofHours(-4)),
                UUID.fromString("00000000-0000-4000-8000-00000000000a"),
                "clave-de-la-persona",
                java.util.Optional.of("evidencia-sintetica"));
        contra(503, "", SERVICIO).retener(a, "k");
        assertThat(cuerpoRecibido.get())
                .isEqualTo("{\"cuentaBilleteraId\":\"" + TRANSACCION
                        + "\",\"monto\":{\"monto\":\"120.00\",\"moneda\":\"BOB\"},\"motivo\":\"COMPRA_A_ALIADO\","
                        + "\"referenciaTipo\":\"COMPRA_A_ALIADO\",\"referenciaId\":\"" + RETENCION
                        + "\",\"expiraEn\":\"2026-12-11T12:00:00Z\",\"confirmacionDeCompra\":{\"publicacionId\":"
                        + "\"00000000-0000-4000-8000-00000000000a\",\"claveDeCompra\":\"clave-de-la-persona\","
                        + "\"evidenciaMfa\":\"evidencia-sintetica\"}}");
    }

    @Test
    @DisplayName("límite: sin confirmación no viaja el campo entero (vacío sería un 400 de esquema); decide núcleo")
    void retenerSinConfirmacion() throws IOException {
        for (String falta : new String[] {null, " "}) {
            var a = apartado(BigDecimal.TEN);
            contra(422, error("AP-CU13-12"), SERVICIO)
                    .retener(
                            new Apartado(
                                    a.compraId(),
                                    a.cuentaBilleteraId(),
                                    a.monto(),
                                    a.moneda(),
                                    a.expiraEn(),
                                    a.publicacionId(),
                                    a.claveDeCompra(),
                                    java.util.Optional.ofNullable(falta)),
                            "k");
            assertThat(cuerpoRecibido.get())
                    .contains("COMPRA_A_ALIADO")
                    .doesNotContain("confirmacionDeCompra")
                    .doesNotContain("evidenciaMfa");
        }
    }
}

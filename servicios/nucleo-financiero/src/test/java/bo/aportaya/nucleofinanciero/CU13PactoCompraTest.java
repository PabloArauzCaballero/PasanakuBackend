package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-13 / CU-139 · el pacto de la compra con la confirmacion EXIGIDA, como en produccion. */
class CU13PactoCompraTest extends BaseDePactoDeCompra {

    @Test
    @DisplayName("cuadre · retener confirmada, marcar la entrega y pagar: el negocio recibe lo suyo una sola vez")
    void compraEntregada() throws Exception {
        cumple("retener-confirmada");
        cumple("retener-repetida");
        assertThat(saldos(billetera)).isEqualTo("940.00/60.00");
        cumple("marcar-entrega");
        cumple("marcar-entrega"); // «repetirla responde 204»
        cumple("liberar-ya-entregada");
        cumple("pagar");
        cumple("pagar-repetido");

        assertThat(saldos(billetera)).isEqualTo("940.00/0.00");
        assertThat(saldos(cuentaDelNegocio())).isEqualTo("60.00/0.00");
    }

    @Test
    @DisplayName("rechaza · sin confirmar, con una confirmacion que no vale o sin saldo: no se aparta nada")
    void sinApartar() throws Exception {
        cumple("retener-sin-confirmar");
        cumple("retener-confirmacion-invalida");
        cumple("retener-sin-saldo");

        assertThat(saldos(billetera)).isEqualTo("1000.00/0.00");
    }

    @Test
    @DisplayName("rls · el servicio publicidad lee la cuenta bancaria del negocio; sin registrar, 404")
    void cuentaDelNegocioRegistrada() throws Exception {
        dslFixtura.execute(
                """
                INSERT INTO nucleo_financiero.instrumento_fondeo
                    (id, socio_comercial_id, tipo, entidad_financiera, hash_identificador, enmascarado, titular_nombre,
                     titular_documento, titular_coincide, moneda, es_principal, estado_verificacion, verificado_en)
                VALUES (?, ?, 'CUENTA_BANCARIA', 'Banco Sintetico', ?, '****4321', 'Comercio de prueba', 'NIT-0',
                        true, 'BOB', true, 'VERIFICADO', now())
                """,
                UUID.randomUUID(),
                negocio,
                "a".repeat(32) + UUID.randomUUID().toString().replace("-", ""));

        cumple("cuenta-del-negocio");
        cumple("cuenta-sin-registrar");
    }
}

package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.notificaciones.aplicacion.AvisosDeMovimientos.Resultado;
import bo.aportaya.notificaciones.dominio.AvisoEnPantallaBloqueada;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Los criterios de CU-80 para los avisos de movimientos. El detalle por tema esta en {@link AvisosDeMovimientosRepositorioTest}. */
class CU80AvisosDeMovimientosTest extends BaseDeMovimientos {

    private static final String RETIRO = "nucleo_financiero.retiro_solicitado";
    private static final String COMPRA = "publicidad.compra_actualizada";

    @Test
    @DisplayName(
            "Dado un retiro pedido, enviado o fallido · Cuando notificaciones lo consume a cualquier hora · Entonces quien lo pidió tiene un solo aviso, con el importe dentro de la app y sin él en la pantalla bloqueada · Y el retiro pedido y la cuenta de retiro nueva preguntan «¿No fuiste vos?» y llevan a soporte")
    void noFuisteVos() {
        for (String tema :
                new String[] {RETIRO, "nucleo_financiero.retiro_pagado", "nucleo_financiero.retiro_rechazado"}) {
            UUID persona = fixtura.usuario();
            UUID evento = UUID.randomUUID();
            UUID orden = UUID.randomUUID();
            String cuerpo = dinero("usuarioId", persona);
            llega(tema, evento, orden, DE_NOCHE, cuerpo);
            llega(tema, evento, orden, DE_NOCHE, cuerpo);

            assertThat(bandeja(persona))
                    .singleElement()
                    .asString()
                    .contains("400.00 BOB")
                    .doesNotContain("PROVEEDOR_RECHAZO");
        }
        for (String tipo : new String[] {"RETIRO_SOLICITADO", "CUENTA_DE_RETIRO_REGISTRADA"}) {
            var pantalla = AvisoEnPantallaBloqueada.de(tipo).orElseThrow();
            assertThat(pantalla.cuerpo()).startsWith("¿No ").doesNotContainPattern("[0-9]");
            assertThat(pantalla.ruta()).startsWith("/soporte/");
        }
        for (String tipo : new String[] {"RETIRO_EJECUTADO", "RETIRO_FALLIDO"}) {
            var pantalla = AvisoEnPantallaBloqueada.de(tipo).orElseThrow();
            assertThat(pantalla.titulo() + pantalla.cuerpo()).doesNotContainPattern("[0-9]|BOB");
        }
    }

    @Test
    @DisplayName(
            "Dado un movimiento de hace más de la antigüedad máxima · Cuando notificaciones lo consume al encenderse · Entonces queda consumido y no sale ningún aviso")
    void losViejosNoSalen() {
        UUID persona = fixtura.usuario();
        var justo = DE_NOCHE.minus(Duration.ofHours(24));
        UUID viejo = UUID.randomUUID();

        assertThat(llega(RETIRO, UUID.randomUUID(), UUID.randomUUID(), justo, dinero("usuarioId", persona)))
                .isEqualTo(Resultado.AVISADO);
        assertThat(llega(RETIRO, viejo, UUID.randomUUID(), justo.minusSeconds(1), dinero("usuarioId", persona)))
                .isEqualTo(Resultado.VENCIDO);
        assertThat(llega(RETIRO, viejo, UUID.randomUUID(), justo.minusSeconds(1), dinero("usuarioId", persona)))
                .isEqualTo(Resultado.YA_PROCESADO);

        assertThat(bandeja(persona)).hasSize(1);
    }

    @Test
    @DisplayName(
            "Dado una venta por entregar que llega después de que esa compra se canceló, venció o se entregó · Cuando notificaciones la consume · Entonces no avisa al negocio que tiene que entregarla")
    void ventaSuperada() {
        UUID comprador = fixtura.usuario();
        UUID negocio = fixtura.usuario();
        UUID compra = UUID.randomUUID();
        llega(COMPRA, UUID.randomUUID(), compra, DE_NOCHE, compra(compra, "CANCELADA", comprador, negocio));

        assertThat(llega(COMPRA, UUID.randomUUID(), compra, DE_NOCHE, compra(compra, "APARTADA", comprador, negocio)))
                .isEqualTo(Resultado.SUPERADO);
        UUID otra = UUID.randomUUID();
        assertThat(llega(COMPRA, UUID.randomUUID(), otra, DE_NOCHE, compra(otra, "APARTADA", comprador, negocio)))
                .isEqualTo(Resultado.AVISADO);
    }
}

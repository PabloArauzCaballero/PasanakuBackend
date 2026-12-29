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
            "Dado un movimiento de hace más de la antigüedad máxima · Cuando notificaciones lo consume al encenderse · Entonces el aviso queda en la app con la fecha del hecho y no sale al teléfono ni al correo · Y el de seguridad sale igual")
    void losViejosQuedanEnLaApp() {
        proveedorDePush();
        String recarga = "nucleo_financiero.recarga_acreditada";
        var justo = DE_NOCHE.minus(Duration.ofHours(24));
        UUID aTiempo = personaConTelefono();
        UUID tarde = personaConTelefono();
        UUID deSeguridad = personaConTelefono();

        // Limite: a las 24 horas justas todavia sale; un segundo despues, solo en la app.
        assertThat(llega(recarga, UUID.randomUUID(), UUID.randomUUID(), justo, dinero("usuarioId", aTiempo)))
                .isEqualTo(Resultado.AVISADO);
        for (UUID persona : new UUID[] {tarde, deSeguridad}) {
            String tema = persona.equals(tarde) ? recarga : RETIRO;
            assertThat(llega(
                            tema,
                            UUID.randomUUID(),
                            UUID.randomUUID(),
                            justo.minusSeconds(1),
                            dinero("usuarioId", persona)))
                    .isEqualTo(Resultado.AVISADO_TARDE);
            // DE_NOCHE son las 03:00 del 25; menos un dia y un segundo, en hora de Bolivia.
            assertThat(bandeja(persona)).singleElement().asString().contains("24/12/2026 02:59");
        }

        assertThat(enviosPorPush(aTiempo)).isEqualTo(1);
        assertThat(enviosPorPush(tarde)).isZero();
        assertThat(enviosPorPush(deSeguridad)).isEqualTo(1);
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

    @Test
    @DisplayName(
            "Dado que no se sabe si el saldo se apartó · Cuando el hecho llega dos veces · Entonces hay un solo aviso, y si la compra ya se confirmó, ninguno de «no compres de nuevo»")
    void compraEnConfirmacion() {
        UUID comprador = fixtura.usuario();
        UUID negocio = fixtura.usuario();
        UUID compra = UUID.randomUUID();
        UUID evento = UUID.randomUUID();
        String enDuda = compra(compra, "EN_CONFIRMACION", comprador, negocio);

        llega(COMPRA, evento, compra, DE_NOCHE, enDuda);
        assertThat(llega(COMPRA, evento, compra, DE_NOCHE, enDuda)).isEqualTo(Resultado.YA_PROCESADO);
        llega(COMPRA, UUID.randomUUID(), compra, DE_NOCHE, enDuda);
        assertThat(bandeja(comprador)).singleElement().asString().contains("No compres de nuevo");

        UUID otra = UUID.randomUUID();
        llega(COMPRA, UUID.randomUUID(), otra, DE_NOCHE, compra(otra, "CONFIRMADA", comprador, negocio));
        assertThat(llega(
                        COMPRA, UUID.randomUUID(), otra, DE_NOCHE, compra(otra, "EN_CONFIRMACION", comprador, negocio)))
                .isEqualTo(Resultado.SUPERADO);
        assertThat(bandeja(comprador)).hasSize(2);
        assertThat(bandeja(negocio)).isEmpty();
    }
}

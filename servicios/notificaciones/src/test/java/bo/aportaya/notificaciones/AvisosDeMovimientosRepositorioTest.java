package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.notificaciones.aplicacion.AvisosDeMovimientos.Resultado;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** La persona se entera cuando su plata se mueve. Todo corre a las 03:00: ningun aviso de estos espera a la manana. */
class AvisosDeMovimientosRepositorioTest extends BaseDeMovimientos {

    private static final String RETIRO = "nucleo_financiero.retiro_solicitado";
    private static final String COMPRA = "publicidad.compra_actualizada";

    @ParameterizedTest(name = "{0} -> {2}")
    @CsvSource({
        "nucleo_financiero.recarga_acreditada, usuarioId, Recarga acreditada",
        "nucleo_financiero.transferencia_ejecutada, destinoUsuarioId, Recibiste una transferencia",
        "nucleo_financiero.retiro_solicitado, usuarioId, Pediste un retiro",
        "nucleo_financiero.retiro_pagado, usuarioId, Retiro enviado",
        "nucleo_financiero.retiro_rechazado, usuarioId, Tu retiro no se pudo completar"
    })
    @DisplayName("cada movimiento deja UN aviso en la app con el importe, y sale al telefono a las 03:00")
    void cadaMovimiento(String tema, String titular, String titulo) {
        proveedorDePush();
        UUID persona = personaConTelefono();
        UUID evento = UUID.randomUUID();
        UUID agregado = UUID.randomUUID();
        String cuerpo = dinero(titular, persona);

        assertThat(llega(tema, evento, agregado, DE_NOCHE, cuerpo)).isEqualTo(Resultado.AVISADO);
        assertThat(llega(tema, evento, agregado, DE_NOCHE, cuerpo)).isEqualTo(Resultado.YA_PROCESADO);
        // El mismo hecho republicado con otro id de evento tampoco avisa de nuevo.
        llega(tema, UUID.randomUUID(), agregado, DE_NOCHE, cuerpo);

        assertThat(bandeja(persona))
                .singleElement()
                .asString()
                .startsWith(titulo)
                .contains("400.00 BOB");
        assertThat(enviosPorPush(persona)).as(estados(persona)).isEqualTo(1);
    }

    @Test
    @DisplayName("la cuenta de retiro nueva se avisa con el numero enmascarado")
    void cuentaNueva() {
        UUID persona = fixtura.usuario();

        llega(
                "entregas.cuenta_destino_registrada",
                UUID.randomUUID(),
                UUID.randomUUID(),
                DE_NOCHE,
                "{\"usuarioId\":\"%s\",\"numeroEnmascarado\":\"****5678\",\"entidad\":\"Banco de Prueba\"}"
                        .formatted(persona));

        assertThat(bandeja(persona))
                .singleElement()
                .asString()
                .contains("****5678", "Banco de Prueba", "¿No fuiste vos?");
    }

    @Test
    @DisplayName("quien pidio no recibir nada igual se entera de un retiro y de una cuenta nueva")
    void noSePuedeApagar() {
        UUID persona = fixtura.usuario();
        for (String categoria : new String[] {"TODAS"}) {
            dslFixtura.execute(
                    """
                    INSERT INTO notificaciones.lista_supresion
                        (id, identificador, canal, motivo, categoria, activa, agregado_en, permanente)
                    VALUES (gen_random_uuid(), ?, 'IN_APP', 'SOLICITUD_LEGAL', ?, true, now(), true)
                    """,
                    persona.toString(),
                    categoria);
        }

        assertThat(llega(RETIRO, UUID.randomUUID(), UUID.randomUUID(), DE_NOCHE, dinero("usuarioId", persona)))
                .isEqualTo(Resultado.AVISADO);

        assertThat(bandeja(persona)).hasSize(1);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({
        "APARTADA, , Tenés una venta por entregar",
        "ENTREGADA, Entrega confirmada, ",
        "CANCELADA, Cancelaste una compra, Se anuló una venta",
        "VENCIDA, Te devolvimos una compra, Se anuló una venta",
        "PAGO_ACREDITADO, , Cobraste una venta",
        "PAGO_RECHAZADO, , Estamos revisando un pago",
        "UN_HECHO_NUEVO, , "
    })
    @DisplayName("cada paso de una compra avisa a quien le toca (contra el doble del pacto de publicidad)")
    void compras(String hecho, String alComprador, String alNegocio) {
        UUID comprador = fixtura.usuario();
        UUID negocio = fixtura.usuario();
        UUID compra = UUID.randomUUID();

        llega(COMPRA, UUID.randomUUID(), compra, DE_NOCHE, compra(compra, hecho, comprador, negocio));

        assertThat(bandeja(comprador)).hasSize(alComprador == null ? 0 : 1);
        assertThat(bandeja(negocio)).hasSize(alNegocio == null ? 0 : 1);
        if (alComprador != null) {
            assertThat(bandeja(comprador).get(0)).startsWith(alComprador).contains(compra.toString());
        }
        if (alNegocio != null) {
            assertThat(bandeja(negocio).get(0)).startsWith(alNegocio).contains(compra.toString());
        }
    }

    @Test
    @DisplayName("rechaza: un evento con mas destinatarios que el pacto no avisa a medias ni queda marcado")
    void demasiados() {
        UUID evento = UUID.randomUUID();
        UUID compra = UUID.randomUUID();
        UUID uno = fixtura.usuario();
        String muchos = java.util.stream.Stream.generate(() -> "\"" + uno + "\"")
                .limit(22)
                .collect(java.util.stream.Collectors.joining(","));
        String cuerpo = compra(compra, "APARTADA", uno, uno).replace("[\"" + uno + "\"]", "[" + muchos + "]");

        assertThatThrownBy(() -> llega(COMPRA, evento, compra, DE_NOCHE, cuerpo))
                .isInstanceOf(IllegalArgumentException.class);

        assertThat(bandeja(uno)).isEmpty();
        assertThat(contar("SELECT count(*)::int FROM notificaciones.evento_consumido WHERE id_evento = ?", evento))
                .isZero();
    }
}

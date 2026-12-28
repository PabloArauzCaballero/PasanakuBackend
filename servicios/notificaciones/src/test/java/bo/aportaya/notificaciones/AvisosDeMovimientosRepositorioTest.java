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

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource({
        "nucleo_financiero.retiro_solicitado, Pediste un retiro del negocio",
        "nucleo_financiero.retiro_pagado, Retiro del negocio enviado",
        "nucleo_financiero.retiro_rechazado, El retiro del negocio no se pudo completar"
    })
    @DisplayName("el retiro de un negocio se avisa a quien lo pidio y nunca habla de «tu billetera»")
    void retiroDelNegocio(String tema, String titulo) {
        UUID administra = fixtura.usuario();

        llega(
                tema,
                UUID.randomUUID(),
                UUID.randomUUID(),
                DE_NOCHE,
                dinero("usuarioId", administra).replace("PERSONA", "NEGOCIO"));

        assertThat(bandeja(administra))
                .singleElement()
                .asString()
                .startsWith(titulo + " |")
                .contains("400.00 BOB")
                .doesNotContain("tu billetera", "a tu cuenta");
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
    @DisplayName(
            "la cuenta rechazada que se vuelve a pedir avisa a su titular, y otra vez si la piden despues de otro rechazo")
    void cuentaEnRevision() {
        UUID persona = fixtura.usuario();
        UUID cuenta = UUID.randomUUID();
        UUID evento = UUID.randomUUID();
        String tema = "entregas.cuenta_destino_revision_pedida";
        String cuerpo = "{\"titularId\":\"%s\"}".formatted(persona);

        llega(tema, evento, cuenta, DE_NOCHE, cuerpo);
        assertThat(llega(tema, evento, cuenta, DE_NOCHE, cuerpo)).isEqualTo(Resultado.YA_PROCESADO);
        assertThat(bandeja(persona)).singleElement().asString().contains("¿No fuiste vos?", "no recibe dinero");

        llega(tema, UUID.randomUUID(), cuenta, DE_NOCHE, cuerpo);
        assertThat(bandeja(persona)).hasSize(2);
    }

    @Test
    @DisplayName("un aporte que no quedo se avisa a quien pago: no se desconto nada y la cuota sigue pendiente")
    void aporteNoAplicado() {
        UUID persona = fixtura.usuario();
        UUID cuota = UUID.randomUUID();
        String tema = "aportes.aporte_compensado";
        String primero = aporte(persona);

        llega(tema, UUID.randomUUID(), cuota, DE_NOCHE, primero);
        llega(tema, UUID.randomUUID(), cuota, DE_NOCHE, primero);
        assertThat(bandeja(persona))
                .singleElement()
                .asString()
                .startsWith("No pudimos cobrar tu cuota |")
                .contains("400.00 BOB", "Sigue pendiente")
                .doesNotContain("SALDO_INSUFICIENTE", "alcance");

        // Otro pago de la MISMA cuota que tampoco queda es otro hecho. Con la cuenta bloqueada el texto es el MISMO: si
        // cambiara, le estaria avisando del bloqueo.
        String bloqueada = aporte(persona).replace("SALDO_INSUFICIENTE", "CUENTA_NO_OPERATIVA");
        llega(tema, UUID.randomUUID(), cuota, DE_NOCHE, bloqueada);
        assertThat(bandeja(persona))
                .hasSize(2)
                .extracting(a -> a.replaceAll("Comprobante .*", ""))
                .containsOnly(bandeja(persona).get(0).replaceAll("Comprobante .*", ""));
        // El pago automatico no guarda de quien es: no se adivina.
        assertThat(llega(
                        tema,
                        UUID.randomUUID(),
                        cuota,
                        DE_NOCHE,
                        aporte(persona).replace(persona.toString(), "")))
                .isEqualTo(Resultado.SIN_DESTINATARIO);
    }

    @ParameterizedTest(name = "canal {0} -> {1}")
    @CsvSource({
        "BILLETERA_MOVIL, Se revirtió tu aporte, volvió a tu saldo",
        "QR_INTEROPERABLE, Se anuló el pago de tu cuota, Estamos resolviendo la devolución",
        "UN_CANAL_NUEVO, Se anuló el pago de tu cuota, Estamos resolviendo la devolución",
        "'', Se anuló el pago de tu cuota, Estamos resolviendo la devolución"
    })
    @DisplayName("un aporte revertido se avisa a quien pago; solo lo pagado con saldo dice que volvio al saldo")
    void aporteRevertido(String canal, String titulo, String dice) {
        UUID persona = fixtura.usuario();
        String cuerpo = aporte(persona).replace("{", "{\"canal\":\"" + canal + "\",");

        llega("aportes.aporte_revertido", UUID.randomUUID(), UUID.randomUUID(), DE_NOCHE, cuerpo);
        llega("aportes.aporte_revertido", UUID.randomUUID(), UUID.randomUUID(), DE_NOCHE, cuerpo);

        assertThat(bandeja(persona))
                .singleElement()
                .asString()
                .startsWith(titulo + " |")
                .contains("400.00 BOB", dice, "pendiente");
        if (!"BILLETERA_MOVIL".equals(canal)) {
            assertThat(bandeja(persona).get(0)).doesNotContain("saldo");
        }
    }

    private static String aporte(UUID persona) {
        return "{\"pagoId\":\"%s\",\"usuarioId\":\"%s\",\"monto\":\"400.00\",\"moneda\":\"BOB\",\"motivo\":\"SALDO_INSUFICIENTE\"}"
                .formatted(UUID.randomUUID(), persona);
    }

    @Test
    @DisplayName("el orden de cobro: un aviso por persona con todos sus turnos; un cambio de titular no avisa")
    void turnos() {
        UUID conDos = fixtura.usuario();
        UUID conUno = fixtura.usuario();
        UUID grupo = UUID.randomUUID();
        String tema = "grupos.turnos_asignados";
        String cuerpo = "{\"turnos\":[%s,%s,%s]}".formatted(turno(3, conDos), turno(2, conUno), turno(1, conDos));

        llega(tema, UUID.randomUUID(), grupo, DE_NOCHE, cuerpo);
        assertThat(llega(tema, UUID.randomUUID(), grupo, DE_NOCHE, "{\"turnos\":[%s]}".formatted(turno(2, conDos))))
                .isEqualTo(Resultado.SIN_DESTINATARIO);

        assertThat(bandeja(conDos)).singleElement().asString().contains("Tu turno: 1 y 3 de 3");
        assertThat(bandeja(conUno)).singleElement().asString().contains("Tu turno: 2 de 3");
    }

    private static String turno(int numero, UUID usuario) {
        return "{\"numero\":%d,\"titularUsuarioId\":\"%s\"}".formatted(numero, usuario);
    }

    @Test
    @DisplayName(
            "la cuenta de cobro de un negocio: avisa a cada uno, de nuevo si se registra otra vez, y sale aunque sea vieja")
    void cuentaDelNegocio() {
        proveedorDePush();
        UUID una = personaConTelefono();
        UUID otra = fixtura.usuario();
        UUID instrumento = UUID.randomUUID();
        UUID evento = UUID.randomUUID();
        String tema = "publicidad.cuenta_de_negocio_cambiada";
        String cuerpo = "{\"destinatariosDelNegocio\":[\"%s\",\"%s\"]}".formatted(una, otra);

        llega(tema, evento, instrumento, DE_NOCHE, cuerpo);
        assertThat(llega(tema, evento, instrumento, DE_NOCHE, cuerpo)).isEqualTo(Resultado.YA_PROCESADO);
        assertThat(bandeja(una)).singleElement().asString().contains("¿No fue nadie del negocio?");
        assertThat(bandeja(otra)).hasSize(1);

        var haceUnaSemana = DE_NOCHE.minus(java.time.Duration.ofDays(7));
        assertThat(llega(tema, UUID.randomUUID(), instrumento, haceUnaSemana, cuerpo))
                .isEqualTo(Resultado.AVISADO_TARDE);
        assertThat(bandeja(una)).hasSize(2);
        assertThat(enviosPorPush(una)).as(estados(una)).isEqualTo(2);
        assertThat(llega(tema, UUID.randomUUID(), instrumento, DE_NOCHE, "{\"destinatariosDelNegocio\":[]}"))
                .isEqualTo(Resultado.SIN_DESTINATARIO);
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
        "PAGO_REVERTIDO, Te devolvimos el dinero de una compra, Se revirtió el pago de una venta",
        "EN_CONFIRMACION, Tu compra está en confirmación, ",
        "CONFIRMADA, Tu compra quedó confirmada, ",
        "NO_REALIZADA, Tu compra no se hizo, "
    })
    @DisplayName("cada paso de una compra avisa a quien le toca (pacto de publicidad)")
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
                .limit(41)
                .collect(java.util.stream.Collectors.joining(","));
        String cuerpo = compra(compra, "APARTADA", uno, uno).replace("[\"" + uno + "\"]", "[" + muchos + "]");

        assertThatThrownBy(() -> llega(COMPRA, evento, compra, DE_NOCHE, cuerpo))
                .isInstanceOf(IllegalArgumentException.class);

        assertThat(bandeja(uno)).isEmpty();
        assertThat(contar("SELECT count(*)::int FROM notificaciones.evento_consumido WHERE id_evento = ?", evento))
                .isZero();
    }
}

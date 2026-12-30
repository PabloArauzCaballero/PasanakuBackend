package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.notificaciones.aplicacion.AvisosDeMovimientos.Resultado;
import bo.aportaya.notificaciones.consumo.MovimientosDeEnsayo;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Fin del pasanaku, pago automatico apagado y reclamo de una entrega. Todo llega a las 03:00. */
class AvisosQueFaltabanRepositorioTest extends BaseDeMovimientos {

    private static final String CICLO = "grupos.ciclo_cerrado";
    private static final String APAGADO = "aportes.pago_automatico_apagado";
    private static final String TERMINADO = "publicidad.reclamo_de_entrega_terminado";

    @Test
    @DisplayName("tu pasanaku termino: uno por persona, una vez; sin la lista no avisa ni falla")
    void pasanakuTerminado() {
        UUID una = fixtura.usuario();
        UUID otra = fixtura.usuario();
        UUID grupo = UUID.randomUUID();
        String cuerpo = "{\"usuarioIds\":[\"%s\",\"%s\"]}".formatted(una, otra);

        llega(CICLO, UUID.randomUUID(), grupo, DE_NOCHE, cuerpo);
        llega(CICLO, UUID.randomUUID(), grupo, DE_NOCHE, cuerpo);

        assertThat(bandeja(una)).singleElement().asString().startsWith("Tu pasanaku terminó |");
        assertThat(bandeja(otra)).hasSize(1);
        assertThat(llega(CICLO, UUID.randomUUID(), grupo, DE_NOCHE, "{\"grupoId\":\"" + grupo + "\"}"))
                .isEqualTo(Resultado.SIN_DESTINATARIO);
    }

    @Test
    @DisplayName("el pago automatico apagado a las 03:00 queda en la app y al telefono sale recien a las 8:00")
    void pagoAutomaticoApagado() {
        proveedorDePush();
        UUID persona = personaConTelefono();

        llega(
                APAGADO,
                UUID.randomUUID(),
                UUID.randomUUID(),
                DE_NOCHE,
                "{\"usuarioId\":\"" + persona + "\",\"motivo\":\"NO_DISPONIBLE\"}");

        assertThat(bandeja(persona))
                .singleElement()
                .asString()
                .startsWith("Apagamos el pago automático |")
                .contains("No se te cobró nada")
                .doesNotContain("NO_DISPONIBLE");
        assertThat(enviosPorPush(persona)).as("nada sale de noche").isZero();
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM notificaciones.cola_envio c
                          JOIN notificaciones.envio_notificacion e ON e.id = c.envio_id
                          JOIN notificaciones.notificacion n ON n.id = e.notificacion_id
                         WHERE n.usuario_id = ? AND e.canal = 'PUSH' AND c.disponible_en = '2026-12-25T12:00:00Z'::timestamptz
                        """,
                        persona))
                .isEqualTo(1);
        assertThat(llega(APAGADO, UUID.randomUUID(), UUID.randomUUID(), DE_NOCHE, "{\"motivo\":\"NO_DISPONIBLE\"}"))
                .isEqualTo(Resultado.SIN_DESTINATARIO);
    }

    @Test
    @DisplayName(
            "el pago automatico apagado en dos grupos a la vez es UN aviso; repetido, sigue uno; otra corrida avisa de nuevo")
    void pagoAutomaticoApagadoEnDosGrupos() {
        UUID persona = fixtura.usuario();
        UUID corrida = UUID.randomUUID();
        UUID evento = UUID.randomUUID();

        assertThat(apagado(persona, evento, corrida, DE_NOCHE)).isEqualTo(Resultado.AVISADO);
        assertThat(apagado(persona, evento, corrida, DE_NOCHE)).isEqualTo(Resultado.YA_PROCESADO);
        apagado(persona, UUID.randomUUID(), corrida, DE_NOCHE);
        assertThat(bandeja(persona)).hasSize(1);

        apagado(persona, UUID.randomUUID(), UUID.randomUUID(), DE_NOCHE);
        assertThat(bandeja(persona)).hasSize(2);
    }

    @ParameterizedTest
    @CsvSource({"true,PUSH", "false,CORREO"})
    @DisplayName(
            "el pago automatico apagado sale por el telefono, o por correo si no hay, aunque tarde y con la baja puesta")
    void pagoAutomaticoApagadoNoSePierde(boolean conTelefono, String esperado) {
        proveedorDePush();
        fixtura.proveedor("CORREO_DE_PRUEBA", "CORREO", 1, new BigDecimal("0.00"), 100, true);
        UUID persona = conTelefono ? personaConTelefono() : fixtura.usuario();
        fixtura.canalVerificado(persona, "CORREO", persona + "@ejemplo.invalid");
        dslFixtura.execute(
                """
                INSERT INTO notificaciones.lista_supresion
                    (id, identificador, canal, motivo, categoria, activa, agregado_en, permanente)
                SELECT gen_random_uuid(), identificador, tipo, 'SOLICITUD_LEGAL', 'TODAS', true, now(), true
                  FROM notificaciones.canal_vinculado WHERE usuario_id = ? AND tipo IN ('PUSH', 'CORREO')
                """,
                persona);

        assertThat(apagado(persona, UUID.randomUUID(), UUID.randomUUID(), DE_NOCHE.minus(Duration.ofDays(3))))
                .isEqualTo(Resultado.AVISADO_TARDE);

        assertThat(bandeja(persona)).hasSize(1);
        assertThat(dslFixtura
                        .fetch(
                                """
                                SELECT e.canal FROM notificaciones.cola_envio c
                                  JOIN notificaciones.envio_notificacion e ON e.id = c.envio_id
                                  JOIN notificaciones.notificacion n ON n.id = e.notificacion_id
                                 WHERE n.usuario_id = ? AND e.canal <> 'IN_APP'
                                """,
                                persona)
                        .getValues(0, String.class))
                .as(estados(persona))
                .containsExactly(esperado);
    }

    private Resultado apagado(UUID persona, UUID evento, UUID corrida, Instant cuando) {
        var movimiento = MovimientosDeEnsayo.leer(
                APAGADO,
                evento,
                UUID.randomUUID(),
                corrida,
                cuando,
                "{\"usuarioId\":\"" + persona + "\",\"motivo\":\"NO_DISPONIBLE\"}");
        return comoServicio(() -> movimientos.avisar(movimiento, sistema()));
    }

    @Test
    @DisplayName("reclamo abierto: a quien compro, con su fecha en hora de Bolivia; una fecha ilegible se rechaza")
    void reclamoAbierto() {
        UUID cliente = fixtura.usuario();
        UUID reclamo = UUID.randomUUID();
        String cuerpo =
                "{\"reclamoId\":\"%s\",\"compraId\":\"%s\",\"clienteId\":\"%s\",\"responderHasta\":\"2026-12-31T03:59:59Z\"}"
                        .formatted(reclamo, UUID.randomUUID(), cliente);

        llega("publicidad.reclamo_de_entrega_abierto", UUID.randomUUID(), reclamo, DE_NOCHE, cuerpo);

        assertThat(bandeja(cliente))
                .singleElement()
                .asString()
                .startsWith("¿Recibiste tu compra? |")
                .contains("hasta el 30/12/2026 23:59");
        String ilegible = cuerpo.replace("2026-12-31T03:59:59Z", "2026-12-30");
        assertThatThrownBy(() ->
                        llega("publicidad.reclamo_de_entrega_abierto", UUID.randomUUID(), reclamo, DE_NOCHE, ilegible))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({
        "A_FAVOR_DEL_NEGOCIO, Se confirmó que recibiste la compra, Se resolvió a favor del negocio",
        "A_FAVOR_DEL_CLIENTE, Se resolvió a tu favor, Se resolvió a favor del cliente",
        "ENTREGADA_CON_CODIGO, Mostraste el código, El cliente mostró el código"
    })
    @DisplayName("reclamo resuelto: cada parte lee como termino, sin afirmar que la plata ya se movio")
    void reclamoTerminado(String resultado, String alCliente, String alNegocio) {
        UUID cliente = fixtura.usuario();
        UUID negocio = fixtura.usuario();
        UUID reclamo = UUID.randomUUID();

        llega(TERMINADO, UUID.randomUUID(), reclamo, DE_NOCHE, terminado(reclamo, cliente, negocio, resultado));

        assertThat(bandeja(cliente))
                .singleElement()
                .asString()
                .contains(alCliente)
                .doesNotContain("devolvi", "saldo");
        assertThat(bandeja(negocio)).singleElement().asString().contains(alNegocio);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({"APLICADO, Tu pago ya figura en tu cuota", "DEVUELTO, Te devolvimos un pago"})
    @DisplayName(
            "pago recibido sin aplicar: dice que no pague de nuevo, y despues como se resolvio; al reves no contradice")
    void pagoSinAplicar(String resultado, String titulo) {
        UUID persona = fixtura.usuario();
        UUID orden = UUID.randomUUID();
        String entro = "{\"ordenId\":\"%s\",\"usuarioId\":\"%s\",\"monto\":\"500.00\",\"moneda\":\"BOB\"}"
                .formatted(orden, persona);
        String resuelto =
                "{\"ordenId\":\"%s\",\"usuarioId\":\"%s\",\"resultado\":\"%s\"}".formatted(orden, persona, resultado);

        llega("aportes.pago_sin_aplicar", UUID.randomUUID(), orden, DE_NOCHE, entro);
        assertThat(bandeja(persona))
                .singleElement()
                .asString()
                .startsWith("Recibimos tu pago |")
                .contains("500.00 BOB", "no pagues de nuevo");
        llega("aportes.pago_sin_aplicar_resuelto", UUID.randomUUID(), orden, DE_NOCHE, resuelto);
        llega("aportes.pago_sin_aplicar_resuelto", UUID.randomUUID(), orden, DE_NOCHE, resuelto);
        assertThat(bandeja(persona)).hasSize(2).anySatisfy(a -> assertThat(a).startsWith(titulo + " |"));

        // Son dos temas: el «resuelto» puede llegar antes.
        UUID otra = UUID.randomUUID();
        llega(
                "aportes.pago_sin_aplicar_resuelto",
                UUID.randomUUID(),
                otra,
                DE_NOCHE,
                resuelto.replace(orden.toString(), otra.toString()));
        assertThat(llega(
                        "aportes.pago_sin_aplicar",
                        UUID.randomUUID(),
                        otra,
                        DE_NOCHE,
                        entro.replace(orden.toString(), otra.toString())))
                .isEqualTo(Resultado.SUPERADO);
    }

    @Test
    @DisplayName("recarga cobrada sin acreditar: dice que la recibimos y que no pague de nuevo, una vez por cobro")
    void recargaSinAcreditar() {
        UUID persona = fixtura.usuario();
        UUID orden = UUID.randomUUID();
        UUID primero = UUID.randomUUID();
        UUID evento = UUID.randomUUID();
        String cuerpo =
                "{\"ordenId\":\"%s\",\"cuentaBilleteraId\":\"%s\",\"usuarioId\":\"%s\",\"monto\":\"100.00\",\"moneda\":\"BOB\"}"
                        .formatted(orden, UUID.randomUUID(), persona);

        llega("nucleo_financiero.recarga_sin_acreditar", evento, primero, DE_NOCHE, cuerpo);
        assertThat(llega("nucleo_financiero.recarga_sin_acreditar", evento, primero, DE_NOCHE, cuerpo))
                .isEqualTo(Resultado.YA_PROCESADO);
        assertThat(bandeja(persona))
                .singleElement()
                .asString()
                .startsWith("Recibimos tu recarga |")
                .contains("100.00 BOB", "no figura en tu saldo", "no pagues de nuevo");

        // El segundo cobro de la misma orden es otra plata: se avisa aparte.
        llega("nucleo_financiero.recarga_sin_acreditar", UUID.randomUUID(), UUID.randomUUID(), DE_NOCHE, cuerpo);
        assertThat(bandeja(persona)).hasSize(2);
    }

    @Test
    @DisplayName("le aceptaron el descargo: dice que no pague el recargo, o que se lo van a devolver si ya lo pago")
    void recargoDeUnDescargoAceptado() {
        UUID persona = fixtura.usuario();
        UUID evento = UUID.randomUUID();
        UUID recargo = UUID.randomUUID();
        String cuerpo = "{\"obligacionId\":\"%s\",\"usuarioId\":\"%s\",\"monto\":\"10.00\",\"moneda\":\"BOB\"}"
                .formatted(recargo, persona);

        llega("aportes.recargo_anulado", evento, recargo, DE_NOCHE, cuerpo);
        assertThat(llega("aportes.recargo_anulado", evento, recargo, DE_NOCHE, cuerpo))
                .isEqualTo(Resultado.YA_PROCESADO);
        assertThat(bandeja(persona))
                .singleElement()
                .asString()
                .startsWith("Ya no debés el recargo |")
                .contains("10.00 BOB", "No tenés que pagarlo");

        llega("aportes.recargo_por_devolver", UUID.randomUUID(), UUID.randomUUID(), DE_NOCHE, cuerpo);
        assertThat(bandeja(persona)).hasSize(2).anySatisfy(m -> assertThat(m.toString())
                .contains("Te vamos a devolver el recargo", "10.00 BOB"));
    }

    @Test
    @DisplayName("limite: el recargo que vuelve avisa una vez, y un «lo quitamos» que llega después ya no sale")
    void recargoRepuesto() throws Exception {
        dslFixtura.execute(Files.readString(Path.of("")
                .toAbsolutePath()
                .resolve("../../sql/60_semillas/15-eventos-y-plantillas.sql")
                .normalize()));
        UUID persona = fixtura.usuario();
        UUID evento = UUID.randomUUID();
        UUID recargo = UUID.randomUUID();
        String cuerpo = "{\"obligacionId\":\"%s\",\"usuarioId\":\"%s\",\"monto\":\"10.00\",\"moneda\":\"BOB\"}"
                .formatted(recargo, persona);

        llega("aportes.recargo_repuesto", evento, recargo, DE_NOCHE, cuerpo);
        assertThat(llega("aportes.recargo_repuesto", evento, recargo, DE_NOCHE, cuerpo))
                .isEqualTo(Resultado.YA_PROCESADO);
        assertThat(llega("aportes.recargo_anulado", UUID.randomUUID(), recargo, DE_NOCHE, cuerpo))
                .isEqualTo(Resultado.SUPERADO);

        assertThat(bandeja(persona))
                .singleElement()
                .asString()
                .startsWith("Volvemos a sumar un recargo |")
                .contains("10.00 BOB", "vuelve a quedar por pagar");
    }

    @Test
    @DisplayName("rechaza: un resultado que no se conoce va a la cola de fallos")
    void resultadoDesconocido() {
        UUID reclamo = UUID.randomUUID();
        String cuerpo = terminado(reclamo, UUID.randomUUID(), UUID.randomUUID(), "OTRO");

        assertThatThrownBy(() -> llega(TERMINADO, UUID.randomUUID(), reclamo, DE_NOCHE, cuerpo))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static String terminado(UUID reclamo, UUID cliente, UUID negocio, String resultado) {
        return "{\"reclamoId\":\"%s\",\"compraId\":\"%s\",\"clienteId\":\"%s\",\"destinatariosDelNegocio\":[\"%s\"],\"resultado\":\"%s\"}"
                .formatted(reclamo, UUID.randomUUID(), cliente, negocio, resultado);
    }
}

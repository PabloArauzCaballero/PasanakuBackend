package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import bo.aportaya.nucleofinanciero.aplicacion.ReclamosDeRestitucion;
import bo.aportaya.nucleofinanciero.consumo.ConsumidorDeAvisosDeRestitucionKafka;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;

/** CU-245 · aviso y reclamo antes de cobrar. {@code notificaciones} es un DOBLE: confirma llamando al servicio. */
@TestPropertySource(properties = "RESTITUCION_AVISO_PREVIO_HABILITADO=true")
class CU245AvisoYReclamoTest extends BaseDeRestituciones {

    private static final String MOTIVO = "No reconozco ese cobro, esa plata era mia";

    @Autowired
    private ReclamosDeRestitucion reclamos;

    private UUID deudor;

    /** A quien le entro la plata de la recarga del caso: es quien debe. */
    @BeforeEach
    void quienRecibioLaPlata() {
        deudor = dslFixtura
                .fetchOne(
                        """
                        SELECT c.usuario_id FROM nucleo_financiero.movimiento_billetera m
                          JOIN nucleo_financiero.cuenta_billetera c ON c.id = m.cuenta_billetera_id
                         WHERE m.transaccion_id = ? AND m.sentido = 'CREDITO' AND c.usuario_id IS NOT NULL""",
                        original)
                .get(0, UUID.class);
    }

    @AfterEach
    void borrarAvisos() {
        sinDisparadores("DELETE FROM nucleo_financiero.aviso_de_restitucion");
    }

    private Traza traza() {
        return new Traza(UUID.randomUUID().toString());
    }

    private static OffsetDateTime hace(long dias) {
        return OffsetDateTime.now(ZoneOffset.UTC).minusDays(dias);
    }

    private String cobroPedido() {
        return pedido(cobro("PAGO", "30.00", "deposito G-" + UUID.randomUUID()));
    }

    private int estadoAlAutorizar(String acto) {
        return autorizarActo(autoriza, acto).estado();
    }

    @Test
    @DisplayName(
            "Dado el aviso previo encendido · Cuando se quiere cobrar sin aviso guardado o con el plazo corriendo · Entonces no se cobra; vencido sin reclamo, sí")
    void sinAvisoNoSeCobra() {
        String acto = cobroPedido();
        assertThat(estadoAlAutorizar(acto)).isEqualTo(422);

        assertThat(reclamos.avisoGuardado(reverso, deudor, hace(1), hace(-4), traza()))
                .isTrue();
        assertThat(estadoAlAutorizar(acto)).isEqualTo(422);

        sinDisparadores(
                """
                UPDATE nucleo_financiero.aviso_de_restitucion
                   SET guardado_en = now() - interval '6 days', fecha_limite = now() - interval '1 day'""");
        assertThat(estadoAlAutorizar(acto)).isEqualTo(200);
    }

    @Test
    @DisplayName(
            "Dado un reclamo presentado dentro del plazo · Cuando se quiere cobrar antes y después de rechazarlo · Entonces primero no se cobra y después sí")
    void conReclamoAbiertoNoSeCobra() {
        String acto = cobroPedido();
        reclamos.avisoGuardado(reverso, deudor, hace(1), hace(-4), traza());
        var mio = transaccion.execute(t -> reclamos.reclamar(reverso, MOTIVO, contextoDe(deudor)));
        assertThat(transaccion
                        .execute(t -> reclamos.reclamar(reverso, MOTIVO, contextoDe(deudor)))
                        .id())
                .isEqualTo(mio.id());
        assertThat(estadoAlAutorizar(acto)).isEqualTo(422);

        assertThatThrownBy(() -> transaccion.execute(t -> reclamos.resolver(
                        mio.id(),
                        false,
                        MOTIVO,
                        bo.aportaya.nucleofinanciero.dominio.Ajenos.NINGUNO,
                        contextoDe(deudor))))
                .isInstanceOf(ErrorDeNegocio.class);
        transaccion.execute(t -> reclamos.resolver(
                mio.id(), false, MOTIVO, bo.aportaya.nucleofinanciero.dominio.Ajenos.NINGUNO, contextoDe(pide)));

        var salida = autorizarActo(autoriza, acto);
        assertThat(salida.estado()).as(salida.crudo()).isEqualTo(200);
    }

    @Test
    @DisplayName(
            "Dado el rol real del servicio · Cuando quien debe reclama y alguien sin parte lo ve y lo acepta · Entonces queda aceptado y no se cobra")
    void porHttpConElRolDelServicio() {
        String acto = cobroPedido();
        reclamos.avisoGuardado(reverso, deudor, hace(1), hace(-4), traza());
        var ruta = post("/billetera/restituciones/{reversoId}/reclamo", reverso);
        String cuerpo = "{\"motivo\":\"" + MOTIVO + "\"}";

        var ajeno = enviar(fixtura.usuario(), ruta, null, cuerpo, "BILLETERA_VER");
        assertThat(ajeno.estado()).as(ajeno.crudo()).isEqualTo(422);
        var mio = enviar(deudor, ruta, null, cuerpo, "BILLETERA_VER");
        assertThat(mio.estado()).as(mio.crudo()).isEqualTo(200);

        var lista = pedirComo(
                autoriza,
                "BACKOFFICE",
                get("/contabilidad/restituciones/{reversoId}/reclamos", reverso),
                "RESTITUCION_AUTORIZAR");
        assertThat(lista.estado()).as(lista.crudo()).isEqualTo(200);
        String aviso = lista.json().path("avisos").path(0).path("avisoId").asText();

        var resuelto = enviar(
                autoriza,
                post("/contabilidad/restituciones/reclamos/{avisoId}/resolucion", aviso),
                null,
                "{\"aceptado\":true,\"motivo\":\"" + MOTIVO + "\"}",
                "RESTITUCION_AUTORIZAR");
        assertThat(resuelto.estado()).as(resuelto.crudo()).isEqualTo(200);
        assertThat(estadoAlAutorizar(acto)).isEqualTo(422);
    }

    @Test
    @DisplayName(
            "Dado un aviso de otra persona, del futuro, repetido o un reclamo fuera de plazo · Cuando llegan · Entonces no cambian nada")
    void avisosYReclamosQueNoValen() {
        cobroPedido();

        assertThat(reclamos.avisoGuardado(reverso, fixtura.usuario(), hace(1), hace(-4), traza()))
                .isFalse();
        assertThatThrownBy(() -> reclamos.avisoGuardado(reverso, deudor, hace(-1), hace(-4), traza()))
                .isInstanceOf(ErrorDeNegocio.class);
        assertThat(reclamos.avisoGuardado(reverso, deudor, hace(9), hace(2), traza()))
                .isTrue();
        assertThat(reclamos.avisoGuardado(reverso, deudor, hace(1), hace(-4), traza()))
                .isFalse();
        assertThatThrownBy(() -> transaccion.execute(t -> reclamos.reclamar(reverso, MOTIVO, contextoDe(deudor))))
                .isInstanceOf(ErrorDeNegocio.class);
    }

    @Test
    @DisplayName("rechaza por R-BIL-64 en la base: un aviso no se borra, no queda sin plazo y lo guardado no se edita")
    void laBaseCuidaElAviso() {
        cobroPedido();
        assertThatThrownBy(() ->
                        dslFixtura.execute("UPDATE nucleo_financiero.aviso_de_restitucion SET guardado_en = now()"))
                .hasStackTraceContaining("ck_aviso_restitucion_forma");
        reclamos.avisoGuardado(reverso, deudor, hace(1), hace(-4), traza());

        assertThatThrownBy(() -> dslFixtura.execute(
                        "UPDATE nucleo_financiero.aviso_de_restitucion SET fecha_limite = now() - interval '1 hour'"))
                .hasStackTraceContaining("R-BIL-64");
        assertThatThrownBy(() -> dslFixtura.execute("DELETE FROM nucleo_financiero.aviso_de_restitucion"))
                .hasStackTraceContaining("R-BIL-64");
    }

    @Autowired
    private ConsumidorDeAvisosDeRestitucionKafka oyente;

    private static ConsumerRecord<String, String> mensaje(String cuerpo) {
        var registro = new ConsumerRecord<>("t", 0, 0, "k", cuerpo);
        registro.headers().add("correlation_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        return registro;
    }

    private int eventos(String tipo) {
        return dslFixtura
                .fetchOne(
                        "SELECT count(*)::int FROM nucleo_financiero.evento_dominio WHERE tipo = ? AND agregado_id = ?",
                        tipo,
                        reverso)
                .get(0, Integer.class);
    }

    @Test
    @DisplayName(
            "Dada una billetera de un negocio · Cuando se quiere cobrarle · Entonces se avisa a quien lo representa y no se cobra hasta que venza su plazo")
    void alNegocioSeLeAvisaASuRepresentante() {
        UUID socio = UUID.randomUUID();
        UUID representante = fixtura.usuario();
        String billetera =
                """
                UPDATE nucleo_financiero.cuenta_billetera SET tipo = ?, socio_comercial_id = ?, usuario_id = ?
                 WHERE id = (SELECT cuenta_billetera_id FROM nucleo_financiero.movimiento_billetera
                              WHERE transaccion_id = ? AND sentido = 'CREDITO' LIMIT 1)""";
        sinDisparadores(billetera, "SOCIO_COMERCIAL", socio, null, original);
        try {
            String acto = cobroPedido();
            assertThat(eventos("nucleo_financiero.restitucion_de_negocio_por_avisar"))
                    .isEqualTo(1);
            assertThat(estadoAlAutorizar(acto)).isEqualTo(422);

            assertThat(reclamos.representantesDelNegocio(reverso, UUID.randomUUID(), List.of(representante), traza()))
                    .isZero();
            String quienes = "{\"referenciaId\":\"%s\",\"socioId\":\"%s\",\"destinatariosDelNegocio\":[\"%s\"]}"
                    .formatted(reverso, socio, representante);
            oyente.alSaberQuienes(mensaje(quienes));
            oyente.alSaberQuienes(mensaje(quienes));
            assertThat(eventos("nucleo_financiero.restitucion_por_avisar")).isEqualTo(1);
            assertThat(estadoAlAutorizar(acto)).isEqualTo(422);

            String constancia =
                    "{\"tipo\":\"%s\",\"referenciaId\":\"%s\",\"usuarioId\":\"%s\",\"guardadoEn\":\"%s\",\"fechaLimite\":\"%s\"}";
            oyente.alGuardarse(
                    mensaje(constancia.formatted("DESCARGO_HABILITADO", reverso, representante, hace(9), hace(2))));
            assertThat(estadoAlAutorizar(acto)).isEqualTo(422);
            oyente.alGuardarse(
                    mensaje(constancia.formatted("RESTITUCION_HABILITADA", reverso, representante, hace(9), hace(2))));
            var salida = autorizarActo(autoriza, acto);
            assertThat(salida.estado()).as(salida.crudo()).isEqualTo(200);
        } finally {
            sinDisparadores(billetera, "USUARIO", null, deudor, original);
        }
    }

    @Test
    @DisplayName("rechaza una constancia de reclamo sin fecha límite o sin cabecera")
    void rechazaConstanciaMalFormada() {
        assertThatThrownBy(() -> oyente.alGuardarse(mensaje(
                        "{\"tipo\":\"RESTITUCION_HABILITADA\",\"referenciaId\":\"%s\",\"usuarioId\":\"%s\",\"guardadoEn\":\"%s\"}"
                                .formatted(reverso, deudor, hace(1)))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> oyente.alSaberQuienes(new ConsumerRecord<>("t", 0, 0, "k", "{}")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("rechaza mostrar cobros ajenos, sin sesión o sin permiso")
    void cadaQuienVeLoSuyo() throws Exception {
        cobroPedido();
        String ruta = "/billetera/restituciones/por-reclamar";
        reclamos.avisoGuardado(reverso, deudor, hace(1), hace(-4), traza());

        var mio = pedirComo(deudor, "CLIENTE", get(ruta), "BILLETERA_VER");
        assertThat(mio.estado()).as(mio.crudo()).isEqualTo(200);
        assertThat(mio.crudo()).contains(reverso.toString(), "100.00");
        var ajeno = pedirComo(fixtura.usuario(), "CLIENTE", get(ruta), "BILLETERA_VER");
        assertThat(ajeno.crudo()).doesNotContain(reverso.toString());
        assertThat(mvc.perform(get(ruta)).andReturn().getResponse().getStatus()).isEqualTo(401);
        assertThat(pedirComo(deudor, "CLIENTE", get(ruta), "GRUPO_VER").estado())
                .isEqualTo(403);
    }
}

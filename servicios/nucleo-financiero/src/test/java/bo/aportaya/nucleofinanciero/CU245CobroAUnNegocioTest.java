package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import bo.aportaya.nucleofinanciero.aplicacion.ReclamosDeRestitucion;
import bo.aportaya.nucleofinanciero.consumo.ConsumidorDeAvisosDeRestitucionKafka;
import bo.aportaya.nucleofinanciero.socios.dominio.RepresentacionDeSocios;
import bo.aportaya.nucleofinanciero.socios.dominio.RolDelSocio;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * CU-245 · cuando quien debe es un negocio. {@code publicidad} (quien representa) y {@code notificaciones} (la constancia)
 * son DOBLES.
 */
@TestPropertySource(properties = "RESTITUCION_AVISO_PREVIO_HABILITADO=true")
class CU245CobroAUnNegocioTest extends BaseDeRestituciones {

    private static final String MOTIVO = "No reconozco ese cobro, esa plata era mia";
    private static final String LISTA = "/billetera/restituciones/por-reclamar";

    /** Las dos billeteras que recibieron la plata se reparten entre los negocios; {@code limit 1} toma una. */
    private static final String BILLETERA =
            """
            UPDATE nucleo_financiero.cuenta_billetera SET tipo = ?, socio_comercial_id = ?, usuario_id = ?
             WHERE id = (SELECT cuenta_billetera_id FROM nucleo_financiero.movimiento_billetera
                          WHERE transaccion_id = ? AND sentido = 'CREDITO' LIMIT 1)""";

    private static final String CAMBIAR_DE_NEGOCIO =
            "UPDATE nucleo_financiero.cuenta_billetera SET socio_comercial_id = ? WHERE socio_comercial_id = ?";

    @MockitoBean
    private RepresentacionDeSocios representacion;

    @Autowired
    private ReclamosDeRestitucion reclamos;

    @Autowired
    private ConsumidorDeAvisosDeRestitucionKafka oyente;

    private final UUID socio = UUID.randomUUID();
    private UUID representante;
    private UUID duenioAnterior;

    @BeforeEach
    void laBilleteraEsDeUnNegocio() {
        representante = fixtura.usuario();
        duenioAnterior = dslFixtura
                .fetchOne(
                        """
                        SELECT c.usuario_id FROM nucleo_financiero.movimiento_billetera m
                          JOIN nucleo_financiero.cuenta_billetera c ON c.id = m.cuenta_billetera_id
                         WHERE m.transaccion_id = ? AND m.sentido = 'CREDITO' LIMIT 1""",
                        original)
                .get(0, UUID.class);
        sinDisparadores(BILLETERA, "SOCIO_COMERCIAL", socio, null, original);
        when(representacion.consultar(any(), any()))
                .thenReturn(new RepresentacionDeSocios.Representa(RolDelSocio.ADMIN, "ACTIVO"));
    }

    @AfterEach
    void devolverLaBilletera() {
        sinDisparadores("DELETE FROM nucleo_financiero.aviso_de_restitucion");
        sinDisparadores(BILLETERA, "USUARIO", null, duenioAnterior, original);
    }

    private void representa(UUID persona, boolean si) {
        when(representacion.consultar(eq(socio), eq(persona)))
                .thenReturn(
                        si
                                ? new RepresentacionDeSocios.Representa(RolDelSocio.ADMIN, "ACTIVO")
                                : new RepresentacionDeSocios.NoRepresenta());
    }

    private static OffsetDateTime hace(long dias) {
        return OffsetDateTime.now(ZoneOffset.UTC).minusDays(dias);
    }

    private static ConsumerRecord<String, String> mensaje(String cuerpo) {
        var registro = new ConsumerRecord<>("t", 0, 0, "k", cuerpo);
        registro.headers().add("correlation_id", UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        return registro;
    }

    private String quienes(UUID negocio) {
        return "{\"referenciaId\":\"%s\",\"socioId\":\"%s\",\"destinatariosDelNegocio\":[\"%s\"]}"
                .formatted(reverso, negocio, representante);
    }

    private static Traza traza() {
        return new Traza(UUID.randomUUID().toString());
    }

    private String cobroPedido() {
        return pedido(cobro("PAGO", "30.00", "deposito G-" + UUID.randomUUID()));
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
        String acto = cobroPedido();
        assertThat(eventos("nucleo_financiero.restitucion_de_negocio_por_avisar"))
                .isEqualTo(1);
        assertThat(autorizarActo(autoriza, acto).estado()).isEqualTo(422);

        assertThat(reclamos.representantesDelNegocio(reverso, UUID.randomUUID(), List.of(representante), traza()))
                .isZero();
        oyente.alSaberQuienes(mensaje(quienes(socio)));
        oyente.alSaberQuienes(mensaje(quienes(socio)));
        assertThat(eventos("nucleo_financiero.restitucion_por_avisar")).isEqualTo(1);
        assertThat(autorizarActo(autoriza, acto).estado()).isEqualTo(422);

        String constancia =
                "{\"tipo\":\"%s\",\"referenciaId\":\"%s\",\"usuarioId\":\"%s\",\"guardadoEn\":\"%s\",\"fechaLimite\":\"%s\"}";
        oyente.alGuardarse(
                mensaje(constancia.formatted("DESCARGO_HABILITADO", reverso, representante, hace(9), hace(2))));
        assertThat(autorizarActo(autoriza, acto).estado()).isEqualTo(422);
        oyente.alGuardarse(mensaje(
                constancia.formatted("RESTITUCION_DE_NEGOCIO_HABILITADA", reverso, representante, hace(9), hace(2))));
        var salida = autorizarActo(autoriza, acto);
        assertThat(salida.estado()).as(salida.crudo()).isEqualTo(200);
    }

    @Test
    @DisplayName(
            "Dado un aviso guardado por otro negocio · Cuando se quiere cobrar al que debe · Entonces no se cobra hasta avisar también por él")
    void elAvisoPorOtroNegocioNoAlcanza() {
        UUID otro = UUID.randomUUID();
        String acto = cobroPedido();
        oyente.alSaberQuienes(mensaje(quienes(socio)));
        reclamos.avisoGuardado(reverso, representante, hace(9), hace(2), traza());
        // El pago de prueba tiene una sola billetera que recibio: se imita cambiandola de negocio despues del primer
        // aviso.
        sinDisparadores(CAMBIAR_DE_NEGOCIO, otro, socio);
        try {
            assertThat(autorizarActo(autoriza, acto).estado()).isEqualTo(422);
            oyente.alSaberQuienes(mensaje(quienes(otro)));
            assertThat(autorizarActo(autoriza, acto).estado()).isEqualTo(200);
        } finally {
            sinDisparadores(CAMBIAR_DE_NEGOCIO, socio, otro);
        }
    }

    @Test
    @DisplayName(
            "Dado un caso de un negocio ya cerrado · Cuando llega quién lo representa · Entonces no se pide ningún aviso")
    void conElCasoCerradoNoSeAvisa() {
        String acto = pedido(cobro("PAGO", "100.00", "deposito G-" + UUID.randomUUID()));
        oyente.alSaberQuienes(mensaje(quienes(socio)));
        reclamos.avisoGuardado(reverso, representante, hace(9), hace(2), traza());
        var salida = autorizarActo(autoriza, acto);
        assertThat(salida.estado()).as(salida.crudo()).isEqualTo(200);

        representante = fixtura.usuario();
        oyente.alSaberQuienes(mensaje(quienes(socio)));

        assertThat(eventos("nucleo_financiero.restitucion_por_avisar")).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza que quien dejó de representar al negocio vea o reclame su cobro")
    void quienDejoDeRepresentarNoVeNiReclama() throws Exception {
        cobroPedido();
        oyente.alSaberQuienes(mensaje(quienes(socio)));
        reclamos.avisoGuardado(reverso, representante, hace(1), hace(-4), traza());
        var ruta = post("/billetera/restituciones/{reversoId}/reclamo", reverso);
        String cuerpo = "{\"motivo\":\"" + MOTIVO + "\"}";

        var antes = pedirComo(representante, "CLIENTE", get(LISTA), "BILLETERA_VER");
        assertThat(antes.crudo()).contains(reverso.toString(), "\"delNegocio\":true");

        representa(representante, false);
        var despues = pedirComo(representante, "CLIENTE", get(LISTA), "BILLETERA_VER");
        assertThat(despues.estado()).as(despues.crudo()).isEqualTo(200);
        assertThat(despues.crudo()).doesNotContain(reverso.toString());
        var rechazado = enviar(representante, ruta, null, cuerpo, "BILLETERA_VER");
        assertThat(rechazado.estado()).as(rechazado.crudo()).isEqualTo(422);

        representa(representante, true);
        var reclamado = enviar(representante, ruta, null, cuerpo, "BILLETERA_VER");
        assertThat(reclamado.estado()).as(reclamado.crudo()).isEqualTo(200);
    }

    private UUID avisarAlRepresentante() {
        oyente.alSaberQuienes(mensaje(quienes(socio)));
        reclamos.avisoGuardado(reverso, representante, hace(9), hace(2), traza());
        return representante;
    }

    @Test
    @DisplayName(
            "Dado un aviso vencido a quien ya no representa · Cuando se quiere cobrar · Entonces no se cobra y se pide avisar al representante de ahora")
    void elAvisoDeQuienYaNoRepresentaNoVale() {
        String acto = cobroPedido();
        var anterior = avisarAlRepresentante();
        representa(anterior, false);
        int pedidos = eventos("nucleo_financiero.restitucion_de_negocio_por_avisar");

        assertThat(autorizarActo(autoriza, acto).estado()).isEqualTo(422);
        assertThat(eventos("nucleo_financiero.restitucion_de_negocio_por_avisar"))
                .isEqualTo(pedidos + 1);

        representante = fixtura.usuario();
        oyente.alSaberQuienes(mensaje(quienes(socio)));
        assertThat(autorizarActo(autoriza, acto).estado()).as("corre su plazo").isEqualTo(422);
        reclamos.avisoGuardado(reverso, representante, hace(9), hace(2), traza());
        var salida = autorizarActo(autoriza, acto);
        assertThat(salida.estado()).as(salida.crudo()).isEqualTo(200);
    }

    @Test
    @DisplayName("rechaza cobrar si publicidad no contesta quién representa")
    void sinRespuestaNoSeCobra() {
        String acto = cobroPedido();
        avisarAlRepresentante();
        when(representacion.consultar(any(), any()))
                .thenReturn(new RepresentacionDeSocios.NoVerificable("sin respuesta"));

        var salida = autorizarActo(autoriza, acto);

        assertThat(salida.estado()).as(salida.crudo()).isNotEqualTo(200);
        assertThat(contar(
                        "SELECT count(*)::int FROM nucleo_financiero.acto_de_restitucion WHERE id = ?::uuid AND estado = 'AUTORIZADO'",
                        acto))
                .isZero();
    }

    @Test
    @DisplayName(
            "Dado un representante con su reclamo ya rechazado · Cuando responde un segundo negocio suyo · Entonces queda anotado y se puede cobrar")
    void conElReclamoResueltoElSegundoNegocioQuedaAnotado() {
        UUID otro = UUID.randomUUID();
        String acto = cobroPedido();
        oyente.alSaberQuienes(mensaje(quienes(socio)));
        reclamos.avisoGuardado(reverso, representante, hace(1), hace(-4), traza());
        var reclamado = enviar(
                representante,
                post("/billetera/restituciones/{reversoId}/reclamo", reverso),
                null,
                "{\"motivo\":\"" + MOTIVO + "\"}",
                "BILLETERA_VER");
        assertThat(reclamado.estado()).as(reclamado.crudo()).isEqualTo(200);
        sinDisparadores(
                """
                UPDATE nucleo_financiero.aviso_de_restitucion
                   SET estado_del_reclamo = 'RECHAZADO', resuelto_por = ?, resuelto_en = now(),
                       motivo_de_la_resolucion = 'No corresponde: la plata se uso'""",
                pide);
        sinDisparadores(CAMBIAR_DE_NEGOCIO, otro, socio);
        try {
            assertThat(autorizarActo(autoriza, acto).estado()).isEqualTo(422);
            oyente.alSaberQuienes(mensaje(quienes(otro)));
            var salida = autorizarActo(autoriza, acto);
            assertThat(salida.estado()).as(salida.crudo()).isEqualTo(200);
        } finally {
            sinDisparadores(CAMBIAR_DE_NEGOCIO, socio, otro);
        }
    }
}

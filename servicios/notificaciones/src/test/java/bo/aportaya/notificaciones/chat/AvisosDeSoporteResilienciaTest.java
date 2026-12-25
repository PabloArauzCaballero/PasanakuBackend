package bo.aportaya.notificaciones.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.notificaciones.aplicacion.CU80DespacharNotificacion;
import bo.aportaya.notificaciones.aplicacion.DespachoDeAviso;
import bo.aportaya.notificaciones.aplicacion.EncoladoDeEnvio;
import bo.aportaya.notificaciones.consumo.ConsumidorDeSoporteKafka;
import bo.aportaya.notificaciones.dominio.Canal;
import bo.aportaya.notificaciones.dominio.VentanaDeEnvio;
import bo.aportaya.notificaciones.infraestructura.AvisoInternoRepositorio;
import bo.aportaya.notificaciones.infraestructura.EnvioRepositorio;
import bo.aportaya.notificaciones.infraestructura.NotificacionRepositorio;
import bo.aportaya.notificaciones.infraestructura.PlantillaRepositorio;
import bo.aportaya.notificaciones.infraestructura.ProveedorRepositorio;
import bo.aportaya.notificaciones.infraestructura.SupresionRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalTime;
import java.util.Set;
import java.util.UUID;
import javax.sql.DataSource;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.internals.RecordHeader;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;

/**
 * Los avisos de soporte contra PostgreSQL real y con el rol REAL del servicio ({@code svc_notificaciones}): con el rol
 * dueno las politicas de fila no se aplican y un permiso que falta no se ve.
 */
class AvisosDeSoporteResilienciaTest extends BaseDePushDelChat {

    private ConsumidorDeSoporteKafka soporte;

    @BeforeEach
    void armarSoporte() throws Exception {
        dslFixtura.execute(Files.readString(
                Path.of(System.getProperty("user.dir"))
                        .resolve("../../sql/60_semillas/15-eventos-y-plantillas.sql")
                        .normalize(),
                StandardCharsets.UTF_8));
        var c = BaseDePrueba.contenedor();
        String url = c.getJdbcUrl();
        DataSource fuente = new DriverManagerDataSource(
                url + (url.contains("?") ? "&" : "?") + "options=-c%20role=svc_notificaciones",
                c.getUsername(),
                c.getPassword());
        var dslDelServicio = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        assertThat(dslDelServicio.fetchOne("SELECT current_user").get(0, String.class))
                .isEqualTo("svc_notificaciones");
        var datos = new Datos(dslDelServicio);
        var notificaciones = new NotificacionRepositorio();
        var supresiones = new SupresionRepositorio();
        var despacho = new DespachoDeAviso(
                notificaciones,
                new PlantillaRepositorio(),
                supresiones,
                new EncoladoDeEnvio(new EnvioRepositorio(), new ProveedorRepositorio(), 70, MAX_INTENTOS),
                new Outbox("notificaciones"),
                Set.of(Canal.IN_APP, Canal.CORREO, Canal.PUSH));
        var cu80 = new CU80DespacharNotificacion(
                datos,
                notificaciones,
                supresiones,
                despacho,
                RELOJ,
                new VentanaDeEnvio(LocalTime.of(0, 0), LocalTime.of(23, 59)));
        soporte = new ConsumidorDeSoporteKafka(
                datos,
                notificaciones,
                cu80,
                new AvisoInternoRepositorio(),
                RELOJ,
                new DataSourceTransactionManager(fuente));
    }

    @Test
    @DisplayName("correcto: soporte respondio y a la persona le llega un push, una sola vez aunque el evento se repita")
    void respondido() {
        UUID ticket = UUID.randomUUID();
        UUID evento = UUID.randomUUID();
        soporte.alResponder(respuesta(evento, ticket, 2));
        soporte.alResponder(respuesta(evento, ticket, 2));
        soporte.alResponder(respuesta(UUID.randomUUID(), ticket, 2));
        despacharCola();
        assertThat(pushesA(tokenSintetico)).isEqualTo(1);
        assertThat(PROVEEDOR.avisos.getFirst().cuerpo()).doesNotContain("SOP-");
    }

    @Test
    @DisplayName("correcto: el vencido va a quien lo tiene; si nadie lo tomo, a los roles de soporte, una vez cada uno")
    void vencido() {
        UUID operador = usuario();
        UUID conDueno = UUID.randomUUID();
        UUID sinDueno = UUID.randomUUID();
        for (int i = 0; i < 2; i++) {
            soporte.alVencer(vencimiento(UUID.randomUUID(), conDueno, operador.toString()));
            soporte.alVencer(vencimiento(UUID.randomUUID(), sinDueno, ""));
        }
        assertThat(destinatarios(conDueno)).containsExactly(operador.toString());
        assertThat(destinatarios(sinDueno)).containsExactlyInAnyOrder("SOPORTE", "SUPPORT_AGENT");
    }

    @Test
    @DisplayName("invalido: otro tipo, ilegible o sin un campo se rechaza y no queda marcado como procesado")
    void invalido() {
        UUID evento = UUID.randomUUID();
        for (var malo : java.util.List.of(
                sobre(evento, "conversaciones.otro", "{}"),
                sobre(evento, "conversaciones.ticket_vencido", "{no es json"),
                sobre(evento, "conversaciones.ticket_vencido", "{\"ticketId\":\"" + UUID.randomUUID() + "\"}"))) {
            assertThatThrownBy(() -> soporte.alVencer(malo)).isInstanceOf(IllegalArgumentException.class);
        }
        UUID ticket = UUID.randomUUID();
        soporte.alVencer(vencimiento(evento, ticket, ""));
        assertThat(destinatarios(ticket)).hasSize(2);
    }

    private java.util.List<String> destinatarios(UUID ticket) {
        return dslFixtura
                .fetch(
                        "SELECT coalesce(usuario_id::text, rol_destinatario) FROM notificaciones.aviso_interno WHERE enlace = ?",
                        "/soporte/tickets/" + ticket)
                .getValues(0, String.class);
    }

    private ConsumerRecord<String, String> respuesta(UUID evento, UUID ticket, int secuencia) {
        return sobre(
                evento,
                "conversaciones.ticket_respondido",
                "{\"ticketId\":\"%s\",\"personaId\":\"%s\",\"codigo\":\"SOP-ABCD2345\",\"secuencia\":\"%d\"}"
                        .formatted(ticket, destinatario, secuencia));
    }

    private static ConsumerRecord<String, String> vencimiento(UUID evento, UUID ticket, String operador) {
        return sobre(
                evento,
                "conversaciones.ticket_vencido",
                "{\"ticketId\":\"%s\",\"codigo\":\"SOP-ABCD2345\",\"operadorId\":\"%s\",\"vencioEn\":\"2026-12-25T13:00Z\"}"
                        .formatted(ticket, operador));
    }

    private static ConsumerRecord<String, String> sobre(UUID evento, String tipo, String cuerpo) {
        var r = new ConsumerRecord<String, String>("t", 0, 0, "k", cuerpo);
        r.headers().add(new RecordHeader("type", tipo.getBytes(StandardCharsets.UTF_8)));
        r.headers().add(new RecordHeader("event_id", evento.toString().getBytes(StandardCharsets.UTF_8)));
        return r;
    }
}

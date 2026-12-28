package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.notificaciones.aplicacion.AvisosDelExpediente;
import bo.aportaya.notificaciones.aplicacion.AvisosDelExpediente.Resultado;
import bo.aportaya.notificaciones.aplicacion.CU80DespacharNotificacion;
import bo.aportaya.notificaciones.consumo.MovimientosDeEnsayo;
import bo.aportaya.notificaciones.dominio.VentanaDeEnvio;
import bo.aportaya.notificaciones.infraestructura.BandejaAlAlcanceRepositorio;
import bo.aportaya.notificaciones.infraestructura.NotificacionRepositorio;
import bo.aportaya.notificaciones.infraestructura.SupresionRepositorio;
import bo.aportaya.plataforma.datos.CalendarioDelCatalogo;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.time.LocalTime;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;

/** Calendario, servicio de avisos y ayudas comunes de los avisos del expediente. */
abstract class BaseDeAvisosDelExpediente extends BaseDeMovimientos {


    static final String DECLARADO = "garantia.incumplimiento_declarado";
    /** Miercoles 23 de diciembre de 2026, 15:00 en La Paz. El viernes 25 es feriado nacional en el catalogo. */
    static final Instant MIERCOLES = Instant.parse("2026-12-23T19:00:00.123456789Z");

    Instant hora = MIERCOLES;
    AvisosDelExpediente avisos;

    @AfterEach
    void sinFeriadoDePrueba() {
        dslFixtura.execute("DELETE FROM catalogo.dia_no_habil WHERE descripcion = 'prueba del plazo del expediente'");
    }

    @BeforeEach
    void armarExpedientes() {
        // La base de pruebas no trae el calendario sembrado (sql/60_semillas/12-calendario-habil.sql).
        dslFixtura.execute(
                "INSERT INTO catalogo.dia_no_habil (fecha, descripcion, alcance) VALUES ('2026-12-25', 'prueba del plazo del expediente', 'NACIONAL') ON CONFLICT DO NOTHING");
        Datos datos = new Datos(dsl);
        var notificaciones = new NotificacionRepositorio();
        Reloj reloj = () -> hora;
        avisos = new AvisosDelExpediente(
                datos,
                notificaciones,
                new CU80DespacharNotificacion(
                        datos,
                        notificaciones,
                        new SupresionRepositorio(),
                        despachoDeAviso,
                        reloj,
                        new VentanaDeEnvio(LocalTime.of(8, 0), LocalTime.of(20, 0))),
                new BandejaAlAlcanceRepositorio(),
                new CalendarioDelCatalogo(dsl),
                new Outbox("notificaciones"),
                reloj,
                "notificaciones");
    }

    Resultado novedad(String tema, UUID evento, String cuerpo) {
        var n = MovimientosDeEnsayo.leerExpediente(tema, evento, UUID.randomUUID(), MIERCOLES, cuerpo);
        return comoServicio(() -> avisos.avisar(n, sistema()));
    }

    static String cuerpo(UUID expediente, UUID persona, String ademas) {
        return "{\"expedienteId\":\"%s\",\"codigoExpediente\":\"EXP-1\",\"usuarioId\":\"%s\"%s}"
                .formatted(expediente, persona, ademas);
    }

    static String declarado(UUID expediente, UUID persona) {
        return cuerpo(
                expediente,
                persona,
                ",\"tipo\":\"APORTE_IMPAGO\",\"monto\":\"500.00\",\"moneda\":\"BOB\",\"diasHabilesDeDescargo\":\"5\"");
    }

    int constancias(UUID expediente) {
        return contar(
                "SELECT count(*)::int FROM notificaciones.evento_dominio WHERE tipo = 'notificaciones.aviso_guardado' AND agregado_id = ?",
                expediente);
    }

    private JsonNode constancia(UUID expediente) throws Exception {
        assertThat(constancias(expediente)).isEqualTo(1);
        return new ObjectMapper()
                .readTree(dslFixtura
                        .fetchOne(
                                "SELECT payload::text FROM notificaciones.evento_dominio WHERE tipo = 'notificaciones.aviso_guardado' AND agregado_id = ?",
                                expediente)
                        .get(0, String.class));
    }
}

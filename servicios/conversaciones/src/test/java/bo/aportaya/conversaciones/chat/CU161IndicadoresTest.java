package bo.aportaya.conversaciones.chat;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.conversaciones.aplicacion.soporte.CU160Conversar.Lado;
import bo.aportaya.conversaciones.aplicacion.soporte.IndicadoresDeSoporte;
import bo.aportaya.conversaciones.infraestructura.soporte.IndicadoresDeSoporteRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Indicador;
import bo.aportaya.plataforma.dominio.Indicador.Motivo;
import bo.aportaya.plataforma.dominio.PeriodoDeTablero;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.CalculadorDeIndicadores.Calculado;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Tableros · tickets, con los casos de uso reales y el rol del servicio. Datos sinteticos en 1971: ninguna otra prueba
 * escribe ahi, y al terminar los tickets quedan cerrados para no aparecer en bandejas ni barridos de las demas.
 */
class CU161IndicadoresTest extends BaseDeSoporte {

    private List<Calculado> calcular(String periodo) {
        ContextoSesion sistema = ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
        var calculador = new IndicadoresDeSoporte(new IndicadoresDeSoporteRepositorio());
        return new TransactionTemplate(transacciones).execute(t -> new Datos(dsl)
                .conContexto(sistema, d -> calculador.calcular(d, PeriodoDeTablero.de(periodo))));
    }

    private static Indicador abiertos(List<Calculado> c) {
        return c.get(0).indicador();
    }

    private void el(String momento) {
        reloj.fijar(OffsetDateTime.parse(momento + ":00-04:00").toInstant());
    }

    private static BigDecimal directo(String sql) {
        return dslFixtura.fetchSingle(sql).get(0, BigDecimal.class);
    }

    @Test
    @DisplayName("Dado tickets resueltos, reabiertos, cerrados y sin responder en un mes"
            + " · Cuando se calculan los tickets abiertos de ese mes"
            + " · Entonces cuenta los que al cierre seguían sin resolver según su historial")
    void abiertosAlCierre() {
        UUID op = usuario();
        UUID ana = usuario();
        UUID beto = usuario();

        el("1971-03-01T09:00");
        UUID resuelto = tomadoPor(ana, op);
        UUID reabierto = tomadoPor(ana, op);
        UUID sinRespuesta = ticketDe(usuario());
        UUID otroMes = tomadoPor(usuario(), op);
        UUID cerradoSinRespuesta = ticketDe(beto);
        UUID reabiertoEnAbril = tomadoPor(beto, op);
        pedir.cerrar(cerradoSinRespuesta, como(beto));

        el("1971-03-01T11:00");
        escribe(resuelto, Lado.SOPORTE, op, "Respuesta sintetica");
        atender.cambiarEstado(resuelto, "RESUELTO", "Resuelto", como(op));
        el("1971-03-01T12:00");
        atender.cambiarEstado(reabiertoEnAbril, "RESUELTO", "Resuelto", como(op));
        el("1971-03-01T13:00");
        escribe(reabierto, Lado.SOPORTE, op, "Respuesta sintetica");
        atender.cambiarEstado(reabierto, "RESUELTO", "Resuelto", como(op));
        el("1971-03-02T09:00");
        escribe(reabierto, Lado.PERSONA, ana, "Sigue igual");
        el("1971-04-05T09:00");
        escribe(otroMes, Lado.SOPORTE, op, "Respuesta sintetica");
        escribe(reabiertoEnAbril, Lado.PERSONA, beto, "Sigue igual");

        var marzo = calcular("1971-03");

        // Reabierto, sin respuesta y el que se respondio en abril. El de abril no cambia lo que marzo ya cerro.
        assertThat(abiertos(marzo).codigo()).isEqualTo("TICKETS_ABIERTOS");
        assertThat(abiertos(marzo).valor())
                .isEqualByComparingTo("3")
                .isEqualByComparingTo(
                        directo(
                                """
                        SELECT count(*)::numeric FROM conversaciones.ticket_atencion t
                         WHERE t.abierto_en < '1971-04-01T00:00:00-04:00'
                           AND NOT EXISTS (
                               SELECT 1 FROM conversaciones.evento_ticket c
                                WHERE c.ticket_atencion_id = t.id AND c.tipo = 'ESTADO'
                                  AND c.datos ->> 'a' IN ('RESUELTO', 'CERRADO')
                                  AND c.ocurrido_en < '1971-04-01T00:00:00-04:00'
                                  AND NOT EXISTS (
                                      SELECT 1 FROM conversaciones.evento_ticket r
                                       WHERE r.ticket_atencion_id = t.id AND r.version > c.version
                                         AND r.actor_id = t.persona_id AND r.tipo = 'MENSAJE'
                                         AND r.ocurrido_en < '1971-04-01T00:00:00-04:00'))
                        """));
        // El primer dia, antes de que la persona volviera a escribir, el reabierto todavia estaba resuelto.
        assertThat(abiertos(calcular("1971-03-01")).valor()).isEqualByComparingTo("2");

        for (UUID ticket : List.of(resuelto, reabierto, sinRespuesta, otroMes, reabiertoEnAbril)) {
            UUID dueno = dslFixtura
                    .fetchSingle("SELECT persona_id FROM conversaciones.ticket_atencion WHERE id = ?", ticket)
                    .get(0, UUID.class);
            pedir.cerrar(ticket, como(dueno));
        }
    }

    @Test
    @DisplayName("Dado tickets con y sin respuesta de un operador"
            + " · Cuando se calcula el tiempo de primera respuesta del mes"
            + " · Entonces promedia solo los respondidos en el mes y dice cuántas personas hay detrás")
    void primeraRespuesta() {
        UUID op = usuario();
        UUID ana = usuario();
        UUID beto = usuario();

        el("1971-06-07T09:00");
        UUID dosHoras = tomadoPor(ana, op);
        UUID cuatroHoras = tomadoPor(ana, op);
        UUID seisHoras = tomadoPor(beto, op);
        UUID sinRespuesta = ticketDe(beto);
        reloj.avanzar(Duration.ofHours(2));
        escribe(dosHoras, Lado.SOPORTE, op, "Respuesta sintetica");
        reloj.avanzar(Duration.ofHours(2));
        escribe(cuatroHoras, Lado.SOPORTE, op, "Respuesta sintetica");
        reloj.avanzar(Duration.ofHours(2));
        escribe(seisHoras, Lado.SOPORTE, op, "Respuesta sintetica");
        escribe(dosHoras, Lado.SOPORTE, op, "Una segunda respuesta no mueve la primera");

        var c = calcular("1971-06").get(1);

        assertThat(c.indicador().codigo()).isEqualTo("PRIMERA_RESPUESTA_TICKET");
        assertThat(c.indicador().unidad()).isEqualTo(Indicador.Unidad.HORAS);
        assertThat(c.indicador().valor())
                .isEqualByComparingTo("4")
                .isEqualByComparingTo(
                        directo(
                                """
                        SELECT round((sum(EXTRACT(EPOCH FROM m.primera) - EXTRACT(EPOCH FROM t.abierto_en))
                                      / 3600 / count(*))::numeric, 2)
                          FROM conversaciones.ticket_atencion t
                          JOIN (SELECT ticket_atencion_id, min(enviado_en) AS primera
                                  FROM conversaciones.mensaje_ticket WHERE lado = 'SOPORTE'
                                 GROUP BY ticket_atencion_id) m ON m.ticket_atencion_id = t.id
                         WHERE m.primera >= '1971-06-01T00:00:00-04:00' AND m.primera < '1971-07-01T00:00:00-04:00'
                        """));
        assertThat(c.personas().total()).isEqualTo(2);
        var vacio = calcular("1971-01").get(1).indicador();
        assertThat(vacio.motivo()).isEqualTo(Motivo.SIN_DATOS);

        for (UUID ticket : List.of(dosHoras, cuatroHoras)) {
            pedir.cerrar(ticket, como(ana));
        }
        pedir.cerrar(seisHoras, como(beto));
        pedir.cerrar(sinRespuesta, como(beto));
    }
}

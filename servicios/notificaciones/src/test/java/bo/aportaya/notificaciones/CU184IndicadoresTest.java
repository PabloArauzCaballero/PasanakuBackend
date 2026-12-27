package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.notificaciones.aplicacion.CU184LeerMisAvisos;
import bo.aportaya.notificaciones.aplicacion.IndicadoresDeAvisos;
import bo.aportaya.notificaciones.infraestructura.BandejaRepositorio;
import bo.aportaya.notificaciones.infraestructura.IndicadoresDeAvisosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Indicador.Motivo;
import bo.aportaya.plataforma.dominio.PeriodoDeTablero;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.CalculadorDeIndicadores.Calculado;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Tableros · avisos comerciales abiertos, con la lectura real de la persona y el rol del servicio. Datos sinteticos. */
class CU184IndicadoresTest extends BaseDeNotificaciones {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private Calculado calcular(String periodo) {
        ContextoSesion sistema = ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
        var calculador = new IndicadoresDeAvisos(new IndicadoresDeAvisosRepositorio());
        return transaccion.execute(t -> new Datos(dsl)
                .conContexto(sistema, d -> calculador.calcular(d, PeriodoDeTablero.de(periodo))).stream()
                        .filter(c -> c.indicador().codigo().equals("AVISOS_COMERCIALES_ABIERTOS"))
                        .findFirst()
                        .orElseThrow());
    }

    private static ContextoSesion persona(UUID usuario) {
        return ContextoSesion.de(
                usuario, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
    }

    private static CU184LeerMisAvisos leyendoEn(String momento) {
        return new CU184LeerMisAvisos(new Datos(dsl), new BandejaRepositorio(), () -> OffsetDateTime.parse(momento)
                .toInstant());
    }

    /** Un aviso en la bandeja; devuelve su id. */
    private UUID aviso(UUID usuario, UUID evento, String creado) {
        UUID notificacion = UUID.randomUUID();
        UUID id = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO notificaciones.notificacion
                    (id, usuario_id, evento_id, prioridad, contexto, clave_deduplicacion, estado, programada_para,
                     creada_en, correlation_id)
                VALUES (?, ?, ?, 'BAJA', '{}'::jsonb, ?, 'ENTREGADA', ?::timestamptz, ?::timestamptz, gen_random_uuid())
                """,
                notificacion,
                usuario,
                evento,
                "tablero-" + notificacion,
                creado,
                creado);
        dslFixtura.execute(
                """
                INSERT INTO notificaciones.bandeja_entrada (id, usuario_id, notificacion_id, titulo, resumen)
                VALUES (?, ?, ?, 'Aviso sintetico', 'Aviso sintetico')
                """,
                id,
                usuario,
                notificacion);
        return id;
    }

    private void marcar(UUID usuario, UUID aviso, String momento) {
        transaccion.executeWithoutResult(t -> leyendoEn(momento).marcarLeido(aviso, persona(usuario)));
    }

    @Test
    @DisplayName("Dado avisos comerciales leídos dentro del mes, leídos después y sin leer"
            + " · Cuando se calculan los avisos comerciales abiertos de ese mes"
            + " · Entonces cuenta como leídos solo los leídos hasta el cierre, incluido marcar todos")
    void leidosAlCierre() {
        UUID comercial = fixtura.evento("AVISO_COMERCIAL", "COMERCIAL", false, "BAJA");
        UUID otro = fixtura.evento("TABLERO_OTRO", "COMERCIAL", false, "BAJA");
        UUID lee = fixtura.usuario();
        UUID marcaTodos = fixtura.usuario();
        UUID noLee = fixtura.usuario();
        String creado = "2167-03-10T10:00:00-04:00";
        UUID leido = aviso(lee, comercial, creado);
        UUID tarde = aviso(lee, comercial, creado);
        aviso(marcaTodos, comercial, creado);
        aviso(noLee, comercial, creado);
        // Fuera de la cuenta: no es comercial, y es de otro mes.
        UUID ajeno = aviso(lee, otro, creado);
        aviso(noLee, comercial, "2167-04-02T10:00:00-04:00");

        marcar(lee, leido, "2167-03-31T23:00:00-04:00");
        marcar(lee, ajeno, "2167-03-11T10:00:00-04:00");
        marcar(lee, tarde, "2167-04-01T01:00:00-04:00");
        transaccion.executeWithoutResult(t -> leyendoEn("2167-03-20T10:00:00-04:00")
                .marcarLeidos(true, OffsetDateTime.parse("2167-03-15T00:00:00-04:00"), persona(marcaTodos)));

        Calculado c = calcular("2167-03");

        assertThat(c.indicador().denominador()).isEqualByComparingTo("4");
        assertThat(c.indicador().numerador()).isEqualByComparingTo("2");
        assertThat(c.indicador().valor())
                .isEqualByComparingTo("50")
                .isEqualByComparingTo(dslFixtura
                        .fetchSingle(
                                """
                                SELECT round(100.0 * count(*) FILTER (WHERE b.leida
                                             AND b.leida_en < '2167-04-01T00:00:00-04:00') / count(*), 2)
                                  FROM notificaciones.bandeja_entrada b
                                 WHERE b.notificacion_id IN (
                                       SELECT n.id FROM notificaciones.notificacion n
                                        WHERE n.evento_id = ? AND n.creada_en >= '2167-03-01T00:00:00-04:00'
                                          AND n.creada_en < '2167-04-01T00:00:00-04:00')
                                """,
                                comercial)
                        .get(0, BigDecimal.class));
        // Dos personas leyeron alguno y una no: el menor de los dos grupos.
        assertThat(c.personas().total()).isEqualTo(1);
    }

    @Test
    @DisplayName("Dado un mes sin avisos comerciales en la bandeja"
            + " · Cuando se calculan los avisos comerciales abiertos de ese mes"
            + " · Entonces no hay valor")
    void sinAvisos() {
        assertThat(calcular("1983-01").indicador().motivo()).isEqualTo(Motivo.SIN_DATOS);
    }
}

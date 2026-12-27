package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.notificaciones.aplicacion.IndicadoresDeAvisos;
import bo.aportaya.notificaciones.infraestructura.IndicadoresDeAvisosRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Indicador.Motivo;
import bo.aportaya.plataforma.dominio.PeriodoDeTablero;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.CalculadorDeIndicadores.Calculado;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Tableros · avisos no entregados. Datos sinteticos. */
class CUIndicadoresDeAvisosTest extends BaseDeNotificaciones {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private Calculado calcular(String periodo) {
        ContextoSesion sistema = ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
        var calculador = new IndicadoresDeAvisos(new IndicadoresDeAvisosRepositorio());
        return transaccion
                .execute(t ->
                        new Datos(dsl).conContexto(sistema, d -> calculador.calcular(d, PeriodoDeTablero.de(periodo))))
                .get(0);
    }

    private void envio(UUID usuario, UUID evento, UUID proveedor, UUID version, String estado, String encolado) {
        UUID notificacion = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO notificaciones.notificacion
                    (id, usuario_id, evento_id, prioridad, contexto, clave_deduplicacion, estado, programada_para,
                     correlation_id)
                VALUES (?, ?, ?, 'NORMAL', '{}'::jsonb, ?, 'ENVIADA', now(), gen_random_uuid())
                """,
                notificacion,
                usuario,
                evento,
                "tablero-" + notificacion);
        dslFixtura.execute(
                """
                INSERT INTO notificaciones.envio_notificacion
                    (id, notificacion_id, proveedor_id, version_plantilla_id, canal, destinatario, clave_idempotencia,
                     encolado_en, contenido_enviado, estado, orden, intentos, max_intentos, costo, moneda)
                VALUES (gen_random_uuid(), ?, ?, ?, 'CORREO', 'sintetico@prueba.test', ?, ?::timestamptz, 'Aviso', ?, 1,
                        1, 3, 0, 'BOB')
                """,
                notificacion,
                proveedor,
                version,
                "tablero-" + UUID.randomUUID(),
                encolado,
                estado);
    }

    @Test
    @DisplayName("fallidos, rechazados y expirados sobre los resueltos; los pendientes y los de otro periodo no")
    void tasa() {
        UUID evento = fixtura.evento("TABLERO_PRUEBA", "TRANSACCIONAL", false, "NORMAL");
        UUID proveedor = fixtura.proveedor("TABLERO", "CORREO", 1, BigDecimal.ZERO, 100, true);
        UUID version = fixtura.plantilla("TABLERO_CORREO", evento, "CORREO", "Aviso");
        UUID conFallo = fixtura.usuario();
        UUID sinFallo = fixtura.usuario();
        String dia = "2166-03-10T10:00:00-04:00";
        envio(conFallo, evento, proveedor, version, "FALLIDO", dia);
        envio(conFallo, evento, proveedor, version, "RECHAZADO", dia);
        envio(conFallo, evento, proveedor, version, "EXPIRADO", dia);
        envio(conFallo, evento, proveedor, version, "ENTREGADO", dia);
        envio(sinFallo, evento, proveedor, version, "ENVIADO", dia);
        envio(sinFallo, evento, proveedor, version, "PENDIENTE", dia);
        envio(sinFallo, evento, proveedor, version, "FALLIDO", "2166-04-10T10:00:00-04:00");

        Calculado c = calcular("2166-03");

        assertThat(c.indicador().codigo()).isEqualTo("AVISOS_NO_ENTREGADOS");
        assertThat(c.indicador().denominador()).isEqualByComparingTo("5");
        assertThat(c.indicador().valor())
                .isEqualByComparingTo("60")
                .isEqualByComparingTo(dslFixtura
                        .fetchSingle(
                                """
                                SELECT round(100.0 * (count(*) - count(*) FILTER (WHERE estado IN ('ENVIADO', 'ENTREGADO',
                                             'LEIDO', 'ACEPTADO_POR_PROVEEDOR'))) / count(*), 2)
                                  FROM notificaciones.envio_notificacion
                                 WHERE estado <> 'PENDIENTE' AND encolado_en >= '2166-03-01T00:00:00-04:00'
                                   AND encolado_en < '2166-04-01T00:00:00-04:00'
                                """)
                        .get(0, BigDecimal.class));
        // Una persona con fallos y una sin ninguno: el menor de los dos grupos.
        assertThat(c.personas().total()).isEqualTo(1);
    }

    @Test
    @DisplayName("sin envios en el periodo no hay valor")
    void vacio() {
        assertThat(calcular("1982-01").indicador().motivo()).isEqualTo(Motivo.SIN_DATOS);
    }
}

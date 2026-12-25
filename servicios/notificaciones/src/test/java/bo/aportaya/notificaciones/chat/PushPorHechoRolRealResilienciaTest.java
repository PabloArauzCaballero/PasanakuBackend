package bo.aportaya.notificaciones.chat;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.notificaciones.dominio.Canal;
import bo.aportaya.notificaciones.infraestructura.push.CanalesDePush;
import bo.aportaya.notificaciones.infraestructura.push.EnrutadorDePush;
import bo.aportaya.notificaciones.infraestructura.push.HechoDelEnvio;
import bo.aportaya.notificaciones.infraestructura.simulado.MensajeriaSimulada;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;
import javax.sql.DataSource;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DelegatingDataSource;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;

/**
 * N-1: dos hechos distintos salen con texto y pantalla distintos, con el enrutador conectado como
 * {@code svc_notificaciones} (el rol de produccion). El proveedor es el DOBLE DECLARADO de {@link BaseDePushDelChat}.
 */
class PushPorHechoRolRealResilienciaTest extends BaseDePushDelChat {

    private EnrutadorDePush enrutador;

    @BeforeEach
    void armarConElRolDelServicio() {
        var c = BaseDePrueba.contenedor();
        DataSource fuente =
                new DelegatingDataSource(
                        new DriverManagerDataSource(c.getJdbcUrl(), c.getUsername(), c.getPassword())) {
                    @Override
                    public Connection getConnection() throws SQLException {
                        Connection conexion = super.getConnection();
                        try (Statement s = conexion.createStatement()) {
                            s.execute("SET ROLE svc_notificaciones");
                        }
                        return conexion;
                    }
                };
        var transacciones = new DataSourceTransactionManager(fuente);
        Datos datos = new Datos(DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES));
        enrutador = new EnrutadorDePush(
                new MensajeriaSimulada(),
                PROVEEDOR,
                new CanalesDePush(datos, transacciones),
                new HechoDelEnvio(datos, transacciones),
                "AportaYa",
                "Tenés una novedad en la app.");
    }

    /** Un envio PUSH de ese hecho; el contenido renderizado lleva un importe, que no puede llegar al telefono. */
    private UUID envioDe(String tipo) {
        dslFixtura.execute(
                """
                INSERT INTO notificaciones.evento_notificable
                    (id, tipo, descripcion, categoria, es_obligatorio, prioridad, es_transaccional, permite_agrupacion,
                     ventana_deduplicacion_min, canales_permitidos, cadena_respaldo, activo)
                VALUES (gen_random_uuid(), ?, 'Sintetico', 'TRANSACCIONAL', true, 'ALTA', true, false, 0, 'PUSH', 'PUSH', true)
                ON CONFLICT (tipo) DO NOTHING
                """,
                tipo);
        UUID notificacion = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO notificaciones.notificacion
                    (id, usuario_id, evento_id, prioridad, contexto, clave_deduplicacion, estado, programada_para,
                     creada_en, correlation_id)
                VALUES (?, ?, (SELECT id FROM notificaciones.evento_notificable WHERE tipo = ?), 'ALTA', '{}'::jsonb, ?,
                        'EN_COLA', now(), now(), gen_random_uuid())
                """,
                notificacion,
                destinatario,
                tipo,
                "hecho-" + notificacion);
        UUID envio = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO notificaciones.envio_notificacion
                    (id, notificacion_id, proveedor_id, version_plantilla_id, canal, destinatario, clave_idempotencia,
                     encolado_en, contenido_enviado, estado, orden, intentos, max_intentos, costo, moneda)
                VALUES (?, ?, (SELECT id FROM notificaciones.proveedor_mensajeria WHERE codigo = 'PUSH_APP'),
                        (SELECT id FROM notificaciones.version_plantilla LIMIT 1), 'PUSH', ?, ?, now(),
                        'Registramos tu aporte de Bs 350,00', 'PENDIENTE', 1, 0, 3, 0, 'BOB')
                """,
                envio,
                notificacion,
                tokenSintetico,
                "idem-" + envio);
        return envio;
    }

    private void enviar(UUID envio) {
        assertThat(enrutador
                        .enviar("PUSH_APP", Canal.PUSH, tokenSintetico, envio, "idem-" + envio)
                        .aceptado())
                .isTrue();
    }

    @Test
    @DisplayName("Correcto: el aporte y el retiro dicen que paso, abren su pantalla y no llevan el importe")
    void cadaHechoLoSuyo() {
        enviar(envioDe("APORTE_ACREDITADO"));
        enviar(envioDe("RETIRO_EJECUTADO"));

        var aporte = PROVEEDOR.avisos.get(0);
        var retiro = PROVEEDOR.avisos.get(1);
        assertThat(aporte.titulo()).isEqualTo("Registramos tu aporte");
        assertThat(aporte.datos()).containsEntry("ruta", "/pasanaku/mi-estado");
        assertThat(retiro.titulo()).isEqualTo("Tu retiro está en camino");
        assertThat(retiro.datos()).containsEntry("ruta", "/billetera/extracto");
        assertThat(aporte.toString() + retiro).doesNotContain("350");
    }

    @Test
    @DisplayName("Limite: un hecho nuevo sin texto seguro sale con el general y abre la bandeja")
    void hechoSinTexto() {
        enviar(envioDe("HECHO_SINTETICO_NUEVO"));

        assertThat(PROVEEDOR.avisos.get(0).titulo()).isEqualTo("AportaYa");
        assertThat(PROVEEDOR.avisos.get(0).datos()).containsEntry("ruta", "/notificaciones/bandeja");
    }

    @Test
    @DisplayName("Invalido: un envio que no existe no rompe el despacho ni inventa un hecho")
    void envioInexistente() {
        enviar(UUID.randomUUID());

        assertThat(PROVEEDOR.avisos.get(0).cuerpo()).isEqualTo("Tenés una novedad en la app.");
    }
}

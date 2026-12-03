package bo.aportaya.notificaciones;

import bo.aportaya.notificaciones.aplicacion.CU83DespacharLote;
import bo.aportaya.notificaciones.aplicacion.CU83DespacharLote.AdaptadorMensajeria;
import bo.aportaya.notificaciones.infraestructura.EnvioRepositorio;
import bo.aportaya.notificaciones.infraestructura.ProveedorRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DelegatingDataSource;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;

/**
 * B-24 / R9-02 · CU-83 con un envio «veneno», con el rol de produccion y SIN transaccion de afuera: asi lo llama el
 * trabajo programado ({@code DespachoDeLaCola}).
 *
 * <p>El veneno es un envio cuyo registro no se puede escribir (un disparador de prueba rechaza cualquier UPDATE de su
 * fila en {@code envio_notificacion}): representa cualquier error al marcar. Antes, ese envio deshacia el lote entero
 * —tambien el contador y la cola muerta— y cada lote volvia a mandar los mensajes ya aceptados, sin fin.
 *
 * <p>Base comun de {@link CU83VenenoRolRealTest} y {@link CU83ReplicasRolRealTest}: se partio la clase original (fusion
 * con nice-mayer, 2026-12-02) por el tope de 300 lineas del barrido, sin quitar ni cambiar ninguna prueba.
 */
abstract class BaseDeVenenoRolReal extends BaseDeNotificaciones {

    protected static final BigDecimal GRATIS = new BigDecimal("0.00");

    /** Lo que el proveedor recibio: «envioId|clave». */
    protected final List<String> recibidos = new ArrayList<>();
    /** Lo que vio otra conexion en el momento del envio: «intentos|reservada». */
    protected final List<String> vistoAlEnviar = new ArrayList<>();

    protected CU83DespacharLote despacho;
    protected final SimpleMeterRegistry metricas = new SimpleMeterRegistry();
    protected final List<String> disparadores = new ArrayList<>();

    /** Cada conexion nueva entra ya con el rol del servicio: no hay transaccion de afuera donde hacer SET LOCAL. */
    protected static DataSource comoServicio() {
        var c = BaseDePrueba.contenedor();
        return new DelegatingDataSource(new DriverManagerDataSource(c.getJdbcUrl(), c.getUsername(), c.getPassword())) {
            @Override
            public Connection getConnection() throws SQLException {
                Connection conexion = super.getConnection();
                try (Statement s = conexion.createStatement()) {
                    s.execute("SET ROLE svc_notificaciones");
                }
                return conexion;
            }
        };
    }

    @BeforeEach
    void armarDespachoConElRolDelServicio() {
        AdaptadorMensajeria proveedor = (codigo, canal, destinatario, envioId, clave) -> {
            recibidos.add(envioId + "|" + clave);
            // Otra conexion, en el instante del envio: si la reserva ya se ve, se confirmo ANTES de mandar.
            vistoAlEnviar.add(String.valueOf(dslFixtura.fetchValue(
                    "SELECT intentos || '|' || (bloqueada_hasta IS NOT NULL) FROM notificaciones.cola_envio WHERE envio_id = ?",
                    envioId)));
            return new AdaptadorMensajeria.Resultado(true, "msg-" + envioId, null);
        };
        despacho = despachoCon(Duration.ofMinutes(2), proveedor);
    }

    /** Un despacho con el rol del servicio (otra «replica» si se arma dos veces), con esa reserva y ese proveedor. */
    protected static CU83DespacharLote despachoCon(Duration reserva, AdaptadorMensajeria proveedor) {
        DataSource fuente = comoServicio();
        return new CU83DespacharLote(
                new Datos(DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES)),
                new EnvioRepositorio(),
                new ProveedorRepositorio(),
                new Outbox("notificaciones"),
                Reloj.delSistema(),
                UMBRAL_DE_SALUD,
                Duration.ofMinutes(60),
                reserva,
                // Por debajo de la reserva (lo exige el constructor) y por encima de la latencia del doble lento.
                reserva.compareTo(Duration.ofSeconds(1)) <= 0 ? Duration.ofMillis(800) : Duration.ofSeconds(2),
                proveedor,
                new DataSourceTransactionManager(fuente),
                CU83DespacharLote.RespaldoAlResolver.NINGUNO);
    }

    @AfterEach
    void limpiar() {
        for (String d : disparadores) {
            dslFixtura.execute("DROP TRIGGER IF EXISTS " + d + " ON notificaciones.envio_notificacion");
        }
        fixtura.limpiar();
    }

    protected static ContextoSesion sistema() {
        return ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
    }

    protected UUID envioEnCola(UUID proveedorId, int maxIntentos) {
        return envioEnCola(proveedorId, maxIntentos, "OBLIGATORIO");
    }

    protected UUID envioEnCola(UUID proveedorId, int maxIntentos, String particion) {
        return envioEnCola(proveedorId, maxIntentos, particion, 0, 1);
    }

    protected UUID envioEnCola(UUID proveedorId, int maxIntentos, String particion, int intentos, int minutosAtras) {
        UUID evento = fixtura.evento(
                "aporte.recordatorio." + UUID.randomUUID().toString().substring(0, 8), "COBRANZA", true, "ALTA");
        UUID version =
                fixtura.plantilla("PL-" + UUID.randomUUID().toString().substring(0, 6), evento, "IN_APP", "hola");
        UUID notificacion = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO notificaciones.notificacion
                    (id, usuario_id, evento_id, prioridad, contexto, clave_deduplicacion, estado,
                     programada_para, creada_en, correlation_id)
                VALUES (?, ?, ?, 'ALTA', '{}'::jsonb, ?, 'EN_COLA', now(), now(), gen_random_uuid())
                """,
                notificacion,
                fixtura.usuario(),
                evento,
                "dedupe-" + notificacion);
        UUID envio = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO notificaciones.envio_notificacion
                    (id, notificacion_id, proveedor_id, version_plantilla_id, canal, destinatario,
                     clave_idempotencia, encolado_en, contenido_enviado, estado, orden, intentos,
                     max_intentos, costo, moneda)
                VALUES (?, ?, ?, ?, 'IN_APP', 'app:destino', ?, now(), 'hola', 'PENDIENTE', 1, 0, ?, 0.00, 'BOB')
                """,
                envio,
                notificacion,
                proveedorId,
                version,
                "idem-" + envio,
                (short) maxIntentos);
        dslFixtura.execute(
                """
                INSERT INTO notificaciones.cola_envio (id, envio_id, particion, disponible_en, intentos)
                VALUES (gen_random_uuid(), ?, ?, now() - make_interval(mins => ?), ?)
                """,
                envio,
                particion,
                minutosAtras,
                (short) intentos);
        return envio;
    }

    /** El envio cuya fila de envio_notificacion no se deja actualizar. */
    protected void envenenar(UUID envio) {
        String nombre = "tg_veneno_" + envio.toString().substring(0, 8);
        dslFixtura.execute("CREATE OR REPLACE FUNCTION public.fn_prueba_veneno() RETURNS trigger LANGUAGE plpgsql AS"
                + " $$ BEGIN RAISE EXCEPTION 'veneno de prueba: no se puede marcar este envio'; END $$");
        dslFixtura.execute("CREATE TRIGGER " + nombre + " BEFORE UPDATE ON notificaciones.envio_notificacion"
                + " FOR EACH ROW WHEN (OLD.id = '" + envio + "'::uuid) EXECUTE FUNCTION public.fn_prueba_veneno()");
        disparadores.add(nombre);
    }

    /** Lo que en produccion es esperar el retroceso: lo que quedo en la cola vuelve a estar disponible ya. */
    protected void pasaElTiempo() {
        dslFixtura.execute(
                "UPDATE notificaciones.cola_envio SET disponible_en = now() - interval '1 minute', bloqueada_hasta = NULL");
    }

    protected int contar(String sql, UUID envio) {
        return ((Number) dslFixtura.fetchValue(sql, envio)).intValue();
    }

    protected long vecesQueSalio(UUID envio) {
        return recibidos.stream().filter(r -> r.startsWith(envio + "|")).count();
    }
}

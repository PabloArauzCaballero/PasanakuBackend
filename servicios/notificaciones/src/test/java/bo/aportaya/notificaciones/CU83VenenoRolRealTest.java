package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.notificaciones.aplicacion.CU83DespacharLote;
import bo.aportaya.notificaciones.aplicacion.CU83DespacharLote.AdaptadorMensajeria;
import bo.aportaya.notificaciones.aplicacion.CU83DespacharLote.EntradaLote;
import bo.aportaya.notificaciones.infraestructura.EnvioRepositorio;
import bo.aportaya.notificaciones.infraestructura.ProveedorRepositorio;
import bo.aportaya.notificaciones.trabajos.DespachoDeLaCola;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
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
 */
class CU83VenenoRolRealTest extends BaseDeNotificaciones {

    private static final BigDecimal GRATIS = new BigDecimal("0.00");

    /** Lo que el proveedor recibio: «envioId|clave». */
    private final List<String> recibidos = new ArrayList<>();
    /** Lo que vio otra conexion en el momento del envio: «intentos|reservada». */
    private final List<String> vistoAlEnviar = new ArrayList<>();

    private CU83DespacharLote despacho;
    private final List<String> disparadores = new ArrayList<>();

    /** Cada conexion nueva entra ya con el rol del servicio: no hay transaccion de afuera donde hacer SET LOCAL. */
    private static DataSource comoServicio() {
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
        DataSource fuente = comoServicio();
        DSLContext dslServicio = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        AdaptadorMensajeria proveedor = (codigo, canal, destinatario, envioId, clave) -> {
            recibidos.add(envioId + "|" + clave);
            // Otra conexion, en el instante del envio: si la reserva ya se ve, se confirmo ANTES de mandar.
            vistoAlEnviar.add(String.valueOf(dslFixtura.fetchValue(
                    "SELECT intentos || '|' || (bloqueada_hasta IS NOT NULL) FROM notificaciones.cola_envio WHERE envio_id = ?",
                    envioId)));
            return new AdaptadorMensajeria.Resultado(true, "msg-" + envioId, null);
        };
        despacho = new CU83DespacharLote(
                new Datos(dslServicio),
                new EnvioRepositorio(),
                new ProveedorRepositorio(),
                new Outbox("notificaciones"),
                Reloj.delSistema(),
                UMBRAL_DE_SALUD,
                Duration.ofMinutes(60),
                Duration.ofMinutes(2),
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

    private static ContextoSesion sistema() {
        return ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
    }

    private UUID envioEnCola(UUID proveedorId, int maxIntentos) {
        return envioEnCola(proveedorId, maxIntentos, "OBLIGATORIO");
    }

    private UUID envioEnCola(UUID proveedorId, int maxIntentos, String particion) {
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
                VALUES (gen_random_uuid(), ?, ?, now() - interval '1 minute', 0)
                """,
                envio,
                particion);
        return envio;
    }

    /** El envio cuya fila de envio_notificacion no se deja actualizar. */
    private void envenenar(UUID envio) {
        String nombre = "tg_veneno_" + envio.toString().substring(0, 8);
        dslFixtura.execute("CREATE OR REPLACE FUNCTION public.fn_prueba_veneno() RETURNS trigger LANGUAGE plpgsql AS"
                + " $$ BEGIN RAISE EXCEPTION 'veneno de prueba: no se puede marcar este envio'; END $$");
        dslFixtura.execute("CREATE TRIGGER " + nombre + " BEFORE UPDATE ON notificaciones.envio_notificacion"
                + " FOR EACH ROW WHEN (OLD.id = '" + envio + "'::uuid) EXECUTE FUNCTION public.fn_prueba_veneno()");
        disparadores.add(nombre);
    }

    /** Lo que en produccion es esperar el retroceso: lo que quedo en la cola vuelve a estar disponible ya. */
    private void pasaElTiempo() {
        dslFixtura.execute(
                "UPDATE notificaciones.cola_envio SET disponible_en = now() - interval '1 minute', bloqueada_hasta = NULL");
    }

    private int contar(String sql, UUID envio) {
        return ((Number) dslFixtura.fetchValue(sql, envio)).intValue();
    }

    private long vecesQueSalio(UUID envio) {
        return recibidos.stream().filter(r -> r.startsWith(envio + "|")).count();
    }

    @Test
    @DisplayName(
            "rls: Dado un lote con un envío bueno y uno veneno (no se puede marcar), con el rol real y sin transacción de"
                    + " afuera · Cuando se despacha hasta vaciar la cola · Entonces el bueno sale UNA vez y queda"
                    + " ENVIADO, y el veneno agota sus intentos y termina en cola muerta")
    void elVenenoTerminaEnColaMuertaYElBuenoSaleUnaVez() {
        UUID proveedor = fixtura.proveedor("SANO", "IN_APP", 1, GRATIS, 99, true);
        UUID bueno = envioEnCola(proveedor, 3);
        UUID veneno = envioEnCola(proveedor, 3);
        envenenar(veneno);

        for (int vuelta = 1; vuelta <= 6; vuelta++) {
            despacho.ejecutar(new EntradaLote("OBLIGATORIO", 10), sistema());
            pasaElTiempo();
        }

        assertThat(vecesQueSalio(bueno)).isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM notificaciones.envio_notificacion WHERE id = ? AND estado = 'ENVIADO'",
                        bueno))
                .isEqualTo(1);
        // El veneno sale una vez por intento (3), siempre con la MISMA clave: el proveedor lo reconoce.
        assertThat(vecesQueSalio(veneno)).isEqualTo(3);
        assertThat(recibidos.stream().filter(r -> r.startsWith(veneno + "|")).distinct())
                .containsExactly(veneno + "|idem-" + veneno);
        assertThat(contar("SELECT count(*)::int FROM notificaciones.cola_envio WHERE envio_id = ?", veneno))
                .isZero();
        assertThat(contar(
                        "SELECT count(*)::int FROM notificaciones.cola_muerta WHERE envio_id = ? AND motivo = 'AGOTADOS_LOS_REINTENTOS'",
                        veneno))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "rls: Cuando sale un envío, la reserva (intentos + 1 y bloqueada_hasta) ya está confirmada y otra conexión la"
                    + " ve: el envío ocurre fuera de la transacción que lo tomó")
    void laReservaSeConfirmaAntesDeEnviar() {
        UUID proveedor = fixtura.proveedor("SANO", "IN_APP", 1, GRATIS, 99, true);
        UUID envio = envioEnCola(proveedor, 3);

        despacho.ejecutar(new EntradaLote("OBLIGATORIO", 10), sistema());

        assertThat(vistoAlEnviar).containsExactly("1|true");
        assertThat(recibidos).containsExactly(envio + "|idem-" + envio);
        assertThat(contar("SELECT count(*)::int FROM notificaciones.cola_envio WHERE envio_id = ?", envio))
                .isZero();
    }

    @Test
    @DisplayName(
            "rls: Dados envíos en la partición obligatoria y en la masiva · Cuando corre el trabajo de despacho con el"
                    + " rol real · Entonces salen los dos, una vez cada uno, y la cola queda vacía")
    void elTrabajoDespachaTodasLasParticiones() {
        UUID proveedor = fixtura.proveedor("SANO", "IN_APP", 1, GRATIS, 99, true);
        UUID urgente = envioEnCola(proveedor, 3, "OBLIGATORIO");
        UUID masivo = envioEnCola(proveedor, 3, "MASIVO");

        new DespachoDeLaCola(despacho, 10).despachar();

        assertThat(vecesQueSalio(urgente)).isEqualTo(1);
        assertThat(vecesQueSalio(masivo)).isEqualTo(1);
        assertThat(((Number) dslFixtura.fetchValue("SELECT count(*) FROM notificaciones.cola_envio")).intValue())
                .isZero();
    }
}

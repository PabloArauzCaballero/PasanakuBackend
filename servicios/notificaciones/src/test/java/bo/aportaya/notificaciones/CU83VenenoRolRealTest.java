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
    private final SimpleMeterRegistry metricas = new SimpleMeterRegistry();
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
    private static CU83DespacharLote despachoCon(Duration reserva, AdaptadorMensajeria proveedor) {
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
                new DataSourceTransactionManager(fuente));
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
        return envioEnCola(proveedorId, maxIntentos, particion, 0, 1);
    }

    private UUID envioEnCola(UUID proveedorId, int maxIntentos, String particion, int intentos, int minutosAtras) {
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

        new DespachoDeLaCola(despacho, 10, Duration.ofSeconds(2), Duration.ofMinutes(2), metricas).despachar();

        assertThat(vecesQueSalio(urgente)).isEqualTo(1);
        assertThat(vecesQueSalio(masivo)).isEqualTo(1);
        assertThat(((Number) dslFixtura.fetchValue("SELECT count(*) FROM notificaciones.cola_envio")).intValue())
                .isZero();
    }

    @Test
    @DisplayName(
            "rls: R9-07 · Dado un envío que ya agotó sus intentos y que cola_muerta no acepta, otro sano detrás en la"
                    + " misma partición y otro en la transaccional · Cuando el trabajo de despacho corre tres vueltas"
                    + " · Entonces el sano y el transaccional salen una vez cada uno, el sano gasta un solo intento,"
                    + " el veneno no corta nada y queda contado en la métrica de envíos atascados (R9-10)")
    void unEnvioQueNoEntraAColaMuertaNoCortaElLoteNiLasParticiones() {
        UUID proveedor = fixtura.proveedor("SANO", "IN_APP", 1, GRATIS, 99, true);
        UUID veneno = envioEnCola(proveedor, 1, "OBLIGATORIO", 1, 10);
        UUID sano = envioEnCola(proveedor, 3, "OBLIGATORIO", 0, 5);
        UUID transaccional = envioEnCola(proveedor, 3, "TRANSACCIONAL", 0, 5);
        String nombre = "tg_sin_cola_muerta_" + veneno.toString().substring(0, 8);
        dslFixtura.execute("CREATE OR REPLACE FUNCTION public.fn_prueba_sin_cola_muerta() RETURNS trigger"
                + " LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'cola_muerta no acepta este envio (prueba)'; END $$");
        dslFixtura.execute("CREATE TRIGGER " + nombre + " BEFORE INSERT ON notificaciones.cola_muerta FOR EACH ROW"
                + " WHEN (NEW.envio_id = '" + veneno + "'::uuid) EXECUTE FUNCTION public.fn_prueba_sin_cola_muerta()");
        try {
            DespachoDeLaCola trabajo =
                    new DespachoDeLaCola(despacho, 10, Duration.ofSeconds(2), Duration.ofMinutes(2), metricas);
            for (int vuelta = 1; vuelta <= 3; vuelta++) {
                try {
                    trabajo.despachar();
                } catch (RuntimeException seCorto) {
                    // Lo que se mide es el efecto: si la vuelta se corta, los envios de abajo no salen.
                }
                pasaElTiempo();
            }
        } finally {
            dslFixtura.execute("DROP TRIGGER IF EXISTS " + nombre + " ON notificaciones.cola_muerta");
        }

        assertThat(vecesQueSalio(sano)).isEqualTo(1);
        assertThat(vecesQueSalio(transaccional)).isEqualTo(1);
        assertThat(vecesQueSalio(veneno)).isZero();
        assertThat(((Number) dslFixtura.fetchValue(
                                "SELECT intentos FROM notificaciones.envio_notificacion WHERE id = ?", sano))
                        .intValue())
                .isEqualTo(1);
        assertThat(contar("SELECT count(*)::int FROM notificaciones.cola_envio WHERE envio_id = ?", veneno))
                .isEqualTo(1);
        // R9-10: no queda mudo. La metrica que mira operaciones lo cuenta.
        assertThat(metricas.get("aportaya.notificaciones.envios_atascados")
                        .gauge()
                        .value())
                .isEqualTo(1.0);
    }

    @Test
    @DisplayName(
            "rls: R9-09 · Dado un proveedor lento y una reserva que vence a mitad del lote · Cuando otra réplica toma"
                    + " la cola mientras la primera todavía está enviando · Entonces cada mensaje sale una sola vez")
    void conReservaVencidaYOtraReplicaCadaMensajeSaleUnaVez() {
        UUID proveedor = fixtura.proveedor("SANO", "IN_APP", 1, GRATIS, 99, true);
        List<UUID> envios = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            envios.add(envioEnCola(proveedor, 3, "OBLIGATORIO", 0, 10 - i));
        }
        List<String> salidas = java.util.Collections.synchronizedList(new ArrayList<>());
        CU83DespacharLote[] otraReplica = new CU83DespacharLote[1];
        Thread[] hiloDeLaOtra = new Thread[1];
        java.util.concurrent.atomic.AtomicInteger enviadosPorLaPrimera =
                new java.util.concurrent.atomic.AtomicInteger();
        AdaptadorMensajeria lento = (codigo, canal, destinatario, envioId, clave) -> {
            salidas.add(envioId.toString());
            dormir(400);
            return new AdaptadorMensajeria.Resultado(true, "msg-" + envioId, null);
        };
        AdaptadorMensajeria primeraReplica = (codigo, canal, destinatario, envioId, clave) -> {
            var r = lento.enviar(codigo, canal, destinatario, envioId, clave);
            if (enviadosPorLaPrimera.incrementAndGet() == 3) {
                // Ya paso mas de 1 s desde que la primera tomo el lote: su reserva vencio. Entra la otra replica, en
                // su propio hilo (otro proceso), mientras la primera sigue con su lote.
                hiloDeLaOtra[0] = Thread.ofPlatform()
                        .start(() -> otraReplica[0].ejecutar(new EntradaLote("OBLIGATORIO", 10), sistema()));
            }
            return r;
        };
        CU83DespacharLote primera = despachoCon(Duration.ofSeconds(1), primeraReplica);
        otraReplica[0] = despachoCon(Duration.ofSeconds(1), lento);

        primera.ejecutar(new EntradaLote("OBLIGATORIO", 10), sistema());
        try {
            hiloDeLaOtra[0].join(30_000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        assertThat(hiloDeLaOtra[0].isAlive()).isFalse();
        for (UUID envio : envios) {
            assertThat(salidas.stream().filter(envio.toString()::equals).count())
                    .as(envio.toString())
                    .isEqualTo(1);
        }
        assertThat(contar("SELECT count(*)::int FROM notificaciones.cola_envio WHERE envio_id = ?", envios.get(4)))
                .isZero();
    }

    @Test
    @DisplayName(
            "rls: R9-09 · Dado un proveedor que no contesta dentro del tiempo máximo · Cuando se despacha con el rol"
                    + " real · Entonces el envío no queda colgado: cuenta como no aceptado y vuelve a la cola con un"
                    + " intento gastado")
    void unProveedorQueNoContestaATiempoNoCuelgaElDespacho() {
        UUID proveedor = fixtura.proveedor("SANO", "IN_APP", 1, GRATIS, 99, true);
        UUID envio = envioEnCola(proveedor, 3);
        AdaptadorMensajeria colgado = (codigo, canal, destinatario, envioId, clave) -> {
            recibidos.add(envioId + "|" + clave);
            dormir(3_000);
            return new AdaptadorMensajeria.Resultado(true, "tarde-" + envioId, null);
        };

        var salida =
                despachoCon(Duration.ofSeconds(1), colgado).ejecutar(new EntradaLote("OBLIGATORIO", 10), sistema());

        assertThat(salida.detalle()).singleElement().satisfies(d -> assertThat(d.estado())
                .isEqualTo("EN_COLA"));
        assertThat(dslFixtura.fetchValue(
                        "SELECT codigo_error FROM notificaciones.envio_notificacion WHERE id = ?", envio))
                .isEqualTo("TIEMPO_AGOTADO");
        assertThat(contar("SELECT intentos::int FROM notificaciones.cola_envio WHERE envio_id = ?", envio))
                .isEqualTo(1);
    }

    /** La latencia del proveedor simulado: no es una espera de la prueba, es lo que tarda el doble. */
    private static void dormir(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}

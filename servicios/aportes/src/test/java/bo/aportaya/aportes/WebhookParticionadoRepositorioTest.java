package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.aportes.infraestructura.WebhookRepositorio;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * F1.L1.M16 · `webhook_pasarela` particionada por mes y su idempotencia global (`webhook_clave`), contra PostgreSQL real.
 * Datos sinteticos: ningun aviso ni proveedor es real.
 */
class WebhookParticionadoRepositorioTest extends BaseDeAportes {

    private final WebhookRepositorio webhooks = new WebhookRepositorio();

    @BeforeEach
    void particionesDelMesEnCurso() {
        dslFixtura.fetch("SELECT * FROM aportes.fn_webhook_mantener_particiones(current_date, 24, 3, true)");
    }

    @AfterEach
    void limpiar() {
        // Solo las particiones que estas pruebas crean (anios 2020, 2022 y 2031, sueltas o no): jamas las reales.
        dslFixtura.execute(
                """
                DO $$ DECLARE r RECORD; BEGIN
                  FOR r IN SELECT c.relname FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
                            WHERE n.nspname = 'aportes' AND c.relname ~ '^webhook_pasarela_(2020|2022|2031)[0-9]{2}$' LOOP
                    EXECUTE format('DROP TABLE aportes.%I', r.relname);
                  END LOOP;
                END $$""");
        fixtura.limpiar();
    }

    private UUID proveedor() {
        return fixtura.proveedor("M16_" + UUID.randomUUID().toString().substring(0, 8), false, 1);
    }

    private Optional<UUID> registrar(UUID proveedor, String clave, OffsetDateTime recibidoEn) {
        return transaccion.execute(
                e -> webhooks.registrar(dsl, proveedor, "pago.acreditado", "{}", "firma-sintetica", clave, recibidoEn));
    }

    private int avisos(String clave) {
        return contar("SELECT count(*)::int FROM aportes.webhook_pasarela WHERE clave_idempotencia = ?", clave);
    }

    private int claves(String clave) {
        return contar("SELECT count(*)::int FROM aportes.webhook_clave WHERE clave_idempotencia = ?", clave);
    }

    private OffsetDateTime utc(String instante) {
        return OffsetDateTime.parse(instante).withOffsetSameInstant(ZoneOffset.UTC);
    }

    // ------------------------------------------------------------------ correcto --

    @Test
    @DisplayName("correcto · el aviso cae en la particion de su mes y su clave queda reservada")
    void caeEnLaParticionDeSuMes() {
        UUID p = proveedor();
        OffsetDateTime ahora = OffsetDateTime.now(ZoneOffset.UTC);
        assertThat(registrar(p, "evt-mes-1", ahora)).isPresent();

        String particion = (String) dslFixtura
                .fetchOne(
                        "SELECT (SELECT n.nspname || '.' || c.relname FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace WHERE c.oid = tableoid) FROM aportes.webhook_pasarela WHERE clave_idempotencia = 'evt-mes-1'")
                .get(0);
        assertThat(particion).isEqualTo(String.format("aportes.webhook_pasarela_%tY%<tm", ahora));
        assertThat(claves("evt-mes-1")).isEqualTo(1);
    }

    @Test
    @DisplayName("correcto · el mismo aviso reenviado en OTRO mes es DUPLICADO (idempotencia global)")
    void elMismoAvisoEnOtroMesEsDuplicado() {
        UUID p = proveedor();
        dslFixtura.fetch("SELECT * FROM aportes.fn_webhook_mantener_particiones(current_date, 24, 3, true)");
        OffsetDateTime hoy = OffsetDateTime.now(ZoneOffset.UTC);

        assertThat(registrar(p, "evt-otro-mes", hoy.minusMonths(2))).isPresent();
        // La pasarela reenvia el mismo evento dos meses despues: la clave es global, no por particion.
        assertThat(registrar(p, "evt-otro-mes", hoy)).isEmpty();

        assertThat(avisos("evt-otro-mes")).isEqualTo(1);
        assertThat(claves("evt-otro-mes")).isEqualTo(1);
    }

    @Test
    @DisplayName("correcto · la misma clave de OTRO proveedor es otro aviso")
    void laMismaClaveDeOtroProveedorEsOtroAviso() {
        OffsetDateTime ahora = OffsetDateTime.now(ZoneOffset.UTC);
        assertThat(registrar(proveedor(), "evt-compartida", ahora)).isPresent();
        assertThat(registrar(proveedor(), "evt-compartida", ahora)).isPresent();
        assertThat(avisos("evt-compartida")).isEqualTo(2);
    }

    // ----------------------------------------------------------------- simultaneo --

    @Test
    @DisplayName("limite · dos avisos simultaneos con la misma clave dejan UNO (el otro es duplicado)")
    void dosAvisosSimultaneosDejanUno() throws Exception {
        UUID p = proveedor();
        OffsetDateTime ahora = OffsetDateTime.now(ZoneOffset.UTC);
        int hilos = 6;
        ExecutorService pool = Executors.newFixedThreadPool(hilos);
        CountDownLatch largada = new CountDownLatch(1);
        List<Future<Optional<UUID>>> resultados = new ArrayList<>();
        for (int i = 0; i < hilos; i++) {
            resultados.add(pool.submit(() -> {
                largada.await();
                return registrar(p, "evt-simultaneo", ahora);
            }));
        }
        largada.countDown();
        int ganadores = 0;
        for (Future<Optional<UUID>> f : resultados) {
            if (f.get().isPresent()) {
                ganadores++;
            }
        }
        pool.shutdown();

        assertThat(ganadores).isEqualTo(1);
        assertThat(avisos("evt-simultaneo")).isEqualTo(1);
        assertThat(claves("evt-simultaneo")).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "limite · un INSERT directo con una clave ya usada lo frena la base (unique_violation), sin pasar por el codigo")
    void unInsertDirectoDuplicadoLoFrenaLaBase() {
        UUID p = proveedor();
        assertThat(registrar(p, "evt-directo", OffsetDateTime.now(ZoneOffset.UTC)))
                .isPresent();

        assertThatThrownBy(() -> transaccionDelDueno.execute(e -> dslFixtura.execute(
                        """
                        INSERT INTO aportes.webhook_pasarela (id, proveedor_id, evento, payload_crudo, firma,
                            firma_valida, recibido_en, estado, clave_idempotencia)
                        VALUES (gen_random_uuid(), ?::uuid, 'pago', '{}', 'f', true,
                            now() - interval '40 days', 'RECIBIDO', 'evt-directo')
                        """,
                        p.toString())))
                .hasMessageContaining("aviso duplicado");
        assertThat(avisos("evt-directo")).isEqualTo(1);
    }

    // --------------------------------------------------------------------- borde --

    @Test
    @DisplayName("limite · el aviso al borde del mes cae en el mes que le toca (UTC), al microsegundo")
    void avisoAlBordeDelMes() {
        UUID p = proveedor();
        dslFixtura.fetch("SELECT * FROM aportes.fn_webhook_mantener_particiones(current_date, 24, 3, true)");
        OffsetDateTime inicio = OffsetDateTime.now(ZoneOffset.UTC)
                .plusMonths(1)
                .withDayOfMonth(1)
                .toLocalDate()
                .atStartOfDay()
                .atOffset(ZoneOffset.UTC);

        assertThat(registrar(p, "evt-borde-a", inicio.minusNanos(1000)))
                .isPresent(); // 23:59:59.999999 del mes anterior
        assertThat(registrar(p, "evt-borde-b", inicio)).isPresent(); // 00:00:00 del mes siguiente

        String antes = (String) dslFixtura
                .fetchOne(
                        "SELECT (SELECT n.nspname || '.' || c.relname FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace WHERE c.oid = tableoid) FROM aportes.webhook_pasarela WHERE clave_idempotencia = 'evt-borde-a'")
                .get(0);
        String despues = (String) dslFixtura
                .fetchOne(
                        "SELECT (SELECT n.nspname || '.' || c.relname FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace WHERE c.oid = tableoid) FROM aportes.webhook_pasarela WHERE clave_idempotencia = 'evt-borde-b'")
                .get(0);
        assertThat(antes).isEqualTo(String.format("aportes.webhook_pasarela_%tY%<tm", inicio.minusMonths(1)));
        assertThat(despues).isEqualTo(String.format("aportes.webhook_pasarela_%tY%<tm", inicio));
    }

    // ------------------------------------------------------------ sin particion --

    @Test
    @DisplayName(
            "limite · sin particion para la fecha, el aviso NO se pierde: cae al desborde y sigue siendo idempotente")
    void sinParticionNoSePierdeElAviso() {
        UUID p = proveedor();
        assertThat(registrar(p, "evt-viejo", utc("2015-06-15T12:00:00Z"))).isPresent();
        assertThat(registrar(p, "evt-futuro", utc("2045-06-15T12:00:00Z"))).isPresent();

        for (String clave : new String[] {"evt-viejo", "evt-futuro"}) {
            String particion = (String) dslFixtura
                    .fetchOne(
                            "SELECT (SELECT n.nspname || '.' || c.relname FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace WHERE c.oid = tableoid) FROM aportes.webhook_pasarela WHERE clave_idempotencia = ?",
                            clave)
                    .get(0);
            assertThat(particion).isEqualTo("aportes.webhook_pasarela_desborde");
            assertThat(registrar(p, clave, OffsetDateTime.now(ZoneOffset.UTC))).isEmpty();
        }
    }

    // ------------------------------------------------------------ el historial --

    @Test
    @DisplayName("invalido · el cierre de un aviso que no existe lo frena la base (sin FK, por trigger)")
    void elHistorialDeUnAvisoInexistenteSeRechaza() {
        assertThatThrownBy(
                        () -> transaccionDelDueno.execute(
                                e -> dslFixtura.execute(
                                        """
                        INSERT INTO aportes.historial_estado_webhook (id, webhook_id, estado_anterior, estado_nuevo, fecha_hora)
                        VALUES (gen_random_uuid(), gen_random_uuid(), 'RECIBIDO', 'PROCESADO', now())
                        """)))
                .hasMessageContaining("el aviso no existe");
    }

    @Test
    @DisplayName("correcto · el cierre de un aviso existente (en cualquier particion) se registra una sola vez")
    void elHistorialDeUnAvisoExistenteSeRegistra() {
        UUID p = proveedor();
        UUID aviso = registrar(p, "evt-historial", OffsetDateTime.now(ZoneOffset.UTC))
                .orElseThrow();
        transaccion.execute(e -> {
            webhooks.marcarProcesado(dsl, aviso, "PROCESADO", null, null, OffsetDateTime.now(ZoneOffset.UTC));
            webhooks.marcarProcesado(dsl, aviso, "FALLIDO", "segunda salida", null, OffsetDateTime.now(ZoneOffset.UTC));
            return null;
        });
        assertThat(contar("SELECT count(*)::int FROM aportes.historial_estado_webhook WHERE webhook_id = ?", aviso))
                .isEqualTo(1);
        assertThat(webhooks.porClaveDeEvento(dsl, p, "evt-historial")
                        .orElseThrow()
                        .estado())
                .isEqualTo("PROCESADO");
    }
}

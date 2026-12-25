package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.aportes.infraestructura.WebhookRepositorio;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** F1.L1.M16 · la purga de 24 meses de `webhook_pasarela` sin DELETE, contra PostgreSQL real. Datos sinteticos. */
class WebhookPurgaRepositorioTest extends BaseDeAportes {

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

    // ------------------------------------------------------------------- purga --

    @Test
    @DisplayName("correcto · la particion vencida se SUELTA sin DELETE: la fila sobrevive intacta en la tabla suelta")
    void laParticionVencidaSeSueltaSinDelete() {
        UUID p = proveedor();
        dslFixtura.fetch("SELECT * FROM aportes.fn_webhook_mantener_particiones(date '2020-03-10', 24, 3, true)");
        assertThat(registrar(p, "evt-vencido", utc("2020-03-15T10:00:00Z"))).isPresent();
        assertThat(registrar(p, "evt-vigente-2020", utc("2020-06-15T10:00:00Z")))
                .isPresent();

        // Dos anios y dos meses despues: vencen marzo y abril de 2020 (su limite superior es <= 2020-05-01).
        var r = dslFixtura.fetchOne(
                """
                SELECT creadas, sueltas, eliminadas, claves_purgadas
                  FROM aportes.fn_webhook_mantener_particiones(date '2022-05-01', 24, 0, false)
                """);
        assertThat(r.get("sueltas", Integer.class)).isEqualTo(2);
        assertThat(r.get("eliminadas", Integer.class)).isZero();
        assertThat(r.get("claves_purgadas", Long.class)).isEqualTo(1L);

        // Ya no es del padre: el aviso no se ve por webhook_pasarela, ni su clave...
        assertThat(avisos("evt-vencido")).isZero();
        assertThat(claves("evt-vencido")).isZero();
        // ... pero la fila sigue en la tabla suelta: nadie la borro (un DELETE lo habria frenado R-AUD-01).
        assertThat(
                        contar(
                                "SELECT count(*)::int FROM aportes.webhook_pasarela_202003 WHERE clave_idempotencia = 'evt-vencido'"))
                .isEqualTo(1);
        // La de junio de 2020 sigue vigente (vence recien en junio de 2022).
        assertThat(avisos("evt-vigente-2020")).isEqualTo(1);

        // Y descartarla es un DROP, no un DELETE.
        dslFixtura.execute("DROP TABLE aportes.webhook_pasarela_202003");
        dslFixtura.execute("DROP TABLE IF EXISTS aportes.webhook_pasarela_202004");
    }

    @Test
    @DisplayName("correcto · con eliminar, la vencida se descarta (DETACH + DROP) y el mantenimiento es idempotente")
    void laVencidaSeDescartaYLaSegundaCorridaNoHaceNada() {
        UUID p = proveedor();
        dslFixtura.fetch("SELECT * FROM aportes.fn_webhook_mantener_particiones(date '2020-03-10', 24, 0, true)");
        assertThat(registrar(p, "evt-descartado", utc("2020-03-20T10:00:00Z"))).isPresent();

        var primera = dslFixtura.fetchOne(
                """
                SELECT sueltas, eliminadas, claves_purgadas
                  FROM aportes.fn_webhook_mantener_particiones(date '2022-05-01', 24, 0, true)
                """);
        var segunda = dslFixtura.fetchOne(
                """
                SELECT creadas, sueltas, eliminadas, claves_purgadas, pendientes
                  FROM aportes.fn_webhook_mantener_particiones(date '2022-05-01', 24, 0, true)
                """);
        // La del mes de 2022-05 se creo en la primera corrida; la segunda ya la encuentra.

        assertThat(primera.get("sueltas", Integer.class)).isEqualTo(1);
        assertThat(primera.get("eliminadas", Integer.class)).isEqualTo(1);
        assertThat(segunda.get("creadas", Integer.class)).isZero();
        assertThat(segunda.get("sueltas", Integer.class)).isZero();
        assertThat(segunda.get("eliminadas", Integer.class)).isZero();
        assertThat(segunda.get("claves_purgadas", Long.class)).isZero();
        assertThat(contar("SELECT count(*)::int FROM pg_class WHERE relname = 'webhook_pasarela_202003'"))
                .isZero();
        assertThat(avisos("evt-descartado")).isZero();
    }

    @Test
    @DisplayName("limite · el mantenimiento crea los meses que vienen y nunca toca el desborde")
    void creaLosMesesQueVienenYNoTocaElDesborde() {
        UUID p = proveedor();
        assertThat(registrar(p, "evt-en-desborde", utc("2010-01-01T00:00:00Z"))).isPresent();

        dslFixtura.fetch("SELECT * FROM aportes.fn_webhook_mantener_particiones(date '2031-01-15', 24, 3, true)");
        assertThat(
                        contar(
                                """
                        SELECT count(*)::int FROM pg_class WHERE relname IN ('webhook_pasarela_203101',
                            'webhook_pasarela_203102', 'webhook_pasarela_203103', 'webhook_pasarela_203104')
                        """))
                .isEqualTo(4);
        // Lo que esta en el desborde (mas viejo que cualquier particion) no se purga solo.
        assertThat(avisos("evt-en-desborde")).isEqualTo(1);
    }

    @Test
    @DisplayName("invalido · parametros fuera de rango se rechazan")
    void parametrosInvalidos() {
        assertThatThrownBy(() -> dslFixtura.fetch(
                        "SELECT * FROM aportes.fn_webhook_mantener_particiones(current_date, 0, 3, true)"))
                .hasMessageContaining("parametros fuera de rango");
        assertThatThrownBy(() -> dslFixtura.fetch(
                        "SELECT * FROM aportes.fn_webhook_mantener_particiones(current_date, 24, -1, true)"))
                .hasMessageContaining("parametros fuera de rango");
    }

    @Test
    @DisplayName(
            "correcto · el trabajo mensual suelta lo vencido, cuenta en la metrica y la segunda corrida no hace nada")
    void elTrabajoMensualSueltaYMide() {
        UUID p = proveedor();
        dslFixtura.fetch("SELECT * FROM aportes.fn_webhook_mantener_particiones(date '2020-03-10', 24, 0, true)");
        assertThat(registrar(p, "evt-trabajo", utc("2020-03-15T10:00:00Z"))).isPresent();
        var metricas = new io.micrometer.core.instrument.simple.SimpleMeterRegistry();
        var reloj = bo.aportaya.plataforma.dominio.Reloj.fijo(java.time.Instant.parse("2022-05-01T12:00:00Z"));
        var trabajo = new bo.aportaya.aportes.trabajos.MantenimientoMensualDeWebhooks(
                new bo.aportaya.aportes.aplicacion.MantenimientoDeParticionesDeWebhook(
                        new bo.aportaya.plataforma.datos.Datos(dsl)),
                metricas,
                reloj,
                true);

        // En produccion la transaccion la abre el @Transactional del servicio; aca no hay proxy de Spring.
        transaccion.execute(e -> {
            trabajo.correr();
            return null;
        });
        double sueltas = metricas.counter("aportaya.aportes.webhook.particiones", "accion", "sueltas")
                .count();
        double indices = metricas.counter("aportaya.aportes.webhook.particiones", "accion", "claves_purgadas")
                .count();
        transaccion.execute(e -> {
            trabajo.correr();
            return null;
        });

        assertThat(sueltas).isEqualTo(1.0);
        assertThat(indices).isEqualTo(1.0);
        assertThat(metricas.counter("aportaya.aportes.webhook.particiones", "accion", "sueltas")
                        .count())
                .isEqualTo(1.0);
        assertThat(metricas.counter("aportaya.aportes.webhook.particiones", "accion", "fallos")
                        .count())
                .isZero();
        assertThat(avisos("evt-trabajo")).isZero();
        assertThat(claves("evt-trabajo")).isZero();
    }
}

package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera.Pata;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import bo.aportaya.plataforma.pruebas.Espera;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CU-10 5a, CU-11 paso 8, CU-12 4a y CU-41 · una operacion que alcanza un umbral se completa y deja su registro. Con el
 * rol de base {@code svc_nucleo_financiero} (ADR-093), por el camino real del libro y con los umbrales de la semilla.
 *
 * <p>Cada caso parte de 600 USD ya movidos por el mismo concepto; el umbral acumulado de los tres es de 1.000 en 3 dias.
 */
class CU41OperacionesEnElUmbralTest extends BaseDeBilletera {

    private static DSLContext real;
    private static TransactionTemplate enLibro;
    private static UUID custodiaUsd;

    private final LibroDeBilletera libro = new LibroDeBilletera();
    private UUID persona;
    private UUID suya;
    private UUID otra;

    @BeforeAll
    static void conElRolDelServicio() {
        var fuente = ComoElServicio.conRol("svc_nucleo_financiero");
        real = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        enLibro = new TransactionTemplate(new DataSourceTransactionManager(fuente));
        UmbralesDeLaSemilla.encender(dslFixtura);
        custodiaUsd = cuentaUsd("PUENTE_CUSTODIA", null, true);
    }

    @AfterAll
    static void apagar() {
        UmbralesDeLaSemilla.apagar(dslFixtura);
    }

    @BeforeEach
    void persona() {
        persona = fixtura.usuario();
        suya = cuentaUsd("USUARIO", persona, false);
        otra = cuentaUsd("USUARIO", fixtura.usuario(), false);
    }

    @ParameterizedTest(name = "{0} de 600 + {1}: registros {2} = {3}")
    @DisplayName("la operacion se completa justo debajo, en y sobre el umbral; en y sobre deja su registro")
    @CsvSource({
        "RECARGA,           399.99, PCC-01, 0",
        "RECARGA,           400.00, PCC-01, 1",
        "RECARGA,           400.01, PCC-01, 1",
        "RECARGA,           9000.00, PCC-01, 1",
        "RETIRO,            399.99, PCC-01, 0",
        "RETIRO,            400.00, PCC-01, 1",
        "RETIRO,            400.01, PCC-01, 1",
        "TRANSFERENCIA_P2P, 399.99, ROG-03, 0",
        "TRANSFERENCIA_P2P, 400.00, ROG-03, 1",
        "TRANSFERENCIA_P2P, 400.01, ROG-03, 1",
        "APORTE_A_GRUPO,    399.99, ROG-03, 0",
        "APORTE_A_GRUPO,    400.00, ROG-03, 1",
        "APORTE_A_GRUPO,    400.01, ROG-03, 1"
    })
    void debajoEnYSobre(String tipo, String segunda, String formulario, int registros) {
        sembrarSaldo(tipo);
        BigDecimal antes = saldo();
        operar(tipo, "600.00");
        UUID cruce = operar(tipo, segunda);

        BigDecimal movido = new BigDecimal("600.00").add(new BigDecimal(segunda));
        assertThat(saldo())
                .as("la operacion se completa")
                .isEqualByComparingTo("RECARGA".equals(tipo) ? antes.add(movido) : antes.subtract(movido));
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM cumplimiento.registro_operacion_relevante
                         WHERE transaccion_id = ? AND formulario = ? AND es_acumulada AND NOT exento
                           AND monto_acumulado_ventana = ?::numeric
                           AND (formulario <> 'PCC-01' OR motivo_exencion LIKE 'Declaracion%pendiente%')
                        """,
                        cruce, formulario, movido))
                .isEqualTo(registros);
        assertThat(registrosDeLaPersona()).as("y ninguno de mas").isEqualTo(registros);
    }

    @Test
    @DisplayName("la siguiente ventana cita el registro que cerro la anterior")
    void siguienteVentana() {
        UUID primera = operar("RECARGA", "1000.00", OffsetDateTime.now().minusDays(1));
        UUID segunda = operar("RECARGA", "1000.00");
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM cumplimiento.registro_operacion_relevante b
                          JOIN cumplimiento.registro_operacion_relevante a ON a.id = b.operacion_inicio_ventana_id
                         WHERE b.transaccion_id = ? AND a.transaccion_id = ?
                        """,
                        segunda,
                        primera))
                .isEqualTo(1);
    }

    @ParameterizedTest(name = "{0}: {1} y despues {2} → registros {3}")
    @DisplayName("la ventana siguiente empieza en la operacion posterior a la que alcanzo el umbral, el mismo dia")
    @CsvSource({
        "RECARGA,           1000.00, 5000.00, 2",
        "RECARGA,           1000.00, 400.00,  1",
        "RECARGA,           1000.00, 999.99,  1",
        "RECARGA,           1000.00, 1000.00, 2",
        "RETIRO,            1000.00, 5000.00, 2",
        "TRANSFERENCIA_P2P, 1000.00, 1200.00, 2",
        "APORTE_A_GRUPO,    1000.00, 400.00,  1"
    })
    void mismoDia(String tipo, String primera, String segunda, int registros) {
        sembrarSaldo(tipo);
        // El mismo instante para las dos: las distingue la secuencia del libro.
        OffsetDateTime instante = OffsetDateTime.now();
        operar(tipo, primera, instante);
        operar(tipo, segunda, instante);
        assertThat(acumuladosRegistrados()).isEqualTo(registros);
    }

    @Test
    @DisplayName("ninguna queda sin contar y ninguna cuenta dos veces: cada registro suma lo suyo")
    void cadaUnaEnUnaSolaVentana() {
        for (String monto : List.of("600.00", "400.00", "700.00", "299.99", "0.01", "900.00")) {
            operar("RECARGA", monto);
        }
        // 600+400 · 700+299,99+0,01 · 900 sigue abierta.
        assertThat(dslFixtura
                        .fetch(
                                """
                                SELECT monto_acumulado_ventana FROM cumplimiento.registro_operacion_relevante
                                 WHERE usuario_id = ? AND es_acumulada ORDER BY registrada_en
                                """,
                                persona)
                        .getValues(0, BigDecimal.class))
                .containsExactly(new BigDecimal("1000.00"), new BigDecimal("1000.00"));
        operar("RECARGA", "100.00");
        assertThat(acumuladosRegistrados()).isEqualTo(3);
    }

    @Test
    @DisplayName("una operacion con fecha anterior que se confirma despues entra en la ventana siguiente")
    void confirmadaDespuesConFechaAnterior() {
        operar("RECARGA", "1000.00");
        operar("RECARGA", "600.00", OffsetDateTime.now().minusMinutes(1));
        assertThat(acumuladosRegistrados()).isEqualTo(1);
        operar("RECARGA", "400.00");
        assertThat(acumuladosRegistrados()).isEqualTo(2);
    }

    @Test
    @DisplayName(
            "concurrencia: despues de alcanzarlo, dos a la vez que juntas lo alcanzan de nuevo dejan un registro mas")
    void dosALaVezEnLaVentanaSiguiente() throws Exception {
        operar("RECARGA", "1000.00");
        var barrera = new CyclicBarrier(2);
        try (var hilos = Executors.newFixedThreadPool(2)) {
            var tareas = List.of("600.00", "600.00").stream()
                    .map(monto -> hilos.submit(() -> {
                        barrera.await();
                        return operar("RECARGA", monto);
                    }))
                    .toList();
            for (var tarea : tareas) {
                assertThat(tarea.get()).isNotNull();
            }
        }
        assertThat(acumuladosRegistrados()).isEqualTo(2);
    }

    private int acumuladosRegistrados() {
        return contar(
                """
                SELECT count(*)::int FROM cumplimiento.registro_operacion_relevante
                 WHERE usuario_id = ? AND es_acumulada
                """,
                persona);
    }

    @ParameterizedTest(name = "dos {0} de 600 a la vez")
    @DisplayName(
            "concurrencia: dos operaciones simultaneas que juntas alcanzan el umbral se completan y dejan un registro")
    @CsvSource({"RECARGA", "RETIRO", "TRANSFERENCIA_P2P", "APORTE_A_GRUPO"})
    void dosALaVez(String tipo) throws Exception {
        for (int vuelta = 0; vuelta < 5; vuelta++) {
            persona();
            sembrarSaldo(tipo);
            BigDecimal antes = saldo();
            var barrera = new CyclicBarrier(2);
            try (var hilos = Executors.newFixedThreadPool(2)) {
                var tareas = List.of("600.00", "600.00").stream()
                        .map(monto -> hilos.submit(() -> {
                            barrera.await();
                            return operar(tipo, monto);
                        }))
                        .toList();
                for (var tarea : tareas) {
                    assertThat(tarea.get()).isNotNull();
                }
            }
            assertThat(saldo().subtract(antes).abs()).isEqualByComparingTo("1200.00");
            assertThat(registrosDeLaPersona()).isEqualTo(1);
        }
    }

    @Test
    @DisplayName("concurrencia: desde sus dos billeteras a la vez, sin saldo ni destino en comun, tambien se ven")
    void dosBilleterasALaVez() throws Exception {
        dslFixtura.execute("DELETE FROM catalogo.tipo_cambio");
        dslFixtura.execute(
                """
                INSERT INTO catalogo.tipo_cambio (moneda_origen, moneda_destino, fecha, tipo_cambio, fuente, cargado_en)
                VALUES ('BOB', 'USD', current_date - 1, 1, 'MANUAL', now())
                """);
        UUID enBolivianos = cuenta("USUARIO", persona, false, "BOB");
        UUID destino = cuenta("USUARIO", fixtura.usuario(), false, "BOB");
        mover("DEVOLUCION", custodiaUsd, suya, "600.00", OffsetDateTime.now());
        mover("DEVOLUCION", puente, enBolivianos, "600.00", OffsetDateTime.now(), Moneda.BOB);

        // La primera ya se evaluo y todavia no se confirmo cuando entra la segunda: es el cruce que se perderia.
        try (var hilo = Executors.newSingleThreadExecutor()) {
            var segunda = enLibro.execute(t -> {
                mover("TRANSFERENCIA_P2P", suya, otra, "600.00", OffsetDateTime.now());
                real.execute("SET CONSTRAINTS ALL IMMEDIATE");
                var enCurso = hilo.submit(() ->
                        mover("TRANSFERENCIA_P2P", enBolivianos, destino, "600.00", OffsetDateTime.now(), Moneda.BOB));
                Espera.hasta(
                        Duration.ofSeconds(20),
                        Duration.ofMillis(20),
                        "la segunda espera a la primera, o termino sin esperarla",
                        () -> enCurso.isDone() || esperandoCandado() > 0);
                return enCurso;
            });
            assertThat(segunda.get()).isNotNull();
        }
        assertThat(registrosDeLaPersona()).isEqualTo(1);
    }

    private static int esperandoCandado() {
        return dslFixtura
                .fetchOne("SELECT count(*)::int FROM pg_locks WHERE locktype = 'advisory' AND NOT granted")
                .get(0, Integer.class);
    }

    // ---------------------------------------------------------------- escenario

    /** Para que haya de donde sacar: un reverso es ELECTRONICA y chico, no suma en ninguno de los tres conceptos. */
    private void sembrarSaldo(String tipo) {
        if (!"RECARGA".equals(tipo)) {
            for (int i = 0; i < 8; i++) {
                mover("DEVOLUCION", custodiaUsd, suya, "1200.00", OffsetDateTime.now());
            }
        }
    }

    private UUID operar(String tipo, String monto) {
        return operar(tipo, monto, OffsetDateTime.now());
    }

    private UUID operar(String tipo, String monto, OffsetDateTime cuando) {
        return switch (tipo) {
            case "RECARGA" -> mover(tipo, custodiaUsd, suya, monto, cuando);
            case "RETIRO" -> mover(tipo, suya, custodiaUsd, monto, cuando);
            default -> mover(tipo, suya, otra, monto, cuando);
        };
    }

    private UUID mover(String tipo, UUID desde, UUID hacia, String monto, OffsetDateTime cuando) {
        return mover(tipo, desde, hacia, monto, cuando, Moneda.USD);
    }

    private UUID mover(String tipo, UUID desde, UUID hacia, String monto, OffsetDateTime cuando, Moneda moneda) {
        Dinero importe = Dinero.de(monto, moneda);
        return enLibro.execute(t -> new Datos(real)
                .conContexto(
                        contextoDe(persona),
                        d -> libro.registrar(
                                d,
                                tipo,
                                origenDe(tipo),
                                UUID.randomUUID(),
                                "APP",
                                importe,
                                UUID.randomUUID().toString(),
                                Optional.of(persona),
                                List.of(Pata.debito(desde, importe, "prueba"), Pata.credito(hacia, importe, "prueba")),
                                cuando)));
    }

    private static String origenDe(String tipo) {
        return switch (tipo) {
            case "RECARGA" -> "ORDEN_RECARGA";
            case "RETIRO" -> "ORDEN_RETIRO";
            case "APORTE_A_GRUPO" -> "OBLIGACION_APORTE";
            case "DEVOLUCION" -> "AJUSTE";
            default -> "TRANSFERENCIA_P2P";
        };
    }

    private BigDecimal saldo() {
        return dslFixtura
                .fetchOne("SELECT saldo_disponible FROM nucleo_financiero.cuenta_billetera WHERE id = ?", suya)
                .get(0, BigDecimal.class);
    }

    /** Los de los tres conceptos en juego: el saldo sembrado puede dejar el suyo como operacion electronica. */
    private int registrosDeLaPersona() {
        return contar(
                """
                SELECT count(*)::int FROM cumplimiento.registro_operacion_relevante
                 WHERE usuario_id = ? AND concepto_operacion <> 'ELECTRONICA'
                """,
                persona);
    }

    private static UUID cuentaUsd(String tipo, UUID usuario, boolean sobregiro) {
        return cuenta(tipo, usuario, sobregiro, "USD");
    }

    private static UUID cuenta(String tipo, UUID usuario, boolean sobregiro, String moneda) {
        UUID id = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO nucleo_financiero.cuenta_billetera
                    (id, numero_cuenta, tipo, usuario_id, moneda, estado, nivel_debida_diligencia, saldo_disponible,
                     saldo_retenido, permite_saldo_negativo, fecha_apertura, version)
                VALUES (?, ?, ?, ?, ?, 'ACTIVA', 'ESTANDAR', 0, 0, ?, now(), 0)
                """,
                id,
                "UM-" + id.toString().substring(0, 12),
                tipo,
                usuario,
                moneda,
                sobregiro);
        return id;
    }
}

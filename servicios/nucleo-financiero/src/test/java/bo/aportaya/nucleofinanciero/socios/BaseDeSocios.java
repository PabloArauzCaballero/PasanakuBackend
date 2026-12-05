package bo.aportaya.nucleofinanciero.socios;

import bo.aportaya.nucleofinanciero.aplicacion.CU13PagarAlAliado;
import bo.aportaya.nucleofinanciero.aplicacion.CU13RetenerSaldo;
import bo.aportaya.nucleofinanciero.aplicacion.CU13RetenerSaldo.EntradaRetencion;
import bo.aportaya.nucleofinanciero.dominio.puertos.CotizadorDeComision;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentasDeSistemaRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera;
import bo.aportaya.nucleofinanciero.infraestructura.MovimientoBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.RegistroDeIdempotencia;
import bo.aportaya.nucleofinanciero.infraestructura.RetencionRepositorio;
import bo.aportaya.nucleofinanciero.socios.dominio.DatosDelSocio;
import bo.aportaya.nucleofinanciero.socios.dominio.QuienOpera;
import bo.aportaya.nucleofinanciero.socios.dominio.RepresentacionDeSocios;
import bo.aportaya.nucleofinanciero.socios.dominio.RolDelSocio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import javax.sql.DataSource;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeAll;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.TransactionAwareDataSourceProxy;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * El armado de las pruebas de la billetera del socio (MKT Ola 2, CU-148/149) contra PostgreSQL real.
 *
 * <p>Las bases del paquete raiz son package-private y el lote L2 no toca esos archivos (regla 70.4.9): esta base repite
 * lo minimo con filas SINTETICAS (usuarios «Socio Prueba», telefonos de una secuencia, socios con UUID al azar — en
 * nucleo el socio es una referencia por valor, sin FK a publicidad). {@code tarifas} es un DOBLE del contrato
 * {@code CotizadorDeComision.costoDe} (regla 65), igual que en {@code BaseDePagoAlAliado}.
 */
abstract class BaseDeSocios {

    private static final AtomicInteger SECUENCIA = new AtomicInteger(71_000_000);

    protected static DSLContext dsl;
    protected static DSLContext dslFixtura;
    protected static TransactionTemplate transaccion;
    protected static CU13RetenerSaldo retencionCU;

    /** El doble de tarifas: lo que «responde» en esta prueba. Vacio = no respondio. */
    static final AtomicReference<Optional<Dinero>> TARIFA = new AtomicReference<>(Optional.of(Dinero.cero(Moneda.BOB)));

    /** Fija por corrida: la vigencia entra en la huella, y un reintento con otro {@code now()} seria otra peticion. */
    static final OffsetDateTime VENCE_LA_COMPRA =
            OffsetDateTime.now(ZoneOffset.UTC).plusDays(7).withNano(0);

    static final CotizadorDeComision TARIFAS_DOBLE = (hecho, ref, base, clave) -> TARIFA.get();

    @BeforeAll
    static void armarSocios() {
        DataSource fuente = fuente();
        dsl = DSL.using(new TransactionAwareDataSourceProxy(fuente), SQLDialect.POSTGRES);
        dslFixtura = DSL.using(fuente, SQLDialect.POSTGRES);
        transaccion = new TransactionTemplate(new DataSourceTransactionManager(fuente));
        retencionCU = new CU13RetenerSaldo(
                new Datos(dsl),
                new CuentaBilleteraRepositorio(),
                new RetencionRepositorio(),
                new Outbox("nucleo_financiero"),
                Reloj.delSistema(),
                new RegistroDeIdempotencia());
    }

    private static DataSource fuente() {
        String urlExterna = System.getenv("APORTAYA_TEST_DB_URL");
        if (urlExterna != null && !urlExterna.isBlank()) {
            return new DriverManagerDataSource(
                    urlExterna,
                    System.getenv().getOrDefault("APORTAYA_TEST_DB_USER", "pasanaku"),
                    System.getenv().getOrDefault("APORTAYA_TEST_DB_PASSWORD", ""));
        }
        var contenedor = BaseDePrueba.contenedor();
        return new DriverManagerDataSource(contenedor.getJdbcUrl(), contenedor.getUsername(), contenedor.getPassword());
    }

    CU13PagarAlAliado pagoCU() {
        return new CU13PagarAlAliado(
                new Datos(dsl),
                new CuentaBilleteraRepositorio(),
                new RetencionRepositorio(),
                new CuentasDeSistemaRepositorio(),
                retencionCU,
                new LibroDeBilletera(),
                new MovimientoBilleteraRepositorio(),
                TARIFAS_DOBLE,
                new Outbox("nucleo_financiero"),
                Reloj.delSistema());
    }

    // ---------------------------------------------------------------- sesiones

    ContextoSesion contextoDe(UUID usuarioId) {
        return ContextoSesion.de(
                usuarioId, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
    }

    ContextoSesion comoServicio(String servicio) {
        return ContextoSesion.de(
                UUID.randomUUID(), servicio, new Traza(UUID.randomUUID().toString()));
    }

    // ---------------------------------------------------------------- fixturas (sinteticas)

    UUID usuario() {
        UUID id = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO identidad.usuario
                    (id, codigo_publico, nombres, apellidos, telefono_e164, fecha_nacimiento,
                     estado, nivel_kyc, idioma, zona_horaria, fecha_registro)
                VALUES (?, ?, 'Socio', 'Prueba', ?, DATE '1990-01-01', 'ACTIVO', 'BASICO',
                        'es', 'America/La_Paz', now())
                """,
                id,
                "SOC-" + id.toString().substring(0, 8),
                "+591" + SECUENCIA.incrementAndGet());
        return id;
    }

    /** La politica vigente: la cuenta del socio la toma al abrirse (sin politica no hay plazo de retencion). */
    UUID politica() {
        var vigente = dslFixtura.fetchOptional(
                "SELECT id FROM nucleo_financiero.politica_billetera WHERE moneda = 'BOB' AND vigente_desde <= now()"
                        + " ORDER BY vigente_desde DESC, codigo LIMIT 1");
        if (vigente.isPresent()) {
            return vigente.get().get(0, UUID.class);
        }
        UUID id = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO nucleo_financiero.politica_billetera
                    (id, codigo, moneda, dias_inactividad_para_limitar, permite_transferencia_p2p,
                     requiere_mfa_desde, ventana_enfriamiento_retiro_horas, dias_vigencia_retencion,
                     permite_saldo_negativo, vigente_desde)
                VALUES (?, ?, 'BOB', 365, true, 500.00, 24, 30, false, now() - interval '1 day')
                """,
                id,
                "POL-" + id.toString().substring(0, 8));
        return id;
    }

    /** Una billetera de persona con saldo que entra por el LIBRO (transaccion cuadrada contra un puente). */
    UUID billetera(UUID usuarioId, String saldo) {
        UUID id = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO nucleo_financiero.cuenta_billetera
                    (id, numero_cuenta, tipo, usuario_id, politica_billetera_id, moneda, estado,
                     nivel_debida_diligencia, saldo_disponible, saldo_retenido,
                     permite_saldo_negativo, fecha_apertura, version)
                VALUES (?, ?, 'USUARIO', ?, ?, 'BOB', 'ACTIVA', 'ESTANDAR', 0, 0, false, now(), 0)
                """,
                id,
                "BOB-" + id.toString().substring(0, 12),
                usuarioId,
                politica());
        acreditar(id, new BigDecimal(saldo));
        return id;
    }

    UUID cuentaDeSistema(String tipo) {
        var existente = dslFixtura.fetchOptional(
                "SELECT id FROM nucleo_financiero.cuenta_billetera WHERE tipo = ? AND moneda = 'BOB' AND estado = 'ACTIVA'",
                tipo);
        if (existente.isPresent()) {
            return existente.get().get(0, UUID.class);
        }
        UUID id = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO nucleo_financiero.cuenta_billetera
                    (id, numero_cuenta, tipo, politica_billetera_id, moneda, estado,
                     nivel_debida_diligencia, saldo_disponible, saldo_retenido,
                     permite_saldo_negativo, fecha_apertura, version)
                VALUES (?, ?, ?, ?, 'BOB', 'ACTIVA', 'SIMPLIFICADA', 0, 0, false, now(), 0)
                """,
                id,
                "SYS-" + id.toString().substring(0, 12),
                tipo,
                politica());
        return id;
    }

    void acreditar(UUID cuentaId, BigDecimal monto) {
        dslFixtura.execute(
                """
                INSERT INTO catalogo.tipo_cambio
                    (id, moneda_origen, moneda_destino, fecha, tipo_cambio, fuente, cargado_en)
                VALUES (gen_random_uuid(), 'BOB', 'USD', current_date, 6.96, 'BCB', now())
                ON CONFLICT DO NOTHING
                """);
        UUID puente = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO nucleo_financiero.cuenta_billetera
                    (id, numero_cuenta, tipo, politica_billetera_id, moneda, estado,
                     nivel_debida_diligencia, saldo_disponible, saldo_retenido,
                     permite_saldo_negativo, fecha_apertura, version)
                VALUES (?, ?, 'PUENTE_CUSTODIA', ?, 'BOB', 'ACTIVA', 'SIMPLIFICADA', 0, 0, true, now(), 0)
                """,
                puente,
                "PUE-" + puente.toString().substring(0, 12),
                politica());
        dslFixtura.transaction(config -> {
            var tx = DSL.using(config);
            UUID t = UUID.randomUUID();
            tx.execute(
                    """
                    INSERT INTO nucleo_financiero.transaccion_billetera
                        (id, tipo, estado, moneda, monto_total, origen_tipo, origen_id, canal,
                         clave_idempotencia, hash_registro, ocurrida_en, registrada_en)
                    VALUES (?, 'RECARGA', 'APLICADA', 'BOB', ?, 'ORDEN_RECARGA', gen_random_uuid(), 'API',
                            ?, repeat('a', 64), now(), now())
                    """,
                    t,
                    monto,
                    "semilla-" + t);
            tx.execute(
                    """
                    INSERT INTO nucleo_financiero.movimiento_billetera
                        (id, transaccion_id, cuenta_billetera_id, orden, sentido, monto,
                         saldo_disponible_posterior, saldo_retenido_posterior, glosa, registrado_en)
                    VALUES (gen_random_uuid(), ?, ?, 1, 'DEBITO', ?, 0, 0, 'Ingreso desde custodia', now())
                    """,
                    t,
                    puente,
                    monto);
            tx.execute(
                    """
                    INSERT INTO nucleo_financiero.movimiento_billetera
                        (id, transaccion_id, cuenta_billetera_id, orden, sentido, monto,
                         saldo_disponible_posterior, saldo_retenido_posterior, glosa, registrado_en)
                    VALUES (gen_random_uuid(), ?, ?, 2, 'CREDITO', ?, ?, 0, 'Saldo de prueba', now())
                    """,
                    t,
                    cuentaId,
                    monto,
                    monto);
        });
    }

    // ---------------------------------------------------------------- operaciones

    /** La retencion de una compra en la tienda, tal como la pide publicidad con el token de la persona. */
    UUID retenerCompra(UUID usuario, UUID cuenta, String monto, UUID compraId, Optional<UUID> socio) {
        return transaccion
                .execute(t -> retencionCU.retener(
                        new EntradaRetencion(
                                cuenta,
                                Dinero.de(monto, Moneda.BOB),
                                "COMPRA_A_ALIADO",
                                Optional.empty(),
                                Optional.of("COMPRA_A_ALIADO"),
                                Optional.of(compraId),
                                Optional.of(VENCE_LA_COMPRA),
                                socio),
                        "ret-" + compraId,
                        contextoDe(usuario)))
                .retencionId();
    }

    /** Una venta ya liberada al socio: retencion de la compra + pagarAlAliado (la acreditacion SOCIO_COMERCIAL). */
    UUID ventaLiberada(UUID persona, UUID cuenta, UUID socio, String monto) {
        UUID retencion = retenerCompra(persona, cuenta, monto, UUID.randomUUID(), Optional.of(socio));
        var pago = pagoCU();
        var servicio = comoServicio("SERVICIO_PUBLICIDAD");
        return transaccion
                .execute(t -> pago.pagar(retencion, "pago-" + retencion, servicio))
                .transaccionId();
    }

    /** El doble de {@code publicidad.consultarRepresentacion} (regla 65): responde lo que diga la prueba. */
    static final class RepresentacionDoble implements RepresentacionDeSocios {
        final AtomicReference<Veredicto> veredicto = new AtomicReference<>(new Representa(RolDelSocio.ADMIN, "ACTIVO"));
        final AtomicInteger consultas = new AtomicInteger();
        final AtomicReference<RuntimeException> falla = new AtomicReference<>();

        @Override
        public Veredicto consultar(UUID socioId, UUID usuarioId) {
            consultas.incrementAndGet();
            if (falla.get() != null) {
                throw falla.get();
            }
            return veredicto.get();
        }
    }

    /** El doble de publicidad para la razon social y el NIT (regla 65): responde lo que diga la prueba. */
    static final class DatosDelSocioDoble implements DatosDelSocio {
        final AtomicReference<Respuesta> respuesta =
                new AtomicReference<>(new Identificado("Comercial Sintetica S.R.L.", "1020304050"));
        final AtomicReference<String> ultimoToken = new AtomicReference<>();

        @Override
        public Respuesta consultar(UUID socioId, QuienOpera quien, String token) {
            ultimoToken.set(token);
            return respuesta.get();
        }
    }

    /** Un numero de cuenta SINTETICO de 12 digitos, distinto en cada llamada. */
    static String numeroSintetico() {
        return "9"
                + String.format("%011d", Math.floorMod(UUID.randomUUID().getMostSignificantBits(), 100_000_000_000L));
    }

    String codigo(Throwable e) {
        return ((ErrorDeNegocio) e).codigo().valor();
    }

    int contar(String consulta, Object... parametros) {
        return ((Number) dslFixtura.fetchOne(consulta, parametros).get(0)).intValue();
    }

    BigDecimal decimal(String consulta, Object... parametros) {
        return dslFixtura.fetchOne(consulta, parametros).get(0, BigDecimal.class);
    }

    /** El saldo que dice el libro (movimientos menos retenciones vigentes): la formula de {@code consultarSaldo}. */
    BigDecimal saldoDelLibro(UUID cuenta) {
        return decimal(
                """
                SELECT COALESCE((SELECT SUM(CASE WHEN sentido = 'CREDITO' THEN monto ELSE -monto END)
                                   FROM nucleo_financiero.movimiento_billetera WHERE cuenta_billetera_id = ?), 0)
                     - COALESCE((SELECT SUM(monto) FROM nucleo_financiero.retencion_saldo
                                  WHERE cuenta_billetera_id = ? AND estado = 'VIGENTE'), 0)
                """,
                cuenta,
                cuenta);
    }
}

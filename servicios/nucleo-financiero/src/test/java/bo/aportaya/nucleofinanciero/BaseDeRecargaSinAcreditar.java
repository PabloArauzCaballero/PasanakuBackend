package bo.aportaya.nucleofinanciero;

import bo.aportaya.nucleofinanciero.aplicacion.CU10ConsultarRecargasVencidas;
import bo.aportaya.nucleofinanciero.aplicacion.CU10ExpirarRecargas;
import bo.aportaya.nucleofinanciero.aplicacion.RecargasConProveedor;
import bo.aportaya.nucleofinanciero.aplicacion.SolicitudDeRecarga;
import bo.aportaya.nucleofinanciero.dominio.puertos.ProveedorDeRecargas;
import bo.aportaya.nucleofinanciero.dominio.puertos.ProveedorDeRecargas.Confirmacion;
import bo.aportaya.nucleofinanciero.infraestructura.OrdenRecargaRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.RecargasPorPreguntarRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;

/** CU-174 · una recarga pedida, vencida y con el banco diciendo lo que cada prueba necesita. Base y casos de uso reales. */
abstract class BaseDeRecargaSinAcreditar extends BaseDeBilletera {

    protected static final Duration PLAZO = Duration.ofHours(72);
    protected static final Duration CADA = Duration.ofMinutes(15);

    /** Lo que el banco dice de cada orden; de las demas, que nadie la pago. */
    protected final Map<UUID, Confirmacion> banco = new ConcurrentHashMap<>();

    /** El banco no contesta: cada consulta falla como una conexion que se corta. */
    protected boolean bancoCaido;

    protected final AtomicInteger preguntas = new AtomicInteger();
    protected final ContextoSesion sistema = ContextoSesion.deSistema(
            UUID.fromString("00000000-0000-4000-8000-0000000000ee"),
            new Traza(UUID.randomUUID().toString()));
    protected UUID cuenta;
    protected ContextoSesion titular;
    protected RecargasConProveedor flujo;

    @BeforeEach
    void preparar() {
        // El motor de la UIF convierte con el tipo de cambio del dia en que se pago.
        dslFixtura.execute(
                """
                INSERT INTO catalogo.tipo_cambio
                    (id, moneda_origen, moneda_destino, fecha, tipo_cambio, fuente, cargado_en)
                VALUES (gen_random_uuid(), 'BOB', 'USD', current_date - 10, 6.96, 'MANUAL', now())
                ON CONFLICT DO NOTHING""");
        fixtura.limite("RECARGA", "ESTANDAR", "MES", new BigDecimal("10000.00"), null);
        UUID usuario = fixtura.usuario();
        cuenta = fixtura.billetera(usuario, "ESTANDAR", BigDecimal.ZERO);
        titular = contextoDe(usuario);
        flujo = FlujosDePrueba.recargas(new ProveedorDeRecargas() {
            @Override
            public Optional<CobroQr> solicitar(UUID referencia, Dinero monto) {
                return Optional.empty();
            }

            @Override
            public Confirmacion consultar(UUID referencia) {
                preguntas.incrementAndGet();
                if (bancoCaido) {
                    throw new IllegalStateException("el banco no contesta");
                }
                return banco.computeIfAbsent(
                        referencia,
                        r -> new Confirmacion(r, UUID.randomUUID(), Dinero.de("0.01", Moneda.BOB), "PENDIENTE", null));
            }
        });
        // Las vencidas que dejaron otras clases comparten la base: esta corrida no las toma.
        dslFixtura.execute("UPDATE nucleo_financiero.orden_recarga SET ultima_consulta_en = now()");
    }

    @AfterEach
    void limpiar() {
        fixtura.limpiarBilleteras();
    }

    protected UUID pedir(String monto) {
        return flujo.solicitar(
                        new SolicitudDeRecarga(
                                "tarde-" + UUID.randomUUID(),
                                cuenta,
                                Dinero.de(monto, Moneda.BOB),
                                Dinero.cero(Moneda.BOB),
                                "QR",
                                Optional.empty()),
                        titular)
                .ordenRecargaId();
    }

    /** Pedida hace {@code hace} y con el plazo cumplido media hora despues; corre el vencimiento real. */
    protected UUID vencida(String monto, Duration hace) {
        UUID orden = pedir(monto);
        OffsetDateTime pedida = ahora().minus(hace);
        dslFixtura.execute(
                "UPDATE nucleo_financiero.orden_recarga SET solicitada_en = ?::timestamptz, expira_en = ?::timestamptz WHERE id = ?",
                pedida,
                pedida.plusMinutes(30),
                orden);
        transaccion.execute(e -> new CU10ExpirarRecargas(
                        new Datos(dsl),
                        new OrdenRecargaRepositorio(),
                        new Outbox("nucleo_financiero"),
                        Reloj.delSistema())
                .expirarVencidas(sistema));
        return orden;
    }

    /** El banco dice que la cobro, con esa fecha. Devuelve la referencia del cobro. */
    protected UUID cobrada(UUID orden, String monto, OffsetDateTime cuando) {
        UUID cobro = UUID.randomUUID();
        banco.put(orden, new Confirmacion(orden, cobro, Dinero.de(monto, Moneda.BOB), "CONFIRMADO", cuando));
        return cobro;
    }

    protected CU10ConsultarRecargasVencidas consulta() {
        return new CU10ConsultarRecargasVencidas(
                transaccion.getTransactionManager(),
                new Datos(dsl),
                new RecargasPorPreguntarRepositorio(),
                flujo,
                Reloj.delSistema(),
                PLAZO,
                CADA);
    }

    protected static OffsetDateTime ahora() {
        return OffsetDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
    }

    protected int saldo() {
        return contar("SELECT saldo_disponible::int FROM nucleo_financiero.cuenta_billetera WHERE id = ?", cuenta);
    }

    protected String texto(String sql, Object... parametros) {
        return String.valueOf(dsl.fetchValue(sql, parametros));
    }

    protected String estado(UUID orden) {
        return texto("SELECT estado FROM nucleo_financiero.orden_recarga WHERE id = ?", orden);
    }

    /** Motivo, importe y estado de lo registrado para esa orden; vacio si no hay nada. */
    protected String registrado(UUID orden) {
        return texto(
                """
                SELECT coalesce(string_agg(motivo || '|' || monto || '|' || estado, ',' ORDER BY recibida_en), '')
                  FROM nucleo_financiero.recarga_sin_acreditar WHERE orden_recarga_id = ?""",
                orden);
    }

    /** Los avisos «recibimos tu recarga y la estamos revisando» de esa orden. */
    protected String avisosSinAcreditar(UUID orden) {
        return texto(
                """
                SELECT coalesce(string_agg(concat_ws('|', payload ->> 'usuarioId', payload ->> 'monto', payload ->> 'moneda'), ','), '')
                  FROM nucleo_financiero.evento_dominio
                 WHERE tipo = 'nucleo_financiero.recarga_sin_acreditar' AND payload ->> 'ordenId' = ?""",
                orden.toString());
    }

    /** Lo que cuenta ALR-55, con el rol que la consulta. */
    protected int alarmaDeRecargas() {
        return dslFixtura.transactionResult(c -> {
            c.dsl().execute("SET LOCAL ROLE rol_alarmas");
            return ((Number)
                            c.dsl()
                                    .fetchValue(
                                            "SELECT coalesce(sum(cuantos), 0) FROM aportes.fn_ops_plata_sin_acreditar(0) WHERE origen = 'RECARGA'"))
                    .intValue();
        });
    }

    /** Haber menos debe de «pagos por aplicar»: lo que el mayor dice que les debemos por plata sin acreditar. */
    protected BigDecimal porAplicar() {
        return (BigDecimal) dsl.fetchValue(
                """
                SELECT coalesce(sum(m.haber - m.debe), 0) FROM nucleo_financiero.movimiento_contable m
                  JOIN nucleo_financiero.cuenta_contable c ON c.id = m.cuenta_id WHERE c.codigo = ?""",
                FixturaDeEspejo.actual().codigoPorAplicar());
    }
}

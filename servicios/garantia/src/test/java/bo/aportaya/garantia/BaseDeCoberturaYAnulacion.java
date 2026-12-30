package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.garantia.aplicacion.AnulacionDeExpedientes;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaDeclaracion;
import bo.aportaya.garantia.dominio.MotivoDeAnulacion;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio;
import bo.aportaya.garantia.infraestructura.ReemplazoDeExpedientes;
import bo.aportaya.garantia.infraestructura.SegundoFactorDeAnulacionPorJwt;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import bo.aportaya.plataforma.pruebas.SufijoUnico;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;

/** Las dos operaciones sobre un mismo expediente y las palancas para ordenarlas. Datos SINTETICOS. */
abstract class BaseDeCoberturaYAnulacion extends BaseDeCobertura {

    protected final EvidenciasDePrueba evidencias = new EvidenciasDePrueba();
    protected final ExecutorService hilos = Executors.newFixedThreadPool(2);
    protected AnulacionDeExpedientes anulacion;

    /** Una anulacion propuesta que otra persona esta por confirmar. */
    protected record Pendiente(Caso caso, UUID propuesta, ContextoSesion quienConfirma, String evidencia) {}

    @BeforeEach
    void armarAnulacion() {
        anulacion = new AnulacionDeExpedientes(
                new Datos(dsl),
                new ExpedienteRepositorio(),
                firmeza,
                new Outbox("garantia"),
                RELOJ,
                new SegundoFactorDeAnulacionPorJwt(evidencias, "aportaya-garantia"));
    }

    @AfterEach
    void limpiar() {
        hilos.shutdownNow();
        fixtura.limpiar();
    }

    /**
     * Corre {@code primero} y, sin confirmar su transaccion, lanza {@code segundo}; comprueba en PostgreSQL que
     * {@code segundo} quedo esperando el candado y recien ahi confirma.
     */
    protected <T> Future<T> mientras(Supplier<?> primero, Supplier<T> segundo) {
        return transaccion.execute(t -> {
            primero.get();
            Future<T> otro = hilos.submit(() -> transaccion.execute(u -> segundo.get()));
            esperarQueAlguienAguardeElCandado(otro);
            return otro;
        });
    }

    protected void esperarQueAlguienAguardeElCandado(Future<?> otro) {
        long limite = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (contar("SELECT count(*) FROM pg_locks WHERE locktype = 'advisory' AND NOT granted") == 0) {
            assertThat(otro.isDone())
                    .as("la segunda operacion espera a la primera")
                    .isFalse();
            assertThat(System.nanoTime()).isLessThan(limite);
            Thread.onSpinWait();
        }
    }

    protected static void esperar(CountDownLatch salida) {
        try {
            salida.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    protected ContextoSesion operador() {
        return ComoElServicio.operador(contextoDe(fixtura.usuario()));
    }

    protected Pendiente proponer(Caso c) {
        ContextoSesion primera = operador();
        ContextoSesion segunda = operador();
        UUID propuesta = transaccion
                .execute(t -> anulacion.proponer(c.registro(), "Se abrio sobre la cuota equivocada", primera))
                .propuesta()
                .propuestaId();
        BigDecimal monto = new BigDecimal("500.00");
        String evidencia = evidencias.emitir(EvidenciasDePrueba.reclamos(segunda.usuarioId(), c.registro(), monto));
        return new Pendiente(c, propuesta, segunda, evidencia);
    }

    protected AnulacionDeExpedientes.Estado confirmar(Pendiente p) {
        return transaccion.execute(
                t -> anulacion.confirmar(p.caso().registro(), p.propuesta(), p.evidencia(), p.quienConfirma()));
    }

    protected boolean anulado(Caso c) {
        return contar(
                        "SELECT count(*) FROM garantia.historial_estado_incumplimiento WHERE registro_id = ? AND estado_nuevo = 'ANULADO_POR_ERROR'",
                        c.registro())
                == 1;
    }

    protected void sinDinero(Caso c) {
        assertThat(movimientos(c)).isZero();
        assertThat(contar("SELECT count(*) FROM garantia.cobertura_incumplimiento WHERE registro_id = ?", c.registro()))
                .isZero();
        assertThat(contar("SELECT count(*) FROM garantia.deuda_participante WHERE registro_id = ?", c.registro()))
                .isZero();
    }

    protected void anularPorErrorNuestro(Caso c) {
        var expedientes = new ExpedienteRepositorio();
        ContextoSesion quien = operador();
        transaccion.executeWithoutResult(t -> new Datos(dsl).conContexto(quien, d -> {
            new ReemplazoDeExpedientes()
                    .anular(
                            d,
                            expedientes.ver(d, c.registro()).orElseThrow(),
                            expedientes.estadoCorriente(d, c.registro()),
                            MotivoDeAnulacion.YA_NO_SE_DEBIA,
                            OffsetDateTime.now(ZoneOffset.UTC));
            return null;
        }));
    }

    protected UUID declararOtraVez(Caso c) {
        UUID cupo = (UUID) dslFixtura
                .fetchOne("SELECT cupo_id FROM garantia.registro_incumplimiento WHERE id = ?", c.registro())
                .get(0);
        return transaccion
                .execute(t -> expedienteCU.declarar(
                        new EntradaDeclaracion(
                                "EXP-" + SufijoUnico.nuevo(),
                                c.usuario(),
                                c.participante(),
                                c.grupo(),
                                c.periodo(),
                                cupo,
                                c.obligacion(),
                                "APORTE_IMPAGO",
                                "GRAVE",
                                "AUDITORIA_INTERNA",
                                Dinero.de("500.00", Moneda.BOB),
                                30,
                                false,
                                "LOG_SISTEMA",
                                "Vencido y sin pago",
                                null,
                                null),
                        operador()))
                .expedienteId();
    }
}

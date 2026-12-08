package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.nucleofinanciero.aplicacion.CU10ConsultarRecargasPendientes;
import bo.aportaya.nucleofinanciero.aplicacion.RecargasConProveedor;
import bo.aportaya.nucleofinanciero.aplicacion.SolicitudDeRecarga;
import bo.aportaya.nucleofinanciero.dominio.puertos.ProveedorDeRecargas;
import bo.aportaya.nucleofinanciero.infraestructura.OrdenRecargaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H3.S2.M1 · la consulta automatica al banco de las recargas pendientes, contra PostgreSQL real.
 *
 * <p>Solo el banco es un doble ({@link BancoProgramable}). Tres niveles: correcto (el banco confirma y el Sistema
 * acredita), limite (dos replicas a la vez: un solo movimiento y UNA sola consulta al banco, porque la segunda salta
 * la fila bloqueada; el banco sin respuesta deja la orden pendiente y se espera antes de volver a preguntar) e
 * invalido (importe distinto: discrepancia, sin acreditar; un fallo del banco no tumba a las demas ordenes).
 */
class CU10ConsultaConcurrenciaTest extends BaseDeBilletera {

    private static final UUID PROCESO = UUID.fromString("00000000-0000-4000-8000-000000000013");

    private UUID cuenta;
    private ContextoSesion titular;
    private ContextoSesion sistema;
    private final BancoProgramable banco = new BancoProgramable();
    private RecargasConProveedor flujo;

    @BeforeEach
    void preparar() {
        // El trabajo mira TODA orden pendiente de la base, no solo las de esta prueba, y las ordenes que dejan las
        // otras clases no se borran en limpiarBilleteras: se cierran aqui para que la corrida vea solo las propias.
        dsl.execute("UPDATE nucleo_financiero.orden_recarga SET estado = 'EXPIRADA' WHERE estado = 'PENDIENTE'");
        fixtura.tipoDeCambioDeHoy();
        fixtura.limite("RECARGA", "ESTANDAR", "MES", new BigDecimal("10000.00"), null);
        UUID usuario = fixtura.usuario();
        cuenta = fixtura.billetera(usuario, "ESTANDAR", BigDecimal.ZERO);
        titular = contextoDe(usuario);
        sistema = ContextoSesion.deSistema(PROCESO, new Traza(UUID.randomUUID().toString()));
        flujo = FlujosDePrueba.recargas(banco);
    }

    @AfterEach
    void limpiar() {
        fixtura.limpiarBilleteras();
    }

    /** Una replica del trabajo: su propia instancia (y su propia memoria de esperas) sobre la misma base. */
    private CU10ConsultarRecargasPendientes replica() {
        return new CU10ConsultarRecargasPendientes(
                transaccion.getTransactionManager(),
                new Datos(dsl),
                new OrdenRecargaRepositorio(),
                flujo,
                Reloj.delSistema(),
                10_000L);
    }

    private UUID pedir(String clave, String monto) {
        UUID orden = flujo.solicitar(
                        new SolicitudDeRecarga(
                                clave,
                                cuenta,
                                Dinero.de(monto, Moneda.BOB),
                                Dinero.cero(Moneda.BOB),
                                "QR",
                                Optional.empty()),
                        titular)
                .ordenRecargaId();
        banco.pendiente(orden, monto);
        return orden;
    }

    private int saldo() {
        return contar("SELECT saldo_disponible::int FROM nucleo_financiero.cuenta_billetera WHERE id=?", cuenta);
    }

    private int creditos() {
        return contar(
                "SELECT count(*)::int FROM nucleo_financiero.movimiento_billetera WHERE cuenta_billetera_id=? AND sentido='CREDITO'",
                cuenta);
    }

    private int asientos() {
        return contar(
                "SELECT count(DISTINCT t.asiento_contable_id)::int FROM nucleo_financiero.transaccion_billetera t JOIN nucleo_financiero.movimiento_billetera m ON m.transaccion_id = t.id WHERE m.cuenta_billetera_id=? AND t.asiento_contable_id IS NOT NULL",
                cuenta);
    }

    private String estado(UUID orden) {
        return (String) dsl.fetchOne("SELECT estado FROM nucleo_financiero.orden_recarga WHERE id=?", orden)
                .get(0);
    }

    @Test
    @DisplayName(
            "Dadas dos recargas que el banco ya cobró · Cuando corre la consulta automática · Entonces el Sistema acredita las dos, una vez cada una")
    void acreditaLasPagadas() {
        UUID a = pedir("auto-a", "100.00");
        UUID b = pedir("auto-b", "50.00");
        banco.pagado(a, "100.00");
        banco.pagado(b, "50.00");

        var corrida = replica().consultar(sistema, 10);

        assertThat(corrida.acreditadas()).isEqualTo(2);
        assertThat(corrida.fallidas()).isZero();
        assertThat(saldo()).isEqualTo(150);
        assertThat(creditos()).isEqualTo(2);
        assertThat(asientos()).isEqualTo(2);
        // Repetir la corrida no vuelve a preguntar por lo ya acreditado ni mueve nada.
        assertThat(replica().consultar(sistema, 10).consultadas()).isZero();
        assertThat(saldo()).isEqualTo(150);
    }

    @Test
    @DisplayName(
            "concurrencia: dos réplicas del trabajo ven la misma recarga pagada · Entonces un solo movimiento, un solo asiento y una sola consulta al banco")
    void dosReplicasUnSoloMovimiento() throws Exception {
        UUID orden = pedir("auto-dos", "300.00");
        banco.pagado(orden, "300.00");
        // La primera replica se queda esperando al banco con la fila bloqueada; mientras, corre la segunda.
        banco.retener();

        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            Future<CU10ConsultarRecargasPendientes.Corrida> primera =
                    pool.submit(() -> replica().consultar(sistema, 10));
            assertThat(banco.alguienConsulta.await(20, TimeUnit.SECONDS)).isTrue();

            var segunda = replica().consultar(sistema, 10);

            assertThat(segunda.consultadas())
                    .as("la segunda replica salta la fila bloqueada")
                    .isZero();
            banco.soltar();
            assertThat(primera.get(20, TimeUnit.SECONDS).acreditadas()).isEqualTo(1);
        } finally {
            banco.soltar();
            pool.shutdownNow();
        }

        assertThat(banco.consultas(orden)).isEqualTo(1);
        assertThat(saldo()).isEqualTo(300);
        assertThat(creditos()).isEqualTo(1);
        assertThat(asientos()).isEqualTo(1);
        assertThat(estado(orden)).isEqualTo("ACREDITADA");
    }

    @Test
    @DisplayName(
            "Dado un banco que no responde · Cuando corre la consulta · Entonces la orden sigue PENDIENTE, se espera antes de volver a preguntar y al responder se acredita una vez")
    void sinRespuestaSeEsperaYLuegoSeAcredita() {
        UUID orden = pedir("auto-sin", "80.00");
        banco.sinRespuesta(orden);
        var replica = replica();

        var primera = replica.consultar(sistema, 10);
        assertThat(primera.sinCambio()).isEqualTo(1);
        assertThat(estado(orden)).isEqualTo("PENDIENTE");
        assertThat(saldo()).isZero();

        // Inmediatamente despues la misma replica no vuelve a preguntar (espera exponencial).
        assertThat(replica.consultar(sistema, 10).consultadas()).isZero();
        assertThat(banco.consultas(orden)).isEqualTo(1);

        banco.pagado(orden, "80.00");
        var despues = replica().consultar(sistema, 10);
        assertThat(despues.acreditadas()).isEqualTo(1);
        assertThat(saldo()).isEqualTo(80);
        assertThat(creditos()).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un banco que informa otro importe · Cuando corre la consulta · Entonces se registra la discrepancia, no se acredita y la orden no queda colgada del trabajo")
    void importeDistintoEsDiscrepancia() {
        UUID orden = pedir("auto-monto", "100.00");
        banco.pagado(orden, "99.00");

        var corrida = replica().consultar(sistema, 10);

        assertThat(corrida.acreditadas()).isZero();
        assertThat(corrida.sinCambio()).isEqualTo(1);
        assertThat(saldo()).isZero();
        assertThat(contar(
                        "SELECT count(*)::int FROM nucleo_financiero.discrepancia_proveedor WHERE referencia_id=? AND tipo='MONTO_DISTINTO'",
                        orden))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un banco que falla con un error inesperado en una orden · Cuando corre la consulta · Entonces las demás órdenes se acreditan igual")
    void unFalloDelBancoNoTumbaALasDemas() {
        UUID rota = pedir("auto-rota", "10.00");
        UUID sana = pedir("auto-sana", "20.00");
        banco.revienta(rota);
        banco.pagado(sana, "20.00");

        var corrida = replica().consultar(sistema, 10);

        assertThat(corrida.fallidas()).isEqualTo(1);
        assertThat(corrida.acreditadas()).isEqualTo(1);
        assertThat(estado(rota)).isEqualTo("PENDIENTE");
        assertThat(estado(sana)).isEqualTo("ACREDITADA");
        assertThat(saldo()).isEqualTo(20);
    }

    @Test
    @DisplayName(
            "Dada una orden vencida · Cuando corre la consulta · Entonces no se le pregunta al banco (la expiración la cierra)")
    void unaOrdenVencidaNoSeConsulta() {
        UUID orden = pedir("auto-vencida", "40.00");
        banco.pagado(orden, "40.00");
        dsl.execute(
                "UPDATE nucleo_financiero.orden_recarga SET expira_en = now() - interval '1 minute' WHERE id = ?",
                orden);

        var corrida = replica().consultar(sistema, 10);

        assertThat(corrida.consultadas()).isZero();
        assertThat(banco.consultas(orden)).isZero();
        assertThat(saldo()).isZero();
    }

    /** El banco: responde lo que cada orden tenga programado y cuenta cuantas veces se le pregunto. */
    private static final class BancoProgramable implements ProveedorDeRecargas {
        private final Map<UUID, Confirmacion> respuestas = new ConcurrentHashMap<>();
        private final Map<UUID, AtomicInteger> preguntas = new ConcurrentHashMap<>();
        private final Map<UUID, String> fallos = new ConcurrentHashMap<>();
        final CountDownLatch alguienConsulta = new CountDownLatch(1);
        private volatile CountDownLatch liberar;

        void pendiente(UUID orden, String monto) {
            respuestas.put(
                    orden, new Confirmacion(orden, UUID.randomUUID(), Dinero.de(monto, Moneda.BOB), "PENDIENTE", null));
        }

        void pagado(UUID orden, String monto) {
            fallos.remove(orden);
            respuestas.put(
                    orden,
                    new Confirmacion(
                            orden,
                            UUID.nameUUIDFromBytes(orden.toString().getBytes()),
                            Dinero.de(monto, Moneda.BOB),
                            "CONFIRMADO",
                            OffsetDateTime.now(ZoneOffset.UTC)));
        }

        void sinRespuesta(UUID orden) {
            fallos.put(orden, "SIN_RESPUESTA");
        }

        void revienta(UUID orden) {
            fallos.put(orden, "ERROR_BANCO");
        }

        void retener() {
            liberar = new CountDownLatch(1);
        }

        void soltar() {
            if (liberar != null) {
                liberar.countDown();
            }
        }

        int consultas(UUID orden) {
            return preguntas.getOrDefault(orden, new AtomicInteger()).get();
        }

        @Override
        public Optional<CobroQr> solicitar(UUID referencia, Dinero monto) {
            return Optional.empty();
        }

        @Override
        public Confirmacion consultar(UUID referencia) {
            preguntas.computeIfAbsent(referencia, r -> new AtomicInteger()).incrementAndGet();
            alguienConsulta.countDown();
            var espera = liberar;
            if (espera != null) {
                try {
                    espera.await(20, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
            String fallo = fallos.get(referencia);
            if ("SIN_RESPUESTA".equals(fallo)) {
                throw new bo.aportaya.plataforma.dominio.ErrorDeNegocio(
                        bo.aportaya.plataforma.dominio.CodigoError.de(10, 5), "El proveedor no confirmo la operacion.");
            }
            if ("ERROR_BANCO".equals(fallo)) {
                throw new IllegalStateException("el banco respondio 500");
            }
            return respuestas.get(referencia);
        }
    }
}

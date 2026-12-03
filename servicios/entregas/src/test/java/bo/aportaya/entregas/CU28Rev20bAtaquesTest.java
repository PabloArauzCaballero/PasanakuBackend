package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso;
import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.SalidaOrden;
import bo.aportaya.entregas.dominio.puertos.RecaudoDelPozo;
import bo.aportaya.entregas.dominio.puertos.RecaudoDelPozo.Recaudo;
import bo.aportaya.entregas.infraestructura.CuentaDestinoRepositorio;
import bo.aportaya.entregas.infraestructura.DesembolsoRepositorio;
import bo.aportaya.entregas.infraestructura.EntregaRepositorio;
import bo.aportaya.entregas.infraestructura.FondeoRepositorio;
import bo.aportaya.entregas.infraestructura.RetencionDeOrdenRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * REV-20 (segunda pasada) · ataques propios contra la correccion de EJEC-20b (R20-01): CU-28 relee el recaudo del
 * dueño antes de emitir. Todos contra PostgreSQL real (Testcontainers); {@code aportes} es un DOBLE declarado (regla
 * 65) — en la carrera, un doble que lee una fila REAL de PostgreSQL que otro hilo revierte en su propia transaccion.
 * Ninguna prueba de aca verifica al servicio {@code aportes} real. Datos sinteticos.
 */
class CU28Rev20bAtaquesTest extends EscenarioDeDesembolso {

    private static final String ORDENADO = "entregas.desembolso_ordenado";

    /** Un CU-28 igual al de {@link BaseDeEntregas} pero con el puerto de recaudo que elige cada ataque. */
    private CU28EmitirDesembolso cu28Con(RecaudoDelPozo recaudo) {
        return new CU28EmitirDesembolso(
                new Datos(dsl),
                new DesembolsoRepositorio(),
                new EntregaRepositorio(),
                new CuentaDestinoRepositorio(),
                new FondeoRepositorio(),
                stepUpEnConvivencia,
                new RetencionDeOrdenRepositorio(),
                new Outbox("entregas"),
                Reloj.delSistema(),
                INTENTOS_MAXIMOS,
                Duration.ofMinutes(15),
                Duration.ofHours(24),
                recaudo,
                transaccion);
    }

    private Recaudo recaudoActual() {
        return aportesDoble.consultar(UUID.randomUUID()).orElseThrow();
    }

    private static Recaudo con(Recaudo base, String pozo, String confirmado) {
        return new Recaudo(
                base.periodoId(),
                base.grupoId(),
                OffsetDateTime.now(),
                Dinero.de(pozo, Moneda.BOB),
                Dinero.de(confirmado, Moneda.BOB),
                Dinero.de("0.00", Moneda.BOB));
    }

    private int ordenesDe(UUID entregaId) {
        return dsl.fetchOne("SELECT count(*) FROM entregas.orden_desembolso WHERE entrega_id = ?", entregaId)
                .get(0, Integer.class);
    }

    private int eventosOrdenados(UUID entregaId) {
        return dsl.fetchOne(
                        "SELECT count(*) FROM entregas.evento_dominio WHERE tipo = ? AND payload->>'entregaId' = ?",
                        ORDENADO,
                        entregaId.toString())
                .get(0, Integer.class);
    }

    private static String codigo(Throwable e) {
        return e instanceof ErrorDeNegocio n ? n.codigo().valor() : e.getClass().getSimpleName();
    }

    @Test
    @DisplayName(
            "A1 · Una reversa que llega a aportes ENTRE la relectura y la escritura no se ve: la orden nace por 6000 con el periodo ya con faltante (ventana residual)")
    void reversaEntreLecturaYEscritura() {
        Caso c = caso(true, true);
        Recaudo completo = recaudoActual();
        AtomicReference<Recaudo> enAportes = new AtomicReference<>(completo);
        // El doble contesta lo que hay en aportes en ESE instante y, apenas contesto, cae la reversa (CU-14).
        RecaudoDelPozo aportes = periodo -> {
            Recaudo leido = enAportes.get();
            enAportes.set(con(completo, "6000.00", "5500.00"));
            return Optional.of(leido);
        };

        SalidaOrden orden = transaccion.execute(t -> cu28Con(aportes).emitir(orden(c, "a1"), tesoreria));

        assertThat(orden.esNueva()).isTrue();
        assertThat(enAportes.get().faltante()).isEqualTo(Dinero.de("500.00", Moneda.BOB));
        assertThat(ordenesDe(c.entregaId())).isEqualTo(1);
        System.out.println("A1 · orden nacida=" + orden.ordenId() + " con aportes informando ahora faltante="
                + enAportes.get().faltante());
    }

    @Test
    @DisplayName(
            "A2 · Carrera real: emitir contra una reversa que otro hilo confirma en PostgreSQL; nunca nace una orden si la reversa se confirmo antes de la relectura")
    void carreraRealReversaContraDesembolso() throws Exception {
        dslFixtura.execute(
                "CREATE TABLE IF NOT EXISTS public.rev20b_recaudo (periodo uuid PRIMARY KEY, confirmado numeric(14,2) NOT NULL)");
        int rondas = 16;
        int nacidas = 0;
        int rechazadas = 0;
        int nacidasConReversaYaConfirmadaAlEscribir = 0;
        var pool = Executors.newFixedThreadPool(2);
        try {
            for (int i = 0; i < rondas; i++) {
                Caso c = caso(true, true);
                var operador = tesoreria;
                Recaudo base = recaudoActual();
                dslFixtura.execute(
                        "INSERT INTO public.rev20b_recaudo VALUES (?, 6000.00) ON CONFLICT (periodo) DO UPDATE SET confirmado = 6000.00",
                        base.periodoId());
                AtomicReference<BigDecimal> leido = new AtomicReference<>();
                AtomicLong leidoEn = new AtomicLong();
                // El doble lee la fila REAL, en su propia conexion y fuera de la transaccion de CU-28.
                RecaudoDelPozo aportes = periodo -> {
                    BigDecimal conf = dslFixtura
                            .fetchOne("SELECT confirmado FROM public.rev20b_recaudo WHERE periodo = ?", periodo)
                            .get(0, BigDecimal.class);
                    leido.set(conf);
                    leidoEn.set(System.nanoTime());
                    return Optional.of(con(base, "6000.00", conf.toPlainString()));
                };
                var cu = cu28Con(aportes);
                var largada = new CountDownLatch(1);
                AtomicLong revertidoEn = new AtomicLong();
                long demora = (i % 8) * 2L; // ms: la reversa cae antes, durante o despues de la relectura
                var emision = pool.submit(() -> {
                    largada.await();
                    // Como en produccion (DesembolsosController): SIN transaccion exterior; CU-28 abre la suya.
                    try {
                        return (Object) cu.emitir(orden(c, "a2-" + UUID.randomUUID()), operador);
                    } catch (RuntimeException e) {
                        return e;
                    }
                });
                var reversa = pool.submit(() -> {
                    largada.await();
                    Thread.sleep(demora);
                    dslFixtura.transaction(conf -> conf.dsl()
                            .execute("UPDATE public.rev20b_recaudo SET confirmado = 5500.00 WHERE periodo = ?",
                                    base.periodoId()));
                    revertidoEn.set(System.nanoTime());
                    return null;
                });
                largada.countDown();
                Object resultado = emision.get(60, TimeUnit.SECONDS);
                reversa.get(60, TimeUnit.SECONDS);
                long finEscritura = System.nanoTime();

                if (resultado instanceof SalidaOrden s) {
                    nacidas++;
                    // Invariante que SI garantiza la correccion: lo que se leyo estaba completo.
                    assertThat(leido.get()).as("ronda " + i + ": nacio orden habiendo leido faltante")
                            .isEqualByComparingTo("6000.00");
                    if (revertidoEn.get() < finEscritura) {
                        nacidasConReversaYaConfirmadaAlEscribir++;
                    }
                    assertThat(eventosOrdenados(c.entregaId())).isEqualTo(1);
                } else {
                    rechazadas++;
                    assertThat(codigo((Throwable) resultado)).isEqualTo("AP-CU28-23");
                    assertThat(leido.get()).isEqualByComparingTo("5500.00");
                    assertThat(ordenesDe(c.entregaId())).isZero();
                    assertThat(eventosOrdenados(c.entregaId())).isZero();
                }
            }
        } finally {
            pool.shutdownNow();
        }
        System.out.println("A2 · rondas=" + rondas + " nacidas=" + nacidas + " rechazadas=" + rechazadas
                + " nacidas_con_reversa_confirmada_antes_del_fin_de_la_escritura=" + nacidasConReversaYaConfirmadaAlEscribir);
        assertThat(nacidas + rechazadas).isEqualTo(rondas);
    }

    @Test
    @DisplayName(
            "A3 · Aportes caido rechaza sin escribir nada (0 ordenes, 0 eventos); al volver, la MISMA clave emite una sola orden y un solo evento")
    void caidoYVuelveConLaMismaClave() {
        Caso c = caso(true, true);
        Recaudo completo = recaudoActual();
        aportesDoble.seCae();
        assertThatThrownBy(() -> transaccion.execute(t -> desembolsoCU.emitir(orden(c, "a3"), tesoreria)))
                .extracting(CU28Rev20bAtaquesTest::codigo)
                .isEqualTo("AP-CU28-24");
        assertThat(ordenesDe(c.entregaId())).isZero();
        assertThat(eventosOrdenados(c.entregaId())).isZero();

        aportesDoble.responde(completo);
        SalidaOrden primera = transaccion.execute(t -> desembolsoCU.emitir(orden(c, "a3"), tesoreria));
        SalidaOrden repetida = transaccion.execute(t -> desembolsoCU.emitir(orden(c, "a3"), tesoreria));

        assertThat(primera.esNueva()).isTrue();
        assertThat(repetida.ordenId()).isEqualTo(primera.ordenId());
        assertThat(repetida.esNueva()).isFalse();
        assertThat(ordenesDe(c.entregaId())).isEqualTo(1);
        assertThat(eventosOrdenados(c.entregaId())).isEqualTo(1);
        assertThat(dsl.fetchOne(
                                "SELECT payload->>'monto' FROM entregas.evento_dominio WHERE tipo = ? AND payload->>'entregaId' = ?",
                                ORDENADO,
                                c.entregaId().toString())
                        .get(0, String.class))
                .startsWith("6000.00");
    }

    @Test
    @DisplayName("A4 · Aportes responde 'periodo sin obligaciones' (422 AP-CU21-05): no nace orden")
    void sinObligacionesNoEmite() {
        Caso c = caso(true, true);
        RecaudoDelPozo aportes = periodo -> {
            throw new RecaudoDelPozo.PeriodoSinObligaciones(periodo);
        };
        assertThatThrownBy(() -> transaccion.execute(t -> cu28Con(aportes).emitir(orden(c, "a4"), tesoreria)))
                .isInstanceOf(RecaudoDelPozo.PeriodoSinObligaciones.class);
        assertThat(ordenesDe(c.entregaId())).isZero();
        assertThat(eventosOrdenados(c.entregaId())).isZero();
    }

    @Test
    @DisplayName(
            "A5 · Pozo que se ACHICA en aportes (5500 confirmados de 5500, faltante 0) con la entrega por 6000: la orden nace por 6000 (la relectura solo mira el faltante)")
    void pozoQueSeAchicaEmitePorElNetoViejo() {
        Caso c = caso(true, true);
        aportesDoble.responde(con(recaudoActual(), "5500.00", "5500.00"));

        SalidaOrden orden = transaccion.execute(t -> desembolsoCU.emitir(orden(c, "a5"), tesoreria));

        assertThat(orden.esNueva()).isTrue();
        assertThat(dsl.fetchOne("SELECT monto::text FROM entregas.orden_desembolso WHERE id = ?", orden.ordenId())
                        .get(0, String.class))
                .isEqualTo("6000.00");
        System.out.println("A5 · orden por 6000.00 con aportes confirmando 5500.00 de un pozo de 5500.00");
    }

    @Test
    @DisplayName(
            "A6 · Ocho emisiones concurrentes con claves distintas sobre la misma entrega: una sola orden, un solo evento")
    void concurrentesConClavesDistintas() throws Exception {
        Caso c = caso(true, true);
        var operador = tesoreria;
        int n = 8;
        var pool = Executors.newFixedThreadPool(n);
        var largada = new CountDownLatch(1);
        List<java.util.concurrent.Future<Object>> futuros = new ArrayList<>();
        AtomicInteger i = new AtomicInteger();
        Function<Integer, Object> emitir = k -> {
            try {
                return transaccion.execute(t -> desembolsoCU.emitir(orden(c, "a6-" + k), operador));
            } catch (RuntimeException e) {
                return e;
            }
        };
        for (int k = 0; k < n; k++) {
            int clave = k;
            futuros.add(pool.submit(() -> {
                largada.await();
                return emitir.apply(clave);
            }));
        }
        largada.countDown();
        List<String> resultados = new ArrayList<>();
        for (var f : futuros) {
            Object r = f.get(60, TimeUnit.SECONDS);
            resultados.add(r instanceof SalidaOrden s ? "NUEVA" : codigo((Throwable) r));
            i.incrementAndGet();
        }
        pool.shutdownNow();
        System.out.println("A6 · " + resultados);
        assertThat(resultados.stream().filter("NUEVA"::equals).count()).isEqualTo(1);
        assertThat(ordenesDe(c.entregaId())).isEqualTo(1);
        assertThat(eventosOrdenados(c.entregaId())).isEqualTo(1);
    }
}

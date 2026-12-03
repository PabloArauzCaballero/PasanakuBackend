package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.aportes.aplicacion.CU19ReembolsarPago.EntradaReembolso;
import bo.aportaya.aportes.aplicacion.MoraDeCuotasVencidas;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * REV-19 tercera pasada (revisora, no del ejecutor). Intenta romper R19-07: concurrencia real entre dos caminos que
 * pasan la MISMA cuota a EN_MORA, rollback cuando falla la publicacion inyectado en Postgres (trigger, no un doble de
 * Java), que la mora no toque importes ni otros esquemas, y dos caracterizaciones de bordes (RECARGO_MORA y cuotas
 * EN_MORA historicas sin marca). Postgres 16 real, datos sinteticos.
 */
class CU21R19TerceraPasadaCandadoTest extends BaseDeReversaDeAporte {

    private static final String AVISO = "aportes.cuota_en_mora";

    private int vencerHoy() {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_aportes");
            var ctx = ContextoSesion.deSistema(UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
            return new Datos(dsl)
                    .conContexto(ctx, d -> BaseDeCalendario.mora(Reloj.delSistema()).alVencer(d, UUID.randomUUID()))
                    .size();
        });
    }

    private int marcas(UUID obligacion) {
        return contar(
                "SELECT count(*)::int FROM aportes.evento_consumido WHERE consumidor = 'aportes.cuota_en_mora.emitido' AND id_evento = ?",
                MoraDeCuotasVencidas.claveDelAviso(obligacion));
    }

    private int rastros(UUID obligacion) {
        return contar(
                """
                SELECT count(*)::int FROM comun.bitacora_evento WHERE entidad = 'obligacion_aporte' AND entidad_id = ?
                AND accion = 'CAMBIO_ESTADO' AND valor_nuevo::text LIKE '%EN_MORA%'
                """,
                obligacion);
    }

    private int esperandoCandado() {
        return contar(
                "SELECT count(*)::int FROM pg_stat_activity WHERE wait_event_type = 'Lock' AND datname = current_database()");
    }

    private void esperarCandados(int n) throws InterruptedException {
        long hasta = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        while (esperandoCandado() < n) {
            if (System.nanoTime() > hasta) {
                throw new AssertionError("no se llego a " + n + " sesiones esperando candado");
            }
            Thread.sleep(20);
        }
    }

    /** Una sesion aparte toma la fila con FOR UPDATE hasta que se suelte el pestillo. */
    private Future<?> tomarFila(ExecutorService hilos, UUID obligacion, CountDownLatch tomada, CountDownLatch soltar) {
        return hilos.submit(() -> transaccion.executeWithoutResult(t -> {
            dsl.execute("SELECT id FROM aportes.obligacion_aporte WHERE id = ? FOR UPDATE", obligacion);
            tomada.countDown();
            try {
                soltar.await(60, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }));
    }

    private void falloAlInsertar(String tabla, String condicion) {
        dslFixtura.execute(
                """
                CREATE OR REPLACE FUNCTION public.rev19c_falla() RETURNS trigger LANGUAGE plpgsql AS $$
                BEGIN RAISE EXCEPTION 'REV19c publicacion rota'; END $$
                """);
        dslFixtura.execute("DROP TRIGGER IF EXISTS rev19c_falla ON " + tabla);
        dslFixtura.execute("CREATE TRIGGER rev19c_falla BEFORE INSERT ON " + tabla + " FOR EACH ROW WHEN (" + condicion
                + ") EXECUTE FUNCTION public.rev19c_falla()");
    }

    private void sanar(String tabla) {
        dslFixtura.execute("DROP TRIGGER IF EXISTS rev19c_falla ON " + tabla);
    }

    // ------------------------------------------------------------------ concurrencia

    @Test
    @DisplayName(
            "REV19c · un pago PARCIAL y el vencimiento diario esperan el MISMO candado de una cuota vencida PENDIENTE y se sueltan juntos: EN_MORA con UN aviso, UNA marca y UN rastro (x3)")
    void parcialYVencimientoSobreElMismoCandado() throws Exception {
        for (int vuelta = 0; vuelta < 3; vuelta++) {
            UUID usuario = fixtura.usuario();
            var o = fixtura.obligacion(usuario, "500.00", -10);
            ExecutorService hilos = Executors.newFixedThreadPool(3);
            Object pago;
            int vencidas;
            try {
                var tomada = new CountDownLatch(1);
                var soltar = new CountDownLatch(1);
                var duena = tomarFila(hilos, o.id(), tomada, soltar);
                assertThat(tomada.await(30, TimeUnit.SECONDS)).isTrue();
                int antes = esperandoCandado();
                Future<Object> parcial = hilos.submit(() -> intentarPagar(o.id(), usuario, "200.00"));
                Future<Integer> vencimiento = hilos.submit(this::vencerHoy);
                esperarCandados(antes + 2);
                soltar.countDown();
                duena.get(60, TimeUnit.SECONDS);
                pago = parcial.get(60, TimeUnit.SECONDS);
                vencidas = vencimiento.get(60, TimeUnit.SECONDS);
            } finally {
                hilos.shutdownNow();
            }
            System.out.printf(
                    "REV19c CANDADO parcial+vencimiento vuelta=%d pago=%s vencimiento=%d estado=%s pagado=%s avisos=%d marcas=%d rastros=%d%n",
                    vuelta, pago, vencidas, estadoDe(o.id()), pagadoDe(o.id()), eventos(AVISO, o.id()), marcas(o.id()),
                    rastros(o.id()));
            assertThat(pago).isEqualTo("EN_MORA");
            assertThat(estadoDe(o.id())).isEqualTo("EN_MORA");
            assertThat(pagadoDe(o.id())).isEqualByComparingTo("200.00");
            assertThat(eventos(AVISO, o.id())).isEqualTo(1);
            assertThat(marcas(o.id())).isEqualTo(1);
            assertThat(rastros(o.id())).isEqualTo(1);
        }
    }

    @Test
    @DisplayName(
            "REV19c · la reversa CU-14 espera el candado de una cuota vencida PAGADA mientras corre el vencimiento diario (x3): EN_MORA con UN aviso; el vencimiento no la toca (no es candidata: PAGADO)")
    void reversaConElVencimientoCorriendo() throws Exception {
        for (int vuelta = 0; vuelta < 3; vuelta++) {
            Caso c = pagado("500.00", -10);
            var reverso = reverso(c.obligacion(), "500.00");
            ExecutorService hilos = Executors.newFixedThreadPool(3);
            try {
                var tomada = new CountDownLatch(1);
                var soltar = new CountDownLatch(1);
                var duena = tomarFila(hilos, c.obligacion(), tomada, soltar);
                assertThat(tomada.await(30, TimeUnit.SECONDS)).isTrue();
                int antes = esperandoCandado();
                Future<?> reversa = hilos.submit(() -> revertir(reverso));
                esperarCandados(antes + 1);
                Future<Integer> vencimiento = hilos.submit(this::vencerHoy);
                soltar.countDown();
                duena.get(60, TimeUnit.SECONDS);
                reversa.get(60, TimeUnit.SECONDS);
                vencimiento.get(60, TimeUnit.SECONDS);
                vencerHoy();
            } finally {
                hilos.shutdownNow();
            }
            System.out.printf(
                    "REV19c CANDADO reversa+vencimiento vuelta=%d estado=%s avisos=%d marcas=%d rastros=%d%n",
                    vuelta, estadoDe(c.obligacion()), eventos(AVISO, c.obligacion()), marcas(c.obligacion()),
                    rastros(c.obligacion()));
            assertThat(estadoDe(c.obligacion())).isEqualTo("EN_MORA");
            assertThat(estadoDelPago(c.pago())).isEqualTo("REVERSADO");
            assertThat(eventos(AVISO, c.obligacion())).isEqualTo(1);
            assertThat(marcas(c.obligacion())).isEqualTo(1);
            assertThat(rastros(c.obligacion())).isEqualTo(1);
        }
    }

    @Test
    @DisplayName(
            "REV19c · dos pagos PARCIALES y el vencimiento diario a la vez sobre la misma cuota vencida PENDIENTE (x5): EN_MORA con UN aviso; lo pagado = los cobros que se confirmaron")
    void dosParcialesYVencimientoALaVez() throws Exception {
        for (int vuelta = 0; vuelta < 5; vuelta++) {
            UUID usuario = fixtura.usuario();
            var o = fixtura.obligacion(usuario, "500.00", -10);
            List<Object> r = enParalelo(
                    () -> intentarPagar(o.id(), usuario, "100.00"),
                    () -> intentarPagar(o.id(), usuario, "150.00"),
                    () -> (Object) vencerHoy());
            int pagos = contar(
                    "SELECT count(*)::int FROM aportes.pago WHERE obligacion_id = ? AND estado = 'ACREDITADO'", o.id());
            System.out.printf(
                    "REV19c CONCURRENCIA 2 parciales+vencimiento vuelta=%d resultados=%s estado=%s pagado=%s pagos=%d avisos=%d marcas=%d rastros=%d%n",
                    vuelta, r, estadoDe(o.id()), pagadoDe(o.id()), pagos, eventos(AVISO, o.id()), marcas(o.id()),
                    rastros(o.id()));
            assertThat(estadoDe(o.id())).isEqualTo("EN_MORA");
            assertThat(eventos(AVISO, o.id())).isEqualTo(1);
            assertThat(marcas(o.id())).isEqualTo(1);
            assertThat(rastros(o.id())).isEqualTo(1);
            assertThat(pagadoDe(o.id()))
                    .isEqualByComparingTo(contar(
                                    "SELECT COALESCE(sum(monto),0)::int FROM aportes.pago WHERE obligacion_id = ? AND estado = 'ACREDITADO'",
                                    o.id())
                            + ".00");
        }
    }

    private Object intentarPagar(UUID obligacion, UUID usuario, String monto) {
        try {
            return pagar(obligacion, contextoDe(usuario), monto).estadoObligacion();
        } catch (RuntimeException e) {
            return "rechazo:" + raizDe(e);
        }
    }

    // ------------------------------------------------------------------ rollback con la falla en Postgres

    @Test
    @DisplayName(
            "REV19c · compensacion CU-21 de una cuota vencida PAGADA con el INSERT del aviso roto en Postgres: no queda nada (pago, cuota, marca, rastro, aviso, aporte_compensado); sano, UN aviso")
    void compensacionConAvisoRotoEnPostgres() {
        Caso c = pagado("500.00", -10);
        var aviso = aviso(c);
        try {
            falloAlInsertar("aportes.evento_dominio", "NEW.tipo = 'aportes.cuota_en_mora'");
            assertThatThrownBy(() -> compensar(aviso)).hasStackTraceContaining("REV19c publicacion rota");
        } finally {
            sanar("aportes.evento_dominio");
        }
        System.out.printf(
                "REV19c ROLLBACK compensacion: estado=%s pago=%s pagado=%s marcas=%d rastros=%d avisos=%d%n",
                estadoDe(c.obligacion()), estadoDelPago(c.pago()), pagadoDe(c.obligacion()), marcas(c.obligacion()),
                rastros(c.obligacion()), eventos(AVISO, c.obligacion()));
        assertThat(estadoDe(c.obligacion())).isEqualTo("PAGADO");
        assertThat(estadoDelPago(c.pago())).isEqualTo("ACREDITADO");
        assertThat(pagadoDe(c.obligacion())).isEqualByComparingTo("500.00");
        assertThat(marcas(c.obligacion())).isZero();
        assertThat(rastros(c.obligacion())).isZero();
        assertThat(eventos(AVISO, c.obligacion())).isZero();

        compensar(aviso);

        assertThat(estadoDe(c.obligacion())).isEqualTo("EN_MORA");
        assertThat(eventos(AVISO, c.obligacion())).isEqualTo(1);
        assertThat(marcas(c.obligacion())).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "REV19c · aprobacion de un reembolso CU-19 de una cuota vencida PAGADA con el INSERT del aviso roto en Postgres: el reembolso sigue sin ejecutar y la cuota PAGADO; sano, EN_MORA con UN aviso")
    void reembolsoConAvisoRotoEnPostgres() {
        Caso c = pagado("500.00", -10);
        ContextoSesion soporte = contextoDe(fixtura.usuario());
        var solicitud = transaccion.execute(t -> reembolsoCU.solicitar(
                new EntradaReembolso(c.pago(), bob("500.00"), "DUPLICADO", "reemb-" + UUID.randomUUID()), soporte));
        ContextoSesion aprobador = contextoDe(fixtura.usuario());
        try {
            falloAlInsertar("aportes.evento_dominio", "NEW.tipo = 'aportes.cuota_en_mora'");
            assertThatThrownBy(() -> transaccion.execute(t -> reembolsoCU.aprobar(solicitud.reembolsoId(), aprobador)))
                    .hasStackTraceContaining("REV19c publicacion rota");
        } finally {
            sanar("aportes.evento_dominio");
        }
        System.out.printf(
                "REV19c ROLLBACK reembolso: estado=%s pagado=%s marcas=%d rastros=%d avisos=%d%n",
                estadoDe(c.obligacion()), pagadoDe(c.obligacion()), marcas(c.obligacion()), rastros(c.obligacion()),
                eventos(AVISO, c.obligacion()));
        assertThat(estadoDe(c.obligacion())).isEqualTo("PAGADO");
        assertThat(pagadoDe(c.obligacion())).isEqualByComparingTo("500.00");
        assertThat(marcas(c.obligacion())).isZero();
        assertThat(rastros(c.obligacion())).isZero();
        assertThat(eventos(AVISO, c.obligacion())).isZero();

        var ejecucion = transaccion.execute(t -> reembolsoCU.aprobar(solicitud.reembolsoId(), aprobador));
        assertThat(ejecucion.estadoObligacion()).isEqualTo("EN_MORA");
        assertThat(eventos(AVISO, c.obligacion())).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "REV19c · el vencimiento diario con la MARCA del aviso rota en Postgres: no queda ninguna cuota EN_MORA, ni rastro, ni aviso; sano, una vez")
    void vencimientoConMarcaRota() {
        UUID usuario = fixtura.usuario();
        var o = fixtura.obligacion(usuario, "500.00", -10);
        try {
            falloAlInsertar("aportes.evento_consumido", "NEW.consumidor = 'aportes.cuota_en_mora.emitido'");
            assertThatThrownBy(this::vencerHoy).hasStackTraceContaining("REV19c publicacion rota");
        } finally {
            sanar("aportes.evento_consumido");
        }
        assertThat(estadoDe(o.id())).isEqualTo("PENDIENTE");
        assertThat(rastros(o.id())).isZero();
        assertThat(eventos(AVISO, o.id())).isZero();

        vencerHoy();
        assertThat(estadoDe(o.id())).isEqualTo("EN_MORA");
        assertThat(eventos(AVISO, o.id())).isEqualTo(1);
        System.out.printf("REV19c ROLLBACK marca vencimiento: tras sanar estado=%s avisos=%d%n", estadoDe(o.id()),
                eventos(AVISO, o.id()));
    }

    // ------------------------------------------------------------------ 91.4 · no sanciona, no toca importes ni otros esquemas

    private long filasFueraDeAportes() {
        long total = 0;
        for (var t : dslFixtura.fetch(
                """
                SELECT table_schema, table_name FROM information_schema.tables
                 WHERE table_type = 'BASE TABLE' AND table_schema NOT IN ('aportes', 'comun', 'pg_catalog', 'information_schema', 'public')
                """)) {
            total += dslFixtura
                    .fetchOne("SELECT count(*) FROM \"" + t.get(0, String.class) + "\".\"" + t.get(1, String.class) + "\"")
                    .get(0, Long.class);
        }
        return total;
    }

    private String importes(UUID obligacion) {
        return dslFixtura
                .fetchOne(
                        "SELECT monto_esperado||'|'||monto_pagado||'|'||monto_recargo||'|'||monto_condonado||'|'||monto_cubierto_garantia||'|'||saldo_pendiente FROM aportes.obligacion_aporte WHERE id = ?",
                        obligacion)
                .get(0, String.class);
    }

    @Test
    @DisplayName(
            "REV19c · la mora por reversa no sanciona: solo cambia lo pagado por el importe revertido; sin RECARGO_MORA, sin filas nuevas fuera de aportes/comun (el mayor incluido), aviso con montoPendiente = saldo")
    void laMoraNoSancionaNiTocaImportes() {
        Caso c = pagado("500.00", -10);
        String antes = importes(c.obligacion());
        long fuera = filasFueraDeAportes();
        int obligacionesDelParticipante = contar(
                "SELECT count(*)::int FROM aportes.obligacion_aporte WHERE participante_id = (SELECT participante_id FROM aportes.obligacion_aporte WHERE id = ?)",
                c.obligacion());

        revertir(reverso(c.obligacion(), "500.00"));

        String despues = importes(c.obligacion());
        long fueraDespues = filasFueraDeAportes();
        String carga = dslFixtura
                .fetchOne(
                        "SELECT payload::text FROM aportes.evento_dominio WHERE tipo = 'aportes.cuota_en_mora' AND agregado_id = ?",
                        c.obligacion())
                .get(0, String.class);
        System.out.printf(
                "REV19c 91.4 importes antes=%s despues=%s | filas fuera de aportes/comun antes=%d despues=%d | carga=%s%n",
                antes, despues, fuera, fueraDespues, carga);
        assertThat(antes).isEqualTo("500.00|500.00|0.00|0.00|0.00|0.00");
        assertThat(despues).isEqualTo("500.00|0.00|0.00|0.00|0.00|500.00");
        assertThat(fueraDespues).isEqualTo(fuera);
        assertThat(contar(
                        "SELECT count(*)::int FROM aportes.obligacion_aporte WHERE participante_id = (SELECT participante_id FROM aportes.obligacion_aporte WHERE id = ?)",
                        c.obligacion()))
                .isEqualTo(obligacionesDelParticipante);
        assertThat(carga).contains("\"montoPendiente\": \"500.00\"").doesNotContainIgnoringCase("sancion");
    }

    // ------------------------------------------------------------------ caracterizaciones de bordes

    @Test
    @DisplayName(
            "REV19c · caracterizacion: un RECARGO_MORA vencido con pago parcial queda EN_MORA sin aviso NI rastro de la transicion")
    void recargoEnMoraSinAvisoNiRastro() {
        UUID usuario = fixtura.usuario();
        var o = fixtura.obligacion(usuario, "500.00", -10);
        dslFixtura.execute("UPDATE aportes.obligacion_aporte SET tipo = 'RECARGO_MORA' WHERE id = ?", o.id());

        var cobro = pagar(o.id(), contextoDe(usuario), "100.00");

        System.out.printf(
                "REV19c RECARGO_MORA parcial vencido: estado=%s avisos=%d marcas=%d rastros=%d%n",
                cobro.estadoObligacion(), eventos(AVISO, o.id()), marcas(o.id()), rastros(o.id()));
        assertThat(cobro.estadoObligacion()).isEqualTo("EN_MORA");
        assertThat(eventos(AVISO, o.id())).isZero();
        assertThat(rastros(o.id())).isZero();
    }

    @Test
    @DisplayName(
            "REV19c · caracterizacion: una cuota APORTE_PERIODICO que YA estaba EN_MORA sin marca (escrita por el codigo anterior a EJEC-19c) no recibe aviso del vencimiento diario; solo si un movimiento la saca y la vuelve a meter")
    void historicaEnMoraSinMarcaNuncaAvisa() {
        UUID usuario = fixtura.usuario();
        var o = fixtura.obligacion(usuario, "500.00", -10);
        dslFixtura.execute("UPDATE aportes.obligacion_aporte SET estado = 'EN_MORA' WHERE id = ?", o.id());

        vencerHoy();
        int trasElVencimiento = eventos(AVISO, o.id());
        System.out.printf("REV19c HISTORICA EN_MORA sin marca: tras el vencimiento diario avisos=%d%n", trasElVencimiento);
        assertThat(trasElVencimiento).isZero();
        var cobro = pagar(o.id(), contextoDe(usuario), "100.00");

        System.out.printf(
                "REV19c HISTORICA EN_MORA sin marca: tras vencimiento y parcial estado=%s avisos=%d marcas=%d%n",
                cobro.estadoObligacion(), eventos(AVISO, o.id()), marcas(o.id()));
        assertThat(cobro.estadoObligacion()).isEqualTo("EN_MORA");
        // El parcial la saca a PAGADO_PARCIAL y la vuelve a meter por el punto unico: esa SI avisa.
        assertThat(eventos(AVISO, o.id())).isEqualTo(1);
    }
}

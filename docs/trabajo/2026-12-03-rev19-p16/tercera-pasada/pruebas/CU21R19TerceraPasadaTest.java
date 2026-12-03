package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.aportes.aplicacion.CU21CompensarAporte;
import bo.aportaya.aportes.aplicacion.DevolucionDeUnPago;
import bo.aportaya.aportes.aplicacion.MoraDeCuotasVencidas;
import bo.aportaya.aportes.infraestructura.AuditoriaRepositorio;
import bo.aportaya.aportes.infraestructura.MoraAlAbrirRepositorio;
import bo.aportaya.aportes.infraestructura.ObligacionRepositorio;
import bo.aportaya.aportes.infraestructura.PagoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.math.BigDecimal;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * REV-19, tercera pasada (revisora, no ejecutora). Intenta romper R19-07 de EJEC-19c contra Postgres real: dos
 * disparadores sobre la MISMA cuota a la vez (en los dos ordenes de candado), la publicacion rota en la compensacion,
 * que la mora por movimiento no toque importes ni salga del esquema, y que la base no tenga otra via (funcion o trigger)
 * que escriba EN_MORA. Datos sinteticos.
 */
class CU21R19TerceraPasadaTest extends BaseDeReversaDeAporte {

    private static final String AVISO = "aportes.cuota_en_mora";

    private int vencerHoy() {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_aportes");
            var ctx = ContextoSesion.deSistema(
                    UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
            return new Datos(dsl)
                    .conContexto(
                            ctx, d -> BaseDeCalendario.mora(Reloj.delSistema()).alVencer(d, UUID.randomUUID()))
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

    private void esperarCandado() {
        long hasta = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        while (contar("SELECT count(*)::int FROM pg_stat_activity WHERE wait_event_type = 'Lock'") == 0) {
            assertThat(System.nanoTime()).isLessThan(hasta);
            Thread.onSpinWait();
        }
    }

    private static void esperar(CountDownLatch l) {
        try {
            assertThat(l.await(30, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException ex) {
            throw new IllegalStateException(ex);
        }
    }

    @Test
    @DisplayName(
            "REV19c · un pago PARCIAL tiene la fila (ya la paso a EN_MORA y aviso, sin commit) cuando corre el vencimiento diario: el vencimiento espera y no emite otro")
    void parcialPrimeroVencimientoDespues() throws Exception {
        UUID usuario = fixtura.usuario();
        var o = fixtura.obligacion(usuario, "500.00", -10);
        var tomada = new CountDownLatch(1);
        var soltar = new CountDownLatch(1);
        var hilos = Executors.newFixedThreadPool(2);
        try {
            Future<String> pago = hilos.submit(() -> transaccion.execute(t -> {
                String estado = pagar(o.id(), contextoDe(usuario), "200.00").estadoObligacion();
                tomada.countDown();
                esperar(soltar);
                return estado;
            }));
            esperar(tomada);
            Future<Integer> venc = hilos.submit(this::vencerHoy);
            esperarCandado();
            soltar.countDown();
            assertThat(pago.get(30, TimeUnit.SECONDS)).isEqualTo("EN_MORA");
            venc.get(30, TimeUnit.SECONDS);
        } finally {
            hilos.shutdownNow();
        }
        assertThat(estadoDe(o.id())).isEqualTo("EN_MORA");
        assertThat(eventos(AVISO, o.id())).isEqualTo(1);
        assertThat(marcas(o.id())).isEqualTo(1);
        assertThat(rastros(o.id())).isEqualTo(1);
        System.out.println("REV19c CONC parcial->venc | estado=" + estadoDe(o.id()) + " avisos="
                + eventos(AVISO, o.id()) + " marcas=" + marcas(o.id()) + " rastros=" + rastros(o.id()));
    }

    @Test
    @DisplayName(
            "REV19c · el vencimiento diario tiene la fila (EN_MORA + aviso, sin commit) cuando llega un pago PARCIAL: el pago espera; al final hay UN aviso y el pago o entra sin avisar o se rechaza entero")
    void vencimientoPrimeroParcialDespues() throws Exception {
        UUID usuario = fixtura.usuario();
        var o = fixtura.obligacion(usuario, "500.00", -10);
        var tomada = new CountDownLatch(1);
        var soltar = new CountDownLatch(1);
        var hilos = Executors.newFixedThreadPool(2);
        String resultadoDelPago;
        try {
            Future<Integer> venc = hilos.submit(() -> transaccion.execute(t -> {
                int n = vencerHoy();
                tomada.countDown();
                esperar(soltar);
                return n;
            }));
            esperar(tomada);
            Future<String> pago = hilos.submit(() -> {
                try {
                    return pagar(o.id(), contextoDe(usuario), "200.00").estadoObligacion();
                } catch (RuntimeException ex) {
                    return "RECHAZADO:" + raizDe(ex);
                }
            });
            esperarCandado();
            soltar.countDown();
            assertThat(venc.get(30, TimeUnit.SECONDS)).isGreaterThanOrEqualTo(1);
            resultadoDelPago = pago.get(30, TimeUnit.SECONDS);
        } finally {
            hilos.shutdownNow();
        }
        BigDecimal pagado = pagadoDe(o.id());
        int pagos = contar("SELECT count(*)::int FROM aportes.pago WHERE obligacion_id = ?", o.id());
        assertThat(estadoDe(o.id())).isEqualTo("EN_MORA");
        assertThat(eventos(AVISO, o.id())).isEqualTo(1);
        assertThat(marcas(o.id())).isEqualTo(1);
        assertThat(rastros(o.id())).isEqualTo(1);
        // Coherencia del pago: o entro entero (200 y un pago) o no quedo nada.
        if (resultadoDelPago.startsWith("RECHAZADO")) {
            assertThat(pagado).isEqualByComparingTo("0.00");
            assertThat(pagos).isZero();
        } else {
            assertThat(pagado).isEqualByComparingTo("200.00");
            assertThat(pagos).isEqualTo(1);
        }
        System.out.println("REV19c CONC venc->parcial | pago=" + resultadoDelPago + " pagado=" + pagado + " pagos="
                + pagos + " estado=" + estadoDe(o.id()) + " avisos=" + eventos(AVISO, o.id()) + " marcas="
                + marcas(o.id()));
    }

    @Test
    @DisplayName(
            "REV19c · invalido: la compensacion deja la cuota vencida impaga y el aviso no se puede publicar: no queda nada; el reintento sano deja EN_MORA con UN aviso")
    void compensacionConPublicacionRota() {
        Caso c = pagado("500.00", -10);
        var a = aviso(c);
        var moraRota = new MoraDeCuotasVencidas(
                new MoraAlAbrirRepositorio(),
                new AuditoriaRepositorio(),
                new Outbox("esquema_que_no_existe"),
                consumidos,
                Reloj.delSistema());
        var rota = new CU21CompensarAporte(
                new Datos(dsl),
                new PagoRepositorio(),
                new ObligacionRepositorio(),
                consumidos,
                new Outbox("aportes"),
                new AuditoriaRepositorio(),
                new DevolucionDeUnPago(new ObligacionRepositorio(), moraRota),
                Reloj.delSistema());

        assertThatThrownBy(() -> transaccion.execute(t -> rota.procesar(a)))
                .hasStackTraceContaining("esquema_que_no_existe");
        assertThat(estadoDe(c.obligacion())).isEqualTo("PAGADO");
        assertThat(pagadoDe(c.obligacion())).isEqualByComparingTo("500.00");
        assertThat(estadoDelPago(c.pago())).isEqualTo("ACREDITADO");
        assertThat(marcas(c.obligacion())).isZero();
        assertThat(rastros(c.obligacion())).isZero();
        assertThat(eventos(AVISO, c.obligacion())).isZero();

        compensar(a);
        assertThat(estadoDe(c.obligacion())).isEqualTo("EN_MORA");
        assertThat(eventos(AVISO, c.obligacion())).isEqualTo(1);
        assertThat(marcas(c.obligacion())).isEqualTo(1);
        System.out.println(
                "REV19c ROLLBACK compensacion | tras fallo: PAGADO/ACREDITADO, 0 marcas, 0 avisos | reintento: "
                        + estadoDe(c.obligacion()) + " avisos=" + eventos(AVISO, c.obligacion()));
    }

    @Test
    @DisplayName(
            "REV19c · la mora por movimiento solo cambia el estado: importes = los del movimiento, sin recargo, y el aviso lleva el saldo real")
    void moraPorMovimientoNoTocaImportes() {
        UUID usuario = fixtura.usuario();
        var o = fixtura.obligacion(usuario, "500.00", -10);
        pagar(o.id(), contextoDe(usuario), "200.00");
        var f = dsl.fetchOne(
                "SELECT monto_esperado, monto_pagado, monto_recargo, monto_condonado, monto_cubierto_garantia, saldo_pendiente, estado FROM aportes.obligacion_aporte WHERE id = ?",
                o.id());
        assertThat(f.get(0, BigDecimal.class)).isEqualByComparingTo("500.00");
        assertThat(f.get(1, BigDecimal.class)).isEqualByComparingTo("200.00");
        assertThat(f.get(2, BigDecimal.class)).isEqualByComparingTo("0.00");
        assertThat(f.get(3, BigDecimal.class)).isEqualByComparingTo("0.00");
        assertThat(f.get(4, BigDecimal.class)).isEqualByComparingTo("0.00");
        assertThat(f.get(6, String.class)).isEqualTo("EN_MORA");
        assertThat(contar(
                        "SELECT count(*)::int FROM aportes.obligacion_aporte WHERE obligacion_origen_id = ? AND tipo = 'RECARGO_MORA'",
                        o.id()))
                .isZero();
        String pendiente = dsl.fetchOne(
                        "SELECT payload->>'montoPendiente' FROM aportes.evento_dominio WHERE tipo = ? AND agregado_id = ?",
                        AVISO,
                        o.id())
                .get(0, String.class);
        assertThat(new BigDecimal(pendiente)).isEqualByComparingTo(f.get(5, BigDecimal.class));
        // Los tipos de evento que salieron de esa transaccion para esa cuota: el cobro y el aviso; nada de garantia.
        var tipos = dsl.fetch(
                        "SELECT DISTINCT tipo FROM aportes.evento_dominio WHERE agregado_id = ? OR payload::text LIKE '%' || ? || '%' ORDER BY 1",
                        o.id(), o.id().toString())
                .map(r -> r.get(0, String.class));
        assertThat(tipos).containsExactlyInAnyOrder("aportes.aporte_cobrado", AVISO);
        System.out.println(
                "REV19c IMPORTES | " + f.intoList() + " | aviso montoPendiente=" + pendiente + " | eventos=" + tipos);
    }

    @Test
    @DisplayName(
            "REV19c · la base no tiene otra via: ninguna funcion ni trigger escribe EN_MORA, y svc_aportes no puede escribir el mayor ni garantia")
    void sinOtraViaEnLaBase() {
        var funciones = dsl.fetch(
                        """
                        SELECT n.nspname || '.' || p.proname FROM pg_proc p JOIN pg_namespace n ON n.oid = p.pronamespace
                         WHERE n.nspname NOT IN ('pg_catalog','information_schema') AND p.prosrc ILIKE '%EN_MORA%'
                        """)
                .map(r -> r.get(0, String.class));
        var triggers = dsl.fetch(
                        """
                        SELECT tgname FROM pg_trigger WHERE NOT tgisinternal
                           AND tgrelid = 'aportes.obligacion_aporte'::regclass
                        """)
                .map(r -> r.get(0, String.class));
        var escriturasAjenas = dsl.fetch(
                        """
                        SELECT table_schema || '.' || table_name || ':' || privilege_type
                          FROM information_schema.role_table_grants
                         WHERE grantee = 'svc_aportes' AND privilege_type IN ('INSERT','UPDATE','DELETE')
                           AND table_schema NOT IN ('aportes','comun')
                        """)
                .map(r -> r.get(0, String.class));
        System.out.println("REV19c BASE | funciones con EN_MORA=" + funciones + " | triggers en obligacion_aporte="
                + triggers + " | escrituras de svc_aportes fuera de aportes/comun=" + escriturasAjenas);
        assertThat(funciones).isEmpty();
        assertThat(escriturasAjenas).isEmpty();
    }

    @Test
    @DisplayName(
            "REV19c · limite: una cuota que salio de la mora (pagada) y vuelve por reembolso queda EN_MORA sin un segundo aviso (uno por cuota en su vida)")
    void reentradaPorReembolsoSinSegundoAviso() {
        UUID usuario = fixtura.usuario();
        var o = fixtura.obligacion(usuario, "500.00", -10);
        vencerHoy();
        assertThat(eventos(AVISO, o.id())).isEqualTo(1);
        var cobro = pagar(o.id(), contextoDe(usuario), "500.00");
        assertThat(estadoDe(o.id())).isEqualTo("PAGADO");
        var c = new Caso(usuario, o.id(), cobro.pagoId(), contextoDe(usuario));
        compensar(aviso(c));
        assertThat(estadoDe(o.id())).isEqualTo("EN_MORA");
        assertThat(eventos(AVISO, o.id())).isEqualTo(1);
        assertThat(marcas(o.id())).isEqualTo(1);
        System.out.println("REV19c REENTRADA | vencimiento->aviso, pago total, compensacion -> " + estadoDe(o.id())
                + " avisos=" + eventos(AVISO, o.id()));
    }
}

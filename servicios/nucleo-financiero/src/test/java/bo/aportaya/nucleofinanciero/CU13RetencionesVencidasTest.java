package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.LiberarRetencionesVencidas;
import bo.aportaya.nucleofinanciero.aplicacion.LiberarRetencionesVencidas.Corrida;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.RetencionesVencidasRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CyclicBarrier;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-13 5a (condicion 250) · lo vencido vuelve a su dueno, y nada mas. Con el reloj ocho dias adelante. */
class CU13RetencionesVencidasTest extends BaseDePagoAlAliado {

    private static final Reloj EN_OCHO_DIAS = () -> Instant.now().plus(Duration.ofDays(8));

    private LiberarRetencionesVencidas vencidas;

    @BeforeEach
    void elTrabajo() {
        // El trabajo mira toda la base, y la comparten las demas pruebas: lo que dejaron vigente no es de estos casos.
        dslFixtura.execute(
                "UPDATE nucleo_financiero.retencion_saldo SET estado = 'LIBERADA' WHERE estado = 'VIGENTE' AND expira_en IS NOT NULL AND id <> ?",
                retencion);
        vencidas = trabajo(EN_OCHO_DIAS, Duration.ofHours(1));
    }

    private LiberarRetencionesVencidas trabajo(Reloj reloj, Duration margenDeCompra) {
        return new LiberarRetencionesVencidas(
                new Datos(dsl),
                transaccion.getTransactionManager(),
                new RetencionesVencidasRepositorio(),
                new CuentaBilleteraRepositorio(),
                retencionConReloj(reloj),
                reloj,
                margenDeCompra);
    }

    private static ContextoSesion sistema() {
        return ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
    }

    private UUID compraDe(String monto) {
        return retenerCompraAAliado(monto, UUID.randomUUID(), Optional.empty());
    }

    /** Las que esta base no crea por un caso de uso desde aca: con su motivo y su referencia, vencidas dentro de ocho dias. */
    private UUID otra(UUID billetera, String motivo, String referencia, boolean vence) {
        UUID id = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO nucleo_financiero.retencion_saldo (id, cuenta_billetera_id, motivo, referencia_tipo, referencia_id, monto, estado, expira_en)
                VALUES (?, ?, ?, ?, ?, 1.00, 'VIGENTE', CASE WHEN ? THEN now() + interval '7 days' END)
                """,
                id,
                billetera,
                motivo,
                referencia,
                referencia == null ? null : UUID.randomUUID(),
                vence);
        return id;
    }

    private String saldos() {
        var f = dslFixtura.fetchOne(
                "SELECT saldo_disponible::text, saldo_retenido::text FROM nucleo_financiero.cuenta_billetera WHERE id = ?",
                cuenta);
        return f.get(0) + " / " + f.get(1);
    }

    /** Lo que dice el libro: disponible mas retenido. Soltar no mueve plata, asi que no cambia. */
    private void cuadraConElLibro(String total) {
        BigDecimal libro = (BigDecimal) dslFixtura.fetchValue(
                "SELECT SUM(CASE sentido WHEN 'CREDITO' THEN monto ELSE -monto END) FROM nucleo_financiero.movimiento_billetera WHERE cuenta_billetera_id = ?",
                cuenta);
        BigDecimal cache = (BigDecimal) dslFixtura.fetchValue(
                "SELECT saldo_disponible + saldo_retenido FROM nucleo_financiero.cuenta_billetera WHERE id = ?",
                cuenta);
        assertThat(libro).isEqualByComparingTo(total).isEqualByComparingTo(cache);
    }

    private int avisosDe(UUID id) {
        return contar(
                "SELECT count(*)::int FROM nucleo_financiero.evento_dominio WHERE tipo = 'nucleo_financiero.retencion_liberada' AND agregado_id = ?",
                id);
    }

    @Test
    @DisplayName(
            "reintento · una compra sin entregar: pasados sus siete dias el saldo vuelve entero, con un solo aviso, y repetir no hace nada")
    void vuelve() {
        assertThat(saldos()).isEqualTo("380.00 / 120.00");

        assertThat(vencidas.correr(sistema())).isEqualTo(new Corrida(1, 0));

        assertThat(estadoDe(retencion)).isEqualTo("LIBERADA");
        assertThat(saldos()).isEqualTo("500.00 / 0.00");
        cuadraConElLibro("500.00");
        assertThat(vencidas.correr(sistema())).isEqualTo(new Corrida(0, 0));
        assertThat(avisosDe(retencion)).isOne();
        assertThat(vencidas.atrasadas(sistema()).sinLiberar()).isZero();
    }

    @Test
    @DisplayName(
            "rechaza soltar lo que otro usa: entrega confirmada, retiro, inversion, autoridad, disputa, antifraude, billetera congelada y lo que no vencio")
    void loDemasSigueIgual() {
        transaccion.executeWithoutResult(t -> pagoCU.marcarEjecucionPendiente(retencion, publicidad));
        UUID congelada = fixtura.billetera(fixtura.usuario(), "ESTANDAR", new BigDecimal("10.00"));
        List<UUID> quietas = new ArrayList<>(List.of(
                retencion,
                otra(cuenta, "COMISION_PENDIENTE", "ORDEN_RETIRO", false),
                otra(cuenta, "INVERSION_VOLUNTARIA", "ORDEN_INVERSION", true),
                otra(cuenta, "ORDEN_AUTORIDAD", "BLOQUEO_SALDO", false),
                otra(cuenta, "DISPUTA", null, true),
                otra(cuenta, "ANTIFRAUDE", null, true),
                otra(congelada, "COMPRA_A_ALIADO", "COMPRA_A_ALIADO", true),
                retenerCompraAAliado(
                        "2.00",
                        UUID.randomUUID(),
                        Optional.of(java.time.OffsetDateTime.now().plusDays(9)))));
        dslFixtura.execute(
                "UPDATE nucleo_financiero.cuenta_billetera SET estado = 'CONGELADA' WHERE id = ?", congelada);

        assertThat(vencidas.correr(sistema())).isEqualTo(new Corrida(0, 0));

        assertThat(quietas).allSatisfy(id -> assertThat(estadoDe(id)).isEqualTo("VIGENTE"));
        var atrasadas = vencidas.atrasadas(sistema());
        assertThat(atrasadas.sinLiberar()).isZero();
        assertThat(atrasadas.porMirar())
                .as("inversion, disputa, antifraude y la congelada")
                .isEqualTo(4);
        assertThat(pagar("pago-" + retencion, retencion, publicidad)).isNotNull();
    }

    @Test
    @DisplayName("concurrencia · dos copias del trabajo a la vez: cada una vuelve una sola vez, con un solo aviso")
    void dosCopias() {
        List<UUID> todas = new ArrayList<>(List.of(retencion));
        for (int i = 0; i < 20; i++) {
            todas.add(compraDe("5.00"));
        }

        var a = CompletableFuture.supplyAsync(() -> vencidas.correr(sistema()));
        var b = CompletableFuture.supplyAsync(() -> vencidas.correr(sistema()));

        assertThat(a.join().liberadas() + b.join().liberadas()).isEqualTo(todas.size());
        assertThat(a.join().fallidas() + b.join().fallidas()).isZero();
        assertThat(todas).allSatisfy(id -> {
            assertThat(estadoDe(id)).isEqualTo("LIBERADA");
            assertThat(avisosDe(id)).isOne();
        });
        assertThat(saldos()).isEqualTo("500.00 / 0.00");
        cuadraConElLibro("500.00");
    }

    @Test
    @DisplayName(
            "concurrencia · contra la entrega y contra la cancelacion, cuarenta vueltas: gana una sola y la plata aparece una vez")
    void contraLaEntregaYLaCancelacion() throws Exception {
        for (int vuelta = 0; vuelta < 40; vuelta++) {
            UUID r = compraDe("10.00");
            boolean entrega = vuelta % 2 == 0;
            var largada = new CyclicBarrier(2);
            var otro = CompletableFuture.supplyAsync(() -> juntos(largada, () -> {
                try {
                    if (entrega) {
                        transaccion.executeWithoutResult(t -> pagoCU.marcarEjecucionPendiente(r, publicidad));
                        pagar("carrera-" + r, r, publicidad);
                    } else {
                        transaccion.executeWithoutResult(t -> pagoCU.liberar(r, publicidad));
                    }
                    return true;
                } catch (ErrorDeNegocio perdio) {
                    assertThat(codigo(perdio)).isIn("AP-CU13-03", "AP-CU13-05");
                    return false;
                }
            }));
            var trabajo = CompletableFuture.supplyAsync(() -> juntos(largada, () -> vencidas.correr(sistema())));

            boolean gano = otro.get();
            assertThat(trabajo.get().fallidas()).isZero();
            assertThat(estadoDe(r)).isEqualTo(entrega && gano ? "EJECUTADA" : "LIBERADA");
            assertThat(asientosDe(r)).isEqualTo(entrega && gano ? 1 : 0);
            assertThat(avisosDe(r)).isEqualTo(entrega && gano ? 0 : 1);
        }
    }

    private static <T> T juntos(CyclicBarrier largada, Supplier<T> hacer) {
        try {
            largada.await();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        return hacer.get();
    }

    @Test
    @DisplayName(
            "rechaza · la entrega que llega tarde, con la plata ya devuelta: ni se marca ni se paga, y el saldo no cambia")
    void entregaTarde() {
        vencidas.correr(sistema());

        assertThatThrownBy(() ->
                        transaccion.executeWithoutResult(t -> pagoCU.marcarEjecucionPendiente(retencion, publicidad)))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class, e -> assertThat(codigo(e)).isEqualTo("AP-CU13-03"));
        assertThatThrownBy(() -> pagar("tarde", retencion, publicidad))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class, e -> assertThat(codigo(e)).isEqualTo("AP-CU13-03"));
        assertThat(asientosDe(retencion)).isZero();
        assertThat(saldos()).isEqualTo("500.00 / 0.00");
    }

    @Test
    @DisplayName(
            "compensa · la entrega que se confirmo a tiempo y llega tarde por una caida se cobra: la de una compra espera el margen, las demas no")
    void elMargenDeLaCompra() {
        Duration unDia = Duration.ofHours(24);
        UUID enTurno = otra(cuenta, "COMPRA_EN_MERCADO", "OFERTA_MERCADO", true);
        Reloj unDiaDeCaida = () -> Instant.now().plus(Duration.ofDays(7)).plus(Duration.ofHours(23));
        var trabajo = trabajo(unDiaDeCaida, unDia);

        assertThat(trabajo.correr(sistema()))
                .as("solo la que no es de una compra")
                .isEqualTo(new Corrida(1, 0));
        assertThat(estadoDe(enTurno)).isEqualTo("LIBERADA");
        assertThat(trabajo.atrasadas(sistema()).sinLiberar())
                .as("esperar el margen no es estar atrasada")
                .isZero();
        transaccion.executeWithoutResult(t -> pagoCU.marcarEjecucionPendiente(retencion, publicidad));
        pagar("a-tiempo", retencion, publicidad);
        assertThat(asientosDe(retencion)).isOne();

        UUID nadieLaEntrego = compraDe("3.00");
        Reloj pasadoElMargen = () -> Instant.now().plus(Duration.ofDays(8)).plus(Duration.ofMinutes(1));
        assertThat(trabajo(pasadoElMargen, unDia).correr(sistema())).isEqualTo(new Corrida(1, 0));
        assertThat(estadoDe(nadieLaEntrego)).isEqualTo("LIBERADA");
    }

    @Test
    @DisplayName("rechaza un margen menor que lo que publicidad tarda en reintentar: el servicio no arranca")
    void margenCorto() {
        assertThatThrownBy(() -> trabajo(EN_OCHO_DIAS, Duration.ofMinutes(59)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("margen");
    }

    @Test
    @DisplayName(
            "compensa · una que falla no frena a las demas, queda contada como atrasada, y vuelve en la corrida siguiente")
    void unaQueFalla() {
        UUID mala = compraDe("7.00");
        UUID buena = compraDe("8.00");
        dslFixtura.execute(
                "CREATE FUNCTION nucleo_financiero.fn_prueba_falla() RETURNS trigger AS 'BEGIN RAISE EXCEPTION ''falla de prueba''; END' LANGUAGE plpgsql");
        dslFixtura.execute(
                "CREATE TRIGGER tg_prueba_falla BEFORE UPDATE ON nucleo_financiero.retencion_saldo FOR EACH ROW WHEN (OLD.id = '"
                        + mala + "') EXECUTE FUNCTION nucleo_financiero.fn_prueba_falla()");
        try {
            assertThat(vencidas.correr(sistema())).isEqualTo(new Corrida(2, 1));
            assertThat(estadoDe(buena)).isEqualTo("LIBERADA");
            assertThat(estadoDe(mala)).isEqualTo("VIGENTE");
            assertThat(vencidas.atrasadas(sistema()).sinLiberar()).isOne();
        } finally {
            dslFixtura.execute("DROP FUNCTION nucleo_financiero.fn_prueba_falla() CASCADE");
        }
        assertThat(vencidas.correr(sistema())).isEqualTo(new Corrida(1, 0));
        assertThat(saldos()).isEqualTo("500.00 / 0.00");
    }

    @Test
    @DisplayName("cuadre · lo acumulado sale de a tandas: doscientas por corrida, las mas viejas primero")
    void deATandas() {
        dslFixtura.execute(
                """
                INSERT INTO nucleo_financiero.retencion_saldo (cuenta_billetera_id, motivo, referencia_tipo, referencia_id, monto, estado, expira_en)
                SELECT ?, 'COMPRA_A_ALIADO', 'COMPRA_A_ALIADO', gen_random_uuid(), 1.00, 'VIGENTE', now() + interval '1 day' FROM generate_series(1, 210)
                """,
                cuenta);

        assertThat(vencidas.correr(sistema())).isEqualTo(new Corrida(200, 0));
        assertThat(estadoDe(retencion)).as("vence despues que las otras").isEqualTo("VIGENTE");
        assertThat(vencidas.correr(sistema())).isEqualTo(new Corrida(11, 0));
        assertThat(saldos()).isEqualTo("500.00 / 0.00");
        cuadraConElLibro("500.00");
    }
}

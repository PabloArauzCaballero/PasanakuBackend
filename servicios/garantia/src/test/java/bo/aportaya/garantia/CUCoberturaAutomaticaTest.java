package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.CoberturaAutomatica.CuotaImpaga;
import bo.aportaya.garantia.aplicacion.CoberturaAutomatica.Resultado;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * F3.S3.M2 + M3 · cobertura automatica con subrogacion, contra PostgreSQL real. Datos y plazos SINTETICOS.
 * Los asientos salen en el evento del outbox (garantia propone, el mayor registra: sin doble del mayor que probar aca).
 */
class CUCoberturaAutomaticaTest extends BaseDeCobertura {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    @Test
    @DisplayName(
            "correcto · vencida la gracia, el fondo cubre la cuota: saldo 1000 → 500, cobertura APLICADA, deuda subrogada con el fondo y asientos en el evento")
    void correcto() {
        var c = caso("1000.00");

        assertThat(cubrir(cuota(c, "500.00", 1))).isEqualTo(Resultado.CUBIERTA);

        assertThat(saldo(c)).isEqualByComparingTo("500.00");
        assertThat(movimientos(c)).isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*) FROM garantia.cobertura_incumplimiento WHERE obligacion_id = ? AND estado = 'APLICADA' AND monto_cubierto = 500.00",
                        c.obligacion()))
                .isEqualTo(1);
        // M3 · la deuda existe y se ve: acreedor el fondo, subrogada, por lo cubierto.
        assertThat(contar(
                        "SELECT count(*) FROM garantia.deuda_participante WHERE registro_id = ? AND acreedor = 'FONDO_GARANTIA' AND es_subrogada AND saldo_actual = 500.00",
                        c.registro()))
                .isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*) FROM garantia.subrogacion s JOIN garantia.cobertura_incumplimiento ci ON ci.id = s.cobertura_id WHERE ci.obligacion_id = ? AND s.acreedor_subrogado = 'FONDO_GARANTIA' AND s.monto_subrogado = 500.00",
                        c.obligacion()))
                .isEqualTo(1);
        assertThat(deudaViva(c)).isEqualTo(Dinero.de("500.00", Moneda.BOB));
        // Los asientos propuestos: cobertura D fondo / H pozo; deuda D cuenta por cobrar / H fondo.
        String payload = (String) dslFixtura
                .fetchOne(
                        "SELECT payload::text FROM garantia.evento_dominio WHERE tipo = 'garantia.cobertura_aplicada' AND agregado_id = (SELECT id FROM garantia.cobertura_incumplimiento WHERE obligacion_id = ?)",
                        c.obligacion())
                .get(0);
        assertThat(payload).contains("FONDO_DEL_GRUPO", "POZO_DEL_GRUPO", "CUENTA_POR_COBRAR_AL_MOROSO");
        // F1.L5 (D24): ademas viaja UN asiento que el mayor registra, de origen COBERTURA, con las cuatro partidas y
        // cuadrado.
        var asiento = (String) dslFixtura
                .fetchOne(
                        "SELECT payload->'asiento'->>'origenTipo' || '|' || (payload->'asiento'->>'origenId') || '|' || jsonb_array_length(payload->'asiento'->'partidas') || '|' || (SELECT SUM((p->>'debe')::numeric) - SUM((p->>'haber')::numeric) FROM jsonb_array_elements(payload->'asiento'->'partidas') p) FROM garantia.evento_dominio WHERE tipo = 'garantia.cobertura_aplicada' AND agregado_id = (SELECT id FROM garantia.cobertura_incumplimiento WHERE obligacion_id = ?)",
                        c.obligacion())
                .get(0);
        assertThat(asiento).startsWith("COBERTURA|").endsWith("|4|0.00");
    }

    @Test
    @DisplayName(
            "limite · saldo igual a la cuota cubre y deja el fondo en cero; gracia que vence hoy aun no cubre; la misma obligacion dos veces deja un solo efecto")
    void limite() {
        var c = caso("500.00");
        assertThat(cubrir(cuota(c, "500.00", 0))).isEqualTo(Resultado.GRACIA_NO_VENCIDA);
        assertThat(movimientos(c)).isZero();

        var q = cuota(c, "500.00", 1);
        assertThat(cubrir(q)).isEqualTo(Resultado.CUBIERTA);
        assertThat(saldo(c)).isEqualByComparingTo("0.00");
        // Idempotencia: el segundo intento no duplica movimiento, cobertura ni deuda.
        assertThat(cubrir(q)).isEqualTo(Resultado.YA_CUBIERTA);
        assertThat(movimientos(c)).isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*) FROM garantia.cobertura_incumplimiento WHERE obligacion_id = ?",
                        c.obligacion()))
                .isEqualTo(1);
        assertThat(contar("SELECT count(*) FROM garantia.deuda_participante WHERE registro_id = ?", c.registro()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "concurrencia real · ocho coberturas simultaneas de la misma obligacion dejan un solo efecto y el saldo nunca queda negativo")
    void concurrencia() throws Exception {
        var c = caso("500.00");
        var q = cuota(c, "500.00", 1);
        int hilos = 8;
        ExecutorService pool = Executors.newFixedThreadPool(hilos);
        CountDownLatch salida = new CountDownLatch(1);
        List<Future<Resultado>> futuros = new ArrayList<>();
        for (int i = 0; i < hilos; i++) {
            Callable<Resultado> tarea = () -> {
                salida.await();
                return cubrir(q);
            };
            futuros.add(pool.submit(tarea));
        }
        salida.countDown();
        List<Resultado> resultados = new ArrayList<>();
        for (var f : futuros) {
            resultados.add(f.get());
        }
        pool.shutdown();

        assertThat(resultados.stream().filter(r -> r == Resultado.CUBIERTA)).hasSize(1);
        assertThat(resultados.stream().filter(r -> r == Resultado.YA_CUBIERTA)).hasSize(hilos - 1);
        assertThat(movimientos(c)).isEqualTo(1);
        assertThat(saldo(c)).isEqualByComparingTo("0.00");
        assertThat(contar("SELECT count(*) FROM garantia.deuda_participante WHERE registro_id = ?", c.registro()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "sin saldo · no se cubre: cobertura RECHAZADA con motivo FONDO_SIN_SALDO, el fondo y las deudas intactos; con saldo nuevo el reintento la aplica")
    void sinSaldo() {
        var c = caso("100.00");
        var q = cuota(c, "500.00", 1);

        assertThat(cubrir(q)).isEqualTo(Resultado.SIN_SALDO);

        assertThat(saldo(c)).isEqualByComparingTo("100.00");
        assertThat(movimientos(c)).isZero();
        assertThat(contar(
                        "SELECT count(*) FROM garantia.cobertura_incumplimiento WHERE obligacion_id = ? AND estado = 'RECHAZADA' AND motivo_rechazo = 'FONDO_SIN_SALDO'",
                        c.obligacion()))
                .isEqualTo(1);
        assertThat(contar("SELECT count(*) FROM garantia.deuda_participante WHERE registro_id = ?", c.registro()))
                .isZero();
        assertThat(contar(
                        "SELECT count(*) FROM garantia.evento_dominio WHERE tipo = 'garantia.cobertura_sin_saldo' AND agregado_id = ?",
                        c.obligacion()))
                .isEqualTo(1);
        // Repetir el intento sin saldo no repite el aviso ni escribe otra cobertura.
        assertThat(cubrir(q)).isEqualTo(Resultado.SIN_SALDO);
        assertThat(contar(
                        "SELECT count(*) FROM garantia.cobertura_incumplimiento WHERE obligacion_id = ?",
                        c.obligacion()))
                .isEqualTo(1);

        // El fondo recibe plata (un aporte nuevo) y el reintento aplica la MISMA cobertura.
        dslFixtura.execute("UPDATE garantia.fondo_garantia SET saldo_disponible = 900.00 WHERE id = ?", c.fondo());
        assertThat(cubrir(q)).isEqualTo(Resultado.CUBIERTA);
        assertThat(saldo(c)).isEqualByComparingTo("400.00");
        assertThat(contar(
                        "SELECT count(*) FROM garantia.cobertura_incumplimiento WHERE obligacion_id = ? AND estado = 'APLICADA'",
                        c.obligacion()))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "invalido · importe cero o negativo, moneda distinta a la del fondo y grupo sin fondo se rechazan sin escribir nada")
    void invalido() {
        var c = caso("1000.00");
        assertThatThrownBy(() -> cubrir(cuota(c, "0.00", 1))).isInstanceOf(ErrorDeDominio.class);
        assertThatThrownBy(() -> cubrir(cuota(c, "-5.00", 1))).isInstanceOf(ErrorDeDominio.class);
        var enDolares = new CuotaImpaga(
                c.grupo(),
                c.registro(),
                c.obligacion(),
                c.periodo(),
                c.participante(),
                c.usuario(),
                Dinero.de("500.00", Moneda.USD),
                Reloj.delSistema().hoy().minusDays(1),
                UUID.randomUUID());
        assertThatThrownBy(() -> cubrir(enDolares))
                .isInstanceOf(ErrorDeDominio.class)
                .hasMessageContaining("tipo de cambio");
        var sinFondo = new CuotaImpaga(
                UUID.randomUUID(),
                c.registro(),
                c.obligacion(),
                c.periodo(),
                c.participante(),
                c.usuario(),
                Dinero.de("500.00", Moneda.BOB),
                Reloj.delSistema().hoy().minusDays(1),
                UUID.randomUUID());
        assertThatThrownBy(() -> cubrir(sinFondo))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("no tiene fondo");

        assertThat(saldo(c)).isEqualByComparingTo("1000.00");
        assertThat(movimientos(c)).isZero();
        assertThat(contar(
                        "SELECT count(*) FROM garantia.cobertura_incumplimiento WHERE obligacion_id = ?",
                        c.obligacion()))
                .isZero();
    }
}

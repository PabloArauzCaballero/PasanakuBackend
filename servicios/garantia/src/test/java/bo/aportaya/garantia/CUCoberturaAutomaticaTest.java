package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaDeclaracion;
import bo.aportaya.garantia.aplicacion.CoberturaAutomatica;
import bo.aportaya.garantia.aplicacion.CoberturaAutomatica.CuotaImpaga;
import bo.aportaya.garantia.aplicacion.CoberturaAutomatica.Resultado;
import bo.aportaya.garantia.aplicacion.RecuperacionDeLaDeudaConElFondo;
import bo.aportaya.garantia.infraestructura.CoberturaRepositorio;
import bo.aportaya.garantia.infraestructura.DeudaRepositorio;
import bo.aportaya.garantia.infraestructura.FondoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeDominio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.math.BigDecimal;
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
class CUCoberturaAutomaticaTest extends BaseDeGarantia {

    private static final int DIAS_PARA_EXIGIR = 30;
    private static final int ANIOS_PRESCRIPCION = 5;

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private record Caso(
            UUID usuario, UUID participante, UUID grupo, UUID periodo, UUID obligacion, UUID registro, UUID fondo) {}

    private CoberturaAutomatica servicio() {
        return new CoberturaAutomatica(
                new Datos(dsl),
                new FondoRepositorio(),
                new CoberturaRepositorio(),
                new Outbox("garantia"),
                Reloj.delSistema(),
                DIAS_PARA_EXIGIR,
                ANIOS_PRESCRIPCION);
    }

    private RecuperacionDeLaDeudaConElFondo recuperacion() {
        return new RecuperacionDeLaDeudaConElFondo(
                new Datos(dsl),
                new DeudaRepositorio(),
                new FondoRepositorio(),
                new Outbox("garantia"),
                Reloj.delSistema());
    }

    private Caso caso(String saldoDelFondo) {
        UUID usuario = fixtura.usuario();
        var e = fixtura.escenario(usuario);
        UUID politica = fixtura.politica(e.grupoId(), "100.00", "50000.00", "50000.00", 3, "100000.00", 15);
        UUID fondo = fixtura.fondo(e.grupoId(), politica, saldoDelFondo);
        fixtura.aportarAlFondo(fondo, e.participanteId(), saldoDelFondo, saldoDelFondo);
        var registro = transaccion.execute(t -> expedienteCU.declarar(
                new EntradaDeclaracion(
                        "EXP-" + UUID.randomUUID().toString().substring(0, 8),
                        usuario,
                        e.participanteId(),
                        e.grupoId(),
                        e.periodoId(),
                        e.cupoId(),
                        e.obligacionId(),
                        "APORTE_IMPAGO",
                        "GRAVE",
                        "AUTOMATICO_VENCIMIENTO",
                        Dinero.de("500.00", Moneda.BOB),
                        30,
                        true,
                        "LOG_SISTEMA",
                        "Vencido y sin pago",
                        null,
                        null),
                contextoDe(fixtura.usuario())));
        return new Caso(
                usuario,
                e.participanteId(),
                e.grupoId(),
                e.periodoId(),
                e.obligacionId(),
                registro.expedienteId(),
                fondo);
    }

    private CuotaImpaga cuota(Caso c, String monto, int diasDesdeElFinDeGracia) {
        return new CuotaImpaga(
                c.grupo(),
                c.registro(),
                c.obligacion(),
                c.periodo(),
                c.participante(),
                c.usuario(),
                Dinero.de(monto, Moneda.BOB),
                Reloj.delSistema().hoy().minusDays(diasDesdeElFinDeGracia),
                UUID.randomUUID());
    }

    private Resultado cubrir(CuotaImpaga q) {
        return transaccion.execute(t -> servicio().cubrir(q));
    }

    private Dinero deudaViva(Caso c) {
        return transaccion.execute(
                t -> recuperacion().deudaConElFondo(c.participante(), Moneda.BOB, UUID.randomUUID()));
    }

    /** Un pago real de la obligacion del caso: el abono lo referencia por clave foranea. */
    private UUID pago(Caso c, String monto) {
        UUID id = UUID.randomUUID();
        dsl.execute(
                """
                INSERT INTO aportes.pago (id, obligacion_id, clave_idempotencia, monto, moneda, canal, estado,
                                          fecha_hora_pago, referencia_proveedor)
                VALUES (?, ?, ?, ?, 'BOB', 'QR_INTEROPERABLE', 'ACREDITADO', now(), ?)
                """,
                id,
                c.obligacion(),
                "fixtura-" + id,
                new BigDecimal(monto),
                "ref-" + id);
        return id;
    }

    private BigDecimal saldo(Caso c) {
        return (BigDecimal) dsl.fetchOne("SELECT saldo_disponible FROM garantia.fondo_garantia WHERE id = ?", c.fondo())
                .get(0);
    }

    private int movimientos(Caso c) {
        return contar(
                "SELECT count(*) FROM garantia.movimiento_fondo WHERE fondo_id = ? AND tipo = 'COBERTURA_APLICADA'",
                c.fondo());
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
        String payload = (String) dsl.fetchOne(
                        "SELECT payload::text FROM garantia.evento_dominio WHERE tipo = 'garantia.cobertura_aplicada' AND agregado_id = (SELECT id FROM garantia.cobertura_incumplimiento WHERE obligacion_id = ?)",
                        c.obligacion())
                .get(0);
        assertThat(payload).contains("FONDO_DEL_GRUPO", "POZO_DEL_GRUPO", "CUENTA_POR_COBRAR_AL_MOROSO");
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
        dsl.execute("UPDATE garantia.fondo_garantia SET saldo_disponible = 900.00 WHERE id = ?", c.fondo());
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

    @Test
    @DisplayName(
            "subrogacion · lo que paga el moroso se imputa primero a la deuda con el fondo; el excedente va a la cuota; el mismo pago dos veces no abona dos veces")
    void imputacionDelPago() {
        var c = caso("1000.00");
        cubrir(cuota(c, "500.00", 1));
        UUID pago = pago(c, "200.00");
        var rec = recuperacion();

        // Correcto/limite: pago 200 menor que la deuda 500 → todo a la deuda, nada a la cuota.
        var r1 = transaccion.execute(
                t -> rec.imputar(c.participante(), pago, Dinero.de("200.00", Moneda.BOB), UUID.randomUUID()));
        assertThat(r1.aplicadoALaDeuda()).isEqualTo(Dinero.de("200.00", Moneda.BOB));
        assertThat(r1.aLaCuota().esCero()).isTrue();
        assertThat(saldo(c)).isEqualByComparingTo("700.00");
        // Idempotencia: el mismo pago otra vez no abona nada.
        var otra = transaccion.execute(
                t -> rec.imputar(c.participante(), pago, Dinero.de("200.00", Moneda.BOB), UUID.randomUUID()));
        assertThat(otra.duplicado()).isTrue();
        assertThat(otra.aplicadoALaDeuda().esCero()).isTrue();
        assertThat(saldo(c)).isEqualByComparingTo("700.00");
        assertThat(contar(
                        "SELECT count(*) FROM garantia.abono_recuperacion a JOIN garantia.deuda_participante d ON d.id = a.deuda_id WHERE d.registro_id = ?",
                        c.registro()))
                .isEqualTo(1);

        // Limite: pago mayor que lo que queda (300): paga la deuda entera y el excedente 50 va a la cuota.
        var r2 = transaccion.execute(t ->
                rec.imputar(c.participante(), pago(c, "350.00"), Dinero.de("350.00", Moneda.BOB), UUID.randomUUID()));
        assertThat(r2.aplicadoALaDeuda()).isEqualTo(Dinero.de("300.00", Moneda.BOB));
        assertThat(r2.aLaCuota()).isEqualTo(Dinero.de("50.00", Moneda.BOB));
        assertThat(saldo(c)).isEqualByComparingTo("1000.00");
        assertThat(contar(
                        "SELECT count(*) FROM garantia.deuda_participante WHERE registro_id = ? AND estado = 'PAGADA' AND saldo_actual = 0",
                        c.registro()))
                .isEqualTo(1);
        assertThat(deudaViva(c).esCero()).isTrue();

        // Sin deuda viva: todo el pago va a la cuota (nunca queda dinero sin aplicar).
        var r3 = transaccion.execute(t ->
                rec.imputar(c.participante(), pago(c, "80.00"), Dinero.de("80.00", Moneda.BOB), UUID.randomUUID()));
        assertThat(r3.aplicadoALaDeuda().esCero()).isTrue();
        assertThat(r3.aLaCuota()).isEqualTo(Dinero.de("80.00", Moneda.BOB));
    }

    @Test
    @DisplayName(
            "recargo · el fondo recupera solo el capital: pagando 500.00 + 6.25 de recargo el fondo sube 500.00, el recargo no es suyo, y repetir el pago del recargo no abona dos veces")
    void elRecargoNoEsDelFondo() {
        var c = caso("1000.00");
        cubrir(cuota(c, "500.00", 1));
        dsl.execute(
                "UPDATE garantia.deuda_participante SET recargos_acumulados = 6.25, saldo_actual = saldo_actual + 6.25 WHERE registro_id = ?",
                c.registro());
        var rec = recuperacion();

        var capital = transaccion.execute(t ->
                rec.imputar(c.participante(), pago(c, "500.00"), Dinero.de("500.00", Moneda.BOB), UUID.randomUUID()));
        assertThat(capital.aplicadoALaDeuda()).isEqualTo(Dinero.de("500.00", Moneda.BOB));
        assertThat(saldo(c)).isEqualByComparingTo("1000.00");

        UUID pagoRecargo = pago(c, "10.00");
        var recargo = transaccion.execute(
                t -> rec.imputar(c.participante(), pagoRecargo, Dinero.de("10.00", Moneda.BOB), UUID.randomUUID()));
        assertThat(recargo.aplicadoALaDeuda()).isEqualTo(Dinero.de("6.25", Moneda.BOB));
        assertThat(recargo.aLaCuota()).isEqualTo(Dinero.de("3.75", Moneda.BOB));
        // El fondo no recibe el recargo: sigue en 1000.00.
        assertThat(saldo(c)).isEqualByComparingTo("1000.00");
        assertThat(contar(
                        "SELECT count(*) FROM garantia.abono_recuperacion a JOIN garantia.deuda_participante d ON d.id = a.deuda_id WHERE d.registro_id = ? AND a.aplicado_a_recargos = 6.25 AND a.aplicado_a_capital = 0",
                        c.registro()))
                .isEqualTo(1);
        // El mismo pago otra vez: duplicado, nada se abona.
        var otra = transaccion.execute(
                t -> rec.imputar(c.participante(), pagoRecargo, Dinero.de("10.00", Moneda.BOB), UUID.randomUUID()));
        assertThat(otra.duplicado() || otra.aplicadoALaDeuda().esCero()).isTrue();
        assertThat(contar(
                        "SELECT count(*) FROM garantia.abono_recuperacion a JOIN garantia.deuda_participante d ON d.id = a.deuda_id WHERE d.registro_id = ?",
                        c.registro()))
                .isEqualTo(2);
    }
}

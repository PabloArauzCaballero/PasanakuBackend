package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.CU12TransferirSaldo;
import bo.aportaya.nucleofinanciero.aplicacion.CU12TransferirSaldo.EntradaTransferencia;
import bo.aportaya.nucleofinanciero.aplicacion.CU13RetenerSaldo.EntradaRetencion;
import bo.aportaya.nucleofinanciero.aplicacion.CU14ReversarTransaccion.EntradaReverso;
import bo.aportaya.nucleofinanciero.aplicacion.CU40EvaluarLimites;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera;
import bo.aportaya.nucleofinanciero.infraestructura.LimiteRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.TransferenciaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Condicion 119 · el dia y el mes de los topes cambian a la medianoche de La Paz, no a las 20:00. Con transferencias. */
class CU40HoraDeLaPazTest extends BaseDeBilletera {

    private static final LocalDate ULTIMO =
            Reloj.delSistema().hoy().withDayOfMonth(1).plusMonths(1).minusDays(1);
    private static final LocalDate PRIMERO = ULTIMO.plusDays(1);

    private Instant ahora;
    private UUID ana;
    private UUID deAna;
    private UUID deBeto;
    private CU12TransferirSaldo transferencias;

    @BeforeEach
    void topes() {
        fixtura.limite("TRANSFERENCIA", "ESTANDAR", "DIA", new BigDecimal("1000.00"), null);
        fixtura.limite("TRANSFERENCIA", "ESTANDAR", "MES", new BigDecimal("2500.00"), null);
        ana = fixtura.usuario();
        deAna = fixtura.billetera(ana, "ESTANDAR", new BigDecimal("9000.00"));
        deBeto = fixtura.billetera(fixtura.usuario(), "ESTANDAR", BigDecimal.ZERO);
        Reloj reloj = () -> ahora;
        transferencias = new CU12TransferirSaldo(
                new Datos(dsl),
                new CuentaBilleteraRepositorio(),
                new TransferenciaRepositorio(),
                new LibroDeBilletera(),
                new CU40EvaluarLimites(
                        new Datos(dsl),
                        new CuentaBilleteraRepositorio(),
                        new LimiteRepositorio(),
                        new Outbox("nucleo_financiero"),
                        reloj),
                new Outbox("nucleo_financiero"),
                reloj,
                FixturaDeEspejo.actual().transferencia());
    }

    @AfterEach
    void limpiar() {
        fixtura.limpiarBilleteras();
    }

    private void alas(LocalDate dia, String hora) {
        ahora = dia.atTime(LocalTime.parse(hora)).atZone(Reloj.ZONA).toInstant();
    }

    private UUID transferir(String monto) {
        return transaccion
                .execute(t -> transferencias.ejecutar(
                        new EntradaTransferencia(
                                UUID.randomUUID().toString(),
                                deAna,
                                deBeto,
                                EscenarioDeRetiro.bob(monto),
                                "Sintetica",
                                Optional.empty(),
                                Optional.empty()),
                        contextoDe(ana)))
                .transaccionId();
    }

    private void noEntra(String monto) {
        assertThatThrownBy(() -> transferir(monto))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(
                        e -> assertThat(((ErrorDeNegocio) e).codigo().valor()).isEqualTo("AP-CU40-02"));
    }

    @Test
    @DisplayName("rechaza · 19:59, 20:01 y 23:59 son el mismo dia; a las 00:01 empieza otro")
    void elDia() {
        alas(ULTIMO, "19:59");
        transferir("600.00");
        alas(ULTIMO, "20:01");
        noEntra("400.01");
        transferir("300.00");
        alas(ULTIMO, "23:59");
        noEntra("100.01");
        transferir("100.00");
        alas(PRIMERO, "00:01");
        transferir("1000.00");
        noEntra("0.01");
    }

    @Test
    @DisplayName("rechaza · el mes termina a las 24:00 de La Paz del ultimo dia")
    void elMes() {
        alas(ULTIMO.minusDays(2), "10:00");
        transferir("1000.00");
        alas(ULTIMO.minusDays(1), "10:00");
        transferir("1000.00");
        alas(ULTIMO, "20:01");
        noEntra("500.01");
        alas(ULTIMO, "23:59:59.999999");
        transferir("500.00");
        alas(PRIMERO, "00:00");
        transferir("1000.00");
    }

    @Test
    @DisplayName("rechaza · cambiar de nivel y volver no regala cupo: el dia suma lo movido en los dos niveles")
    void idaYVueltaDeNivel() {
        fixtura.limite("TRANSFERENCIA", "REFORZADA", "DIA", new BigDecimal("1000.00"), null);
        fixtura.limite("TRANSFERENCIA", "REFORZADA", "MES", new BigDecimal("2500.00"), null);
        alas(ULTIMO, "10:00");
        transferir("700.00");
        nivel("REFORZADA");
        noEntra("300.01");
        transferir("200.00");
        nivel("ESTANDAR");
        noEntra("100.01");
        transferir("100.00");
        noEntra("0.01");
    }

    @Test
    @DisplayName("compensa · una transferencia reversada deja de ocupar el cupo de su dia")
    void loReversadoNoCuenta() {
        alas(Reloj.delSistema().hoy(), "10:00");
        UUID transferida = transferir("1000.00");
        noEntra("0.01");

        var solicitud = transaccion.execute(t -> reversoCU.solicitar(
                new EntradaReverso(
                        "rev-" + transferida, transferida, "ERROR_OPERATIVO", "Transferencia hecha a otra persona"),
                reversoCU.porComprobar(transferida, contextoDe(fixtura.usuario())),
                contextoDe(fixtura.usuario())));
        transaccion.execute(t -> reversoCU.autorizar(
                solicitud.solicitudId(),
                reversoCU.porComprobar(transferida, contextoDe(fixtura.usuario())),
                contextoDe(fixtura.usuario())));

        transferir("1000.00");
        noEntra("0.01");
    }

    private void nivel(String cual) {
        dslFixtura.execute(
                "UPDATE nucleo_financiero.cuenta_billetera SET nivel_debida_diligencia = ? WHERE id = ?", cual, deAna);
    }

    @Test
    @DisplayName("cuadre · el dia del cambio: lo ya movido con las ventanas en UTC no se pierde ni se cuenta dos veces")
    void elDiaDelCambio() {
        // Lo que dejo la version anterior: la noche del dia previo (para ella, ya «hoy») y la tarde de hoy, en una
        // misma fila UTC.
        LocalDate hoy = ULTIMO.minusDays(1);
        alas(hoy.minusDays(1), "21:00");
        transferir("700.00");
        alas(hoy, "10:00");
        transferir("200.00");
        dslFixtura.execute("DELETE FROM nucleo_financiero.consumo_limite WHERE cuenta_billetera_id = ?", deAna);
        filaDeAntes("DIA", hoy, "900.00", 2);

        alas(hoy, "21:00");
        noEntra("800.01");
        transferir("800.00");
        noEntra("0.01");

        alas(ULTIMO, "09:00");
        noEntra("800.01");
        transferir("800.00");
    }

    @Test
    @DisplayName(
            "cuadre · al abrir la ventana cuenta el pago a un negocio por QR; una compra de la tienda, que no usa ese tope, no")
    void queCuentaDelLibro() {
        alas(ULTIMO, "10:00");
        UUID compra = transaccion
                .execute(t -> retencionCU.retener(
                        new EntradaRetencion(
                                deAna,
                                EscenarioDeRetiro.bob("50.00"),
                                "COMPRA_A_ALIADO",
                                Optional.empty(),
                                Optional.of("COMPRA_A_ALIADO"),
                                Optional.of(UUID.randomUUID()),
                                Optional.of(OffsetDateTime.now(ZoneOffset.UTC).plusDays(7)),
                                Optional.empty()),
                        "ret-" + UUID.randomUUID(),
                        contextoDe(ana)))
                .retencionId();
        enElLibro(compra, "150.00");
        enElLibro(UUID.randomUUID(), "300.00");

        noEntra("700.01");
        transferir("700.00");
    }

    private void enElLibro(UUID origen, String monto) {
        var importe = EscenarioDeRetiro.bob(monto);
        transaccion.execute(t -> new Datos(dsl)
                .conContexto(
                        contextoDe(ana),
                        d -> Datos.comoSistema(d, () -> new LibroDeBilletera()
                                .registrar(
                                        d,
                                        "COMPRA_A_ALIADO",
                                        "COMPRA_A_ALIADO",
                                        origen,
                                        "APP",
                                        importe,
                                        UUID.randomUUID().toString(),
                                        Optional.empty(),
                                        List.of(
                                                LibroDeBilletera.Pata.debito(deAna, importe, "Sintetico"),
                                                LibroDeBilletera.Pata.credito(deBeto, importe, "Sintetico")),
                                        ahora.atOffset(ZoneOffset.UTC)))));
    }

    private void filaDeAntes(String ventana, LocalDate dia, String monto, int cantidad) {
        OffsetDateTime inicio = dia.atStartOfDay().atOffset(ZoneOffset.UTC);
        dslFixtura.execute(
                """
                INSERT INTO nucleo_financiero.consumo_limite
                    (id, cuenta_billetera_id, limite_id, ventana_inicio, ventana_fin, monto_acumulado, cantidad_acumulada,
                     actualizado_en)
                SELECT gen_random_uuid(), ?, id, ?::timestamptz, ?::timestamptz, ?, ?, now()
                  FROM catalogo.limite_operativo_billetera WHERE concepto = 'TRANSFERENCIA' AND ventana = ?
                """,
                deAna,
                inicio,
                inicio.plusDays(1).minusNanos(1000),
                new BigDecimal(monto),
                cantidad,
                ventana);
    }
}

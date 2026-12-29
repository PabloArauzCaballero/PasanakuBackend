package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.CU24RegistrarAsiento;
import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeReembolsos;
import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeReembolsos.Resultado;
import bo.aportaya.nucleofinanciero.aplicacion.ReembolsoEjecutado;
import bo.aportaya.nucleofinanciero.infraestructura.AsientoRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaBilleteraRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.CuentaContableRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.LibroDeBilletera.Pata;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H1.S2.M2 · {@code aportes.reembolso_ejecutado} devuelve el dinero a la billetera del participante y deja su
 * contra-asiento: el inverso del asiento del aporte, cuenta por cuenta, por el importe reembolsado. El productor
 * (aportes) es un doble de CONTRATO: el evento se arma con los campos de {@code CU19ReembolsarPago.aprobar}. Datos sinteticos.
 */
class CUConsumoDeReembolsosTest extends BaseDeAportes {

    private static ConsumoDeReembolsos reembolsos;

    @BeforeAll
    static void armarConsumoDeReembolsos() {
        reembolsos = new ConsumoDeReembolsos(
                new Datos(dsl),
                new CuentaBilleteraRepositorio(),
                libroReal,
                new bo.aportaya.nucleofinanciero.infraestructura.AporteAplicadoRepositorio(),
                new CU24RegistrarAsiento(
                        new CuentaContableRepositorio(),
                        new AsientoRepositorio(),
                        new Outbox("nucleo_financiero"),
                        Reloj.delSistema()),
                new AsientoRepositorio(),
                new CuentaContableRepositorio(),
                ReversosDePrueba.destinoDelReembolso(),
                new Outbox("nucleo_financiero"),
                Reloj.delSistema());
    }

    private ReembolsoEjecutado reembolso(bo.aportaya.nucleofinanciero.aplicacion.AporteCobrado cobro, String monto) {
        return new ReembolsoEjecutado(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                cobro.pagoId(),
                cobro.obligacionId(),
                cobro.grupoId(),
                Dinero.de(monto, Moneda.BOB),
                cobro.canal());
    }

    private ConsumoDeReembolsos.Salida reembolsar(ReembolsoEjecutado r) {
        return transaccion.execute(t -> reembolsos.procesar(r));
    }

    /** Debe menos haber de los asientos dados: el cuadre de ESTE escenario, no el de una base que otras pruebas comparten. */
    private BigDecimal cuadre(UUID aporte, UUID contraAsiento) {
        return (BigDecimal) dsl.fetchOne(
                        "SELECT COALESCE(SUM(debe) - SUM(haber), 0) FROM nucleo_financiero.movimiento_contable WHERE asiento_id IN (?, ?)",
                        aporte,
                        contraAsiento)
                .get(0);
    }

    @Test
    @DisplayName(
            "Correcto + duplicado + reversa: aporte 500, reembolso 200 -> billetera 700, grupo 300, contra-asiento D grupos / H usuarios 200, y entregado dos veces no duplica")
    void elReembolsoVuelveALaBilletera() {
        var a = aporte("1000.00");
        var cobro = cobrado(a, "500.00");
        var aporteAplicado = procesar(cobro);
        BigDecimal usuariosAntes = saldoDelMayor(MAPEO.get("SALDO_USUARIOS.BOB"));
        BigDecimal gruposAntes = saldoDelMayor(MAPEO.get("SALDO_GRUPOS.BOB"));
        var e = reembolso(cobro, "200.00");

        var primera = reembolsar(e);
        var segunda = reembolsar(e);
        var otroEventoMismoReembolso = new ReembolsoEjecutado(
                UUID.randomUUID(),
                e.correlationId(),
                e.reembolsoId(),
                e.pagoId(),
                e.obligacionId(),
                e.grupoId(),
                e.monto(),
                e.canal());
        var tercera = reembolsar(otroEventoMismoReembolso);

        assertThat(primera.resultado()).isEqualTo(Resultado.APLICADO);
        assertThat(segunda.resultado()).isEqualTo(Resultado.DUPLICADO);
        assertThat(tercera.resultado()).isEqualTo(Resultado.YA_APLICADO);
        // Cada reintento de lo ya pagado repite la confirmacion (quien lo manda no se entero), sin mover nada.
        assertThat(contar(
                        """
                        SELECT count(*) FROM nucleo_financiero.evento_dominio
                         WHERE agregado_id = ? AND tipo = 'nucleo_financiero.reembolso_aplicado'
                        """,
                        e.reembolsoId()))
                .isEqualTo(3);
        // El LIBRO de billeteras (la cache no cuenta).
        assertThat(saldoDelLibro(a.billetera())).isEqualByComparingTo("700.00");
        assertThat(saldoDelLibro(a.billeteraDelGrupo())).isEqualByComparingTo("300.00");
        // El MAYOR: la cuenta de usuarios sube 200 (se les debe mas) y la de grupos baja 200.
        assertThat(saldoDelMayor(MAPEO.get("SALDO_USUARIOS.BOB")).subtract(usuariosAntes))
                .isEqualByComparingTo("200.00");
        assertThat(saldoDelMayor(MAPEO.get("SALDO_GRUPOS.BOB")).subtract(gruposAntes))
                .isEqualByComparingTo("-200.00");
        var partidas = dsl.fetch(
                """
                SELECT c.codigo, m.debe, m.haber FROM nucleo_financiero.movimiento_contable m
                  JOIN nucleo_financiero.cuenta_contable c ON c.id = m.cuenta_id WHERE m.asiento_id = ? ORDER BY m.debe DESC
                """,
                primera.asientoId().orElseThrow());
        assertThat(partidas).hasSize(2);
        assertThat(partidas.get(0).get(0)).isEqualTo(MAPEO.get("SALDO_GRUPOS.BOB"));
        assertThat((BigDecimal) partidas.get(0).get(1)).isEqualByComparingTo("200.00");
        assertThat(partidas.get(1).get(0)).isEqualTo(MAPEO.get("SALDO_USUARIOS.BOB"));
        assertThat((BigDecimal) partidas.get(1).get(2)).isEqualByComparingTo("200.00");
        // Una sola transaccion DEVOLUCION y un solo asiento por el reembolso, enlazados.
        assertThat(contar(
                        "SELECT count(*) FROM nucleo_financiero.transaccion_billetera WHERE tipo = 'DEVOLUCION' AND origen_id = ?",
                        e.reembolsoId()))
                .isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*) FROM nucleo_financiero.transaccion_billetera WHERE id = ? AND asiento_contable_id = ?",
                        primera.transaccionId().orElseThrow(),
                        primera.asientoId().orElseThrow()))
                .isEqualTo(1);
        // El cuadre desde el mayor: el asiento del aporte y su contra-asiento suman debe = haber.
        assertThat(cuadre(
                        aporteAplicado.asientoId().orElseThrow(),
                        primera.asientoId().orElseThrow()))
                .isEqualByComparingTo("0");
        System.out.println(
                "REEMBOLSO | aporte 500 -> reembolso 200 | libro usuario=700.00 grupo=300.00 | contra-asiento D grupos 200 / H usuarios 200"
                        + " | entregado 3 veces -> transacciones DEVOLUCION="
                        + contar(
                                "SELECT count(*) FROM nucleo_financiero.transaccion_billetera WHERE tipo = 'DEVOLUCION' AND origen_id = ?",
                                e.reembolsoId())
                        + " | debe-haber de aporte + contra-asiento="
                        + cuadre(
                                aporteAplicado.asientoId().orElseThrow(),
                                primera.asientoId().orElseThrow()));
    }

    @Test
    @DisplayName(
            "Limite: reembolsar el aporte entero en dos partes deja el grupo en 0 y la billetera como al inicio; un canal que no conocemos se marca y no mueve nada")
    void bordes() {
        var a = aporte("1000.00");
        var cobro = cobrado(a, "500.00");
        procesar(cobro);

        assertThat(reembolsar(reembolso(cobro, "300.00")).resultado()).isEqualTo(Resultado.APLICADO);
        assertThat(reembolsar(reembolso(cobro, "200.00")).resultado()).isEqualTo(Resultado.APLICADO);
        assertThat(saldoDelLibro(a.billetera())).isEqualByComparingTo("1000.00");
        assertThat(saldoDelLibro(a.billeteraDelGrupo())).isEqualByComparingTo("0.00");

        var otro = aporte("100.00");
        var cobroAjeno = cobrado(otro, "50.00", "BOB", "TRANSFERENCIA_BANCARIA");
        var ajeno = reembolso(cobroAjeno, "50.00");
        var s = reembolsar(ajeno);
        assertThat(s.resultado()).isEqualTo(Resultado.CANAL_SIN_BILLETERA);
        assertThat(marcas(ajeno.eventoId())).isEqualTo(1);
        assertThat(saldoDelLibro(otro.billetera())).isEqualByComparingTo("100.00");
    }

    @Test
    @DisplayName(
            "Cuota pagada por QR: la plata vuelve al saldo de la persona, D grupos / H usuarios, una vez, y la custodia no se mueve")
    void laCuotaPorQrVuelveAlSaldo() {
        var a = aporte("0.00");
        var cobro = cobrado(a, "500.00", "BOB", "QR_INTEROPERABLE");
        procesar(cobro);
        BigDecimal custodia = saldoDelLibro(puente);
        BigDecimal usuarios = saldoDelMayor(MAPEO.get("SALDO_USUARIOS.BOB"));
        BigDecimal grupos = saldoDelMayor(MAPEO.get("SALDO_GRUPOS.BOB"));
        var e = reembolso(cobro, "500.00");

        var primera = reembolsar(e);
        assertThat(reembolsar(e).resultado()).isEqualTo(Resultado.DUPLICADO);

        assertThat(primera.resultado()).isEqualTo(Resultado.APLICADO);
        assertThat(saldoDelLibro(a.billetera())).isEqualByComparingTo("500.00");
        assertThat(saldoDelLibro(a.billeteraDelGrupo())).isEqualByComparingTo("0.00");
        assertThat(saldoDelLibro(puente)).isEqualByComparingTo(custodia);
        assertThat(saldoDelMayor(MAPEO.get("SALDO_USUARIOS.BOB")).subtract(usuarios))
                .isEqualByComparingTo("500.00");
        assertThat(saldoDelMayor(MAPEO.get("SALDO_GRUPOS.BOB")).subtract(grupos))
                .isEqualByComparingTo("-500.00");
        assertThat(contar(
                        "SELECT count(*) FROM nucleo_financiero.movimiento_contable WHERE asiento_id = ? AND (debe = 500 OR haber = 500)",
                        primera.asientoId().orElseThrow()))
                .isEqualTo(2);
    }

    @Test
    @DisplayName("Cuota por QR que todavia no se aplico: se rechaza sin marcar, y el reintento la devuelve")
    void porQrAntesQueElCobro() {
        var a = aporte("0.00");
        var cobro = cobrado(a, "80.00", "BOB", "QR_INTEROPERABLE");
        var e = reembolso(cobro, "80.00");
        assertThat(codigo(org.assertj.core.api.Assertions.catchThrowable(() -> reembolsar(e))))
                .isEqualTo("AP-CU24-06");
        assertThat(marcas(e.eventoId())).isZero();
        procesar(cobro);
        assertThat(reembolsar(e).resultado()).isEqualTo(Resultado.APLICADO);
        assertThat(saldoDelLibro(a.billetera())).isEqualByComparingTo("80.00");
    }

    @Test
    @DisplayName(
            "Invalido: mas que el aporte, importe cero, aporte aun no aplicado o grupo sin saldo se rechazan sin escribir ni marcar")
    void invalidos() {
        var a = aporte("1000.00");
        var cobro = cobrado(a, "500.00");
        procesar(cobro);

        var demas = reembolso(cobro, "500.01");
        assertThatThrownBy(() -> reembolsar(demas))
                .satisfies(x -> assertThat(codigo(x)).isEqualTo("AP-CU24-05"));
        var cero = reembolso(cobro, "0.00");
        assertThatThrownBy(() -> reembolsar(cero))
                .satisfies(x -> assertThat(codigo(x)).isEqualTo("AP-CU24-07"));

        var sinAporte = reembolso(cobrado(aporte("10.00"), "5.00"), "5.00"); // el cobro nunca se proceso
        assertThatThrownBy(() -> reembolsar(sinAporte))
                .satisfies(x -> assertThat(codigo(x)).isEqualTo("AP-CU24-06"));

        // El grupo ya no tiene el dinero: se mueve su saldo a otra cuenta por el libro y el reembolso espera.
        var b = aporte("1000.00");
        var cobroB = cobrado(b, "500.00");
        procesar(cobroB);
        UUID otraCuenta = fixtura.billetera(fixtura.usuario(), "ESTANDAR", new BigDecimal("0.00"));
        transaccion.executeWithoutResult(t -> libroReal.registrar(
                dsl,
                "AJUSTE_OPERATIVO",
                "AJUSTE",
                UUID.randomUUID(),
                "API",
                Dinero.de("500.00", Moneda.BOB),
                "vaciar-" + UUID.randomUUID(),
                Optional.empty(),
                List.of(
                        Pata.debito(b.billeteraDelGrupo(), Dinero.de("500.00", Moneda.BOB), "prueba"),
                        Pata.credito(otraCuenta, Dinero.de("500.00", Moneda.BOB), "prueba")),
                OffsetDateTime.now()));
        var sinSaldo = reembolso(cobroB, "100.00");
        assertThatThrownBy(() -> reembolsar(sinSaldo))
                .satisfies(x -> assertThat(codigo(x)).isEqualTo("AP-CU12-01"));

        for (var r : List.of(demas, cero, sinAporte, sinSaldo)) {
            assertThat(marcas(r.eventoId())).isZero();
            assertThat(contar(
                            "SELECT count(*) FROM nucleo_financiero.transaccion_billetera WHERE tipo = 'DEVOLUCION' AND origen_id = ?",
                            r.reembolsoId()))
                    .isZero();
        }
    }
}

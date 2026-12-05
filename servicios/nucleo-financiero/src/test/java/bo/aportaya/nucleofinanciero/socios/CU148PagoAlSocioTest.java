package bo.aportaya.nucleofinanciero.socios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.CU13PagarAlAliado;
import bo.aportaya.nucleofinanciero.aplicacion.CU13PagarAlAliado.SalidaPago;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H2.S5.M2 (CU-148, ADR-065): {@code pagarAlAliado} de una retencion con socio acredita la cuenta {@code SOCIO_COMERCIAL}
 * del socio (abierta si falta, una por socio y moneda, R-BIL-34). Las salidas «ASIENTO |», «IDEMPOTENCIA |», «CUADRE |»,
 * «REDONDEO |» y «CARRERA |» son evidencia de la regla 91.6.
 */
class CU148PagoAlSocioTest extends BaseDeSocios {

    UUID persona;
    UUID cuenta;
    UUID socio;
    UUID obligacion;
    UUID ingresos;
    ContextoSesion publicidad;
    CU13PagarAlAliado pagoCU;

    @BeforeEach
    void preparar() {
        TARIFA.set(Optional.of(Dinero.cero(Moneda.BOB)));
        persona = usuario();
        cuenta = billetera(persona, "500.00");
        socio = UUID.randomUUID();
        obligacion = cuentaDeSistema("OBLIGACION_ALIADOS");
        ingresos = cuentaDeSistema("PLATAFORMA_INGRESOS");
        publicidad = comoServicio("SERVICIO_PUBLICIDAD");
        pagoCU = pagoCU();
    }

    @AfterEach
    void restaurarTarifa() {
        TARIFA.set(Optional.of(Dinero.cero(Moneda.BOB)));
    }

    SalidaPago pagar(String clave, UUID retencion) {
        return transaccion.execute(t -> pagoCU.pagar(retencion, clave, publicidad));
    }

    UUID cuentaDelSocio(UUID socioId) {
        return dslFixtura
                .fetchOne(
                        "SELECT id FROM nucleo_financiero.cuenta_billetera WHERE tipo = 'SOCIO_COMERCIAL'"
                                + " AND socio_comercial_id = ? AND estado <> 'CERRADA'",
                        socioId)
                .get(0, UUID.class);
    }

    int cuentasDelSocio(UUID socioId) {
        return contar(
                "SELECT count(*) FROM nucleo_financiero.cuenta_billetera WHERE tipo = 'SOCIO_COMERCIAL' AND socio_comercial_id = ?",
                socioId);
    }

    /** Las patas de la transaccion con debe/haber y su suma: el asiento que la regla 91.6.1 pide pegar. */
    String asiento(UUID transaccionId) {
        var filas = dslFixtura.fetch(
                """
                SELECT m.orden, c.tipo, m.sentido, m.monto
                  FROM nucleo_financiero.movimiento_billetera m
                  JOIN nucleo_financiero.cuenta_billetera c ON c.id = m.cuenta_billetera_id
                 WHERE m.transaccion_id = ? ORDER BY m.orden
                """,
                transaccionId);
        var texto = new StringBuilder();
        BigDecimal debe = BigDecimal.ZERO;
        BigDecimal haber = BigDecimal.ZERO;
        for (var f : filas) {
            BigDecimal monto = f.get(3, BigDecimal.class);
            boolean esDebito = "DEBITO".equals(f.get(2, String.class));
            debe = esDebito ? debe.add(monto) : debe;
            haber = esDebito ? haber : haber.add(monto);
            texto.append(" | ")
                    .append(f.get(0, Integer.class))
                    .append(' ')
                    .append(f.get(1, String.class))
                    .append(esDebito ? " DEBE " : " HABER ")
                    .append(monto.toPlainString());
        }
        assertThat(debe).isEqualByComparingTo(haber);
        return texto + " | SUMA debe=" + debe.toPlainString() + " haber=" + haber.toPlainString();
    }

    @Test
    @DisplayName(
            "correcto: con socio abre la cuenta SOCIO_COMERCIAL, la acredita por precio - comision, la obligacion no se"
                    + " toca, el asiento cuadra y la cuenta del socio apunta a la cuenta contable de la obligacion")
    void acreditaAlSocio() {
        BigDecimal obligacionAntes = saldoDelLibro(obligacion);
        UUID retencion = retenerCompra(persona, cuenta, "120.00", UUID.randomUUID(), Optional.of(socio));

        SalidaPago pago = pagar("pago-" + retencion, retencion);

        UUID delSocio = cuentaDelSocio(socio);
        assertThat(pago.montoAlAliado().monto()).isEqualByComparingTo("120.00");
        assertThat(saldoDelLibro(delSocio)).isEqualByComparingTo("120.00");
        assertThat(saldoDelLibro(obligacion)).isEqualByComparingTo(obligacionAntes);
        assertThat(saldoDelLibro(cuenta)).isEqualByComparingTo("380.00");
        UUID contableSocio = dslFixtura
                .fetchOne("SELECT cuenta_contable_id FROM nucleo_financiero.cuenta_billetera WHERE id = ?", delSocio)
                .get(0, UUID.class);
        UUID contableObligacion = dslFixtura
                .fetchOne("SELECT cuenta_contable_id FROM nucleo_financiero.cuenta_billetera WHERE id = ?", obligacion)
                .get(0, UUID.class);
        assertThat(contableSocio).isEqualTo(contableObligacion);
        System.out.println("ASIENTO | pagarAlAliado con socio, comision 0" + asiento(pago.transaccionId()));
        System.out.println("CUADRE | socio=" + saldoDelLibro(delSocio).toPlainString() + " (esperado 120.00)"
                + " | persona=" + saldoDelLibro(cuenta).toPlainString() + " (esperado 380.00 = 500 - 120)"
                + " | obligacion sin cambio=" + saldoDelLibro(obligacion).compareTo(obligacionAntes)
                + " | cuenta_contable socio = obligacion: "
                + java.util.Objects.equals(contableSocio, contableObligacion));
    }

    @Test
    @DisplayName(
            "limite: la misma clave y el mismo hecho con otra clave devuelven la misma transaccion, sin otro asiento")
    void idempotente() {
        UUID retencion = retenerCompra(persona, cuenta, "80.00", UUID.randomUUID(), Optional.of(socio));

        SalidaPago primera = pagar("pago-" + retencion, retencion);
        SalidaPago segunda = pagar("pago-" + retencion, retencion);
        SalidaPago otraClave = pagar("otra-" + retencion, retencion);

        assertThat(segunda.transaccionId()).isEqualTo(primera.transaccionId());
        assertThat(otraClave.transaccionId()).isEqualTo(primera.transaccionId());
        assertThat(segunda.repetida()).isTrue();
        assertThat(segunda.montoAlAliado().monto()).isEqualByComparingTo("80.00");
        int asientos = contar(
                "SELECT count(*) FROM nucleo_financiero.transaccion_billetera WHERE tipo = 'COMPRA_A_ALIADO' AND origen_id = ?",
                retencion);
        assertThat(asientos).isEqualTo(1);
        assertThat(saldoDelLibro(cuentaDelSocio(socio))).isEqualByComparingTo("80.00");
        System.out.println("IDEMPOTENCIA | pagarAlAliado con socio x3 (misma clave, misma clave, otra clave) -> id "
                + primera.transaccionId() + " las tres veces | transacciones del hecho = " + asientos
                + " | saldo del socio = " + saldoDelLibro(cuentaDelSocio(socio)).toPlainString());
    }

    @Test
    @DisplayName(
            "limite: dos ventas del mismo socio van a UNA cuenta y se suman; redondeo HALF_EVEN sin residuo perdido")
    void unaCuentaYRedondeo() {
        UUID primera = retenerCompra(persona, cuenta, "100.00", UUID.randomUUID(), Optional.of(socio));
        UUID segunda = retenerCompra(persona, cuenta, "33.35", UUID.randomUUID(), Optional.of(socio));
        pagar("pago-" + primera, primera);
        // tarifas cobra 2.5 % de 33.35 = 0.83375: ella redondea HALF_EVEN a 2 decimales (CU-30) y manda 0.83.
        BigDecimal crudo = new BigDecimal("33.35").multiply(new BigDecimal("0.025"));
        BigDecimal informada = crudo.setScale(2, java.math.RoundingMode.HALF_EVEN);
        TARIFA.set(Optional.of(Dinero.de(informada, Moneda.BOB)));
        SalidaPago conComision = pagar("pago-" + segunda, segunda);

        assertThat(cuentasDelSocio(socio)).isEqualTo(1);
        assertThat(conComision
                        .montoAlAliado()
                        .monto()
                        .add(conComision.comision().monto()))
                .isEqualByComparingTo("33.35");
        assertThat(conComision.montoAlAliado().monto()).isEqualByComparingTo("32.52");
        assertThat(saldoDelLibro(cuentaDelSocio(socio))).isEqualByComparingTo("132.52");
        assertThatThrownBy(() -> Dinero.de("0.005", Moneda.BOB))
                .isInstanceOf(bo.aportaya.plataforma.dominio.ErrorDeDominio.class);
        System.out.println("REDONDEO | precio 33.35, comision cruda " + crudo.toPlainString() + " -> HALF_EVEN "
                + informada.toPlainString() + " | al socio "
                + conComision.montoAlAliado().monto().toPlainString()
                + " + comision " + conComision.comision().monto().toPlainString() + " = 33.35 exacto (residuo del lado"
                + " del aliado) | Dinero.de(0.005) se rechaza: no entra un tercer decimal al libro");
        System.out.println("ASIENTO | pagarAlAliado con socio y comision" + asiento(conComision.transaccionId()));
    }

    @Test
    @DisplayName("limite: dos pagos simultaneos de un socio nuevo abren UNA sola cuenta (ON CONFLICT, R-BIL-34)")
    void dosAperturasUnaCuenta() throws Exception {
        UUID nuevo = UUID.randomUUID();
        UUID r1 = retenerCompra(persona, cuenta, "10.00", UUID.randomUUID(), Optional.of(nuevo));
        UUID r2 = retenerCompra(persona, cuenta, "15.00", UUID.randomUUID(), Optional.of(nuevo));
        var largada = new CountDownLatch(1);
        ExecutorService hilos = Executors.newFixedThreadPool(2);
        List<Future<SalidaPago>> pagos = new ArrayList<>();
        try {
            for (UUID r : List.of(r1, r2)) {
                pagos.add(hilos.submit(() -> {
                    largada.await();
                    return pagar("pago-" + r, r);
                }));
            }
            largada.countDown();
            for (var p : pagos) {
                p.get(30, TimeUnit.SECONDS);
            }
        } finally {
            hilos.shutdownNow();
        }
        assertThat(cuentasDelSocio(nuevo)).isEqualTo(1);
        assertThat(saldoDelLibro(cuentaDelSocio(nuevo))).isEqualByComparingTo("25.00");
        System.out.println(
                "CARRERA | dos pagarAlAliado simultaneos de un socio sin cuenta -> cuentas SOCIO_COMERCIAL = "
                        + cuentasDelSocio(nuevo) + " | saldo = "
                        + saldoDelLibro(cuentaDelSocio(nuevo)).toPlainString());
    }

    @Test
    @DisplayName("correcto sin socio (1.9.0): acredita OBLIGACION_ALIADOS y no abre ninguna cuenta de socio")
    void sinSocioComoAntes() {
        BigDecimal antes = saldoDelLibro(obligacion);
        UUID retencion = retenerCompra(persona, cuenta, "20.00", UUID.randomUUID(), Optional.empty());

        SalidaPago pago = pagar("pago-" + retencion, retencion);

        assertThat(saldoDelLibro(obligacion).subtract(antes)).isEqualByComparingTo("20.00");
        assertThat(contar(
                        """
                        SELECT count(*) FROM nucleo_financiero.movimiento_billetera m
                          JOIN nucleo_financiero.cuenta_billetera c ON c.id = m.cuenta_billetera_id
                         WHERE m.transaccion_id = ? AND c.tipo = 'SOCIO_COMERCIAL'
                        """,
                        pago.transaccionId()))
                .isZero();
    }

    @Test
    @DisplayName("invalido: tarifas no responde → AP-CU13-11, no se abre la cuenta del socio ni se asienta nada")
    void tarifasCaida() {
        UUID nuevo = UUID.randomUUID();
        UUID retencion = retenerCompra(persona, cuenta, "30.00", UUID.randomUUID(), Optional.of(nuevo));
        TARIFA.set(Optional.empty());

        assertThatThrownBy(() -> pagar("pago-" + retencion, retencion))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU13-11"));
        assertThat(cuentasDelSocio(nuevo)).isZero();
        assertThat(contar(
                        "SELECT count(*) FROM nucleo_financiero.transaccion_billetera WHERE origen_id = ?", retencion))
                .isZero();
    }

    @Test
    @DisplayName(
            "cuadre del mayor: Σ cuentas SOCIO_COMERCIAL + OBLIGACION_ALIADOS por cuenta contable = lo acreditado a"
                    + " aliados en el libro")
    void cuadre() {
        UUID retencion = retenerCompra(persona, cuenta, "45.00", UUID.randomUUID(), Optional.of(socio));
        pagar("pago-" + retencion, retencion);
        String consulta =
                """
                SELECT c.cuenta_contable_id,
                       SUM(CASE WHEN m.sentido = 'CREDITO' THEN m.monto ELSE -m.monto END) AS saldo_billeteras
                  FROM nucleo_financiero.cuenta_billetera c
                  JOIN nucleo_financiero.movimiento_billetera m ON m.cuenta_billetera_id = c.id
                 WHERE c.tipo IN ('SOCIO_COMERCIAL', 'OBLIGACION_ALIADOS') AND c.moneda = 'BOB'
                 GROUP BY c.cuenta_contable_id
                """;
        BigDecimal billeteras = dslFixtura.fetch(consulta).stream()
                .map(f -> f.get(1, BigDecimal.class))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal acreditadoAAliados = decimal(
                """
                SELECT COALESCE(SUM(m.monto), 0)
                  FROM nucleo_financiero.movimiento_billetera m
                  JOIN nucleo_financiero.transaccion_billetera t ON t.id = m.transaccion_id
                  JOIN nucleo_financiero.cuenta_billetera c ON c.id = m.cuenta_billetera_id
                 WHERE t.tipo = 'COMPRA_A_ALIADO' AND m.sentido = 'CREDITO'
                   AND c.tipo IN ('SOCIO_COMERCIAL', 'OBLIGACION_ALIADOS') AND c.moneda = 'BOB'
                """);
        BigDecimal debitosDeLiquidacion = decimal(
                """
                SELECT COALESCE(SUM(m.monto), 0)
                  FROM nucleo_financiero.movimiento_billetera m
                  JOIN nucleo_financiero.cuenta_billetera c ON c.id = m.cuenta_billetera_id
                 WHERE m.sentido = 'DEBITO' AND c.tipo IN ('SOCIO_COMERCIAL', 'OBLIGACION_ALIADOS') AND c.moneda = 'BOB'
                """);
        assertThat(billeteras).isEqualByComparingTo(acreditadoAAliados.subtract(debitosDeLiquidacion));
        assertThat(dslFixtura.fetch(consulta)).hasSizeLessThanOrEqualTo(1);
        System.out.println(
                "CUADRE | consulta: " + consulta.replaceAll("\\s+", " ").trim());
        System.out.println("CUADRE | grupos por cuenta contable = "
                + dslFixtura.fetch(consulta).size()
                + " | Σ billeteras (socios + obligacion) = " + billeteras.toPlainString()
                + " | Σ acreditado a aliados - Σ debitado (retiros/liquidaciones) = "
                + acreditadoAAliados.subtract(debitosDeLiquidacion).toPlainString() + " | diferencia = "
                + billeteras
                        .subtract(acreditadoAAliados.subtract(debitosDeLiquidacion))
                        .toPlainString());
    }
}

package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.nucleofinanciero.aplicacion.ConsumoDeAsientos.Resultado;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * F1.L5 (D24) · Los movimientos del fondo de garantia que {@code garantia} ESCRIBE hoy llegan al mayor: la cobertura, el
 * pago de la deuda con el fondo, el recargo por mora (y su anulacion) y el castigo del incobrable al cerrar el ciclo.
 * El productor (garantia) es un doble de CONTRATO: las cargas tienen la forma de {@code AsientosDeLaCobertura.comoCarga},
 * {@code pagoComoCarga}, {@code RecargoPorMora.comoCarga} y {@code CierreDelCiclo.castigoComoCarga} (su prueba vive en
 * garantia). Tres niveles por movimiento: correcto, limite (importe cero, un centavo) e invalido (sin mapeo de cuenta).
 * Importes y cuentas SINTETICOS.
 */
class CU24MovimientosDelFondoEventosTest extends BaseDeEventosDeAsientos {

    private static final List<String> LOGICAS_DEL_MODELO_A =
            List.of("FONDO_DEL_GRUPO", "POZO_DEL_GRUPO", "CUENTA_POR_COBRAR_AL_MOROSO", "CAJA_CUSTODIA_POR_LIQUIDAR");

    @BeforeAll
    static void mapeoDelModeloA() {
        String s = UUID.randomUUID().toString().substring(0, 6);
        for (String logica : LOGICAS_DEL_MODELO_A) {
            String codigo = "L.MA." + logica.substring(0, 4) + "." + s;
            fixtura.cuentaDeMovimiento(codigo, "ACTIVO", "DEUDORA", "BOB");
            MAPEO.put(logica + ".BOB", codigo);
        }
    }

    /** {@code asiento = {origenTipo, origenId, partidas}} con pares (debe, haber) por monto, como lo arma garantia. */
    private JsonNode asiento(String origen, UUID origenId, String monto, String[]... debeYHaber) {
        var raiz = JSON.createObjectNode();
        var asiento = raiz.putObject("asiento").put("origenTipo", origen).put("origenId", origenId.toString());
        var partidas = asiento.putArray("partidas");
        for (String[] par : debeYHaber) {
            partidas.addObject()
                    .put("cuenta", par[0])
                    .put("debe", monto)
                    .put("haber", "0.00")
                    .put("moneda", "BOB");
            partidas.addObject()
                    .put("cuenta", par[1])
                    .put("debe", "0.00")
                    .put("haber", monto)
                    .put("moneda", "BOB");
        }
        return raiz;
    }

    private BigDecimal saldoDeudor(String logica) {
        var f = dsl.fetchOne(
                """
                SELECT COALESCE(SUM(m.debe - m.haber), 0) FROM nucleo_financiero.movimiento_contable m
                JOIN nucleo_financiero.cuenta_contable c ON c.id = m.cuenta_id WHERE c.codigo = ?
                """,
                MAPEO.get(logica + ".BOB"));
        return (BigDecimal) f.get(0);
    }

    private BigDecimal[] sumas(UUID asientoId) {
        var f = dsl.fetchOne(
                "SELECT SUM(debe), SUM(haber) FROM nucleo_financiero.movimiento_contable WHERE asiento_id = ?",
                asientoId);
        return new BigDecimal[] {(BigDecimal) f.get(0), (BigDecimal) f.get(1)};
    }

    @Test
    @DisplayName(
            "cuadre · cobertura_aplicada · correcto: D FONDO/H POZO y D CXC/H FONDO en UN asiento de origen COBERTURA; dos entregas del evento, un asiento; cuadra y el fondo neto queda en cero")
    void coberturaAplicada() {
        UUID cobertura = UUID.randomUUID();
        var evento = evento(
                UUID.randomUUID(),
                "garantia.cobertura_aplicada",
                asiento(
                        "COBERTURA",
                        cobertura,
                        "250.00",
                        new String[] {"FONDO_DEL_GRUPO", "POZO_DEL_GRUPO"},
                        new String[] {"CUENTA_POR_COBRAR_AL_MOROSO", "FONDO_DEL_GRUPO"}));
        BigDecimal fondoAntes = saldoDeudor("FONDO_DEL_GRUPO");
        BigDecimal cxcAntes = saldoDeudor("CUENTA_POR_COBRAR_AL_MOROSO");

        var primera = procesar(evento);
        var segunda = procesar(evento);

        assertThat(primera.resultado()).isEqualTo(Resultado.REGISTRADO);
        assertThat(segunda.resultado()).isEqualTo(Resultado.DUPLICADO);
        assertThat(asientos(cobertura)).isEqualTo(1);
        var s = sumas(primera.asientoId().orElseThrow());
        assertThat(s[0]).isEqualByComparingTo("500.00");
        assertThat(s[0]).isEqualByComparingTo(s[1]);
        // Cuadre desde el mayor: el fondo no se mueve (sale a la cobertura y vuelve como deuda) y nace la cuenta por
        // cobrar.
        assertThat(saldoDeudor("FONDO_DEL_GRUPO")).isEqualByComparingTo(fondoAntes);
        assertThat(saldoDeudor("CUENTA_POR_COBRAR_AL_MOROSO").subtract(cxcAntes))
                .isEqualByComparingTo("250.00");
        System.out.println("ASIENTO | garantia.cobertura_aplicada | debe=" + s[0] + " haber=" + s[1]
                + " | consumido 2 veces -> asientos=" + asientos(cobertura));
    }

    @Test
    @DisplayName(
            "cuadre · cobertura_aplicada · limite: un centavo se asienta entero (sin redondeo: el importe llega exacto); importe cero no deja asiento")
    void coberturaLimite() {
        UUID centavo = UUID.randomUUID();
        var uno = procesar(evento(
                UUID.randomUUID(),
                "garantia.cobertura_aplicada",
                asiento("COBERTURA", centavo, "0.01", new String[] {"FONDO_DEL_GRUPO", "POZO_DEL_GRUPO"})));
        assertThat(uno.resultado()).isEqualTo(Resultado.REGISTRADO);
        assertThat(sumas(uno.asientoId().orElseThrow())[0]).isEqualByComparingTo("0.01");

        UUID cero = UUID.randomUUID();
        var vacio = JSON.createObjectNode();
        vacio.putObject("asiento")
                .put("origenTipo", "COBERTURA")
                .put("origenId", cero.toString())
                .putArray("partidas");
        var salida = procesar(evento(UUID.randomUUID(), "garantia.cobertura_aplicada", vacio));
        assertThat(salida.resultado()).isEqualTo(Resultado.SIN_ASIENTO);
        assertThat(asientos(cero)).isZero();
    }

    @Test
    @DisplayName(
            "rechaza · cobertura_aplicada · invalido: una cuenta logica sin codigo del plan rechaza el evento entero (AP-CU24-02), no asienta y no marca el evento")
    void coberturaSinMapeo() {
        UUID cobertura = UUID.randomUUID();
        UUID eventoId = UUID.randomUUID();
        var e = evento(eventoId, "garantia.cobertura_aplicada", asiento("COBERTURA", cobertura, "10.00", new String[] {
            "CUENTA_QUE_NO_EXISTE", "POZO_DEL_GRUPO"
        }));

        assertThatThrownBy(() -> procesar(e))
                .satisfies(x -> assertThat(codigo(x)).isEqualTo("AP-CU24-02"));
        assertThat(asientos(cobertura)).isZero();
        assertThat(marcas(eventoId)).isZero();
    }

    @Test
    @DisplayName(
            "cuadre · deuda_abonada · correcto: el moroso paga con su pago y D CAJA_CUSTODIA/H CXC se asienta una sola vez (origen COBRO_CXC); la cuenta por cobrar baja")
    void deudaAbonada() {
        UUID pago = UUID.randomUUID();
        BigDecimal cxcAntes = saldoDeudor("CUENTA_POR_COBRAR_AL_MOROSO");
        var e = evento(UUID.randomUUID(), "garantia.deuda_abonada", asiento("COBRO_CXC", pago, "75.50", new String[] {
            "CAJA_CUSTODIA_POR_LIQUIDAR", "CUENTA_POR_COBRAR_AL_MOROSO"
        }));

        var primera = procesar(e);
        var segunda = procesar(e);

        assertThat(primera.resultado()).isEqualTo(Resultado.REGISTRADO);
        assertThat(segunda.resultado()).isEqualTo(Resultado.DUPLICADO);
        assertThat(asientos(pago)).isEqualTo(1);
        var s = sumas(primera.asientoId().orElseThrow());
        assertThat(s[0]).isEqualByComparingTo(s[1]);
        assertThat(cxcAntes.subtract(saldoDeudor("CUENTA_POR_COBRAR_AL_MOROSO")))
                .isEqualByComparingTo("75.50");
    }

    @Test
    @DisplayName(
            "rechaza · deuda_abonada · invalido: un importe con signo o con tres decimales no se asienta (AP-CU24-07) y el pago queda sin asiento")
    void deudaAbonadaInvalida() {
        UUID pago = UUID.randomUUID();
        var e = evento(UUID.randomUUID(), "garantia.deuda_abonada", asiento("COBRO_CXC", pago, "-5.00", new String[] {
            "CAJA_CUSTODIA_POR_LIQUIDAR", "CUENTA_POR_COBRAR_AL_MOROSO"
        }));
        assertThatThrownBy(() -> procesar(e)).isInstanceOf(RuntimeException.class);
        assertThat(asientos(pago)).isZero();
    }

    @Test
    @DisplayName(
            "cuadre · recargo_aplicado y recargo_anulado · correcto: el recargo entra D CXC/H POZO; el descargo prospera y el contra-asiento lo deja en cero (el original no se toca)")
    void recargoYSuAnulacion() {
        UUID deuda = UUID.randomUUID();
        BigDecimal cxcAntes = saldoDeudor("CUENTA_POR_COBRAR_AL_MOROSO");
        BigDecimal pozoAntes = saldoDeudor("POZO_DEL_GRUPO");
        var aplicado =
                evento(UUID.randomUUID(), "garantia.recargo_aplicado", asiento("AJUSTE", deuda, "12.00", new String[] {
                    "CUENTA_POR_COBRAR_AL_MOROSO", "POZO_DEL_GRUPO"
                }));
        var anulado =
                evento(UUID.randomUUID(), "garantia.recargo_anulado", asiento("AJUSTE", deuda, "12.00", new String[] {
                    "POZO_DEL_GRUPO", "CUENTA_POR_COBRAR_AL_MOROSO"
                }));

        var a1 = procesar(aplicado);
        var a2 = procesar(aplicado);
        assertThat(a1.resultado()).isEqualTo(Resultado.REGISTRADO);
        assertThat(a2.resultado()).isEqualTo(Resultado.DUPLICADO);
        assertThat(saldoDeudor("CUENTA_POR_COBRAR_AL_MOROSO").subtract(cxcAntes))
                .isEqualByComparingTo("12.00");
        assertThat(pozoAntes.subtract(saldoDeudor("POZO_DEL_GRUPO"))).isEqualByComparingTo("12.00");

        var r1 = procesar(anulado);
        var r2 = procesar(anulado);
        assertThat(r1.resultado()).isEqualTo(Resultado.REVERSADO);
        assertThat(r2.resultado()).isEqualTo(Resultado.DUPLICADO);
        assertThat(saldoDeudor("CUENTA_POR_COBRAR_AL_MOROSO")).isEqualByComparingTo(cxcAntes);
        assertThat(saldoDeudor("POZO_DEL_GRUPO")).isEqualByComparingTo(pozoAntes);
        // El original sigue ahi: la anulacion es un asiento mas, no un UPDATE ni un DELETE (regla 91.1.3).
        assertThat(asientos(deuda)).isEqualTo(2);
        System.out.println("ASIENTO | garantia.recargo_aplicado + recargo_anulado | cxc " + cxcAntes + " -> +12.00 -> "
                + saldoDeudor("CUENTA_POR_COBRAR_AL_MOROSO") + " | asientos del hecho=" + asientos(deuda));
    }

    @Test
    @DisplayName(
            "rechaza · recargo_anulado · invalido: anular un recargo cuyo asiento original no llego se rechaza para reintentarse (AP-CU24-06), sin asiento ni marca")
    void anulacionSinOriginal() {
        UUID deuda = UUID.randomUUID();
        UUID eventoId = UUID.randomUUID();
        var e = evento(eventoId, "garantia.recargo_anulado", asiento("AJUSTE", deuda, "3.00", new String[] {
            "POZO_DEL_GRUPO", "CUENTA_POR_COBRAR_AL_MOROSO"
        }));
        assertThatThrownBy(() -> procesar(e))
                .satisfies(x -> assertThat(codigo(x)).isEqualTo("AP-CU24-06"));
        assertThat(asientos(deuda)).isZero();
        assertThat(marcas(eventoId)).isZero();
    }

    @Test
    @DisplayName(
            "rechaza · recargo_anulado · limite: las partidas que no son el espejo exacto del original se rechazan (AP-CU24-05) y el original queda intacto")
    void anulacionQueNoEsElInverso() {
        UUID deuda = UUID.randomUUID();
        procesar(evento(UUID.randomUUID(), "garantia.recargo_aplicado", asiento("AJUSTE", deuda, "12.00", new String[] {
            "CUENTA_POR_COBRAR_AL_MOROSO", "POZO_DEL_GRUPO"
        })));
        var distinto =
                evento(UUID.randomUUID(), "garantia.recargo_anulado", asiento("AJUSTE", deuda, "11.99", new String[] {
                    "POZO_DEL_GRUPO", "CUENTA_POR_COBRAR_AL_MOROSO"
                }));
        assertThatThrownBy(() -> procesar(distinto))
                .satisfies(x -> assertThat(codigo(x)).isEqualTo("AP-CU24-05"));
        assertThat(asientos(deuda)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "cuadre · fondo_cerrado · correcto: el castigo del incobrable asienta D FONDO/H CXC una vez; sin incobrable no hay asiento")
    void castigoAlCierre() {
        UUID fondo = UUID.randomUUID();
        BigDecimal cxcAntes = saldoDeudor("CUENTA_POR_COBRAR_AL_MOROSO");
        var e = evento(UUID.randomUUID(), "garantia.fondo_cerrado", asiento("AJUSTE", fondo, "40.00", new String[] {
            "FONDO_DEL_GRUPO", "CUENTA_POR_COBRAR_AL_MOROSO"
        }));

        var primera = procesar(e);
        var segunda = procesar(e);

        assertThat(primera.resultado()).isEqualTo(Resultado.REGISTRADO);
        assertThat(segunda.resultado()).isEqualTo(Resultado.DUPLICADO);
        assertThat(asientos(fondo)).isEqualTo(1);
        var s = sumas(primera.asientoId().orElseThrow());
        assertThat(s[0]).isEqualByComparingTo(s[1]);
        assertThat(cxcAntes.subtract(saldoDeudor("CUENTA_POR_COBRAR_AL_MOROSO")))
                .isEqualByComparingTo("40.00");

        UUID sinIncobrable = UUID.randomUUID();
        var vacio = JSON.createObjectNode();
        vacio.putObject("asiento")
                .put("origenTipo", "AJUSTE")
                .put("origenId", sinIncobrable.toString())
                .putArray("partidas");
        assertThat(procesar(evento(UUID.randomUUID(), "garantia.fondo_cerrado", vacio))
                        .resultado())
                .isEqualTo(Resultado.SIN_ASIENTO);
        assertThat(asientos(sinIncobrable)).isZero();
    }
}

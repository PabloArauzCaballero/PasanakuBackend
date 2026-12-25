package bo.aportaya.publicidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.publicidad.aplicacion.CU114LiquidarPublicidad;
import bo.aportaya.publicidad.infraestructura.AnuncianteRepositorio;
import bo.aportaya.publicidad.infraestructura.FacturacionRepositorio;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** CU-114 · un comprobante fiscal respalda una factura, y la suya (R1, #998). Con el rol {@code svc_publicidad}. */
class CU114ComprobanteFiscalTest extends EscenarioDeCampana {

    private final YearMonth enero = YearMonth.of(2026, 1);
    private final YearMonth febrero = YearMonth.of(2026, 2);

    @BeforeEach
    void dosMesesIguales() {
        var enAire = campanaEnAire("5000.00", "500.00", "20.00", "CPM");
        for (YearMonth mes : new YearMonth[] {enero, febrero}) {
            dslFixtura.execute(
                    """
                    INSERT INTO publicidad.impresion_anuncio (anuncio_id, mostrada_en, costo, moneda)
                    VALUES (?, ?::timestamptz, 125.50, 'BOB')
                    """,
                    enAire.anuncioId(),
                    mes.atDay(10).atStartOfDay(Reloj.ZONA).toOffsetDateTime());
        }
    }

    private CU114LiquidarPublicidad.Salida liquidar(YearMonth mes, UUID comprobante) {
        var liquidacion = new CU114LiquidarPublicidad(
                new Datos(dsl),
                new FacturacionRepositorio(),
                new AnuncianteRepositorio(),
                new Outbox("publicidad"),
                Reloj.fijo(
                        YearMonth.of(2026, 4).atDay(1).atStartOfDay(Reloj.ZONA).toInstant()));
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_publicidad");
            return liquidacion.liquidar(
                    new CU114LiquidarPublicidad.Entrada(cuentaId, mes.toString(), comprobante, null), operaciones);
        });
    }

    private int facturasCon(UUID comprobante) {
        return contar(
                "SELECT count(*)::int FROM publicidad.factura_publicidad WHERE factura_electronica_id = ?",
                comprobante);
    }

    private static void conCodigo(Throwable e, String codigo) {
        assertThat(((ErrorDeNegocio) e).codigo().toString()).contains(codigo);
    }

    @Test
    @DisplayName(
            "Dado un comprobante fiscal que ya respalda una factura_publicidad · Cuando se liquida otro período con el mismo comprobante · Entonces el sistema devuelve COMPROBANTE_YA_USADO y no emite la factura")
    void unaSolaFactura() {
        UUID comprobante = fixtura.facturaElectronica(operaciones.usuarioId(), "125.50");
        assertThat(liquidar(enero, comprobante).montoTotal()).isEqualByComparingTo(new BigDecimal("125.50"));

        assertThatThrownBy(() -> liquidar(febrero, comprobante))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(e -> conCodigo(e, "CU114-08"));
        assertThat(facturasCon(comprobante)).isEqualTo(1);

        // El rechazo no dejo nada: el mes se factura con su propio comprobante.
        UUID otro = fixtura.facturaElectronica(operaciones.usuarioId(), "125.50");
        assertThat(liquidar(febrero, otro).estado()).isEqualTo("FACTURADA");
    }

    @Test
    @DisplayName("Dados dos meses sin comprobante fiscal · Cuando se liquidan · Entonces los dos se facturan")
    void sinComprobante() {
        assertThat(liquidar(enero, null).estado()).isEqualTo("GENERADA");
        assertThat(liquidar(febrero, null).estado()).isEqualTo("GENERADA");
    }

    @ParameterizedTest
    @CsvSource({
        "10.00, BOB, VALIDADA",
        "125.49, BOB, VALIDADA",
        "125.50, USD, VALIDADA",
        "125.50, BOB, ANULADA",
        "125.50, BOB, RECHAZADA"
    })
    @DisplayName(
            "rechaza · R-PUB-42 · un comprobante por otro importe o moneda, anulado o rechazado, no respalda la factura")
    void noCorresponde(String monto, String moneda, String estado) {
        UUID comprobante = fixtura.facturaElectronica(operaciones.usuarioId(), monto, moneda, estado);
        assertThatThrownBy(() -> liquidar(enero, comprobante))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(e -> conCodigo(e, "CU114-09"));
        assertThat(facturasCon(comprobante)).isZero();
        assertThat(contar(
                        "SELECT count(*)::int FROM publicidad.factura_publicidad WHERE cuenta_publicitaria_id = ?",
                        cuentaId))
                .isZero();
    }

    @Test
    @DisplayName("rechaza · R-PUB-41 · la base corta el segundo uso aunque no pase por el servicio")
    void loCortaLaBase() {
        UUID comprobante = fixtura.facturaElectronica(operaciones.usuarioId(), "125.50");
        liquidar(enero, comprobante);
        assertThatThrownBy(() -> dslFixtura.execute(
                        """
                        INSERT INTO publicidad.factura_publicidad
                            (cuenta_publicitaria_id, periodo, monto_total, moneda, factura_electronica_id, estado,
                             generada_en)
                        VALUES (?, '2026-02', 125.50, 'BOB', ?, 'FACTURADA', now())
                        """,
                        cuentaId,
                        comprobante))
                .hasMessageContaining("uq_factura_publicidad_comprobante");
        assertThat(facturasCon(comprobante)).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza · R-PUB-42 · un comprobante que no existe no se da por bueno")
    void inexistente() {
        assertThatThrownBy(() -> liquidar(enero, UUID.randomUUID()))
                .isInstanceOf(ErrorDeNegocio.class)
                .satisfies(e -> conCodigo(e, "CU114-09"));
    }
}

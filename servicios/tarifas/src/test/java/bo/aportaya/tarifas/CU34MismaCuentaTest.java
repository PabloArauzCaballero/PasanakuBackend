package bo.aportaya.tarifas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.tarifas.aplicacion.CU30CotizarComision.EntradaCotizacion;
import bo.aportaya.tarifas.dominio.PoliticaDeRedondeo;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-34 · la cuenta con que la base compara dos versiones es la que se cobra: mismo redondeo, mismos impuestos, mismos rechazos. */
class CU34MismaCuentaTest extends BaseDeTarifas {

    private static final List<String> IMPORTES =
            List.of("0.01", "1.00", "17.85", "99.99", "100.00", "333.33", "1234.56", "49999.99", "750000.00");

    private String nombreDelHecho;
    private UUID hecho;
    private ContextoSesion ctx;

    /** Los impuestos de verdad del catalogo: IVA 13 % e IT 3 %. */
    @BeforeEach
    void conImpuestos() {
        fixtura.limpiar();
        facturacion.impuesto("IVA", "0.13", "INCLUIDO_EN_PRECIO");
        facturacion.impuesto("IT", "0.03");
        nombreDelHecho = "HECHO-" + corto();
        hecho = fixtura.hechoGenerador(nombreDelHecho);
        ctx = contextoDe(fixtura.usuario());
    }

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    @Test
    @DisplayName("cuadre: con IVA e IT de verdad, el total que calcula la base es al centavo el que cotiza el servicio")
    void elMismoTotal() {
        for (String modo : List.of("ARRIBA", "ABAJO", "MAS_CERCANO", "BANCARIO")) {
            for (String unidad : List.of("0.01", "0.10", "0.50")) {
                for (boolean incluye : List.of(true, false)) {
                    String codigo = "TAR-" + corto();
                    UUID tarifario = tarifa(codigo, unidad, modo, "0.0137", incluye);
                    fixtura.activar(tarifario);
                    for (String importe : IMPORTES) {
                        assertThat(cobradoSegunLaBase(tarifario, importe))
                                .as("%s de %s, incluye %s, sobre %s", modo, unidad, incluye, importe)
                                .isEqualByComparingTo(cotizado(codigo, importe));
                    }
                }
            }
        }
    }

    @Test
    @DisplayName("cuadre: sin el metodo encendido la base y el servicio siguen haciendo la misma cuenta")
    void elMismoTotalConLaCuentaDeSiempre() {
        dslFixtura.execute("UPDATE catalogo.impuesto SET segun_tipo_calculo = NULL");
        for (boolean incluye : List.of(true, false)) {
            String codigo = "TAR-" + corto();
            UUID tarifario = tarifa(codigo, "0.01", "BANCARIO", "0.0137", incluye);
            fixtura.activar(tarifario);
            for (String importe : IMPORTES) {
                assertThat(cobradoSegunLaBase(tarifario, importe))
                        .as("incluye %s, sobre %s", incluye, importe)
                        .isEqualByComparingTo(cotizado(codigo, importe));
            }
        }
    }

    @Test
    @DisplayName("cuadre: unos precios avisados de antes, sin metodo, valen lo mismo y no piden un aviso nuevo")
    void avisadoSinMetodo() {
        dslFixtura.execute("UPDATE catalogo.impuesto SET segun_tipo_calculo = NULL");
        UUID tarifario = tarifa("TAR-" + corto(), "0.01", "BANCARIO", "0.0137", false);
        assertThat(contar(
                        """
                        SELECT (tarifas.fn_tar_sube_precio(v.vieja, v.hoy, now()) OR tarifas.fn_tar_sube_precio(v.hoy, v.vieja, now()))::int
                          FROM (SELECT f.hoy, jsonb_set(f.hoy, '{impuestos}',
                                         (SELECT jsonb_agg(i - 'metodo' - 'por_tipo')
                                            FROM jsonb_array_elements(f.hoy -> 'impuestos') i)) AS vieja
                                  FROM (SELECT tarifas.fn_tar_foto(?) AS hoy) f) v
                        """,
                        tarifario))
                .isZero();
    }

    @Test
    @DisplayName("cuadre: el redondeo de la base es el del servicio en los cuatro modos, tambien en la mitad justa")
    void elMismoRedondeo() {
        for (var modo : PoliticaDeRedondeo.Modo.values()) {
            for (String unidad : List.of("0.01", "0.05", "0.10", "0.50", "1.00", "3.00")) {
                var politica = new PoliticaDeRedondeo("P", new BigDecimal(unidad), modo);
                for (String importe :
                        List.of("0", "0.005", "0.015", "0.025", "0.25", "0.75", "1.50", "2.50", "4.004", "7.123456")) {
                    BigDecimal enLaBase = dslFixtura
                            .fetchOne(
                                    "SELECT tarifas.fn_tar_redondear(?, ?, ?)",
                                    new BigDecimal(importe),
                                    new BigDecimal(unidad),
                                    modo.name())
                            .get(0, BigDecimal.class);
                    assertThat(enLaBase)
                            .as("%s de %s sobre %s", modo, unidad, importe)
                            .isEqualByComparingTo(politica.aplicar(new BigDecimal(importe)));
                }
            }
        }
    }

    @Test
    @DisplayName("cuadre: una suba que el redondeo se come no es suba, y un redondeo que da mas si")
    void loQuePagaLaPersona() {
        UUID hoy = fija("5.00", "0.10", "MAS_CERCANO");
        assertThat(sube(hoy, fija("5.04", "0.10", "MAS_CERCANO")))
                .as("se paga lo mismo")
                .isFalse();
        assertThat(sube(hoy, fija("5.05", "0.10", "MAS_CERCANO")))
                .as("se paga 5,10")
                .isTrue();
        assertThat(sube(hoy, fija("4.95", "0.10", "ARRIBA")))
                .as("4,95 se paga 5,00")
                .isFalse();
        assertThat(sube(hoy, fija("5.01", "1.00", "ARRIBA")))
                .as("5,01 se paga 6,00")
                .isTrue();

        UUID variable = tarifa("TAR-" + corto(), "0.01", "BANCARIO", "0.0137", false);
        assertThat(sube(variable, tarifa("TAR-" + corto(), "0.01", "ARRIBA", "0.0137", false)))
                .isTrue();
        assertThat(sube(variable, tarifa("TAR-" + corto(), "0.01", "ABAJO", "0.0137", false)))
                .isFalse();
        assertThat(sube(variable, tarifa("TAR-" + corto(), "0.01", "BANCARIO", "0.0137", true)))
                .as("deja de sumar el impuesto")
                .isFalse();
        assertThat(sube(tarifa("TAR-" + corto(), "0.01", "BANCARIO", "0.0137", true), variable))
                .as("empieza a sumarlo")
                .isTrue();
    }

    @Test
    @DisplayName("cuadre: un redondeo que da mas solo entre dos bordes de la tarifa tambien es suba")
    void laSubaQueNoEstaEnLosBordes() {
        // 1 % con piso 0,30 y techo 900,00: en los bordes las dos dan lo mismo, y a mitad de centavo (30,50 -> 0,305)
        // no.
        UUID bancario = tarifa("TAR-" + corto(), "0.01", "BANCARIO", "0.0100", true);
        UUID cercano = tarifa("TAR-" + corto(), "0.01", "MAS_CERCANO", "0.0100", true);
        for (String borde : List.of("0.01", "30.00", "30.01", "90000.00", "90000.01", "999999999999.99")) {
            assertThat(cobradoSegunLaBase(cercano, borde))
                    .as(borde)
                    .isEqualByComparingTo(cobradoSegunLaBase(bancario, borde));
        }
        assertThat(cobradoSegunLaBase(bancario, "30.50")).isEqualByComparingTo("0.30");
        assertThat(cobradoSegunLaBase(cercano, "30.50")).isEqualByComparingTo("0.31");
        assertThat(sube(bancario, cercano)).isTrue();
        assertThat(sube(cercano, bancario)).isFalse();
    }

    @Test
    @DisplayName("rechaza cotizar un importe que ningun tramo cubre: AP-CU30-01, y la base tampoco le ve precio")
    void elImporteSinTramo() {
        String codigo = "TAR-" + corto();
        UUID tarifario = tarifa(codigo, "0.01", "BANCARIO", "0.0137", true);
        dslFixtura.execute(
                """
                UPDATE tarifas.concepto_tarifa SET metodo_calculo = 'ESCALONADO_POR_TRAMO', valor_porcentual = NULL
                 WHERE tarifario_id = ?
                """,
                tarifario);
        dslFixtura.execute(
                """
                INSERT INTO tarifas.regla_tarifa
                    (concepto_tarifa_id, orden, condicion, monto_base_hasta, valor_porcentual, vigente_desde)
                SELECT id, 1, '{}'::jsonb, 100.00, 0.01, now() - interval '1 day'
                  FROM tarifas.concepto_tarifa WHERE tarifario_id = ?
                """,
                tarifario);
        fixtura.activar(tarifario);

        assertThat(cotizado(codigo, "50.00")).isEqualByComparingTo("0.50");
        assertThat(cobradoSegunLaBase(tarifario, "50.00")).isEqualByComparingTo("0.50");
        var error = catchThrowableOfType(ErrorDeNegocio.class, () -> cotizado(codigo, "100.00"));
        assertThat(error.codigo().valor()).isEqualTo("AP-CU30-01");
        assertThat(cobradoSegunLaBase(tarifario, "100.00")).isNull();
    }

    private String corto() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    /** Gravada con IVA e IT. La paga el organizador: a el si se le puede sumar el impuesto (ck_concepto_precio_final). */
    private UUID tarifa(String codigo, String unidad, String modo, String porcentaje, boolean incluye) {
        UUID tarifario = fixtura.tarifarioBorrador(codigo);
        UUID concepto = fixtura.conceptoPorcentual(
                tarifario,
                hecho,
                fixtura.politicaDeRedondeo("P-" + corto(), unidad, modo),
                facturacion.cuentaDeIngreso(),
                "COM-ORG",
                porcentaje,
                "0.30",
                "900.00",
                // Con IVA el precio siempre lo incluye: «aparte» solo queda el IT.
                incluye,
                incluye,
                "ORGANIZADOR");
        dslFixtura.execute("UPDATE tarifas.concepto_tarifa SET gravado_it = true WHERE id = ?", concepto);
        return tarifario;
    }

    private UUID fija(String valor, String unidad, String modo) {
        UUID tarifario = tarifa("TAR-" + corto(), unidad, modo, "0.0137", true);
        dslFixtura.execute(
                """
                UPDATE tarifas.concepto_tarifa
                   SET metodo_calculo = 'FIJO', valor_fijo = ?, valor_porcentual = NULL, monto_minimo = NULL, monto_maximo = NULL
                 WHERE tarifario_id = ?
                """,
                new BigDecimal(valor),
                tarifario);
        return tarifario;
    }

    private BigDecimal cotizado(String codigo, String importe) {
        var entrada = new EntradaCotizacion(
                UUID.randomUUID().toString(),
                codigo,
                nombreDelHecho,
                "ENTREGA_FONDO",
                UUID.randomUUID(),
                Dinero.de(importe, Moneda.BOB),
                Optional.empty());
        return transaccion
                .execute(t -> cotizacionCU.cotizar(entrada, ctx))
                .montoTotal()
                .monto();
    }

    private BigDecimal cobradoSegunLaBase(UUID tarifario, String importe) {
        return dslFixtura
                .fetchOne(
                        "SELECT cobrado FROM tarifas.fn_tar_precio(tarifas.fn_tar_foto(?), ?, ?, now())",
                        tarifario,
                        hecho,
                        new BigDecimal(importe))
                .get(0, BigDecimal.class);
    }

    private boolean sube(UUID antes, UUID nueva) {
        return dslFixtura
                .fetchOne(
                        "SELECT tarifas.fn_tar_sube_precio(tarifas.fn_tar_foto(?), tarifas.fn_tar_foto(?), now())",
                        antes,
                        nueva)
                .get(0, Boolean.class);
    }
}

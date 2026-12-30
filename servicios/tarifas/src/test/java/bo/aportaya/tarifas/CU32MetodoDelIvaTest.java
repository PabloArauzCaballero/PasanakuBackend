package bo.aportaya.tarifas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import bo.aportaya.tarifas.aplicacion.CU30CotizarComision.EntradaCotizacion;
import bo.aportaya.tarifas.aplicacion.CU31DevengarComision.EntradaCobro;
import bo.aportaya.tarifas.aplicacion.CU31DevengarComision.EntradaDevengo;
import bo.aportaya.tarifas.aplicacion.CU32EmitirFactura;
import bo.aportaya.tarifas.aplicacion.CU32EmitirFactura.EntradaFactura;
import bo.aportaya.tarifas.aplicacion.ConsultarImpuestos;
import bo.aportaya.tarifas.aplicacion.ImpuestosDeLaComision;
import bo.aportaya.tarifas.dominio.ImpuestosDelImporte.Resultado;
import bo.aportaya.tarifas.infraestructura.DevengoRepositorio;
import bo.aportaya.tarifas.infraestructura.FacturaRepositorio;
import bo.aportaya.tarifas.infraestructura.TarifarioRepositorio;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Condicion 155 · una ley cambia el metodo del IVA a partir de una fecha. Cada factura usa el que rige el dia en que se
 * emite, y una nota de credito el de la factura original. Fechas sinteticas.
 */
class CU32MetodoDelIvaTest extends BaseDeTarifas {

    private static final LocalDate ULTIMO_POR_DENTRO = LocalDate.of(2026, 5, 31);
    private static final LocalDate PRIMERO_POR_FUERA = LocalDate.of(2026, 6, 1);

    private UUID tarifario;
    private UUID concepto;
    private UUID usuario;
    private String unico;
    private ContextoSesion contadora;

    @BeforeEach
    void preparar() {
        fixtura.limpiar();
        facturacion.impuesto("IVA", "0.13", "INCLUIDO_EN_PRECIO", "2026-01-01", ULTIMO_POR_DENTRO.toString());
        facturacion.impuesto("IVA", "0.13", "SOBRE_PRECIO", PRIMERO_POR_FUERA.toString(), null);
        facturacion.impuesto("IT", "0.03", "SOBRE_PRECIO", "2026-01-01", null);
        unico = UUID.randomUUID().toString().substring(0, 8);
        tarifario = fixtura.tarifarioVigente("TAR-" + unico);
        concepto = fixtura.conceptoPorcentual(
                tarifario,
                fixtura.hechoGenerador("HECHO-" + unico),
                fixtura.politicaDeRedondeo("CENT-" + unico, "0.01", "BANCARIO"),
                facturacion.cuentaDeIngreso(),
                "COM-SERV",
                "0.0030",
                null,
                null,
                true,
                true);
        dslFixtura.execute("UPDATE tarifas.concepto_tarifa SET gravado_it = true WHERE id = ?", concepto);
        fixtura.activar(tarifario);
        usuario = fixtura.usuario();
        facturacion.datosDeFacturacion(usuario);
        contadora = ComoElServicio.operador(contextoDe(usuario));
    }

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private static Dinero bob(String monto) {
        return Dinero.de(monto, Moneda.BOB);
    }

    private UUID comisionDel(String momentoEnLaPaz) {
        UUID devengo = facturacion.devengoCobrado(concepto, tarifario, usuario, "10.50", "2026-05");
        // Se escribe como duena: el devengo es append-only para el servicio.
        dslFixtura.execute("ALTER TABLE tarifas.devengo_comision DISABLE TRIGGER USER");
        dslFixtura.execute(
                "UPDATE tarifas.devengo_comision SET fecha_devengo = ?::timestamptz WHERE id = ?",
                momentoEnLaPaz,
                devengo);
        dslFixtura.execute("ALTER TABLE tarifas.devengo_comision ENABLE TRIGGER USER");
        return devengo;
    }

    private BigDecimal ivaFacturado(UUID devengo, String informado) {
        var consulta = facturaCU.consultarAlServicio();
        var salida = transaccion.execute(t -> facturaCU.emitir(
                new EntradaFactura(devengo, informado == null ? null : bob(informado), "https://f.test/x.pdf"),
                consulta,
                contadora));
        return dslFixtura
                .fetchOne("SELECT monto_iva FROM tarifas.factura_electronica WHERE id = ?", salida.facturaId())
                .get(0, BigDecimal.class);
    }

    private Resultado impuestosDe(String importe, LocalDate fecha) {
        var consulta = new ConsultarImpuestos(new Datos(dsl), new TarifarioRepositorio());
        return transaccion.execute(t -> consulta.de(bob(importe), true, fecha, contadora));
    }

    @Test
    @DisplayName("cuadre: una comision de antes del cambio, facturada hoy, lleva el metodo de hoy: 1,18 y no 1,37")
    void mandaLaFechaDeLaFactura() {
        assertThat(ivaFacturado(comisionDel("2026-05-31 12:00:00-04"), null)).isEqualByComparingTo("1.18");
        assertThat(ivaFacturado(comisionDel("2026-06-01 00:00:00-04"), null)).isEqualByComparingTo("1.18");
    }

    @Test
    @DisplayName(
            "cuadre: a las 23:59 del 31 en La Paz la factura lleva el metodo de ese dia, aunque en UTC ya sea junio")
    void mandaElDiaDeBoliviaDeLaFactura() {
        assertThat(facturadoEl("2026-05-31T23:59:00-04:00")).isEqualByComparingTo("1.37");
        assertThat(facturadoEl("2026-06-01T00:00:00-04:00")).isEqualByComparingTo("1.18");
    }

    /** La factura se emite con el reloj parado en ese instante. */
    private BigDecimal facturadoEl(String momento) {
        var devengos = new DevengoRepositorio();
        var factura = new CU32EmitirFactura(
                new Datos(dsl),
                new FacturaRepositorio(),
                devengos,
                servicioFiscal,
                new ImpuestosDeLaComision(new TarifarioRepositorio(), devengos),
                new Outbox("tarifas"),
                Reloj.fijo(OffsetDateTime.parse(momento).toInstant()),
                NIT_EMISOR,
                SUCURSAL,
                PUNTO_VENTA,
                Duration.ofHours(48));
        var consulta = factura.consultarAlServicio();
        var entrada = new EntradaFactura(comisionDel("2026-05-20 12:00:00-04"), null, "https://f.test/x.pdf");
        var salida = transaccion.execute(t -> factura.emitir(entrada, consulta, contadora));
        return dslFixtura
                .fetchOne("SELECT monto_iva FROM tarifas.factura_electronica WHERE id = ?", salida.facturaId())
                .get(0, BigDecimal.class);
    }

    @Test
    @DisplayName("compensa: la nota de credito de una factura vieja usa el metodo de esa factura, no el de hoy")
    void notaDeCredito() {
        assertThat(impuestosDe("10.50", ULTIMO_POR_DENTRO).impuestos()).isEqualTo(bob("1.64"));
        assertThat(impuestosDe("10.50", PRIMERO_POR_FUERA).impuestos()).isEqualTo(bob("1.45"));
    }

    @Test
    @DisplayName("rechaza: un IVA informado que no es el de la fecha de la factura, y una fecha sin impuestos cargados")
    void rechazos() {
        UUID vieja = comisionDel("2026-05-31 12:00:00-04");
        assertThatThrownBy(() -> ivaFacturado(vieja, "1.37"))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU32-05"));
        assertThat(ivaFacturado(vieja, "1.18")).isEqualByComparingTo("1.18");

        assertThatThrownBy(() -> impuestosDe("10.50", LocalDate.of(2025, 12, 31)))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU32-06"));
    }

    @Test
    @DisplayName(
            "cuadre: si el metodo cambia entre cobrar y facturar, la factura lleva el nuevo y lo anotado no se toca")
    void cambiaAntesDeFacturar() {
        dslFixtura.execute("DELETE FROM tarifas.calculo_impuesto");
        dslFixtura.execute("DELETE FROM catalogo.impuesto");
        facturacion.impuesto("IVA", "0.13", "INCLUIDO_EN_PRECIO", "2026-01-01", null);
        facturacion.impuesto("IT", "0.03", "SOBRE_PRECIO", "2026-01-01", null);
        var cotizacion = transaccion.execute(t -> cotizacionCU.cotizar(
                new EntradaCotizacion(
                        "cot-" + unico,
                        "TAR-" + unico,
                        "HECHO-" + unico,
                        "ENTREGA_FONDO",
                        UUID.randomUUID(),
                        bob("3500.00"),
                        Optional.empty()),
                contextoDe(usuario)));
        var devengo = transaccion.execute(t -> devengoCU.devengar(
                new EntradaDevengo(
                        "dev-" + unico,
                        cotizacion.cotizacionId(),
                        tarifario,
                        "ENTREGA_FONDO",
                        UUID.randomUUID(),
                        usuario,
                        Optional.empty()),
                contadora));
        transaccion.execute(t -> devengoCU.anotarCobro(
                new EntradaCobro(devengo.devengoId(), "DEDUCCION_DE_ENTREGA", true, null), contadora));
        dslFixtura.execute("UPDATE catalogo.impuesto SET tipo_calculo = 'SOBRE_PRECIO' WHERE codigo = 'IVA'");
        // El estado del devengo no pasa solo a COBRADO (hueco declarado en EstadoDelDevengo): se fija como duena.
        dslFixtura.execute("ALTER TABLE tarifas.devengo_comision DISABLE TRIGGER USER");
        dslFixtura.execute("UPDATE tarifas.devengo_comision SET estado = 'COBRADO' WHERE id = ?", devengo.devengoId());
        dslFixtura.execute("ALTER TABLE tarifas.devengo_comision ENABLE TRIGGER USER");

        assertThat(ivaFacturado(devengo.devengoId(), null)).isEqualByComparingTo("1.18");
        assertThat(dslFixtura
                        .fetchOne(
                                """
                                SELECT c.monto_impuesto FROM tarifas.calculo_impuesto c
                                  JOIN catalogo.impuesto i ON i.id = c.impuesto_id
                                 WHERE c.devengo_id = ? AND i.codigo = 'IVA'
                                """,
                                devengo.devengoId())
                        .get(0, BigDecimal.class))
                .isEqualByComparingTo("1.37");
        assertThat(contar(
                        "SELECT count(*)::int FROM tarifas.calculo_impuesto WHERE devengo_id = ?", devengo.devengoId()))
                .isEqualTo(2);
    }

    @Test
    @DisplayName("compensa: sin IVA el dia anterior y con otro importe hoy, el devengo sale igual y sin detalle")
    void probarElDiaAnteriorNoFrena() {
        dslFixtura.execute("DELETE FROM catalogo.impuesto");
        facturacion.impuesto("IVA", "0.13", "SOBRE_PRECIO", "2026-01-01", null);
        facturacion.impuesto("IT", "0.03", "SOBRE_PRECIO", "2026-01-01", null);
        var cotizacion = transaccion.execute(t -> cotizacionCU.cotizar(
                new EntradaCotizacion(
                        "cot-" + unico,
                        "TAR-" + unico,
                        "HECHO-" + unico,
                        "ENTREGA_FONDO",
                        UUID.randomUUID(),
                        bob("3500.00"),
                        Optional.empty()),
                contextoDe(usuario)));
        dslFixtura.execute(
                """
                UPDATE catalogo.impuesto SET alicuota = 0.14, vigente_desde = (now() AT TIME ZONE 'America/La_Paz')::date
                 WHERE codigo = 'IVA'
                """);

        var devengo = transaccion.execute(t -> devengoCU.devengar(
                new EntradaDevengo(
                        "dev-" + unico,
                        cotizacion.cotizacionId(),
                        tarifario,
                        "ENTREGA_FONDO",
                        UUID.randomUUID(),
                        usuario,
                        Optional.empty()),
                contadora));

        assertThat(contar(
                        "SELECT count(*)::int FROM tarifas.calculo_impuesto WHERE devengo_id = ?", devengo.devengoId()))
                .isZero();
    }

    @Test
    @DisplayName("rechaza por R-TAR-32")
    void rechazaRTAR26() {
        // Dos versiones del mismo impuesto que se pisan: la base no las admite, ni para siempre ni por un dia.
        assertThatThrownBy(() -> facturacion.impuesto("IVA", "0.13", "INCLUIDO_EN_PRECIO", "2026-07-01", null))
                .hasMessageContaining("ex_impuesto_vigencia");
        assertThatThrownBy(() -> facturacion.impuesto(
                        "IVA", "0.13", "SOBRE_PRECIO", ULTIMO_POR_DENTRO.toString(), ULTIMO_POR_DENTRO.toString()))
                .hasMessageContaining("ex_impuesto_vigencia");
    }

    @Test
    @DisplayName("rechaza cotizar una comision gravada sin el IVA de hoy cargado: no sale con impuesto cero")
    void sinIvaNoSeCotiza() {
        dslFixtura.execute(
                "UPDATE catalogo.impuesto SET vigente_hasta = vigente_desde WHERE codigo = 'IVA' AND vigente_hasta IS NULL");

        var pedido = new EntradaCotizacion(
                "cot-" + unico,
                "TAR-" + unico,
                "HECHO-" + unico,
                "ENTREGA_FONDO",
                UUID.randomUUID(),
                bob("10000.00"),
                Optional.empty());
        assertThatThrownBy(() -> transaccion.execute(t -> cotizacionCU.cotizar(pedido, contextoDe(usuario))))
                .hasMessageContaining("Falta cargar el IVA");
    }
}

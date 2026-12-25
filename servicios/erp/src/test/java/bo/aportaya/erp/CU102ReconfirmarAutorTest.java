package bo.aportaya.erp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.erp.aplicacion.CU100AbrirCerrarPeriodo.EntradaCierre;
import bo.aportaya.erp.aplicacion.CU102ReconfirmarAutor;
import bo.aportaya.erp.aplicacion.CU102ReconfirmarAutor.Tipo;
import bo.aportaya.erp.aplicacion.CU103FacturaDeProveedor.EntradaPago;
import bo.aportaya.erp.aplicacion.CU103FacturaDeProveedor.SalidaFactura;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-102 · Lo que se cargo antes de guardar quien lo cargaba: espera a que otra persona responda por el (R-CTB-15). */
class CU102ReconfirmarAutorTest extends EscenarioDeFactura {

    private static final String PAGO =
            """
            INSERT INTO erp.pago_a_proveedor
                (factura_proveedor_id, monto, moneda, forma_pago, numero_comprobante, fecha_pago, autorizado_por)
            VALUES (?, 10, 'BOB', 'CHEQUE', gen_random_uuid()::text, now(), ?)
            """;
    private static final String APROBACION =
            """
            INSERT INTO erp.aprobacion_factura_proveedor (factura_proveedor_id, aprobada_por, aprobada_en)
            VALUES (?, ?, now())
            """;

    private final CU102ReconfirmarAutor autores = new CU102ReconfirmarAutor(new Datos(dsl), Reloj.delSistema());
    private ContextoSesion revisor;

    @BeforeEach
    void quienRevisa() {
        revisor = contextoDe(fixtura.usuario());
    }

    private void reconfirmar(Tipo tipo, UUID documento, ContextoSesion quien) {
        transaccion.executeWithoutResult(t -> autores.reconfirmar(tipo, documento, "Revisado contra el papel", quien));
    }

    private SalidaFactura pagar(UUID factura, ContextoSesion quien) {
        var pago = new EntradaPago(
                factura, new BigDecimal("10.00"), "BOB", "TRANSFERENCIA", comprobante(), UUID.randomUUID());
        return transaccion.execute(t -> facturaCU.pagar(pago, quien));
    }

    private SalidaFactura aprobar(UUID factura, ContextoSesion quien) {
        return transaccion.execute(t -> aprobacionCU.aprobar(factura, quien));
    }

    private static void rechaza(String codigo, ThrowingCallable accion) {
        assertThatThrownBy(accion).isInstanceOf(ErrorDeNegocio.class).satisfies(e -> assertThat(
                        ((ErrorDeNegocio) e).codigo().valor())
                .isEqualTo(codigo));
    }

    private UUID altaDeAntes() {
        UUID id = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO erp.tercero_comercial (id, tipo, razon_social, numero_documento, estado)
                VALUES (?, 'PROVEEDOR', 'Proveedor de antes', ?, 'ACTIVO')
                """,
                id,
                "NIT-ANTES-" + id.toString().substring(0, 8));
        return id;
    }

    private List<UUID> pendientes() {
        var todos = new java.util.ArrayList<UUID>();
        Optional<Tipo> tipo = Optional.empty();
        Optional<UUID> id = Optional.empty();
        while (true) {
            var desdeTipo = tipo;
            var desdeId = id;
            var pagina = transaccion.execute(t -> autores.pendientes(desdeTipo, desdeId, 2, revisor));
            pagina.items().forEach(d -> todos.add(d.id()));
            if (!pagina.hayMas()) {
                assertThat(todos).doesNotHaveDuplicates();
                return todos;
            }
            var ultimo = pagina.items().get(pagina.items().size() - 1);
            tipo = Optional.of(ultimo.tipo());
            id = Optional.of(ultimo.id());
        }
    }

    @Test
    @DisplayName(
            "Dada una factura de antes que no dice quién la cargó · Cuando se la quiere aprobar o pagar · Entonces el"
                    + " sistema devuelve SIN_AUTOR_CONOCIDO hasta que otra persona la reconfirme")
    void facturaDeAntes() {
        UUID sinAprobar = facturaVieja("BOB", null, null);
        UUID aprobada = facturaVieja("BOB", null, aprobador.usuarioId());
        rechaza("AP-CU103-11", () -> aprobar(sinAprobar, aprobador));
        rechaza("AP-CU103-11", () -> pagar(aprobada, tesoreria));
        assertThat(rechazaLaBase(APROBACION, sinAprobar, aprobador.usuarioId())).contains("R-CTB-15");
        assertThat(rechazaLaBase(PAGO, aprobada, tesoreria.usuarioId())).contains("R-CTB-05");
        assertThat(pendientes()).contains(sinAprobar, aprobada);

        // Quien ya la aprobo no responde ademas por haberla cargado.
        rechaza("AP-CU102-07", () -> reconfirmar(Tipo.FACTURA, aprobada, aprobador));
        reconfirmar(Tipo.FACTURA, sinAprobar, revisor);
        reconfirmar(Tipo.FACTURA, aprobada, revisor);

        assertThat(pendientes()).doesNotContain(sinAprobar, aprobada);
        rechaza("AP-CU103-08", () -> aprobar(sinAprobar, revisor));
        rechaza("AP-CU103-02", () -> pagar(aprobada, revisor));
        assertThat(rechazaLaBase(PAGO, aprobada, revisor.usuarioId())).contains("R-CTB-05");
        assertThat(aprobar(sinAprobar, aprobador).estado()).isEqualTo("APROBADA");
        assertThat(pagar(aprobada, tesoreria).estado()).isEqualTo("PAGADA_PARCIAL");
    }

    @Test
    @DisplayName("Dado un proveedor de antes que no dice quién lo dio de alta · Cuando otra persona lo reconfirma ·"
            + " Entonces sus facturas se aprueban y se pagan, pero no por ella")
    void proveedorDeAntes() {
        proveedor = altaDeAntes();
        var cargada = transaccion.execute(t -> facturaCU.registrar(factura("100.00", enPeriodo(1)), cargador));
        rechaza("AP-CU103-11", () -> aprobar(cargada.facturaId(), aprobador));
        assertThat(rechazaLaBase(APROBACION, cargada.facturaId(), aprobador.usuarioId()))
                .contains("R-CTB-15");
        assertThat(pendientes()).contains(proveedor);

        reconfirmar(Tipo.PROVEEDOR, proveedor, revisor);

        rechaza("AP-CU103-08", () -> aprobar(cargada.facturaId(), revisor));
        aprobar(cargada.facturaId(), aprobador);
        rechaza("AP-CU103-02", () -> pagar(cargada.facturaId(), revisor));
        assertThat(pagar(cargada.facturaId(), tesoreria).estado()).isEqualTo("PAGADA_PARCIAL");
    }

    @Test
    @DisplayName("rechaza por R-CTB-14 y 15: la orden de antes se aprueba recien cuando otra persona la reconfirma")
    void ordenDeAntes() {
        UUID orden = UUID.randomUUID();
        dslFixtura.execute(
                """
                INSERT INTO erp.orden_compra (id, tercero_comercial_id, numero, descripcion, monto_total, moneda, estado)
                VALUES (?, ?, ?, 'De antes', 100, 'BOB', 'BORRADOR')
                """,
                orden,
                proveedor,
                "OC-" + orden.toString().substring(0, 8));
        String directa = "UPDATE erp.orden_compra SET estado = 'APROBADA', aprobada_por = ? WHERE id = ?";
        rechaza("AP-CU102-05", () -> transaccion.execute(t -> terceroCU.aprobarOrden(orden, aprobador)));
        assertThat(rechazaLaBase(directa, aprobador.usuarioId(), orden)).contains("R-CTB-14");

        reconfirmar(Tipo.ORDEN, orden, revisor);

        rechaza("AP-CU102-05", () -> transaccion.execute(t -> terceroCU.aprobarOrden(orden, revisor)));
        assertThat(rechazaLaBase(directa, revisor.usuarioId(), orden)).contains("R-CTB-14");
        assertThat(transaccion
                        .execute(t -> terceroCU.aprobarOrden(orden, aprobador))
                        .estado())
                .isEqualTo("APROBADA");
    }

    @Test
    @DisplayName("rechaza por R-CTB-15: reconfirmar lo que ya tiene autor o no existe, y cambiar quien dio de alta")
    void loQueNoSeReconfirma() {
        rechaza("AP-CU102-07", () -> reconfirmar(Tipo.PROVEEDOR, proveedor, revisor));
        rechaza("AP-CU102-07", () -> reconfirmar(Tipo.ORDEN, UUID.randomUUID(), revisor));
        rechaza(
                "AP-CU102-07",
                () -> transaccion.executeWithoutResult(
                        t -> autores.reconfirmar(Tipo.PROVEEDOR, altaDeAntes(), "  ", revisor)));
        String cambio = "UPDATE erp.tercero_comercial SET creado_por = ? WHERE id = ?";
        assertThat(rechazaLaBase(cambio, revisor.usuarioId(), proveedor)).contains("R-CTB-15");
        assertThat(rechazaLaBase(cambio, revisor.usuarioId(), altaDeAntes())).contains("R-CTB-15");
    }

    @Test
    @DisplayName("reintento: la misma persona repite el pedido por un corte de red y no es un rechazo")
    void repetirNoEsRechazo() {
        UUID deAntes = altaDeAntes();
        reconfirmar(Tipo.PROVEEDOR, deAntes, revisor);
        reconfirmar(Tipo.PROVEEDOR, deAntes, revisor);

        assertThat(contar("SELECT count(*)::int FROM erp.reconfirmacion_de_autor WHERE documento_id = ?", deAntes))
                .isEqualTo(1);
        rechaza("AP-CU102-07", () -> reconfirmar(Tipo.PROVEEDOR, deAntes, aprobador));
    }

    @Test
    @DisplayName("concurrencia: dos personas reconfirman a la vez, queda una sola")
    void dosALaVez() {
        UUID deAntes = altaDeAntes();
        var otra = contextoDe(fixtura.usuario());
        var intentos = List.of(revisor, otra).stream()
                .map(quien -> CompletableFuture.supplyAsync(() -> {
                    try {
                        reconfirmar(Tipo.PROVEEDOR, deAntes, quien);
                        return 1;
                    } catch (ErrorDeNegocio e) {
                        assertThat(e.codigo().valor()).isEqualTo("AP-CU102-07");
                        return 0;
                    }
                }))
                .toList();

        assertThat(intentos.stream().mapToInt(CompletableFuture::join).sum()).isEqualTo(1);
        assertThat(contar("SELECT count(*)::int FROM erp.reconfirmacion_de_autor WHERE documento_id = ?", deAntes))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dada una factura cargada en un mes que después cerró · Cuando otra persona la aprueba · Entonces queda"
                    + " aprobada, cita su fecha original y no toca lo sellado")
    void facturaDeUnMesCerrado() {
        var emision = enPeriodo(1);
        var cargada = transaccion.execute(t -> facturaCU.registrar(factura("100.00", emision), cargador));
        assertThat(facturasSinAprobar(1)).isEqualTo(1);
        periodoCU.cerrarPeriodo(new EntradaCierre(idDelPeriodo(1), "Cierre"), aprobador);

        assertThat(aprobar(cargada.facturaId(), aprobador).estado()).isEqualTo("APROBADA");

        assertThat(facturasSinAprobar(1)).isZero();
        assertThat(dslFixtura
                        .fetchOne(
                                """
                                SELECT payload->>'fecha' FROM erp.evento_dominio
                                 WHERE tipo = 'erp.hecho_contable' AND agregado_id = ?
                                """,
                                cargada.facturaId())
                        .get(0, String.class))
                .isEqualTo(emision.toString());
    }

    @Test
    @DisplayName("rechaza cargar o aprobar una factura si su mes cerró y no hay otro abierto donde asentarla")
    void sinMesAbierto() {
        // El unico ejercicio posterior a este tiene que no existir: se usa un anio mas alla de todos los de ensayo.
        UUID ejercicio = transaccion
                .execute(t -> periodoCU.abrirEjercicio(8900, aprobador))
                .ejercicioId();
        var diciembre = dslFixtura.fetchOne(
                "SELECT id, fecha_inicio FROM erp.periodo_contable WHERE ejercicio_fiscal_id = ? AND mes = 12",
                ejercicio);
        var cargada = transaccion.execute(t -> facturaCU.registrar(
                factura("100.00", diciembre.get("fecha_inicio", java.time.LocalDate.class)), cargador));
        // Un anio que no empezo no se cierra por el servicio (R-CTB-17): se arma el estado desde el duenio de la base.
        dslFixtura.execute("ALTER TABLE erp.periodo_contable DISABLE TRIGGER tg_periodo_contable_cierre");
        try {
            dslFixtura.execute(
                    "UPDATE erp.periodo_contable SET estado = 'CERRADO' WHERE ejercicio_fiscal_id = ?", ejercicio);
        } finally {
            dslFixtura.execute("ALTER TABLE erp.periodo_contable ENABLE TRIGGER tg_periodo_contable_cierre");
        }

        rechaza("AP-CU103-12", () -> aprobar(cargada.facturaId(), aprobador));
        var otra = factura("50.00", diciembre.get("fecha_inicio", java.time.LocalDate.class));
        rechaza("AP-CU103-12", () -> transaccion.execute(t -> facturaCU.registrar(otra, cargador)));
    }

    private int facturasSinAprobar(int mes) {
        return transaccion
                .execute(t -> periodoCU.periodosDelEjercicio(ejercicioId, aprobador))
                .periodos()
                .get(mes - 1)
                .facturasSinAprobar();
    }
}

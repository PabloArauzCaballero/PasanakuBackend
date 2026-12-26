package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.SalidaOrden;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-28 · condicion 304: la entrega pagada guarda cuando y cuanto se pago, y las de antes se completan. */
class CU28EntregaPagadaTest extends EscenarioDePagoTardio {

    private record Fila(String estado, OffsetDateTime fecha, BigDecimal monto, String moneda, int version) {}

    /** Las cuentas de la correccion son de toda la tabla: se parte de una sin entregas de otras clases. */
    @BeforeEach
    void sinEntregasAjenas() {
        fixtura.limpiar();
    }

    private Fila entrega(UUID id) {
        return dslFixtura
                .fetchOne(
                        """
                        SELECT estado, fecha_entrega, monto_efectivamente_entregado, moneda, version
                          FROM entregas.entrega_fondo WHERE id = ?""",
                        id)
                .map(r -> new Fila(
                        r.get(0, String.class),
                        r.get(1, OffsetDateTime.class),
                        r.get(2, BigDecimal.class),
                        r.get(3, String.class),
                        r.get(4, Integer.class)));
    }

    private OffsetDateTime acreditadaEn(UUID ordenId) {
        return dslFixtura
                .fetchOne("SELECT acreditada_en FROM entregas.orden_desembolso WHERE id = ?", ordenId)
                .get(0, OffsetDateTime.class);
    }

    private SalidaOrden emitida(Caso c, String clave) {
        return transaccion.execute(t -> desembolsoCU.emitir(orden(c, clave), tesoreria));
    }

    @Test
    @DisplayName(
            "Dada una entrega con descuentos y su orden emitida · Cuando el proveedor confirma el pago · Entonces la entrega guarda el neto pagado y la fecha de la orden acreditada, no la bolsa")
    void guardaLoConfirmado() {
        Caso c = caso(true, true);
        dslFixtura.execute(
                """
                INSERT INTO entregas.deduccion_entrega (entrega_id, tipo, descripcion, monto, es_obligatoria, clave_idempotencia)
                VALUES (?, 'COMISION_PLATAFORMA', 'Deduccion sintetica de prueba', 125.55, true, 'ded-304')""",
                c.entregaId());
        SalidaOrden o = emitida(c, "pagada-1");
        assertThat(entrega(c.entregaId()).fecha()).isNull();

        pago(o.ordenId(), "PAGO-304-1", bob("5874.45"));

        Fila f = entrega(c.entregaId());
        assertThat(f.estado()).isEqualTo("ENTREGADA");
        assertThat(f.monto()).isEqualTo(new BigDecimal("5874.45"));
        assertThat(f.moneda()).isEqualTo("BOB");
        assertThat(f.fecha()).isNotNull().isEqualTo(acreditadaEn(o.ordenId()));
        // Cuadre: lo guardado es lo que la propuesta de asiento acredita como desembolso confirmado, y debe = haber.
        var asiento = dslFixtura.fetchOne(
                """
                SELECT sum((p->>'debe')::numeric), sum((p->>'haber')::numeric),
                       sum((p->>'haber')::numeric) FILTER (WHERE p->>'cuenta' = 'DESEMBOLSO_CONFIRMADO')
                  FROM entregas.evento_dominio e, jsonb_array_elements(e.payload::jsonb->'asiento'->'partidas') p
                 WHERE e.tipo = 'entregas.desembolso_acreditado' AND e.agregado_id = ?""",
                o.ordenId());
        assertThat(asiento.get(0, BigDecimal.class))
                .isEqualByComparingTo("6000.00")
                .isEqualByComparingTo(asiento.get(1, BigDecimal.class));
        assertThat(asiento.get(2, BigDecimal.class)).isEqualByComparingTo(f.monto());
    }

    @Test
    @DisplayName("reintento · la misma confirmacion otra vez, y otra con distinta referencia, no cambian la entrega")
    void repetirNoCambiaNada() {
        Caso c = caso(true, true);
        SalidaOrden o = emitida(c, "pagada-2");
        pago(o.ordenId(), "PAGO-304-2");
        Fila primera = entrega(c.entregaId());
        assertThat(primera.fecha()).isNotNull();

        pago(o.ordenId(), "PAGO-304-2");
        pago(o.ordenId(), "PAGO-304-2-OTRA");

        assertThat(entrega(c.entregaId())).isEqualTo(primera);
        assertThat(acreditados(o.ordenId())).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dada una orden retenida · Cuando el pago se confirma tarde · Entonces la entrega tambien guarda su fecha y su monto")
    void pagoTardio() {
        Caso c = caso(true, true);
        SalidaOrden o = retenidaPorDesenlace(c, "pagada-3");
        assertThat(entrega(c.entregaId()).fecha()).isNull();

        pago(o.ordenId(), "PAGO-304-3");

        assertThat(entrega(c.entregaId()).monto()).isEqualByComparingTo("6000.00");
        assertThat(entrega(c.entregaId()).fecha()).isEqualTo(acreditadaEn(o.ordenId()));
    }

    @Test
    @DisplayName(
            "Dada una orden emitida · Cuando el proveedor informa un pago por otro monto · Entonces no se acredita y la entrega sigue sin fecha ni monto")
    void otroMontoNoGuarda() {
        Caso c = caso(true, true);
        SalidaOrden o = emitida(c, "pagada-4");

        pago(o.ordenId(), "PAGO-304-4", bob("5999.99"));

        Fila f = entrega(c.entregaId());
        assertThat(f.estado()).isEqualTo("AUTORIZADA");
        assertThat(f.fecha()).isNull();
        assertThat(f.monto()).isEqualByComparingTo("0.00");
    }

    @Test
    @DisplayName(
            "Dadas entregas pagadas antes sin fecha ni monto · Cuando se aplica la correccion de datos, una y otra vez · Entonces se completan desde su orden acreditada, sin pisar ni inventar")
    void completaLasDeAntes() throws Exception {
        Caso vieja = caso(true, true);
        SalidaOrden deVieja = emitida(vieja, "vieja-1");
        pago(deVieja.ordenId(), "PAGO-304-V1");
        sinDatos(vieja.entregaId());
        dslFixtura.execute(
                "UPDATE entregas.orden_desembolso SET acreditada_en = now() - interval '40 days' WHERE id = ?",
                deVieja.ordenId());

        Caso guardada = caso(true, true);
        SalidaOrden deGuardada = emitida(guardada, "vieja-2");
        pago(deGuardada.ordenId(), "PAGO-304-V2");
        dslFixtura.execute(
                """
                UPDATE entregas.entrega_fondo SET fecha_entrega = '2026-01-15T10:00:00Z',
                       monto_efectivamente_entregado = 10.00 WHERE id = ?""",
                guardada.entregaId());
        Fila yaGuardada = entrega(guardada.entregaId());

        // Marcada pagada sin ninguna orden acreditada: no hay hecho que copiar.
        Caso sinPago = caso(true, true);
        dslFixtura.execute("UPDATE entregas.entrega_fondo SET estado = 'ENTREGADA' WHERE id = ?", sinPago.entregaId());

        Caso sinPagar = caso(true, true);
        emitida(sinPagar, "vieja-4");
        String historial = "SELECT count(*)::int FROM entregas.historial_estado_entrega";
        int filasDeHistorial = contar(historial);

        assertThat(corregir()).contains("1 entregas pagadas completadas y 1 sin un pago confirmado");
        Fila completada = entrega(vieja.entregaId());
        assertThat(completada.monto()).isEqualByComparingTo("6000.00");
        assertThat(completada.fecha()).isEqualTo(acreditadaEn(deVieja.ordenId()));

        assertThat(corregir()).contains("0 entregas pagadas completadas y 1 sin un pago confirmado");
        assertThat(entrega(vieja.entregaId())).isEqualTo(completada);
        assertThat(entrega(guardada.entregaId())).isEqualTo(yaGuardada);
        for (Caso c : new Caso[] {sinPago, sinPagar}) {
            assertThat(entrega(c.entregaId()).fecha()).isNull();
            assertThat(entrega(c.entregaId()).monto()).isEqualByComparingTo("0.00");
        }
        assertThat(contar(historial)).isEqualTo(filasDeHistorial);
    }

    /** Como quedaba una entrega pagada antes de este cambio. */
    private static void sinDatos(UUID entregaId) {
        dslFixtura.execute(
                "UPDATE entregas.entrega_fondo SET fecha_entrega = NULL, monto_efectivamente_entregado = 0 WHERE id = ?",
                entregaId);
    }

    /** Corre el archivo real que aplica el esquema y devuelve su aviso. */
    private static String corregir() throws SQLException, IOException {
        Path raiz = Path.of("").toAbsolutePath();
        while (!Files.isDirectory(raiz.resolve("sql/15_infra"))) {
            raiz = raiz.getParent();
        }
        String sql = Files.readString(raiz.resolve("sql/15_infra/correccion_304_entrega_pagada.sql"));
        try (Connection conexion = ComoElServicio.dueno().getConnection();
                Statement sentencia = conexion.createStatement()) {
            sentencia.execute(sql);
            return sentencia.getWarnings().getMessage();
        }
    }
}

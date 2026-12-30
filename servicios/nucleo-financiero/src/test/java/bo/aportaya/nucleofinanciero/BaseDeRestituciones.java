package bo.aportaya.nucleofinanciero;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * CU-245 · un reverso autorizado de 100,00 que no movio plata, y dos personas de Tesoreria sin parte. Las cuentas del plan son
 * sinteticas: las verdaderas las tiene que decir Contabilidad.
 */
abstract class BaseDeRestituciones extends BaseDelLibro {

    static final String MOTIVO = "La persona devolvio la plata por ventanilla";
    static final String COBRADA = "RST-COBRADA";
    static final String POR_DEVOLVER = "RST-POR-DEVOLVER";
    static final String PERDIDA = "RST-PERDIDA";

    UUID pide;
    UUID autoriza;
    UUID autorizoElReverso;
    UUID original;
    UUID reverso;

    @DynamicPropertySource
    static void cuentasDeRestitucion(DynamicPropertyRegistry registro) {
        registro.add("CUENTA_LOGICA_RESTITUCION_COBRADA_BOB", () -> COBRADA);
        registro.add("CUENTA_LOGICA_RESTITUCION_POR_DEVOLVER_BOB", () -> POR_DEVOLVER);
        registro.add("CUENTA_LOGICA_RESTITUCION_PERDIDA_BOB", () -> PERDIDA);
    }

    @BeforeEach
    void unaRestitucion() {
        borrar();
        cuenta(COBRADA, "ACTIVO", "DEUDORA");
        cuenta(POR_DEVOLVER, "PASIVO", "ACREEDORA");
        cuenta(PERDIDA, "EGRESO", "DEUDORA");
        pide = fixtura.usuario();
        autoriza = fixtura.usuario();
        autorizoElReverso = fixtura.usuario();
        original = movimiento("RECARGA", "ORDEN_RECARGA", UUID.randomUUID(), "100.00", "BOB", null);
        reverso = reverso(original, "100.00");
    }

    private void cuenta(String codigo, String tipo, String naturaleza) {
        if (contar("SELECT count(*)::int FROM nucleo_financiero.cuenta_contable WHERE codigo = ?", codigo) == 0) {
            contable.cuentaDeMovimiento(codigo, tipo, naturaleza);
        }
    }

    @AfterEach
    void borrar() {
        sinDisparadores(
                """
                DELETE FROM nucleo_financiero.cuota_de_restitucion c
                 USING nucleo_financiero.acto_de_restitucion a, nucleo_financiero.reverso_transaccion r
                 WHERE a.id = c.acto_id AND r.id = a.reverso_transaccion_id AND r.motivo LIKE '%(restitucion)'""");
        sinDisparadores(
                """
                DELETE FROM nucleo_financiero.acto_de_restitucion a USING nucleo_financiero.reverso_transaccion r
                 WHERE r.id = a.reverso_transaccion_id AND r.motivo LIKE '%(restitucion)'""");
        sinDisparadores("DELETE FROM nucleo_financiero.reverso_transaccion WHERE motivo LIKE '%(restitucion)'");
    }

    UUID reverso(UUID de, String monto) {
        UUID id = UUID.randomUUID();
        sinDisparadores(
                """
                INSERT INTO nucleo_financiero.reverso_transaccion
                    (id, transaccion_original_id, autorizada_por, tipo, motivo, monto_reversado, estado, solicitada_en, ejecutada_en)
                VALUES (?, ?, ?, 'ERROR_OPERATIVO', 'El proveedor cobro dos veces (restitucion)', ?::numeric, 'EJECUTADO', now() - interval '1 day', now() - interval '1 day')""",
                id,
                de,
                autorizoElReverso,
                monto);
        return id;
    }

    static String cuerpo(String tipo, String monto, String comprobante, String mas) {
        return """
                {"tipo":"%s","importe":{"monto":"%s","moneda":"BOB"},"motivo":"%s","comprobante":"%s"%s}"""
                .formatted(tipo, monto, MOTIVO, comprobante, mas);
    }

    static String cobro(String tipo, String monto, String comprobante) {
        return cuerpo(tipo, monto, comprobante, ",\"recibidoEn\":\"2026-01-15\"");
    }

    static String acuerdo(LocalDate primera, LocalDate segunda) {
        return cuerpo(
                "ACUERDO",
                "100.00",
                "convenio " + UUID.randomUUID(),
                """
                ,"toleranciaDias":5,"cuotas":[{"venceEn":"%s","monto":"60.00"},{"venceEn":"%s","monto":"40.00"}]"""
                        .formatted(primera, segunda));
    }

    Http pedirActo(UUID quien, UUID clave, String cuerpo) {
        return enviar(
                quien,
                post("/contabilidad/restituciones/{reversoId}/actos", reverso),
                clave,
                cuerpo,
                cuerpo.contains("\"ASUMIDA\"") ? "RESTITUCION_AUTORIZAR" : "TESORERIA_OPERAR");
    }

    Http autorizarActo(UUID quien, String acto) {
        return enviar(
                quien,
                post("/contabilidad/restituciones/actos/{actoId}/autorizacion", acto),
                null,
                "",
                contar(
                                        """
                                        SELECT count(*)::int FROM nucleo_financiero.acto_de_restitucion
                                         WHERE id = ?::uuid AND tipo = 'ASUMIDA'""",
                                        acto)
                                > 0
                        ? "RESTITUCION_ASUMIR"
                        : "RESTITUCION_AUTORIZAR");
    }

    Http rechazarActo(UUID quien, String acto, String motivo) {
        return enviar(
                quien,
                post("/contabilidad/restituciones/actos/{actoId}/rechazo", acto),
                null,
                "{\"motivo\":\"" + motivo + "\"}",
                quien.equals(pide) ? "TESORERIA_OPERAR" : "RESTITUCION_AUTORIZAR");
    }

    String pedido(String cuerpo) {
        var r = pedirActo(pide, UUID.randomUUID(), cuerpo);
        assertThat(r.estado()).as(r.crudo()).isEqualTo(201);
        return r.json().path("id").asText();
    }

    /** Pedido por una y autorizado por la otra; devuelve el acto. */
    JsonNode hecho(String cuerpo) {
        var r = autorizarActo(autoriza, pedido(cuerpo));
        assertThat(r.estado()).as(r.crudo()).isEqualTo(200);
        assertThat(r.json().path("estado").asText()).isEqualTo("AUTORIZADO");
        return r.json();
    }

    JsonNode laFila() {
        var r = pedirComo(
                operador, "BACKOFFICE", get("/contabilidad/restituciones").param("limite", "100"), "TESORERIA_OPERAR");
        assertThat(r.estado()).as(r.crudo()).isEqualTo(200);
        for (JsonNode f : r.json().path("items")) {
            if (f.path("reversoId").asText().equals(reverso.toString())) {
                return f;
            }
        }
        throw new AssertionError("no esta en la lista: " + r.crudo());
    }

    String falta() {
        return laFila().path("falta").path("monto").asText();
    }

    /** {@code cuenta|debe|haber} de cada linea, el debe primero. */
    List<String> lineas(String asiento) {
        return dslFixtura
                .fetch(
                        """
                        SELECT c.codigo || '|' || m.debe || '|' || m.haber FROM nucleo_financiero.movimiento_contable m
                          JOIN nucleo_financiero.cuenta_contable c ON c.id = m.cuenta_id
                         WHERE m.asiento_id = ?::uuid ORDER BY m.debe DESC""",
                        asiento)
                .getValues(0, String.class);
    }

    int asientosDe(String acto) {
        return contar("SELECT count(*)::int FROM nucleo_financiero.asiento_contable WHERE origen_id = ?::uuid", acto);
    }

    /** Cuantas ve Tesoreria en ALR-19, con la misma funcion que el evaluador. */
    int enLaAlarma() {
        return contar("SELECT cuantos::int FROM fn_ops_restituciones_pendientes(1)");
    }
}

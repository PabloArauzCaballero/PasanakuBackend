package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.EntradaRespuesta;
import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.SalidaOrden;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * R10-18 (REV-10, 3.ª pasada) · una orden que ya salio hacia el proveedor no puede acreditarse si su cuenta destino dejo
 * de estar apta mientras estaba en vuelo. El trigger de R-DES-02 solo miraba el INSERT; la acreditacion no volvia a
 * mirar la cuenta. Se prueba con la base real: la respuesta del proveedor, la propia base con cualquier rol, y la
 * correccion R10-14 GENERADA sobre una base con historia (orden viva hacia una cuenta autodeclarada).
 */
class CU28OrdenEnVueloTest extends EscenarioDeDesembolso {

    static String correccion() throws IOException {
        Path p = Path.of("").toAbsolutePath();
        while (p != null && !Files.isDirectory(p.resolve("sql/15_infra"))) {
            p = p.getParent();
        }
        assertThat(p).as("raiz del repositorio").isNotNull();
        return Files.readString(
                p.resolve("sql/15_infra/correccion_r1014_cuentas_autodeclaradas.sql"), StandardCharsets.UTF_8);
    }

    String estadoDe(UUID ordenId) {
        return dslFixtura
                .fetchValue("SELECT estado FROM entregas.orden_desembolso WHERE id = ?", ordenId)
                .toString();
    }

    /** La cuenta deja de estar verificada DESPUES de que la orden salio (p. ej. el verificador la revoco). */
    void degradar(UUID cuentaId) {
        dslFixtura.execute(
                """
                UPDATE entregas.cuenta_bancaria_beneficiario
                   SET estado_verificacion = 'PENDIENTE', verificada_en = NULL
                 WHERE id = ?""",
                cuentaId);
    }

    SalidaOrden enVuelo(Caso c, String clave) {
        SalidaOrden o = transaccion.execute(t -> desembolsoCU.emitir(orden(c, clave), tesoreria));
        assertThat(estadoDe(o.ordenId())).isEqualTo("ENVIADA_A_PROVEEDOR");
        return o;
    }

    void sinAcreditar(Caso c, UUID ordenId) {
        assertThat(dslFixtura.fetchValue("SELECT estado FROM entregas.entrega_fondo WHERE id = ?", c.entregaId()))
                .as("la entrega no se da por entregada")
                .isEqualTo("AUTORIZADA");
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM entregas.evento_dominio
                         WHERE tipo = 'entregas.desembolso_acreditado' AND payload->>'entregaId' = ?""",
                        c.entregaId().toString()))
                .as("no sale el evento que lleva el asiento")
                .isZero();
        assertThat(dslFixtura.fetchValue("SELECT acreditada_en FROM entregas.orden_desembolso WHERE id = ?", ordenId))
                .isNull();
    }

    int incidencias(Caso c, String severidad) {
        return contar(
                """
                SELECT count(*)::int FROM entregas.incidencia_entrega
                 WHERE entrega_id = ? AND tipo = 'CUENTA_DESTINO_NO_VERIFICADA' AND origen = 'SISTEMA'
                   AND estado = 'ABIERTA' AND severidad = ?""",
                c.entregaId(),
                severidad);
    }

    @Test
    @DisplayName("Dada una orden en vuelo cuya cuenta destino dejó de estar verificada · Cuando el proveedor informa"
            + " que pagó · Entonces la orden queda RETENIDA, no se acredita y la entrega no se da por entregada · Y se"
            + " abre una incidencia CRITICA del sistema")
    void pagoHaciaCuentaDegradada() {
        Caso c = caso(true, true);
        SalidaOrden o = enVuelo(c, "r1018-pago");
        degradar(c.cuentaId());

        var r = transaccion.execute(t -> desembolsoCU.anotarRespuesta(
                new EntradaRespuesta(o.ordenId(), arranco(), true, "REF-R1018-A", null, "OK"), tesoreria));

        assertThat(r.estado()).isEqualTo("RETENIDA");
        assertThat(estadoDe(o.ordenId())).isEqualTo("RETENIDA");
        sinAcreditar(c, o.ordenId());
        assertThat(incidencias(c, "CRITICA")).isEqualTo(1);

        // La misma respuesta otra vez (reintento del proveedor): no duplica nada.
        var otra = transaccion.execute(t -> desembolsoCU.anotarRespuesta(
                new EntradaRespuesta(o.ordenId(), arranco(), true, "REF-R1018-A", null, "OK"), tesoreria));
        assertThat(otra.estado()).isEqualTo("RETENIDA");
        assertThat(otra.esNuevo()).isFalse();
        assertThat(incidencias(c, "CRITICA")).isEqualTo(1);
    }

    @Test
    @DisplayName("rechaza · R10-18: un fallo reintentable hacia una cuenta degradada no se reintenta: queda RETENIDA")
    void reintentoHaciaCuentaDegradada() {
        Caso c = caso(true, true);
        SalidaOrden o = enVuelo(c, "r1018-reintento");
        degradar(c.cuentaId());

        var r = transaccion.execute(t -> desembolsoCU.anotarRespuesta(
                new EntradaRespuesta(o.ordenId(), arranco(), false, null, "TIMEOUT", "Sin respuesta"), tesoreria));

        assertThat(r.estado()).isEqualTo("RETENIDA");
        assertThat(r.reintentableEn()).isNull();
        assertThat(estadoDe(o.ordenId())).isEqualTo("RETENIDA");
        assertThat(incidencias(c, "ALTA")).isEqualTo(1);
    }

    @Test
    @DisplayName("rls · INVALIDO · R10-18: la base no deja acreditar una orden cuya cuenta ya no esta verificada,"
            + " con ningun rol")
    void laBaseNoAcredita() {
        Caso c = caso(true, true);
        SalidaOrden o = enVuelo(c, "r1018-base");
        degradar(c.cuentaId());

        assertThatThrownBy(() -> dslFixtura.execute(
                        """
                        UPDATE entregas.orden_desembolso
                           SET estado = 'ACREDITADA', acreditada_en = now(), referencia_proveedor = 'REF-R1018-B'
                         WHERE id = ?""",
                        o.ordenId()))
                .hasMessageContaining("R-DES-02");
        assertThat(estadoDe(o.ordenId())).isEqualTo("ENVIADA_A_PROVEEDOR");
    }

    @Test
    @DisplayName("rls · INVALIDO · R10-18: la correccion R10-14 deja RETENIDA, con rastro, la orden en vuelo hacia una"
            + " cuenta autodeclarada; la segunda corrida no toca nada")
    void correccionRetieneLasOrdenesEnVuelo() throws IOException {
        Caso c = caso(true, true);
        SalidaOrden o = enVuelo(c, "r1018-historia");
        // Base CON historia: la orden salio cuando CU-18 todavia dejaba que el titular se verificara solo.
        dslFixtura.execute(
                "ALTER TABLE entregas.cuenta_bancaria_beneficiario DROP CONSTRAINT ck_cuenta_benef_verificada_ref");
        try {
            dslFixtura.execute(
                    """
                    UPDATE entregas.cuenta_bancaria_beneficiario
                       SET metodo_verificacion = 'DECLARACION_TITULAR', verificacion_ref = NULL WHERE id = ?""",
                    c.cuentaId());
            dslFixtura.execute(correccion());
        } finally {
            dslFixtura.execute(
                    """
                    ALTER TABLE entregas.cuenta_bancaria_beneficiario
                      ADD CONSTRAINT ck_cuenta_benef_verificada_ref CHECK (
                            estado_verificacion <> 'VERIFICADA' OR verificacion_ref IS NOT NULL)""");
        }

        assertThat(estadoDe(o.ordenId())).isEqualTo("RETENIDA");
        sinAcreditar(c, o.ordenId());
        String rastro =
                """
                SELECT count(*)::int FROM comun.bitacora_evento
                 WHERE entidad = 'orden_desembolso' AND entidad_id = ? AND origen = 'MIGRACION'
                   AND accion = 'CAMBIO_ESTADO' AND motivo LIKE 'R10-18:%'""";
        assertThat(contar(rastro, o.ordenId())).isEqualTo(1);
        assertThat(incidencias(c, "ALTA")).isEqualTo(1);

        dslFixtura.execute(correccion());
        assertThat(contar(rastro, o.ordenId())).as("segunda corrida: 0 filas").isEqualTo(1);
        assertThat(incidencias(c, "ALTA")).isEqualTo(1);
    }
}

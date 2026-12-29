package bo.aportaya.tarifas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.tarifas.aplicacion.CU34PublicarTarifario.EntradaPublicacion;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-34 · R-TAR-31: un tarifario se propone y lo publica o devuelve otra persona. Todo corre como {@code svc_tarifas}. */
class CU34PropuestaTest extends BaseDeTarifas {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private EntradaPublicacion entrada() {
        UUID base =
                fixtura.tarifarioVigente("TAR-" + UUID.randomUUID().toString().substring(0, 8));
        fixtura.activar(base);
        return new EntradaPublicacion(
                base,
                "Version propuesta",
                "REDUCCION",
                0,
                null,
                "ACTA-1",
                "https://aportaya.test/v2",
                "c".repeat(64),
                "CORREO",
                false,
                "{}",
                "{}",
                BigDecimal.ZERO,
                0);
    }

    private UUID proponer(ContextoSesion quien, UUID clave) {
        var entrada = entrada();
        return transaccion
                .execute(t -> propuestaCU.proponer(entrada, clave, quien))
                .id();
    }

    private int versionesDesde(UUID propuesta) {
        return contar(
                """
                SELECT count(*)::int FROM catalogo.tarifario t JOIN catalogo.tarifario b ON b.codigo = t.codigo
                JOIN tarifas.propuesta_tarifario p ON p.tarifario_base_id = b.id
                WHERE p.id = ? AND t.version > b.version
                """,
                propuesta);
    }

    private String estado(UUID propuesta) {
        return dslFixtura
                .fetchOne("SELECT estado FROM tarifas.propuesta_tarifario WHERE id = ?", propuesta)
                .get(0, String.class);
    }

    private void rechazado(Runnable accion, String codigo) {
        assertThatThrownBy(accion::run).isInstanceOfSatisfying(ErrorDeNegocio.class, e -> assertThat(
                        e.codigo().valor())
                .isEqualTo(codigo));
    }

    @Test
    @DisplayName("Dado una propuesta sin resolver · Cuando se la mira · Entonces no hay version nueva: nada rige")
    void loPropuestoNoRige() {
        UUID id = proponer(otraPersona(), null);

        assertThat(estado(id)).isEqualTo("PROPUESTA");
        assertThat(versionesDesde(id)).isZero();
    }

    @Test
    @DisplayName("Dado una propuesta · Cuando quien la hizo la quiere publicar o devolver · Entonces AP-CU34-11")
    void quienProponeNoDecide() {
        var quien = otraPersona();
        UUID id = proponer(quien, null);

        rechazado(() -> transaccion.execute(t -> propuestaCU.publicar(id, quien)), "AP-CU34-11");
        rechazado(() -> transaccion.execute(t -> propuestaCU.devolver(id, "no va", quien)), "AP-CU34-11");
        assertThat(estado(id)).isEqualTo("PROPUESTA");
        assertThat(versionesDesde(id)).isZero();
    }

    @Test
    @DisplayName(
            "Dado una propuesta · Cuando otra persona la publica, dos veces · Entonces nace una sola version en preaviso")
    void otraPersonaPublica() {
        var propone = otraPersona();
        var publica = otraPersona();
        UUID id = proponer(propone, null);

        var primera = transaccion.execute(t -> propuestaCU.publicar(id, publica));
        var segunda = transaccion.execute(t -> propuestaCU.publicar(id, publica));

        assertThat(segunda.tarifarioNuevoId()).isEqualTo(primera.tarifarioNuevoId());
        assertThat(versionesDesde(id)).isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*)::int FROM catalogo.tarifario WHERE id = ? AND estado = 'EN_PREAVISO' AND aprobado_por = ?",
                        primera.tarifarioNuevoId(),
                        publica.usuarioId()))
                .isEqualTo(1);
        rechazado(() -> transaccion.execute(t -> propuestaCU.publicar(id, otraPersona())), "AP-CU34-10");
    }

    @Test
    @DisplayName(
            "Dado una propuesta devuelta con motivo · Cuando se la quiere publicar · Entonces AP-CU34-10 y queda el motivo")
    void devueltaNoSePublica() {
        UUID id = proponer(otraPersona(), null);
        var decide = otraPersona();

        var devuelta = transaccion.execute(t -> propuestaCU.devolver(id, "Falta el respaldo", decide));

        assertThat(devuelta.estado()).isEqualTo("DEVUELTA");
        assertThat(devuelta.motivoDevolucion()).isEqualTo("Falta el respaldo");
        rechazado(() -> transaccion.execute(t -> propuestaCU.publicar(id, decide)), "AP-CU34-10");
        assertThat(versionesDesde(id)).isZero();
    }

    @Test
    @DisplayName("Dado un reintento con la misma clave · Cuando se propone otra vez · Entonces es la misma propuesta")
    void proponerEsIdempotente() {
        var quien = otraPersona();
        var clave = UUID.randomUUID();
        var entrada = entrada();

        var una = transaccion.execute(t -> propuestaCU.proponer(entrada, clave, quien));
        var otra = transaccion.execute(t -> propuestaCU.proponer(entrada, clave, quien));

        assertThat(otra.id()).isEqualTo(una.id());
    }

    @Test
    @DisplayName("rechaza por R-TAR-31: la base tampoco deja que decida quien propuso ni que se cambie lo propuesto")
    void rechazaRTAR31() {
        var quien = otraPersona();
        UUID id = proponer(quien, null);

        var decidePropiaPropuesta =
                """
                UPDATE tarifas.propuesta_tarifario SET estado = 'DEVUELTA', resuelta_por = propuesta_por,
                    resuelta_en = now(), motivo_devolucion = 'x' WHERE id = '%s'
                """;
        var cambiaLoPropuesto =
                """
                UPDATE tarifas.propuesta_tarifario SET nombre = 'otro' WHERE id = '%s'
                """;
        assertThat(rechazaLaBase(decidePropiaPropuesta.formatted(id))).contains("ck_propuesta_tarifario_dos_personas");
        assertThat(rechazaLaBase(cambiaLoPropuesto.formatted(id))).contains("R-TAR-31");
        assertThat(estado(id)).isEqualTo("PROPUESTA");
    }
}

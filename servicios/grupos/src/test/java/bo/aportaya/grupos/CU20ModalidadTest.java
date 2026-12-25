package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.grupos.aplicacion.CU20CrearGrupo.SalidaCreacion;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** CU-20 · ADR-059 · Todo grupo nuevo nace con el orden de cobro por calificacion, no por sorteo. Postgres real. */
class CU20ModalidadTest extends BaseDeCU20 {

    @Test
    @DisplayName("Dado un organizador que crea un grupo · Cuando el grupo se guarda · "
            + "Entonces su orden de cobro queda por calificacion (modalidad POR_REPUTACION) y no por sorteo")
    void naceConOrdenPorCalificacion() {
        SalidaCreacion salida = crear(UUID.randomUUID());

        assertThat(dslFixtura
                        .fetchOne("SELECT modalidad_turnos FROM grupos.grupo WHERE id = ?", salida.grupoId())
                        .get(0, String.class))
                .isEqualTo("POR_REPUTACION");
    }
}

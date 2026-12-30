package bo.aportaya.tarifas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.pruebas.ComoElServicio;
import bo.aportaya.tarifas.aplicacion.CU34ProponerTarifario;
import java.util.Optional;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** ADR-093 · las propuestas de tarifario las lee {@code svc_tarifas} y ningun otro servicio. */
class PropuestasRolRealRepositorioTest extends BaseDeTarifas {

    @Test
    @DisplayName("rls · svc_tarifas lista las propuestas; otro servicio no lee la tabla")
    void soloSuServicio() {
        var persona = otraPersona();

        CU34ProponerTarifario.Pagina pagina = transaccion.execute(
                t -> propuestaCU.listar("DEVUELTA", Optional.empty(), Optional.empty(), 5, persona));
        var ajeno = DSL.using(ComoElServicio.conRol("svc_identidad"), SQLDialect.POSTGRES);

        assertThat(pagina.items()).allSatisfy(p -> assertThat(p.estado()).isEqualTo("DEVUELTA"));
        assertThatThrownBy(() -> ajeno.fetch("SELECT id FROM tarifas.propuesta_tarifario"))
                .hasMessageContaining("permission denied");
    }
}

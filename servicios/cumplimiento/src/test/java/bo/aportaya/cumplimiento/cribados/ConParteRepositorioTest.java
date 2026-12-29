package bo.aportaya.cumplimiento.cribados;

import static bo.aportaya.cumplimiento.cribados.CasoPropioRepositorioTest.enGrupo;
import static bo.aportaya.cumplimiento.cribados.CasoPropioRepositorioTest.grupo;
import static bo.aportaya.cumplimiento.cribados.CasoPropioRepositorioTest.representan;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.util.UUID;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * R-UIF-26 · {@code fn_uif_con_parte} con el rol real del servicio: aparta aunque el servicio no lea esas tablas, contesta solo si
 * o no y nadie mas la ejecuta. SINTETICO.
 */
class ConParteRepositorioTest extends BaseDeCribados {

    private static boolean conParte(UUID quien, UUID persona) {
        return DSL.using(ComoElServicio.conRol("svc_cumplimiento"), SQLDialect.POSTGRES)
                .fetchOne("SELECT cumplimiento.fn_uif_con_parte(?::uuid, ?::uuid)", quien, persona)
                .get(0, Boolean.class);
    }

    @Test
    @DisplayName(
            "rls: con svc_cumplimiento aparta a quien comparte grupo o negocio, y las tablas ajenas siguen cerradas")
    void apartaSinLeer() {
        UUID persona = usuario();
        UUID delGrupo = usuario();
        UUID delNegocio = usuario();
        UUID postulante = usuario();
        UUID grupo = grupo();
        enGrupo(grupo, persona, "ACTIVO");
        enGrupo(grupo, delGrupo, "RETIRADO");
        enGrupo(grupo, postulante, "POSTULANTE");
        representan(persona, delNegocio);

        assertThat(conParte(persona, persona)).isTrue();
        assertThat(conParte(delGrupo, persona)).isTrue();
        assertThat(conParte(delNegocio, persona)).isTrue();
        assertThat(conParte(postulante, persona)).isFalse();
        assertThat(conParte(usuario(), persona)).isFalse();
        assertThat(conParte(null, persona)).isFalse();

        var servicio = DSL.using(ComoElServicio.conRol("svc_cumplimiento"), SQLDialect.POSTGRES);
        for (String consulta : new String[] {
            "SELECT * FROM grupos.participante", "SELECT * FROM publicidad.representante_socio_comercial"
        }) {
            assertThatThrownBy(() -> servicio.fetch(consulta)).as(consulta).hasMessageContaining("permission denied");
        }
    }

    @Test
    @DisplayName("BFLA: ningun otro rol de servicio puede ejecutar fn_uif_con_parte")
    void nadieMas() {
        var otros = dslFixtura.fetch(
                """
                SELECT rolname FROM pg_roles
                 WHERE rolname LIKE 'svc\\_%' AND rolname <> 'svc_cumplimiento'
                   AND has_function_privilege(rolname, 'cumplimiento.fn_uif_con_parte(uuid, uuid)', 'EXECUTE')
                """);
        assertThat(otros).isEmpty();
    }
}

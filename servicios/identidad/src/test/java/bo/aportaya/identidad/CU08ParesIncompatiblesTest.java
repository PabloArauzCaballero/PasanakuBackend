package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.identidad.dominio.SegregacionDeFunciones;
import bo.aportaya.identidad.dominio.SegregacionDeFunciones.Par;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * F1.L4.M11: los pares incompatibles son dato de catalogo con FK a {@code permiso}, contra la semilla REAL y PostgreSQL
 * real. Cada par sembrado produce rechazo; la FK impide un codigo inexistente; el orden canonico impide duplicar.
 */
class CU08ParesIncompatiblesTest extends BaseDeCU08 {

    @Test
    @DisplayName(
            "Dado el catalogo sembrado de pares incompatibles · Cuando se lo consulta · Entonces trae los seis pares de P-3 y los cinco de ADR-095, y cada uno produce rechazo")
    void cadaParDelCatalogoRechaza() {
        List<Par> pares = accesos.paresIncompatibles(dsl);

        assertThat(pares).hasSize(14);
        for (Par par : pares) {
            assertThat(SegregacionDeFunciones.conflicto(Set.of(par.otro(), par.uno()), pares))
                    .as("par %s", par)
                    .isPresent();
            assertThat(SegregacionDeFunciones.viola(Set.of(par.uno()), pares)).isFalse();
        }
    }

    @Test
    @DisplayName(
            "Dado un codigo de permiso inexistente · Cuando se lo declara en un par incompatible · Entonces la clave foranea lo rechaza")
    void laFkImpideUnCodigoInexistente() {
        assertThat(
                        rechazaLaBase(
                                """
                INSERT INTO identidad.par_incompatible (permiso_a_id, permiso_b_id, motivo)
                VALUES ('00000000-0000-0000-0000-000000000001', 'ffffffff-ffff-ffff-ffff-fffffffffffe', 'x')
                """))
                .contains("fk_par_incompatible_permiso_a_id");
    }

    @Test
    @DisplayName(
            "Dado un par de permisos incompatibles · Cuando se lo declara contra si mismo o repetido al reves · Entonces el orden canonico lo rechaza (R-SEG-19)")
    void elOrdenCanonicoImpideDuplicados() {
        assertThat(
                        rechazaLaBase(
                                """
                INSERT INTO identidad.par_incompatible (permiso_a_id, permiso_b_id, motivo)
                SELECT id, id, 'consigo mismo' FROM identidad.permiso LIMIT 1
                """))
                .contains("ck_par_incompatible_orden");
        assertThat(
                        rechazaLaBase(
                                """
                INSERT INTO identidad.par_incompatible (permiso_a_id, permiso_b_id, motivo)
                SELECT permiso_b_id, permiso_a_id, 'al reves' FROM identidad.par_incompatible LIMIT 1
                """))
                .contains("ck_par_incompatible_orden");
    }

    private static String enOrden(Par par) {
        return par.uno().compareTo(par.otro()) < 0
                ? par.uno() + " con " + par.otro()
                : par.otro() + " con " + par.uno();
    }
}

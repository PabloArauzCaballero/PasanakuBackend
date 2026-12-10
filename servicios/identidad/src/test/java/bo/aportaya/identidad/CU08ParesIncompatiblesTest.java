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
    @DisplayName("el catalogo sembrado trae exactamente los seis pares cerrados de P-3 y cada uno produce rechazo")
    void cadaParDelCatalogoRechaza() {
        List<Par> pares = accesos.paresIncompatibles(dsl);

        assertThat(pares).hasSize(6);
        for (Par par : pares) {
            assertThat(SegregacionDeFunciones.conflicto(Set.of(par.otro(), par.uno()), pares))
                    .as("par %s", par)
                    .isPresent();
            assertThat(SegregacionDeFunciones.viola(Set.of(par.uno()), pares)).isFalse();
        }
    }

    @Test
    @DisplayName("la FK a permiso impide un codigo inexistente")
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
    @DisplayName("el orden canonico impide un permiso contra si mismo y el par repetido al reves")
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
}

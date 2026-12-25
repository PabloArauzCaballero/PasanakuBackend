package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.grupos.infraestructura.ConsultasRepositorio;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * S2 (dec9 lote5) · {@code ConsultasRepositorio.creoUnGrupo} contra la base real (`alta_grupo`): lo que contesta
 * {@code GET /grupos/creadores/{usuarioId}} a publicidad. Tres niveles: correcto (quien creo un grupo), limite
 * (quien creo varios sigue siendo true, sin contar) e invalido (otra persona, id inexistente).
 */
class CU20CreoUnGrupoTest extends BaseDeCU20 {

    private final ConsultasRepositorio consultas = new ConsultasRepositorio();

    @Test
    @DisplayName("rechaza (invalido) · quien creo un grupo es creador; otra persona y un id inexistente no lo son")
    void creadorYAjeno() {
        UUID tarifa = UUID.randomUUID();
        dobles.publicarTarifario(tarifa);
        transaccion.execute(tx -> crearGrupo.ejecutar(entrada(tarifa, true, true), contexto()));

        assertThat(consultas.creoUnGrupo(dsl, creador)).isTrue();
        assertThat(consultas.creoUnGrupo(dsl, UUID.randomUUID())).isFalse();
    }

    @Test
    @DisplayName("reintento (limite) · con la misma clave no cuenta dos veces y el creador sigue siendo true")
    void reintento() {
        UUID tarifa = UUID.randomUUID();
        dobles.publicarTarifario(tarifa);
        var pedido = entrada(tarifa, true, true);
        var primero = transaccion.execute(tx -> crearGrupo.ejecutar(pedido, contexto()));
        transaccion.execute(tx -> crearGrupo.ejecutar(pedido, contexto()));

        assertThat(consultas.creoUnGrupo(dsl, creador)).isTrue();
        assertThat(dslFixtura
                        .fetchOne("SELECT count(*)::int FROM grupos.alta_grupo WHERE grupo_id = ?", primero.grupoId())
                        .get(0, Integer.class))
                .isEqualTo(1);
    }
}

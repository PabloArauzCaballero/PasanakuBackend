package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * D31 · tope del piloto (AP-CU20-09), contra Postgres real. La base de pruebas se comparte entre clases, asi que el
 * tope se arma RELATIVO a los grupos vivos de antes: «el 10.º entra, el 11.º no» sobre diez lugares libres. No prueba el
 * valor 10 de la configuracion (eso lo declara application.yml); prueba el comportamiento en el borde.
 */
class CU20LimiteDelPilotoTest extends BaseDeCU20 {

    private int vivosEnLaPlataforma() {
        return dslFixtura
                .fetchOne(
                        """
                        SELECT count(*)::int FROM grupos.grupo
                         WHERE estado NOT IN ('FINALIZADO','CANCELADO','DISUELTO_ANTICIPADAMENTE')
                        """)
                .get(0, Integer.class);
    }

    @Test
    @DisplayName(
            "Rechaza el grupo 11 (correcto y limite): con diez lugares libres el 10.º grupo entra y el 11.º sale como AP-CU20-09")
    void elDecimoEntraYElOnceNo() {
        UUID tarifa = UUID.randomUUID();
        dobles.publicarTarifario(tarifa);
        int antes = vivosEnLaPlataforma();
        var conTope = crearGrupoConTope(antes + 10);

        for (int i = 1; i <= 10; i++) {
            var salida = transaccion.execute(tx -> conTope.ejecutar(entrada(tarifa, true, true), contexto()));
            assertThat(salida.grupoId()).as("grupo %d entra", i).isNotNull();
        }
        assertThat(vivosEnLaPlataforma()).isEqualTo(antes + 10);

        assertThatThrownBy(() -> transaccion.execute(tx -> conTope.ejecutar(entrada(tarifa, true, true), contexto())))
                .isInstanceOfSatisfying(ErrorDeNegocio.class, e -> {
                    assertThat(e.codigo().valor()).isEqualTo("AP-CU20-09");
                    assertThat(e.detalle()).containsEntry("maximo", antes + 10);
                });
        assertThat(vivosEnLaPlataforma()).as("el rechazo no deja nada a medias").isEqualTo(antes + 10);
    }

    @Test
    @DisplayName("Reintento (limite): de un alta ya hecha devuelve el grupo original aunque el piloto este lleno")
    void elReintentoNoCuentaComoGrupoNuevo() {
        UUID tarifa = UUID.randomUUID();
        dobles.publicarTarifario(tarifa);
        var pedido = entrada(tarifa, true, true);
        var primero = transaccion.execute(tx -> crearGrupo.ejecutar(pedido, contexto()));
        var lleno = crearGrupoConTope(vivosEnLaPlataforma());

        var repetido = transaccion.execute(tx -> lleno.ejecutar(pedido, contexto()));

        assertThat(repetido).isEqualTo(primero);
    }

    @Test
    @DisplayName(
            "Rechaza en pausa (invalido): con tope 0 no entra ningun grupo y los existentes siguen intactos; tope negativo no arranca")
    void conTopeCeroSePausaSinTocarLoExistente() {
        UUID tarifa = UUID.randomUUID();
        dobles.publicarTarifario(tarifa);
        var existente = transaccion.execute(tx -> crearGrupo.ejecutar(entrada(tarifa, true, true), contexto()));
        int antes = vivosEnLaPlataforma();
        String estadoAntes = dslFixtura
                .fetchOne("SELECT estado FROM grupos.grupo WHERE id=?", existente.grupoId())
                .get(0, String.class);
        var pausado = crearGrupoConTope(0);

        assertThatThrownBy(() -> transaccion.execute(tx -> pausado.ejecutar(entrada(tarifa, true, true), contexto())))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().valor()).isEqualTo("AP-CU20-09"));

        assertThat(vivosEnLaPlataforma()).isEqualTo(antes);
        assertThat(dslFixtura
                        .fetchOne("SELECT estado FROM grupos.grupo WHERE id=?", existente.grupoId())
                        .get(0, String.class))
                .isEqualTo(estadoAntes);
        assertThatThrownBy(() -> crearGrupoConTope(-1))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("aportaya.piloto.max-grupos-vivos");
    }
}

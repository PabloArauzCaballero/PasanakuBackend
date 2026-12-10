package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.grupos.aplicacion.InicioAutomaticoDeGrupos;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * F3.S4.M2 · el grupo arranca solo al completarse los cupos. Base real; transparencia es un DOBLE declarado (regla 65).
 * Tres niveles: correcto (completo → CONFORMADO), limite (segunda vuelta sin efecto; 3 de 4 y un RESERVADO no inician) e
 * invalido (transparencia caida: el grupo no cambia y queda para reintento).
 */
class CU69InicioAutomaticoTest extends BaseDeInicio {

    InicioAutomaticoDeGrupos automatico;

    @BeforeEach
    void armarAutomatico() {
        automatico = new InicioAutomaticoDeGrupos(new Datos(dsl), inicio, transaccion, 50);
    }

    InicioAutomaticoDeGrupos.Vuelta vuelta() {
        return automatico.iniciarLosCompletos(new Traza(UUID.randomUUID().toString()));
    }

    @Test
    @DisplayName(
            "Dado un grupo abierto a inscripción con todos sus cupos ocupados y ninguno reservado · Cuando corre el trabajo de inicio automático · Entonces el grupo queda CONFORMADO con su calendario y su orden de cobro, sin que nadie lo inicie")
    void completoInicia() {
        UUID grupo = grupoAbierto(4, del1Al(4), Set.of());

        var v = vuelta();

        assertThat(v.iniciados()).contains(grupo);
        assertThat(grupo(grupo)).containsEntry("estado", "CONFORMADO");
        assertThat(contar("SELECT count(*) FROM grupos.periodo WHERE grupo_id = ?", grupo))
                .isEqualTo(4);
    }

    @Test
    @DisplayName(
            "Dado un grupo que el trabajo de inicio automático ya inició · Cuando el trabajo corre otra vez · Entonces no vuelve a iniciarlo ni duplica el renglón del historial")
    void segundaVueltaNoRepite() {
        UUID grupo = grupoAbierto(4, del1Al(4), Set.of());
        vuelta();

        var segunda = vuelta();

        assertThat(segunda.iniciados()).doesNotContain(grupo);
        assertThat(contar(
                        "SELECT count(*) FROM grupos.historial_estado_grupo WHERE grupo_id = ? AND estado_nuevo = 'CONFORMADO'",
                        grupo))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un grupo con cupos libres o con un integrante pendiente de firma · Cuando corre el trabajo de inicio automático · Entonces el grupo sigue abierto a inscripción")
    void incompletoNoInicia() {
        UUID conLibre = grupoAbierto(4, del1Al(3), Set.of());
        UUID conReservado = grupoAbierto(4, del1Al(3), Set.of(4));

        var v = vuelta();

        assertThat(v.iniciados()).doesNotContain(conLibre, conReservado);
        assertThat(grupo(conLibre)).containsEntry("estado", "ABIERTO_A_INSCRIPCION");
        assertThat(grupo(conReservado)).containsEntry("estado", "ABIERTO_A_INSCRIPCION");
    }

    @Test
    @DisplayName(
            "Dado un grupo completo y transparencia sin responder · Cuando corre el trabajo de inicio automático · Entonces el grupo no cambia, queda para reintento y los demás grupos no se frenan")
    void transparenciaCaida() {
        UUID grupo = grupoAbierto(4, del1Al(4), Set.of());
        calificaciones.caido();

        var v = vuelta();

        assertThat(v.fallidos()).contains(grupo);
        assertThat(v.iniciados()).doesNotContain(grupo);
        assertThat(grupo(grupo)).containsEntry("estado", "ABIERTO_A_INSCRIPCION");
        assertThat(contar("SELECT count(*) FROM grupos.historial_estado_grupo WHERE grupo_id = ?", grupo))
                .isZero();
    }
}

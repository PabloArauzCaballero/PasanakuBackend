package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * El inicio del grupo despues de mezclar {@code nice-mayer} en {@code ejec11}: en la MISMA transaccion conviven los dos
 * comportamientos que chocaban en {@code CU69IniciarGrupo}. De nice-mayer (R8-01, EJEC-8): abrir el periodo 1 publica
 * {@code grupos.periodo_abierto}. De ejec11 (CU-137, ADR-059): el orden de cobro sale de la calificacion, con su foto,
 * y el {@code grupos.grupo_iniciado} lo emite {@code EventoDeInicio}. Y si el orden no se puede asignar, ninguno de los
 * dos queda. Contra PostgreSQL real con {@code svc_grupos}; {@code transparencia} es el doble declarado
 * {@link DobleDeCalificaciones} (regla 65). Datos sinteticos.
 */
class CU69InicioConPeriodoYOrdenTest extends BaseDeCU137 {

    private static final String PERIODO_ABIERTO = "grupos.periodo_abierto";

    @Test
    @DisplayName("Dado un grupo listo con puntajes distintos · Cuando el organizador lo inicia · Entonces hay un solo "
            + "grupos.periodo_abierto del periodo 1, un grupos.grupo_iniciado, y el orden y su foto por calificacion")
    void ambosComportamientosEnElMismoInicio() {
        UUID grupo = grupoAbierto(4, del1Al(4), Set.of());
        List<UUID> u = listoParaIniciar(grupo);
        calificaciones
                .conPuntaje(u.get(0), "455.00")
                .conPuntaje(u.get(1), "720.50")
                .conPuntaje(u.get(2), "610.00")
                .conPuntaje(u.get(3), "698.25");

        iniciarConRolReal(grupo, UUID.randomUUID());

        // nice-mayer · R8-01: el periodo 1 abierto y su evento, uno solo.
        UUID uno = dslFixtura
                .fetchOne("SELECT id FROM grupos.periodo WHERE grupo_id = ? AND numero = 1", grupo)
                .get(0, UUID.class);
        assertThat(contar("SELECT count(*) FROM grupos.periodo WHERE id = ? AND estado = 'ABIERTO'", uno))
                .isEqualTo(1);
        assertThat(contar(
                        "SELECT count(*) FROM grupos.evento_dominio WHERE agregado_id = ? AND tipo = ?",
                        uno,
                        PERIODO_ABIERTO))
                .isEqualTo(1);
        // ejec11 · CU-137: el orden por calificacion, con la foto de cada turno, y el evento del inicio.
        assertThat(ordenDeCobro(grupo))
                .containsExactlyElementsOf(enOrden("REPUTACION", u.get(1), u.get(3), u.get(2), u.get(0)));
        assertThat(contar("SELECT count(*) FROM grupos.calificacion_turno WHERE grupo_id = ?", grupo))
                .isEqualTo(4);
        assertThat(contar(
                        "SELECT count(*) FROM grupos.evento_dominio WHERE agregado_id = ? AND tipo = 'grupos.grupo_iniciado'",
                        grupo))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("Dado transparencia sin responder · Cuando el organizador inicia el grupo · Entonces falla con "
            + "AP-CU137-01 y tampoco queda el grupos.periodo_abierto: se revierte junto con todo el inicio")
    void sinOrdenNoQuedaElPeriodoAbierto() {
        UUID grupo = grupoAbierto(4, del1Al(4), Set.of());
        listoParaIniciar(grupo);
        calificaciones.caido();

        assertThatThrownBy(() -> iniciarConRolReal(grupo, UUID.randomUUID()))
                .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU137-01"));

        assertThat(contar(
                        "SELECT count(*) FROM grupos.evento_dominio WHERE tipo = ? AND payload ->> 'grupoId' = ?",
                        PERIODO_ABIERTO,
                        grupo.toString()))
                .isZero();
        assertThat(contar("SELECT count(*) FROM grupos.periodo WHERE grupo_id = ?", grupo))
                .isZero();
        assertThat(grupo(grupo)).containsEntry("estado", "ABIERTO_A_INSCRIPCION");
    }
}

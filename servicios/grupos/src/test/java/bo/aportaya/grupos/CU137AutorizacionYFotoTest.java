package bo.aportaya.grupos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.grupos.aplicacion.ConsultarDetalleDelGrupo;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-137 · ADR-059 · Correcciones de la revision REV-11, contra PostgreSQL real con el rol de produccion: quien no
 * organiza no provoca la consulta a transparencia (R11-02), la foto tiene politica de fila y un integrante no lee la
 * ajena en la base (R11-03), y un participante con dos cupos ve la calificacion de su primer turno (R11-07). Datos
 * sinteticos; transparencia es el doble declarado {@link DobleDeCalificaciones}.
 */
class CU137AutorizacionYFotoTest extends BaseDeCU137 {

    private static ContextoSesion participante(UUID usuario) {
        return ContextoSesion.de(
                usuario, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
    }

    @Test
    @DisplayName("rechaza que un integrante o un ajeno inicien el grupo sin consultar a transparencia (AP-CU69-07)")
    void rechazaNoOrganizadorSinConsultar() {
        UUID grupo = grupoAbierto(4, del1Al(4), Set.of());
        List<UUID> u = listoParaIniciar(grupo);
        UUID ajeno = fixtura.usuario();

        for (UUID quien : List.of(u.get(2), ajeno)) {
            assertThatThrownBy(() -> transaccion.execute(t -> {
                        dsl.execute("SET LOCAL ROLE svc_grupos");
                        return inicio.iniciar(grupo, UUID.randomUUID(), de(quien));
                    }))
                    .satisfies(e -> assertThat(codigo(e)).isEqualTo("AP-CU69-07"));
        }

        assertThat(calificaciones.vecesPreguntado()).isZero();
        assertThat(grupo(grupo)).containsEntry("estado", "ABIERTO_A_INSCRIPCION");
    }

    @Test
    @DisplayName(
            "rechaza que un integrante lea en la base la foto ajena: la politica de fila deja solo la suya (R-GRP-21)")
    void rechazaLeerLaFotoAjena() {
        UUID grupo = grupoAbierto(4, del1Al(4), Set.of());
        List<UUID> u = listoParaIniciar(grupo);
        calificaciones.conPuntaje(u.get(1), "720.50").conPuntaje(u.get(2), "610.00");
        iniciarConRolReal(grupo, UUID.randomUUID());

        List<UUID> vistas = transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_grupos");
            return new Datos(dsl).conContexto(participante(u.get(2)), s -> s.fetch(
                            """
                                            SELECT p.usuario_id FROM grupos.calificacion_turno ct
                                              JOIN grupos.participante p ON p.id = ct.participante_id
                                             WHERE ct.grupo_id = ?
                                            """,
                            grupo)
                    .map(r -> r.get(0, UUID.class)));
        });

        assertThat(vistas).containsExactly(u.get(2));
        assertThat(contar("SELECT count(*) FROM grupos.calificacion_turno WHERE grupo_id = ?", grupo))
                .isEqualTo(4);
    }

    @Test
    @DisplayName(
            "rechaza el 500 con dos cupos del mismo participante: el detalle muestra la calificacion de su primer turno")
    void rechazaQuinientosConDosCupos() {
        UUID grupo = grupoAbierto(4, del1Al(4), Set.of());
        List<UUID> u = listoParaIniciar(grupo);
        dsl.execute(
                """
                UPDATE grupos.cupo SET participante_id =
                       (SELECT participante_id FROM grupos.cupo WHERE grupo_id = ? AND numero = 3)
                 WHERE grupo_id = ? AND numero = 4
                """,
                grupo,
                grupo);
        calificaciones.conPuntaje(u.get(2), "650.00").conPuntaje(u.get(0), "700.00");
        iniciarConRolReal(grupo, UUID.randomUUID());

        var detalle = transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_grupos");
            return new ConsultarDetalleDelGrupo(new Datos(dsl)).consultar(grupo, participante(u.get(2)));
        });

        assertThat(contar("SELECT count(*) FROM grupos.turno WHERE grupo_id = ?", grupo))
                .isEqualTo(4);
        // 700 (cupo 1) → turno 1; 650 dos veces (cupos 3 y 4) → turnos 2 y 3; sin historial → 4.
        assertThat(detalle.ordenDeCobro().miCalificacion().turno()).isEqualTo(2);
        assertThat(detalle.ordenDeCobro().miCalificacion().puntaje()).isEqualByComparingTo("650.00");
    }
}

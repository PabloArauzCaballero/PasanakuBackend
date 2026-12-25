package bo.aportaya.grupos;

import bo.aportaya.grupos.aplicacion.CU69IniciarGrupo;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * CU-137 · ADR-059 · Lo comun a las pruebas del orden de cobro por la calificacion: un grupo listo para iniciar, el inicio
 * con el rol de produccion ({@code SET LOCAL ROLE svc_grupos}) y la lectura del orden asignado. {@code transparencia} es
 * el DOBLE declarado {@link DobleDeCalificaciones}. Datos sinteticos.
 */
abstract class BaseDeCU137 extends BaseDeInicio {

    /** Un grupo de 4 cupos con los 4 ocupados y firmados: listo para iniciar. Devuelve los usuarios por numero. */
    protected List<UUID> listoParaIniciar(UUID grupo) {
        List<UUID> usuarios = new ArrayList<>();
        for (int numero = 1; numero <= 4; numero++) usuarios.add(usuarioDelCupo(grupo, numero));
        return usuarios;
    }

    protected UUID usuarioDelCupo(UUID grupo, int numero) {
        return dslFixtura
                .fetchOne(
                        """
                        SELECT p.usuario_id FROM grupos.cupo c JOIN grupos.participante p ON p.id = c.participante_id
                         WHERE c.grupo_id = ? AND c.numero = ?
                        """,
                        grupo,
                        (short) numero)
                .get(0, UUID.class);
    }

    /** Fija la fecha de ingreso de quien ocupa el cupo {@code numero}: los empates se deciden por ella. */
    protected void ingresoDe(UUID grupo, int numero, String instante) {
        dslFixtura.execute(
                """
                UPDATE grupos.participante SET fecha_ingreso = CAST(? AS timestamptz)
                 WHERE id = (SELECT participante_id FROM grupos.cupo WHERE grupo_id = ? AND numero = ?)
                """,
                instante,
                grupo,
                (short) numero);
    }

    protected CU69IniciarGrupo.Iniciado iniciarConRolReal(UUID grupo, UUID clave) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_grupos");
            return inicio.iniciar(grupo, clave, de(organizador));
        });
    }

    /** Los usuarios en el orden de cobro asignado (turno 1 primero), con su criterio. */
    protected List<String> ordenDeCobro(UUID grupo) {
        return dslFixtura
                .fetch(
                        """
                        SELECT p.usuario_id, t.criterio_asignacion FROM grupos.turno t
                          JOIN grupos.cupo c ON c.id = t.cupo_id JOIN grupos.participante p ON p.id = c.participante_id
                         WHERE t.grupo_id = ? ORDER BY t.orden_asignado
                        """,
                        grupo)
                .map(r -> r.get(0, UUID.class) + ":" + r.get(1, String.class));
    }

    protected static List<String> enOrden(String criterio, UUID... usuarios) {
        List<String> salida = new ArrayList<>();
        for (UUID u : usuarios) salida.add(u + ":" + criterio);
        return salida;
    }
}

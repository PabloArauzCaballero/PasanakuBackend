package bo.aportaya.publicidad;

import bo.aportaya.publicidad.dominio.Organizadores;
import java.util.UUID;
import org.jooq.DSLContext;

/**
 * DOBLE de prueba de {@link Organizadores} (regla 65): responde lo que {@code organizador} responderia por su contrato
 * {@code consultarEstadoDeOrganizador}, leyendo la base de PRUEBA donde las fixturas crean organizadores. Solo existe en
 * {@code src/test}: el codigo de produccion de publicidad no lee el esquema ajeno (H4.S5.M3). Lo que el productor real
 * hace esta probado en {@code EstadoDeOrganizadorRepositorioTest} de organizador.
 */
final class OrganizadoresDeEnsayo implements Organizadores {

    private final DSLContext dsl;

    OrganizadoresDeEnsayo(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public Respuesta consultar(UUID organizadorId) {
        var fila = dsl.fetchOne("SELECT usuario_id, estado FROM organizador.organizador WHERE id = ?", organizadorId);
        return fila == null
                ? Respuesta.inexistente()
                : Respuesta.leido(new Organizador(
                        organizadorId, fila.get("usuario_id", UUID.class), fila.get("estado", String.class)));
    }
}

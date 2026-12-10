package bo.aportaya.grupos.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Traza;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * F3.S4.M2 · el grupo arranca solo cuando se completan sus cupos: sin que nadie tenga que apretar «iniciar».
 *
 * <p>No decide nada nuevo: busca los grupos {@code ABIERTO_A_INSCRIPCION} con TODOS los cupos {@code OCUPADO} y ninguno
 * {@code RESERVADO}, y llama a {@link CU69IniciarGrupo}, que conserva sus reglas (minimo, calificaciones de
 * transparencia, orden por calificacion, calendario y reglamento). El inicio parcial al 75 % sigue siendo del creador.
 *
 * <p>Idempotente: la clave del inicio sale del grupo, asi que una segunda vuelta (u otra replica) no hace nada y la
 * precondicion de {@code CU69IniciarGrupo} (estado ABIERTO_A_INSCRIPCION, bajo {@code FOR UPDATE}) lo sostiene. Un grupo
 * que falla (transparencia caida, por ejemplo) no frena a los demas: se reintenta en la vuelta siguiente. El inicio se
 * hace en nombre del creador del grupo (el unico con esa facultad, D25), porque CU-69 exige un administrador; el
 * renglon del historial lo registra con el motivo de siempre.
 */
@Service
public class InicioAutomaticoDeGrupos {

    private static final Logger LOG = LoggerFactory.getLogger(InicioAutomaticoDeGrupos.class);

    public record Vuelta(List<UUID> iniciados, List<UUID> fallidos) {}

    private final Datos datos;
    private final CU69IniciarGrupo inicio;
    private final TransactionTemplate transaccion;
    private final int limite;

    public InicioAutomaticoDeGrupos(
            Datos datos,
            CU69IniciarGrupo inicio,
            TransactionTemplate transaccion,
            @org.springframework.beans.factory.annotation.Value(
                            "${aportaya.grupos.trabajos.inicio-automatico.limite:50}")
                    int limite) {
        this.datos = datos;
        this.inicio = inicio;
        this.transaccion = transaccion;
        this.limite = limite;
    }

    /** Un grupo candidato y quien lo administra. */
    record Candidato(UUID grupoId, UUID creadorId) {}

    public Vuelta iniciarLosCompletos(Traza traza) {
        ContextoSesion sistema = ContextoSesion.deSistema(
                UUID.nameUUIDFromBytes("grupos.inicio-automatico".getBytes(StandardCharsets.UTF_8)), traza);
        List<Candidato> candidatos = transaccion.execute(t -> datos.conContexto(sistema, dsl -> dsl.fetch(
                        """
                        SELECT g.id AS grupo_id,
                               (SELECT p.usuario_id FROM grupos.participante p
                                 WHERE p.grupo_id = g.id AND p.es_organizador AND p.estado = 'ACTIVO'
                                 ORDER BY p.fecha_ingreso, p.id LIMIT 1) AS creador_id
                          FROM grupos.grupo g
                         WHERE g.estado = 'ABIERTO_A_INSCRIPCION'
                           AND (SELECT count(*) FROM grupos.cupo c WHERE c.grupo_id = g.id AND c.estado = 'OCUPADO')
                               = g.cupos_totales
                           AND NOT EXISTS (SELECT 1 FROM grupos.cupo c WHERE c.grupo_id = g.id AND c.estado = 'RESERVADO')
                         ORDER BY g.id
                         LIMIT ?
                        """,
                        limite)
                .map(r -> new Candidato(r.get("grupo_id", UUID.class), r.get("creador_id", UUID.class)))));
        List<UUID> iniciados = new ArrayList<>();
        List<UUID> fallidos = new ArrayList<>();
        for (Candidato c : candidatos) {
            if (c.creadorId() == null) {
                LOG.warn(
                        "F3.S4.M2 · el grupo {} esta completo pero no tiene un creador activo: no se inicia",
                        c.grupoId());
                fallidos.add(c.grupoId());
                continue;
            }
            UUID clave = UUID.nameUUIDFromBytes(("inicio-automatico:" + c.grupoId()).getBytes(StandardCharsets.UTF_8));
            try {
                inicio.iniciar(c.grupoId(), clave, ContextoSesion.de(c.creadorId(), "PARTICIPANTE", traza));
                iniciados.add(c.grupoId());
            } catch (ErrorDeNegocio | org.springframework.dao.DataAccessException e) {
                // Solo la clase y el codigo: el mensaje de la base puede traer valores de una fila (regla 90.2.1).
                LOG.warn(
                        "F3.S4.M2 · el grupo {} no se inicio ({}); se reintenta en la vuelta siguiente",
                        c.grupoId(),
                        e.getClass().getSimpleName());
                fallidos.add(c.grupoId());
            }
        }
        return new Vuelta(List.copyOf(iniciados), List.copyOf(fallidos));
    }
}

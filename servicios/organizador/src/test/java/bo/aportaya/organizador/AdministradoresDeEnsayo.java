package bo.aportaya.organizador;

import bo.aportaya.organizador.dominio.AdministradoresDeGrupo;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * DOBLE declarado de {@code grupos} (regla 65): cumple el contrato de {@link AdministradoresDeGrupo} con un conjunto
 * de (grupo, usuario) administradores y, aparte, un grupo que "no contesta". No es el servicio real: el adaptador
 * real contra un {@code grupos} de verdad lo ejerce {@code AdministradoresDeGrupoPorHttpTest}.
 */
final class AdministradoresDeEnsayo implements AdministradoresDeGrupo {

    private final Set<String> administradores = ConcurrentHashMap.newKeySet();
    private final Set<UUID> sinRespuesta = ConcurrentHashMap.newKeySet();

    void administra(UUID grupoId, UUID usuarioId) {
        administradores.add(grupoId + ":" + usuarioId);
    }

    void nuncaContesta(UUID grupoId) {
        sinRespuesta.add(grupoId);
    }

    /** El ensayo decide por (grupo, usuario) en {@link #consultar}; sin actor no hay respuesta. */
    @Override
    public java.util.Optional<Boolean> administra(UUID grupoId) {
        return java.util.Optional.empty();
    }

    @Override
    public Respuesta consultar(UUID grupoId, UUID usuarioId) {
        if (sinRespuesta.contains(grupoId)) {
            return Respuesta.SIN_RESPUESTA;
        }
        return administradores.contains(grupoId + ":" + usuarioId) ? Respuesta.ADMINISTRA : Respuesta.NO_ADMINISTRA;
    }
}

package bo.aportaya.publicidad;

import bo.aportaya.publicidad.socios.dominio.CreadoresDeGrupo;
import bo.aportaya.publicidad.socios.dominio.KycDeIdentidad;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * DOBLE declarado de {@code grupos} (creo un grupo) e {@code identidad} (nivel de KYC), regla 65. Por omision todo
 * usuario creo un grupo y tiene KYC BASICO; cada prueba cambia lo que necesite para el usuario que usa. No es el
 * servicio real: los adaptadores reales se ejercen en {@code CreadoresDeGrupoPorHttpTest} y
 * {@code ClientesDelExpedientePorHttpTest}.
 */
final class CreadoresDeEnsayo implements CreadoresDeGrupo, KycDeIdentidad {

    private final Map<UUID, Respuesta> grupos = new ConcurrentHashMap<>();
    private final Map<UUID, Nivel> kyc = new ConcurrentHashMap<>();

    void grupos(UUID usuarioId, Respuesta respuesta) {
        grupos.put(usuarioId, respuesta);
    }

    void kyc(UUID usuarioId, Nivel nivel) {
        kyc.put(usuarioId, nivel);
    }

    @Override
    public Respuesta creoUnGrupo(UUID usuarioId) {
        return grupos.getOrDefault(usuarioId, Respuesta.CREO);
    }

    @Override
    public Nivel nivelDe(UUID usuarioId) {
        return kyc.getOrDefault(usuarioId, Nivel.leido("BASICO"));
    }
}

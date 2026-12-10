package bo.aportaya.aportes.aplicacion;

import bo.aportaya.aportes.infraestructura.PuntualidadRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * La puntualidad de cada participante de un grupo (CU-74 de {@code transparencia}, H3.S7.M3, «Grupo perfecto»).
 * Transparencia no lee este esquema (regla 98.1.1): pregunta y recibe banderas, sin importes.
 *
 * <p>Solo la identidad de servicio {@code SERVICIO_TRANSPARENCIA} (o el propio backend): la ruta lo exige con
 * {@code @Permiso} y esta clase lo repite por el rol del contexto (AP-CU74-21).
 */
@Service
public class ConsultarPuntualidadDelGrupo {

    static final String SERVICIO_TRANSPARENCIA = "SERVICIO_TRANSPARENCIA";

    private final Datos datos;
    private final PuntualidadRepositorio cuotas;

    public ConsultarPuntualidadDelGrupo(Datos datos, PuntualidadRepositorio cuotas) {
        this.datos = datos;
        this.cuotas = cuotas;
    }

    /** Una cuota periodica de un participante: sin importes, solo si fue puntual y si ya no espera nada. */
    public record Cuota(
            UUID participanteId, UUID obligacionId, LocalDate vencimiento, boolean puntual, boolean resuelta) {}

    public record DelParticipante(UUID participanteId, List<Cuota> cuotas) {}

    /** {@code resueltas}: ninguna cuota del grupo sigue esperando un pago o una decision. */
    public record Puntualidad(boolean resueltas, List<DelParticipante> participantes) {}

    @Transactional(readOnly = true)
    public Puntualidad de(UUID grupoId, ContextoSesion ctx) {
        if (!ctx.esSistema() && !SERVICIO_TRANSPARENCIA.equals(ctx.rol())) {
            throw new ErrorDeNegocio(
                    CodigoError.de(74, 21),
                    "Esta operacion solo la ejecuta el servicio " + SERVICIO_TRANSPARENCIA + ".");
        }
        List<Cuota> filas = datos.conContexto(ctx, dsl -> cuotas.cuotasDelGrupo(dsl, grupoId));
        var porParticipante = new LinkedHashMap<UUID, List<Cuota>>();
        for (Cuota c : filas) {
            porParticipante
                    .computeIfAbsent(c.participanteId(), p -> new ArrayList<>())
                    .add(c);
        }
        return new Puntualidad(
                filas.stream().allMatch(Cuota::resuelta),
                porParticipante.entrySet().stream()
                        .map(e -> new DelParticipante(e.getKey(), List.copyOf(e.getValue())))
                        .toList());
    }
}

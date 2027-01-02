package bo.aportaya.notificaciones.infraestructura.clientes;

import static bo.aportaya.notificaciones.infraestructura.clientes.LecturaDelPacto.requerido;

import bo.aportaya.notificaciones.dominio.puertos.GruposParaAvisos;
import bo.aportaya.notificaciones.dominio.puertos.RespuestaFueraDeContrato;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * D-16 · {@code GET /grupos/{grupoId}/destinatarios-de-avisos} (pacto
 * {@code contratos/pactos/grupos-notificaciones-destinatarios-consulta.json}). Verificado contra un
 * doble ({@code GruposParaAvisosPorHttpTest}).
 */
public final class GruposParaAvisosPorHttp implements GruposParaAvisos {

    static final String RUTA = "/grupos/{grupoId}/destinatarios-de-avisos";
    private static final String DESTINO = "grupos";

    private final ClienteDelDueno grupos;

    public GruposParaAvisosPorHttp(ClienteDelDueno grupos) {
        this.grupos = grupos;
    }

    @Override
    public Optional<Grupo> grupo(UUID grupoId, UUID correlacion) {
        return grupos.consultar(RUTA, Respuesta.class, correlacion, grupoId).map(r -> r.aGrupo(grupoId));
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record IntegranteLeido(UUID participanteId, UUID usuarioId, Integer turno, LocalDate fechaTurno) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Respuesta(
            UUID grupoId,
            String nombre,
            Integer cuposTotales,
            LocalDate fechaSorteo,
            List<IntegranteLeido> integrantes,
            Boolean cancelado) {

        Grupo aGrupo(UUID pedido) {
            if (!pedido.equals(requerido(grupoId, DESTINO, "grupoId"))) {
                throw new RespuestaFueraDeContrato(DESTINO, "contesto otro grupo");
            }
            int cupos = requerido(cuposTotales, DESTINO, "cuposTotales");
            if (cupos < 1) {
                throw new RespuestaFueraDeContrato(DESTINO, "cuposTotales menor que 1");
            }
            var vistos = new HashSet<UUID>();
            var leidos = requerido(integrantes, DESTINO, "integrantes").stream()
                    .map(i -> {
                        requerido(i, DESTINO, "integrantes[]");
                        if (!vistos.add(requerido(i.participanteId(), DESTINO, "integrantes[].participanteId"))) {
                            throw new RespuestaFueraDeContrato(DESTINO, "participante repetido");
                        }
                        requerido(i.usuarioId(), DESTINO, "integrantes[].usuarioId");
                        if ((i.turno() == null) != (i.fechaTurno() == null)) {
                            throw new RespuestaFueraDeContrato(DESTINO, "turno y fechaTurno van juntos");
                        }
                        if (i.turno() != null && (i.turno() < 1 || i.turno() > cupos)) {
                            throw new RespuestaFueraDeContrato(DESTINO, "turno fuera de 1..cuposTotales");
                        }
                        return new Integrante(i.participanteId(), i.usuarioId(), i.turno(), i.fechaTurno());
                    })
                    .toList();
            if (leidos.size() > cupos) {
                throw new RespuestaFueraDeContrato(DESTINO, "mas integrantes que cupos");
            }
            return new Grupo(
                    grupoId,
                    requerido(nombre, DESTINO, "nombre").strip(),
                    cupos,
                    fechaSorteo,
                    leidos,
                    Boolean.TRUE.equals(cancelado));
        }
    }
}

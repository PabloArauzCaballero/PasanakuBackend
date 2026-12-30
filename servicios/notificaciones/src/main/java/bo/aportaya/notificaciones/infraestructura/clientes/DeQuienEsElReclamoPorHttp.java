package bo.aportaya.notificaciones.infraestructura.clientes;

import bo.aportaya.notificaciones.dominio.puertos.DeQuienEsElReclamo;
import bo.aportaya.notificaciones.dominio.puertos.RespuestaFueraDeContrato;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.UUID;

/** Pacto {@code cumplimiento-notificaciones-destinatario-de-reclamo}. */
public final class DeQuienEsElReclamoPorHttp implements DeQuienEsElReclamo {

    private static final String DESTINO = "cumplimiento";

    private final ClienteDelDueno cumplimiento;

    public DeQuienEsElReclamoPorHttp(ClienteDelDueno cumplimiento) {
        this.cumplimiento = cumplimiento;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Respuesta(UUID usuarioId, String codigo) {}

    @Override
    public Reclamante de(UUID agregadoId, boolean esInstancia, UUID correlacion) {
        var respuesta = cumplimiento
                .consultar(
                        "/reclamos/para-avisar/{id}?tipo={tipo}",
                        Respuesta.class,
                        correlacion,
                        agregadoId,
                        esInstancia ? "INSTANCIA" : "RECLAMO")
                .orElseThrow(() -> new RespuestaFueraDeContrato(DESTINO, "no conoce ese reclamo"));
        return new Reclamante(
                LecturaDelPacto.requerido(respuesta.usuarioId(), DESTINO, "usuarioId"),
                LecturaDelPacto.requerido(respuesta.codigo(), DESTINO, "codigo"));
    }
}

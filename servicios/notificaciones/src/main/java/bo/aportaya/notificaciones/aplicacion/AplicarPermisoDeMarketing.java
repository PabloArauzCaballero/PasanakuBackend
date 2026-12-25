package bo.aportaya.notificaciones.aplicacion;

import bo.aportaya.notificaciones.infraestructura.DestinatarioDeCampanaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.mensajeria.Consumidos;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-181 · la copia local del consentimiento de marketing. El dueno es {@code identidad} ({@code consentimiento}, tipo
 * MARKETING); aca solo se guarda lo ultimo que dijo la persona, para no mandar nada sin un «si» vigente. Gana la decision
 * mas nueva aunque los hechos lleguen desordenados, y con la misma hora gana el retiro.
 */
@Service
public class AplicarPermisoDeMarketing {

    static final String CONSUMIDOR = "notificaciones.consentimiento_marketing";

    private final Datos datos;
    private final DestinatarioDeCampanaRepositorio destinatarios;
    private final Consumidos consumidos;

    public AplicarPermisoDeMarketing(
            Datos datos, DestinatarioDeCampanaRepositorio destinatarios, @Value("${aportaya.esquema}") String esquema) {
        this.datos = datos;
        this.destinatarios = destinatarios;
        this.consumidos = new Consumidos(esquema);
    }

    /** {@code true} si cambio lo guardado; {@code false} si el hecho ya se vio o hay una decision mas nueva. */
    @Transactional
    public boolean aplicar(PermisoCambiado cambio, ContextoSesion ctx) {
        return datos.conContexto(
                ctx,
                dsl -> consumidos.registrar(dsl, cambio.eventoId(), CONSUMIDOR)
                        && destinatarios.aplicarPermiso(
                                dsl,
                                cambio.usuarioId(),
                                cambio.canal(),
                                cambio.otorgado(),
                                cambio.versionTexto(),
                                cambio.ocurridoEn()));
    }

    /** {@code identidad.consentimiento_marketing_cambiado}: identificadores y la decision, sin datos de la persona. */
    public record PermisoCambiado(
            UUID eventoId,
            UUID usuarioId,
            String canal,
            boolean otorgado,
            String versionTexto,
            OffsetDateTime ocurridoEn) {}
}

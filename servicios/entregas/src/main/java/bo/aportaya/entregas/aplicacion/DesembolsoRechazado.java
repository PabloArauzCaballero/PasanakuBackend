package bo.aportaya.entregas.aplicacion;

import bo.aportaya.entregas.dominio.ReintentoDeDesembolso;
import bo.aportaya.entregas.infraestructura.DesembolsoRepositorio.Orden;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.mensajeria.EventoDominio;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * {@code entregas.desembolso_rechazado}: el banco no acepto el envio y no hay otro intento. Dice de quien era la entrega para
 * que esa persona se entere ({@code contratos/pactos/entregas-notificaciones-desembolso-rechazado.json}).
 */
final class DesembolsoRechazado {

    private DesembolsoRechazado() {}

    /** Sin beneficiario conocido viaja vacio: notificaciones no avisa a nadie en vez de adivinar. */
    static EventoDominio evento(Orden orden, String codigoError, Optional<UUID> beneficiario, ContextoSesion ctx) {
        return new EventoDominio(
                "entregas.desembolso_rechazado",
                "orden_desembolso",
                orden.id(),
                Map.of(
                        "entregaId", orden.entregaId().toString(),
                        "usuarioId", beneficiario.map(UUID::toString).orElse(""),
                        "codigoError", String.valueOf(codigoError),
                        "definitivo", Boolean.toString(ReintentoDeDesembolso.esDefinitivo(codigoError)),
                        "monto", orden.monto().toString(),
                        "moneda", orden.monto().moneda().name()),
                UUID.fromString(ctx.traza().id()));
    }
}

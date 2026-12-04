package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.infraestructura.ParticipantesRepositorio;
import bo.aportaya.identidad.infraestructura.TitularesRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * H4.S3.M4 (AMB-F10) · lo que {@code kyc} le pregunta a identidad sobre los titulares de sus expedientes: nombre,
 * apellido, telefono y correo, para la cola del backoffice y el cotejo de titularidad.
 *
 * <p>kyc no copia datos personales a su base; los pide al dueno en cada lectura. Solo la identidad de servicio
 * {@code SERVICIO_KYC} llega hasta aca (lo decide la guardia de la ruta), y cada persona devuelta deja su fila en
 * {@code comun.registro_acceso_datos} en la MISMA transaccion (90.2.7, R-SEG-02): si el rastro no se escribe, no se
 * devuelve nada. Un id sin cuenta no aparece y no deja rastro (no se leyo el dato de nadie).
 */
@Service
public class ConsultarTitulares {

    /** Lo que vuelve a kyc: nada mas que esto. */
    public record Titular(UUID usuarioId, String nombres, String apellidos, String telefono, String correo) {}

    static final String JUSTIFICACION = "H4.S3.M4: kyc (cola de verificacion o cotejo de titularidad)";

    private final Datos datos;
    private final TitularesRepositorio titulares;
    private final ParticipantesRepositorio bitacora;
    private final Reloj reloj;

    public ConsultarTitulares(
            Datos datos, TitularesRepositorio titulares, ParticipantesRepositorio bitacora, Reloj reloj) {
        this.datos = datos;
        this.titulares = titulares;
        this.bitacora = bitacora;
        this.reloj = reloj;
    }

    @Transactional
    public List<Titular> ejecutar(List<UUID> usuarioIds, String ip, ContextoSesion ctx) {
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        var pedidos = new LinkedHashSet<>(usuarioIds);
        return datos.conContexto(
                ctx,
                // Rol de sistema SOLO para esta lectura: la politica de fila deja ver `usuario` a su titular y a los
                // roles de cumplimiento, no a una credencial de servicio que pregunta por OTRAS personas. Quien llega
                // hasta aca lo decide la guardia de la ruta (SERVICIO_KYC). Lo mismo hacia VerificarTitularidad.
                dsl -> Datos.comoSistema(dsl, () -> {
                    var encontrados = titulares.de(dsl, pedidos);
                    for (var t : encontrados) {
                        bitacora.registrarLectura(
                                dsl,
                                ctx.usuarioId(),
                                t.usuarioId(),
                                "FICHA_PARTICIPANTE",
                                "LECTURA",
                                JUSTIFICACION,
                                null,
                                1,
                                ip,
                                ahora);
                    }
                    return encontrados.stream()
                            .map(t -> new Titular(t.usuarioId(), t.nombres(), t.apellidos(), t.telefono(), t.correo()))
                            .toList();
                }));
    }
}

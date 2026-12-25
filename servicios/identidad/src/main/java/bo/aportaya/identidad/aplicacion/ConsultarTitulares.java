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
import java.util.Set;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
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
 *
 * <p><b>P-F6-2 (decision de Pablo, 2026-12-04: «registrar con el operador»).</b> Quien lee es el OPERADOR que origino
 * la lectura en kyc (el del backoffice, o en el cotejo de titularidad la PERSONA que registra su cuenta de cobro en
 * entregas, cuyo token reenvian entregas y kyc), no kyc: su token firmado
 * viaja en {@code Token-Del-Operador} y la capa web lo verifica. El rastro se escribe con SU contexto ({@code app.rol}
 * y {@code app.usuario_id} del operador), fuera de {@code comoSistema}: con {@code app.rol=sistema} la politica
 * {@code pol_registro_acceso_datos_reservado} lo rechazaba (42501) bajo {@code svc_identidad}. La politica no se toco.
 *
 * <p>Se admite (AMB-F15, coordinador 2026-12-04): (a) BACKOFFICE, CUMPLIMIENTO o AUDITOR sobre cualquier titular
 * ({@code pol_registro_acceso_datos_reservado}); (b) cualquier rol cuando TODOS los pedidos son la propia persona: el
 * rastro es una lectura propia, consultor = afectado ({@code pol_registro_acceso_datos_propio}). Sin operador, o una
 * persona que pregunta por otra, es 403 y no se lee ni se escribe nada.
 */
@Service
public class ConsultarTitulares {

    /** Lo que vuelve a kyc: nada mas que esto. La fecha y la edad, porque quien revisa las compara con el documento. */
    public record Titular(
            UUID usuarioId,
            String nombres,
            String apellidos,
            String telefono,
            String correo,
            java.time.LocalDate fechaNacimiento,
            Integer edad) {}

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

    /**
     * Los roles que {@code fn_seg_rol_privilegiado()} admite en {@code comun.registro_acceso_datos}. Se mira ANTES de
     * leer: fuera de este conjunto solo se puede dejar el rastro de una lectura PROPIA, y sin rastro no se lee
     * (90.2.7). La base sigue siendo el control final.
     */
    static final Set<String> ROLES_QUE_DEJAN_RASTRO = Set.of("BACKOFFICE", "CUMPLIMIENTO", "AUDITOR");

    @Transactional
    public List<Titular> ejecutar(List<UUID> usuarioIds, String ip, ContextoSesion operador) {
        if (operador == null) {
            throw new AccessDeniedException("la lectura de titulares exige el operador que la origino");
        }
        var pedidos = new LinkedHashSet<>(usuarioIds);
        boolean privilegiado = ROLES_QUE_DEJAN_RASTRO.contains(operador.rol());
        boolean propia = pedidos.equals(Set.of(operador.usuarioId()));
        if (!privilegiado && !propia) {
            throw new AccessDeniedException("una persona solo lee su propia ficha");
        }
        OffsetDateTime ahora = reloj.ahora().atOffset(ZoneOffset.UTC);
        return datos.conContexto(operador, dsl -> {
            // Rol de sistema SOLO para leer `usuario`: su politica de fila deja ver la fila a su titular y a los roles
            // de cumplimiento, y lo que se pide aca son OTRAS personas. Quien llega lo decide la guardia de la ruta
            // (SERVICIO_KYC) y el operador lo acredita su token. Lo mismo hacia VerificarTitularidad.
            List<TitularesRepositorio.Titular> encontrados = Datos.comoSistema(dsl, () -> titulares.de(dsl, pedidos));
            // El rastro, en cambio, con el contexto del operador: consultor = quien leyo. La politica lo admite por el
            // rol (a) o porque consultor = afectado = quien esta en sesion (b).
            for (var t : encontrados) {
                bitacora.registrarLectura(
                        dsl,
                        operador.usuarioId(),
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
                    .map(t -> new Titular(
                            t.usuarioId(),
                            t.nombres(),
                            t.apellidos(),
                            t.telefono(),
                            t.correo(),
                            t.fechaNacimiento(),
                            bo.aportaya.identidad.dominio.DatosDeLaPersona.edad(t.fechaNacimiento(), reloj.hoy())))
                    .toList();
        });
    }
}

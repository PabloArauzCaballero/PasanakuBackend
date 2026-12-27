package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.infraestructura.ParticipantesRepositorio;
import bo.aportaya.identidad.infraestructura.TitularesRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-15 · el nombre que {@code nucleo-financiero} imprime en un extracto. Una persona por pedido y solo el nombre: ni
 * documento, ni telefono, ni correo.
 *
 * <p>Mismas reglas que {@link ConsultarTitulares}: el rastro va en la misma transaccion y a nombre de quien pidio el
 * extracto; un operador lee a cualquiera y una persona, solo a si misma.
 */
@Service
public class ConsultarNombreDelTitular {

    static final String JUSTIFICACION = "CU-15: nombre del titular para el extracto de cuenta";

    private final Datos datos;
    private final TitularesRepositorio titulares;
    private final ParticipantesRepositorio bitacora;
    private final Reloj reloj;

    public ConsultarNombreDelTitular(
            Datos datos, TitularesRepositorio titulares, ParticipantesRepositorio bitacora, Reloj reloj) {
        this.datos = datos;
        this.titulares = titulares;
        this.bitacora = bitacora;
        this.reloj = reloj;
    }

    @Transactional
    public Optional<String> ejecutar(UUID titular, String ip, ContextoSesion operador) {
        boolean privilegiado = ConsultarTitulares.ROLES_QUE_DEJAN_RASTRO.contains(operador.rol());
        if (!privilegiado && !titular.equals(operador.usuarioId())) {
            throw new AccessDeniedException("una persona solo lee su propio nombre");
        }
        return datos.conContexto(operador, dsl -> {
            // Rol de sistema SOLO para leer `usuario`: ver ConsultarTitulares. El rastro va con el del operador.
            var nombre = Datos.comoSistema(dsl, () -> titulares.nombreCompleto(dsl, titular));
            nombre.ifPresent(n -> bitacora.registrarLectura(
                    dsl,
                    operador.usuarioId(),
                    titular,
                    "FICHA_PARTICIPANTE",
                    "LECTURA",
                    JUSTIFICACION,
                    null,
                    1,
                    ip,
                    reloj.ahora().atOffset(ZoneOffset.UTC)));
            return nombre;
        });
    }
}

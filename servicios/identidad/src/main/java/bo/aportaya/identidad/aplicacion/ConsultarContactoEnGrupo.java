package bo.aportaya.identidad.aplicacion;

import bo.aportaya.identidad.infraestructura.ContactoEnGrupoRepositorio;
import bo.aportaya.identidad.infraestructura.clientes.GruposPorHttp;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Perfil del integrante (2026-10-21): el telefono de una persona, solo para quien esta en el mismo grupo (decision del
 * dueño). La pertenencia es de grupos y se le pregunta FUERA de la transaccion (invariante 6); si no responde o dice
 * que no, es el mismo 403 que para quien no comparte el grupo, asi que la respuesta no cuenta si la persona existe.
 *
 * <p><b>Nace apagado</b> ({@code aportaya.contacto-en-grupo.habilitado}): ni el reglamento que se firma ni la politica
 * de privacidad dicen que el telefono se muestra al grupo. Apagado responde 403 a todos, sin preguntarle a grupos ni
 * leer la base. Se enciende cuando el dueño decida con que permiso se muestra.
 */
@Service
public class ConsultarContactoEnGrupo {

    private final GruposPorHttp grupos;
    private final ContactoEnGrupoRepositorio contactos;
    private final TransactionTemplate transaccion;
    private final boolean habilitado;

    public ConsultarContactoEnGrupo(
            GruposPorHttp grupos,
            ContactoEnGrupoRepositorio contactos,
            PlatformTransactionManager transacciones,
            @Value("${aportaya.contacto-en-grupo.habilitado}") boolean habilitado) {
        this.grupos = grupos;
        this.contactos = contactos;
        this.transaccion = new TransactionTemplate(transacciones);
        this.habilitado = habilitado;
    }

    public String ejecutar(UUID grupoId, UUID usuarioId, ContextoSesion ctx, String ipOrigen) {
        if (!habilitado) {
            throw new AccessDeniedException("el contacto en el grupo esta apagado");
        }
        if (!grupos.compartenGrupo(grupoId, usuarioId)) {
            throw new AccessDeniedException("no comparte el grupo");
        }
        // Se abre recien aca: la pregunta a grupos ya termino y no retiene una conexion.
        return transaccion
                .execute(t -> contactos.telefono(usuarioId, ctx, ipOrigen))
                .orElseThrow(() -> new AccessDeniedException("no comparte el grupo"));
    }
}

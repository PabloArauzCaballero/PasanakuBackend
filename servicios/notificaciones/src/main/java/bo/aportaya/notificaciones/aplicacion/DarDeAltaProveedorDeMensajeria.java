package bo.aportaya.notificaciones.aplicacion;

import bo.aportaya.notificaciones.dominio.PlataformaDeMensajeria;
import bo.aportaya.notificaciones.infraestructura.PlataformaDeMensajeriaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ConflictoDeEstado;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sistemas › Proveedores · L11 (2026-12-12): registering a messaging provider. It is born INACTIVE: switching it into
 * routing is a separate decision. {@code referenciaCredenciales} is the NAME of the secret, never its value (rule
 * 90.3.1); the contract already restricts it to {@code ^[A-Z][A-Z0-9_]{2,119}$}, so a token cannot fit there.
 */
@Service
public class DarDeAltaProveedorDeMensajeria {

    /** The channels a provider can carry; IN_APP is the internal inbox and has no provider. */
    private static final Set<String> CANALES = Set.of("CORREO", "LLAMADA_VOZ", "PUSH", "SMS", "WHATSAPP");

    public record Alta(
            String codigo,
            String nombre,
            List<String> canales,
            String urlBase,
            String referenciaCredenciales,
            int limitePorSegundo,
            int prioridad) {}

    private final Datos datos;
    private final PlataformaDeMensajeriaRepositorio repo;

    public DarDeAltaProveedorDeMensajeria(Datos datos, PlataformaDeMensajeriaRepositorio repo) {
        this.datos = datos;
        this.repo = repo;
    }

    @Transactional
    public PlataformaDeMensajeria.Proveedor darDeAlta(Alta alta, ContextoSesion ctx) {
        if (alta.canales().isEmpty() || !CANALES.containsAll(alta.canales())) {
            throw new ErrorDeNegocio(CodigoError.de(83, 8), "Algun canal no lo puede llevar un proveedor.");
        }
        String canales =
                String.join(",", alta.canales().stream().distinct().sorted().toList());
        return datos.conContexto(
                        ctx,
                        dsl -> repo.darDeAlta(
                                dsl,
                                alta.codigo(),
                                alta.nombre().strip(),
                                canales,
                                alta.urlBase(),
                                alta.referenciaCredenciales(),
                                alta.limitePorSegundo(),
                                alta.prioridad()))
                .orElseThrow(
                        () -> new ConflictoDeEstado(CodigoError.de(83, 7), "Ya existe un proveedor con ese codigo."));
    }
}

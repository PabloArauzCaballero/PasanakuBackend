package bo.aportaya.identidad.web;

import bo.aportaya.identidad.web.generado.UsuariosDeSocioApi;
import bo.aportaya.identidad.web.generado.modelo.EntradaInvitacionDeSocio;
import bo.aportaya.identidad.web.generado.modelo.SalidaInvitacionDeSocio;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/**
 * MKT Ola 2 (CU-145): las rutas de {@link UsuariosDeSocioApi} con su permiso ya declarado y 501 hasta que el lote L3 de
 * {@code docs/trabajo/2026-12-05-marketplace-socios/OLA-2/LOTES-OLA-2.md} las implemente. Controlador aparte (prefijo
 * propio en {@code modelo.PREFIJOS}) para que la Ola 2 no comparta archivos con la Ola 1 (regla 70.4.9).
 *
 * <p>El permiso va desde el primer dia: {@code TodoEndpointDecideSuAcceso} no deja arrancar un endpoint sin el, y
 * la sabana de seguridad lo necesita para armar la sesion. Que un permiso alcance no autoriza el recurso: el lote
 * resuelve ademas el control a nivel de objeto (el rol del usuario EN ese socio) en cada pedido.
 */
@RestController
public class UsuariosDeSocioController implements UsuariosDeSocioApi {

    private static final ResponseEntity<Object> PENDIENTE =
            ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();

    @Override
    @Permiso("SERVICIO_PUBLICIDAD")
    public ResponseEntity<SalidaInvitacionDeSocio> invitarUsuarioDeSocio(
            UUID idempotencyKey, EntradaInvitacionDeSocio entradaInvitacionDeSocio) {
        return todaviaNo();
    }

    @Override
    @Permiso("SERVICIO_PUBLICIDAD")
    public ResponseEntity<Void> revocarAccesoDeSocio(UUID usuarioId, UUID idempotencyKey) {
        return todaviaNo();
    }

    @SuppressWarnings("unchecked")
    private static <T> ResponseEntity<T> todaviaNo() {
        return (ResponseEntity<T>) PENDIENTE;
    }
}

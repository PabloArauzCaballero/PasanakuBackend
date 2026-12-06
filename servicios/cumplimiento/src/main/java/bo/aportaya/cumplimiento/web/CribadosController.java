package bo.aportaya.cumplimiento.web;

import bo.aportaya.cumplimiento.web.generado.CribadosApi;
import bo.aportaya.cumplimiento.web.generado.modelo.Cribado;
import bo.aportaya.cumplimiento.web.generado.modelo.EntradaCribado;
import bo.aportaya.cumplimiento.web.generado.modelo.EntradaResolucionDeCribado;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/**
 * MKT Ola 2 (CU-143): las rutas de {@link CribadosApi} con su permiso ya declarado y 501 hasta que el lote L3 de
 * {@code docs/trabajo/2026-12-05-marketplace-socios/OLA-2/LOTES-OLA-2.md} las implemente. Controlador aparte (prefijo
 * propio en {@code modelo.PREFIJOS}) para que la Ola 2 no comparta archivos con la Ola 1 (regla 70.4.9).
 *
 * <p>El permiso va desde el primer dia: {@code TodoEndpointDecideSuAcceso} no deja arrancar un endpoint sin el, y
 * la sabana de seguridad lo necesita para armar la sesion. Que un permiso alcance no autoriza el recurso: el lote
 * resuelve ademas el control a nivel de objeto (el rol del usuario EN ese socio) en cada pedido.
 */
@RestController
public class CribadosController implements CribadosApi {

    private static final ResponseEntity<Object> PENDIENTE =
            ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();

    @Override
    @Permiso("SERVICIO_PUBLICIDAD")
    @PermisoAlternativo("OFICIAL_CUMPLIMIENTO")
    public ResponseEntity<Cribado> consultarCribado(UUID cribadoId) {
        return todaviaNo();
    }

    @Override
    @Permiso("SERVICIO_PUBLICIDAD")
    public ResponseEntity<Cribado> cribarContraparte(UUID idempotencyKey, EntradaCribado entradaCribado) {
        return todaviaNo();
    }

    @Override
    @Permiso("OFICIAL_CUMPLIMIENTO")
    public ResponseEntity<Cribado> resolverCribado(
            UUID cribadoId, UUID idempotencyKey, EntradaResolucionDeCribado entradaResolucionDeCribado) {
        return todaviaNo();
    }

    @SuppressWarnings("unchecked")
    private static <T> ResponseEntity<T> todaviaNo() {
        return (ResponseEntity<T>) PENDIENTE;
    }
}

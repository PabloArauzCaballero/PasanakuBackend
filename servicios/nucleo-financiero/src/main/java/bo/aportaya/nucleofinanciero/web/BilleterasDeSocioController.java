package bo.aportaya.nucleofinanciero.web;

import bo.aportaya.nucleofinanciero.web.generado.BilleterasDeSocioApi;
import bo.aportaya.nucleofinanciero.web.generado.modelo.BilleteraDeSocio;
import bo.aportaya.nucleofinanciero.web.generado.modelo.CuentaBancariaDeSocio;
import bo.aportaya.nucleofinanciero.web.generado.modelo.EntradaCuentaBancariaDeSocio;
import bo.aportaya.nucleofinanciero.web.generado.modelo.EntradaRetiroDeSocio;
import bo.aportaya.nucleofinanciero.web.generado.modelo.EntradaVerificacionDeCuentaDeSocio;
import bo.aportaya.nucleofinanciero.web.generado.modelo.PaginaDeMovimientosDeSocio;
import bo.aportaya.nucleofinanciero.web.generado.modelo.PaginaDeRetirosDeSocio;
import bo.aportaya.nucleofinanciero.web.generado.modelo.RetiroDeSocio;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/**
 * MKT Ola 2 (CU-148 y CU-149): las rutas de {@link BilleterasDeSocioApi} con su permiso ya declarado y 501 hasta que el lote L2 de
 * {@code docs/trabajo/2026-12-05-marketplace-socios/OLA-2/LOTES-OLA-2.md} las implemente. Controlador aparte (prefijo
 * propio en {@code modelo.PREFIJOS}) para que la Ola 2 no comparta archivos con la Ola 1 (regla 70.4.9).
 *
 * <p>El permiso va desde el primer dia: {@code TodoEndpointDecideSuAcceso} no deja arrancar un endpoint sin el, y
 * la sabana de seguridad lo necesita para armar la sesion. Que un permiso alcance no autoriza el recurso: el lote
 * resuelve ademas el control a nivel de objeto (el rol del usuario EN ese socio) en cada pedido.
 */
@RestController
public class BilleterasDeSocioController implements BilleterasDeSocioApi {

    private static final ResponseEntity<Object> PENDIENTE =
            ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).build();

    @Override
    @Permiso("PORTAL_SOCIO")
    public ResponseEntity<BilleteraDeSocio> consultarBilleteraDeSocio(UUID socioId) {
        return todaviaNo();
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    @PermisoAlternativo({"PUBLICIDAD_ANUNCIANTES", "SERVICIO_PUBLICIDAD"})
    public ResponseEntity<CuentaBancariaDeSocio> consultarCuentaBancariaDeSocio(UUID socioId) {
        return todaviaNo();
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    public ResponseEntity<PaginaDeMovimientosDeSocio> listarMovimientosDeSocio(
            UUID socioId, LocalDate desde, LocalDate hasta, Integer limite, String cursor) {
        return todaviaNo();
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    public ResponseEntity<PaginaDeRetirosDeSocio> listarRetirosDeSocio(UUID socioId, Integer limite, String cursor) {
        return todaviaNo();
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    @PermisoAlternativo("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<CuentaBancariaDeSocio> registrarCuentaBancariaDeSocio(
            UUID socioId, UUID idempotencyKey, EntradaCuentaBancariaDeSocio entradaCuentaBancariaDeSocio) {
        return todaviaNo();
    }

    @Override
    @Permiso("PORTAL_SOCIO")
    public ResponseEntity<RetiroDeSocio> solicitarRetiroDeSocio(
            UUID socioId, UUID idempotencyKey, EntradaRetiroDeSocio entradaRetiroDeSocio) {
        return todaviaNo();
    }

    @Override
    @Permiso("PUBLICIDAD_ANUNCIANTES")
    public ResponseEntity<CuentaBancariaDeSocio> verificarCuentaBancariaDeSocio(
            UUID socioId, UUID idempotencyKey, EntradaVerificacionDeCuentaDeSocio entradaVerificacionDeCuentaDeSocio) {
        return todaviaNo();
    }

    @SuppressWarnings("unchecked")
    private static <T> ResponseEntity<T> todaviaNo() {
        return (ResponseEntity<T>) PENDIENTE;
    }
}

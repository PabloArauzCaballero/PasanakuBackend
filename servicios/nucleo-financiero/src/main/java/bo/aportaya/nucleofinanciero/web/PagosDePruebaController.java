package bo.aportaya.nucleofinanciero.web;

import bo.aportaya.nucleofinanciero.aplicacion.DesembolsoDePrueba;
import bo.aportaya.nucleofinanciero.aplicacion.OrdenesPorSimular;
import bo.aportaya.nucleofinanciero.aplicacion.OrdenesPorSimular.Clase;
import bo.aportaya.nucleofinanciero.aplicacion.QrDeNegocioDePrueba;
import bo.aportaya.nucleofinanciero.aplicacion.SimulacionDeOperacion;
import bo.aportaya.nucleofinanciero.web.generado.PagosDePruebaApi;
import bo.aportaya.nucleofinanciero.web.generado.modelo.EntradaDesembolsoDePrueba;
import bo.aportaya.nucleofinanciero.web.generado.modelo.EntradaQrDeNegocioDePrueba;
import bo.aportaya.nucleofinanciero.web.generado.modelo.MiRetiro;
import bo.aportaya.nucleofinanciero.web.generado.modelo.OrdenPorSimular;
import bo.aportaya.nucleofinanciero.web.generado.modelo.OrdenSimulada;
import bo.aportaya.nucleofinanciero.web.generado.modelo.PaginaDeOrdenesPorSimular;
import bo.aportaya.nucleofinanciero.web.generado.modelo.SalidaQrEmitido;
import bo.aportaya.plataforma.web.errores.ErrorApi;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/**
 * Las simulaciones de dinero de los ambientes de prueba (2.2.0). Donde no hay doble, cada operacion se ve igual que una ruta
 * que no existe: mismo 404 y mismo cuerpo que {@link RecargasDePruebaController}.
 */
@RestController
public class PagosDePruebaController implements PagosDePruebaApi {

    private final ObjectProvider<DesembolsoDePrueba> desembolso;
    private final ObjectProvider<QrDeNegocioDePrueba> negocio;
    private final ObjectProvider<SimulacionDeOperacion> operacion;
    private final ObjectProvider<OrdenesPorSimular> ordenes;
    private final SesionDeLaPeticion sesion;

    public PagosDePruebaController(
            ObjectProvider<DesembolsoDePrueba> desembolso,
            ObjectProvider<QrDeNegocioDePrueba> negocio,
            ObjectProvider<SimulacionDeOperacion> operacion,
            ObjectProvider<OrdenesPorSimular> ordenes,
            SesionDeLaPeticion sesion) {
        this.desembolso = desembolso;
        this.negocio = negocio;
        this.operacion = operacion;
        this.ordenes = ordenes;
        this.sesion = sesion;
    }

    @Override
    @Permiso("BILLETERA_OPERAR")
    @PermisoAlternativo({"PORTAL_SOCIO"})
    public ResponseEntity<MiRetiro> simularDesembolso(
            UUID ordenId, UUID idempotencyKey, EntradaDesembolsoDePrueba cuerpo) {
        if (!desembolso.getObject().disponible()) {
            return noExiste();
        }
        Traza.marcarCasoDeUso("CU-11", ordenId.toString());
        boolean pagado = cuerpo.getResultado() == EntradaDesembolsoDePrueba.ResultadoEnum.PAGADO;
        return ResponseEntity.ok(
                RutasDeRetirosPropios.retiro(desembolso.getObject().terminar(ordenId, pagado, sesion.actual())));
    }

    @Override
    @Permiso("BILLETERA_OPERAR")
    public ResponseEntity<SalidaQrEmitido> emitirQrDeNegocioDePrueba(EntradaQrDeNegocioDePrueba cuerpo) {
        if (!negocio.getObject().disponible()) {
            return noExiste();
        }
        Traza.marcarCasoDeUso("CU-12", "qr-de-negocio-de-prueba");
        return QrDeLaBilletera.emitido(negocio.getObject()
                .emitir(
                        MapeoDeBilletera.dineroOpcional(cuerpo.getMonto()),
                        Optional.ofNullable(cuerpo.getConcepto()),
                        sesion.actual()));
    }

    @Override
    @Permiso("RECARGA_ACREDITAR")
    public ResponseEntity<PaginaDeOrdenesPorSimular> listarRecargasPorSimular(
            Integer limite, OffsetDateTime despuesDeFecha, UUID despuesDeId) {
        if (!operacion.getObject().simulaRecargas()) {
            return noExiste();
        }
        Traza.marcarCasoDeUso("CU-10", "recargas-por-simular");
        return pagina(Clase.RECARGA, limite, despuesDeFecha, despuesDeId);
    }

    @Override
    @Permiso("RECARGA_ACREDITAR")
    public ResponseEntity<OrdenSimulada> simularPagoDeRecargaAjena(UUID ordenId, UUID idempotencyKey) {
        if (!operacion.getObject().simulaRecargas()) {
            return noExiste();
        }
        Traza.marcarCasoDeUso("CU-10", ordenId.toString());
        operacion.getObject().acreditarRecarga(ordenId, OrigenDeLaPeticion.ip(), sesion.actual());
        return simulada(ordenId, OrdenSimulada.EstadoEnum.ACREDITADA);
    }

    @Override
    @Permiso("RECARGA_ACREDITAR")
    public ResponseEntity<OrdenSimulada> simularRechazoDeRecargaAjena(UUID ordenId, UUID idempotencyKey) {
        if (!operacion.getObject().simulaRecargas()) {
            return noExiste();
        }
        Traza.marcarCasoDeUso("CU-10", ordenId.toString());
        operacion.getObject().rechazarRecarga(ordenId, OrigenDeLaPeticion.ip(), sesion.actual());
        return simulada(ordenId, OrdenSimulada.EstadoEnum.RECHAZADA);
    }

    @Override
    @Permiso("ENTREGA_EJECUTAR")
    public ResponseEntity<PaginaDeOrdenesPorSimular> listarRetirosPorSimular(
            Integer limite, OffsetDateTime despuesDeFecha, UUID despuesDeId) {
        if (!operacion.getObject().simulaRetiros()) {
            return noExiste();
        }
        Traza.marcarCasoDeUso("CU-11", "retiros-por-simular");
        return pagina(Clase.RETIRO, limite, despuesDeFecha, despuesDeId);
    }

    @Override
    @Permiso("ENTREGA_EJECUTAR")
    public ResponseEntity<OrdenSimulada> simularDesembolsoAjeno(
            UUID ordenId, UUID idempotencyKey, EntradaDesembolsoDePrueba cuerpo) {
        if (!operacion.getObject().simulaRetiros()) {
            return noExiste();
        }
        Traza.marcarCasoDeUso("CU-11", ordenId.toString());
        boolean pagado = cuerpo.getResultado() == EntradaDesembolsoDePrueba.ResultadoEnum.PAGADO;
        operacion.getObject().terminarRetiro(ordenId, pagado, OrigenDeLaPeticion.ip(), sesion.actual());
        return simulada(ordenId, pagado ? OrdenSimulada.EstadoEnum.PAGADA : OrdenSimulada.EstadoEnum.RECHAZADA);
    }

    private ResponseEntity<PaginaDeOrdenesPorSimular> pagina(
            Clase clase, Integer limite, OffsetDateTime despuesDeFecha, UUID despuesDeId) {
        var pagina = ordenes.getObject()
                .listar(
                        clase,
                        limite,
                        Optional.ofNullable(despuesDeFecha),
                        Optional.ofNullable(despuesDeId),
                        OrigenDeLaPeticion.ip(),
                        sesion.actual());
        var salida = new PaginaDeOrdenesPorSimular();
        salida.setItems(pagina.items().stream()
                .map(o -> new OrdenPorSimular(o.ordenId(), MapeoDeBilletera.dinero(o.monto()), o.solicitadaEn()))
                .toList());
        pagina.ultima().ifPresent(u -> {
            salida.setProximoFecha(u.solicitadaEn());
            salida.setProximoId(u.ordenId());
        });
        return ResponseEntity.ok(salida);
    }

    private static ResponseEntity<OrdenSimulada> simulada(UUID ordenId, OrdenSimulada.EstadoEnum estado) {
        return ResponseEntity.ok(new OrdenSimulada(ordenId, estado));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static <T> ResponseEntity<T> noExiste() {
        return (ResponseEntity) ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ErrorApi.de("AP-VAL-05", "Esa ruta no existe.", Traza.actual()));
    }
}

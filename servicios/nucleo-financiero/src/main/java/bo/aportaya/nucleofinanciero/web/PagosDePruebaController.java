package bo.aportaya.nucleofinanciero.web;

import bo.aportaya.nucleofinanciero.aplicacion.DesembolsoDePrueba;
import bo.aportaya.nucleofinanciero.aplicacion.QrDeNegocioDePrueba;
import bo.aportaya.nucleofinanciero.web.generado.PagosDePruebaApi;
import bo.aportaya.nucleofinanciero.web.generado.modelo.EntradaDesembolsoDePrueba;
import bo.aportaya.nucleofinanciero.web.generado.modelo.EntradaQrDeNegocioDePrueba;
import bo.aportaya.nucleofinanciero.web.generado.modelo.MiRetiro;
import bo.aportaya.nucleofinanciero.web.generado.modelo.SalidaQrEmitido;
import bo.aportaya.plataforma.web.errores.ErrorApi;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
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
    private final SesionDeLaPeticion sesion;

    public PagosDePruebaController(
            ObjectProvider<DesembolsoDePrueba> desembolso,
            ObjectProvider<QrDeNegocioDePrueba> negocio,
            SesionDeLaPeticion sesion) {
        this.desembolso = desembolso;
        this.negocio = negocio;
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

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static <T> ResponseEntity<T> noExiste() {
        return (ResponseEntity) ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ErrorApi.de("AP-VAL-05", "Esa ruta no existe.", Traza.actual()));
    }
}

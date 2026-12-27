package bo.aportaya.nucleofinanciero.web;

import bo.aportaya.nucleofinanciero.aplicacion.CU15DescargarExtracto;
import bo.aportaya.nucleofinanciero.aplicacion.CU15DescargarExtracto.Formato;
import bo.aportaya.nucleofinanciero.aplicacion.CU15DescargarExtracto.Motivo;
import bo.aportaya.nucleofinanciero.web.generado.ExtractosApi;
import bo.aportaya.nucleofinanciero.web.generado.modelo.EntradaComprobacionDeExtracto;
import bo.aportaya.nucleofinanciero.web.generado.modelo.EntradaDescargaDeExtracto;
import bo.aportaya.nucleofinanciero.web.generado.modelo.SalidaComprobacionDeExtracto;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.PermitidoEnRestriccion;
import bo.aportaya.plataforma.web.seguridad.Publico;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** CU-15 · Bajar el extracto y, sin sesion, comprobar que es autentico. */
@RestController
public class ExtractosController implements ExtractosApi {

    private static final UUID PROCESO_PUBLICO = UUID.fromString("00000000-0000-0000-0000-0000000000f6");
    private static final MediaType CSV = MediaType.parseMediaType("text/csv;charset=UTF-8");

    private final CU15DescargarExtracto cu15;
    private final SesionDeLaPeticion sesion;
    private final boolean suspendidaBajaSuExtracto;

    public ExtractosController(
            CU15DescargarExtracto cu15,
            SesionDeLaPeticion sesion,
            @Value("${aportaya.cuenta-suspendida.bajar-extracto}") boolean suspendidaBajaSuExtracto) {
        this.cu15 = cu15;
        this.sesion = sesion;
        this.suspendidaBajaSuExtracto = suspendidaBajaSuExtracto;
    }

    // CU-134: una cuenta suspendida llega hasta aca para que se le diga a quien pedirlo; bajarlo depende del
    // interruptor.
    @Override
    @Permiso("BILLETERA_VER")
    @PermisoAlternativo({"BILLETERA_VER_TERCEROS"})
    @PermitidoEnRestriccion
    public ResponseEntity<Resource> descargarExtracto(EntradaDescargaDeExtracto cuerpo) {
        Traza.marcarCasoDeUso("CU-15", cuerpo.getCuentaBilleteraId().toString());
        boolean restringida = sesion.restringida();
        if (restringida && !suspendidaBajaSuExtracto) {
            // Sin decir por que: el motivo lo ve en su medida, no en un extracto.
            throw new ErrorDeNegocio(
                    CodigoError.de(15, 9), "Por ahora no podés bajar tu extracto desde acá. Pedíselo a Soporte.");
        }
        var archivo = cu15.descargar(
                new CU15DescargarExtracto.Pedido(
                        cuerpo.getCuentaBilleteraId(),
                        cuerpo.getDesde(),
                        cuerpo.getHasta(),
                        Formato.valueOf(cuerpo.getFormato().getValue()),
                        Optional.ofNullable(cuerpo.getMotivo()).map(m -> Motivo.valueOf(m.getValue())),
                        // Con la cuenta suspendida, solo lo propio: aunque su rol alcance a otras personas.
                        !restringida && sesion.permisos().contains("BILLETERA_VER_TERCEROS"),
                        OrigenDeLaPeticion.ip()),
                sesion.actual());
        return ResponseEntity.ok()
                .contentType(archivo.formato() == Formato.PDF ? MediaType.APPLICATION_PDF : CSV)
                .contentLength(archivo.contenido().length)
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment()
                                .filename(archivo.nombre())
                                .build()
                                .toString())
                .header("X-Content-Type-Options", "nosniff")
                // Un extracto no se queda en la cache del navegador ni en la de un intermediario.
                .cacheControl(CacheControl.noStore())
                .body(new ByteArrayResource(archivo.contenido()));
    }

    @Override
    @Publico(
            "CU-15: el banco que recibe el extracto lo comprueba sin tener cuenta; no se le dice de quien es ni cuanto")
    public ResponseEntity<SalidaComprobacionDeExtracto> comprobarExtracto(EntradaComprobacionDeExtracto cuerpo) {
        Traza.marcarCasoDeUso("CU-15", "comprobacion");
        var sistema =
                ContextoSesion.deSistema(PROCESO_PUBLICO, new bo.aportaya.plataforma.dominio.Traza(Traza.actual()));
        var respuesta = new SalidaComprobacionDeExtracto();
        respuesta.setAutentico(false);
        cu15.comprobar(cuerpo.getCodigo(), sistema).ifPresent(c -> {
            respuesta.setAutentico(true);
            respuesta.setEmitidoEn(c.emitidoEn());
            respuesta.setDesde(c.desde());
            respuesta.setHasta(c.hasta());
            respuesta.setHuellaDelArchivo(c.huellaDelArchivo());
        });
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(respuesta);
    }
}

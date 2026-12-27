package bo.aportaya.auditoria.web;

import bo.aportaya.auditoria.aplicacion.CU159GestionarIncidente;
import bo.aportaya.auditoria.aplicacion.CU189RegistrarErrorDeCliente;
import bo.aportaya.auditoria.aplicacion.CU190AtenderErroresDeClientes;
import bo.aportaya.auditoria.aplicacion.ConsultarOperacionDePlataforma;
import bo.aportaya.auditoria.aplicacion.FirmaRechazada;
import bo.aportaya.auditoria.aplicacion.RegistrarOperacionDePlataforma;
import bo.aportaya.auditoria.web.generado.modelo.EntradaRegistroFirmado;
import bo.aportaya.auditoria.web.generado.modelo.HistorialDeDespliegues;
import bo.aportaya.auditoria.web.generado.modelo.ListaDeRespaldos;
import bo.aportaya.auditoria.web.generado.modelo.SalidaRegistroDeOperacion;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.Publico;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/**
 * L6 · {@code /plataforma}: deployments and backups (signed receivers + reads) and, through {@link RutasDeIncidentes},
 * CU-159. A new prefix and controller so {@code IndicadoresController} stays untouched: the generator groups operations
 * by first path segment, and {@code /indicadores/...} would have landed in its interface.
 *
 * <p>The two receivers have no session: the host script has no user. What protects them is the HMAC signature, checked
 * before any query; a refusal is a bare 401 that does not say whether the signature, the secret or the clock failed.
 */
@RestController
public class PlataformaController extends RutasDeErroresDeCliente {

    /** Fixed process id for the signed receivers, so the bitacora shows everything that came in through this door. */
    static final UUID PROCESO_DEL_REGISTRO = UUID.fromString("00000000-0000-0000-0000-00000000a6a6");

    private final RegistrarOperacionDePlataforma registrar;
    private final ConsultarOperacionDePlataforma consultar;
    private final SesionDeLaPeticion sesion;

    public PlataformaController(
            RegistrarOperacionDePlataforma registrar,
            ConsultarOperacionDePlataforma consultar,
            CU159GestionarIncidente cu159,
            CU189RegistrarErrorDeCliente cu189,
            CU190AtenderErroresDeClientes cu190,
            bo.aportaya.auditoria.aplicacion.CU191AtenderColasMuertas cu191,
            SesionDeLaPeticion sesion) {
        super(cu189, cu190, cu159, cu191, sesion);
        this.registrar = registrar;
        this.consultar = consultar;
        this.sesion = sesion;
    }

    @Override
    @Publico("L6: el autodespliegue del host no tiene sesion; lo autentica la firma HMAC")
    public ResponseEntity<SalidaRegistroDeOperacion> registrarDespliegue(EntradaRegistroFirmado e) {
        Traza.marcarCasoDeUso("L6-DESPLIEGUE", "registro");
        return firmado(() -> registrar.despliegue(e.getCargaUtil(), e.getFirma(), sistema()));
    }

    @Override
    @Publico("L6: el paso de respaldo y el ensayo de restauracion no tienen sesion; los autentica la firma HMAC")
    public ResponseEntity<SalidaRegistroDeOperacion> registrarRespaldo(EntradaRegistroFirmado e) {
        Traza.marcarCasoDeUso("L6-RESPALDO", "registro");
        return firmado(() -> registrar.respaldo(e.getCargaUtil(), e.getFirma(), sistema()));
    }

    @Override
    @Permiso("TABLERO_SISTEMAS_VER")
    @PermisoAlternativo({"AUDITORIA_LEER"})
    public ResponseEntity<HistorialDeDespliegues> listarDespliegues(Integer dias, String servicio) {
        Traza.marcarCasoDeUso("TABLERO-SISTEMAS", "plataforma/despliegues");
        var historial = consultar.despliegues(dias == null ? 30 : dias, Optional.ofNullable(servicio), sesion.actual());
        return ResponseEntity.ok(MapeoDePlataforma.aContrato(historial));
    }

    @Override
    @Permiso("TABLERO_SISTEMAS_VER")
    @PermisoAlternativo({"AUDITORIA_LEER"})
    public ResponseEntity<ListaDeRespaldos> listarRespaldos(Integer limite) {
        Traza.marcarCasoDeUso("TABLERO-SISTEMAS", "plataforma/respaldos");
        return ResponseEntity.ok(
                MapeoDePlataforma.aContrato(consultar.respaldos(limite == null ? 50 : limite, sesion.actual())));
    }

    private static ResponseEntity<SalidaRegistroDeOperacion> firmado(
            Supplier<bo.aportaya.auditoria.dominio.RegistroDeOperacion> registro) {
        try {
            var r = registro.get();
            return ResponseEntity.status(r.duplicado() ? HttpStatus.OK : HttpStatus.CREATED)
                    .body(MapeoDePlataforma.aContrato(r));
        } catch (FirmaRechazada rechazada) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
    }

    private static ContextoSesion sistema() {
        return ContextoSesion.deSistema(PROCESO_DEL_REGISTRO, new bo.aportaya.plataforma.dominio.Traza(Traza.actual()));
    }
}

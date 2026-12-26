package bo.aportaya.organizador.web;

import bo.aportaya.organizador.aplicacion.CU93SancionarOrganizador;
import bo.aportaya.organizador.aplicacion.ReclamosEnCurso;
import bo.aportaya.organizador.web.generado.modelo.EntradaApelacion;
import bo.aportaya.organizador.web.generado.modelo.EntradaResolucion;
import bo.aportaya.organizador.web.generado.modelo.EntradaSancion;
import bo.aportaya.organizador.web.generado.modelo.SalidaApelacion;
import bo.aportaya.organizador.web.generado.modelo.SalidaResolucion;
import bo.aportaya.organizador.web.generado.modelo.SalidaSancion;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/**
 * Las paginas de {@code /organizadores} que sobreviven a D25: la sancion y su apelacion (CU-93).
 *
 * <p>Sancionar y resolver la apelacion son operaciones distintas con permisos distintos
 * a proposito: **quien decide no resuelve su propia apelacion** (R-SEG-04). Que sean dos
 * rutas es lo que permite exigirlo.
 */
@RestController
public class OrganizadoresController extends RutasRetiradasDeOrganizador {

    private final CU93SancionarOrganizador cu93;
    private final ReclamosEnCurso reclamos;
    private final SesionDeLaPeticion sesion;

    public OrganizadoresController(CU93SancionarOrganizador cu93, ReclamosEnCurso reclamos, SesionDeLaPeticion sesion) {
        super();
        this.cu93 = cu93;
        this.reclamos = reclamos;
        this.sesion = sesion;
    }

    @Override
    @Permiso("ORGANIZADOR_SANCION_APLICAR")
    public ResponseEntity<SalidaSancion> sancionarOrganizador(UUID organizadorId, EntradaSancion cuerpo) {
        Traza.marcarCasoDeUso("CU-93", organizadorId.toString());
        reclamos.exigirQueNoFrene(organizadorId, sesion.actual()); // H13.S1.M6: reclamo en curso != sancion firme
        var salida = cu93.sancionar(
                new CU93SancionarOrganizador.EntradaSancion(
                        organizadorId,
                        Optional.ofNullable(cuerpo.getEvaluacionId()),
                        cuerpo.getTipo().getValue(),
                        cuerpo.getMotivo(),
                        Optional.ofNullable(cuerpo.getDuracionDias()).map(Duration::ofDays)),
                sesion.actual());

        var respuesta = new SalidaSancion();
        respuesta.setSancionId(salida.sancionId());
        respuesta.setTipo(salida.tipo());
        respuesta.setEstadoDelOrganizador(salida.estadoDelOrganizador());
        respuesta.setPuedeApelarHasta(salida.puedeApelarHasta());
        return ResponseEntity.status(HttpStatus.CREATED).body(respuesta);
    }

    @Override
    @Permiso("ORGANIZADOR")
    public ResponseEntity<SalidaApelacion> apelarSancion(UUID sancionId, EntradaApelacion cuerpo) {
        Traza.marcarCasoDeUso("CU-93", sancionId.toString());

        var salida = cu93.apelar(
                new CU93SancionarOrganizador.EntradaApelacion(
                        sancionId, cuerpo.getArgumento(), cuerpo.getEvidenciasJson()),
                sesion.actual());

        var respuesta = new SalidaApelacion();
        respuesta.setApelacionId(salida.apelacionId());
        respuesta.setEstado(salida.estado());
        respuesta.setEsNueva(salida.esNueva());

        var estado = salida.esNueva() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(estado).body(respuesta);
    }

    @Override
    @Permiso("ORGANIZADOR_APELACION_RESOLVER")
    public ResponseEntity<SalidaResolucion> resolverApelacion(UUID sancionId, EntradaResolucion cuerpo) {
        Traza.marcarCasoDeUso("CU-93", sancionId.toString());

        var salida = cu93.resolver(
                new CU93SancionarOrganizador.EntradaResolucion(
                        sancionId,
                        Boolean.TRUE.equals(cuerpo.getAceptada()),
                        cuerpo.getArgumento(),
                        cuerpo.getEvidenciasJson(),
                        cuerpo.getResolucion()),
                sesion.actual());

        var respuesta = new SalidaResolucion();
        respuesta.setApelacionId(salida.apelacionId());
        respuesta.setEstadoDeLaApelacion(
                SalidaResolucion.EstadoDeLaApelacionEnum.fromValue(salida.estadoDeLaApelacion()));
        respuesta.setEstadoDeLaSancion(SalidaResolucion.EstadoDeLaSancionEnum.fromValue(salida.estadoDeLaSancion()));
        return ResponseEntity.ok(respuesta);
    }
}

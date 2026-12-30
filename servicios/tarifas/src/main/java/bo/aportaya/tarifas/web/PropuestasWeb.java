package bo.aportaya.tarifas.web;

import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import bo.aportaya.tarifas.aplicacion.CU34ProponerTarifario;
import bo.aportaya.tarifas.aplicacion.CU34PublicarTarifario;
import bo.aportaya.tarifas.dominio.Propuesta;
import bo.aportaya.tarifas.web.generado.modelo.EntradaDevolucionDePropuesta;
import bo.aportaya.tarifas.web.generado.modelo.EntradaPublicacion;
import bo.aportaya.tarifas.web.generado.modelo.PaginaDePropuestas;
import bo.aportaya.tarifas.web.generado.modelo.PropuestaDeTarifario;
import bo.aportaya.tarifas.web.generado.modelo.SalidaPublicacion;
import java.math.BigDecimal;
import java.net.URI;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

/**
 * CU-34 en el borde: proponer, publicar y devolver un tarifario. El {@code @Permiso} vive en {@link TarifasController}. Quien
 * propone y quien decide salen del token.
 */
@Component
class PropuestasWeb {

    private final CU34ProponerTarifario cu34;
    private final SesionDeLaPeticion sesion;

    PropuestasWeb(CU34ProponerTarifario cu34, SesionDeLaPeticion sesion) {
        this.cu34 = cu34;
        this.sesion = sesion;
    }

    ResponseEntity<PropuestaDeTarifario> proponer(EntradaPublicacion cuerpo, UUID idempotencyKey) {
        Traza.marcarCasoDeUso("CU-34", cuerpo.getNombre());
        var propuesta = cu34.proponer(entrada(cuerpo), idempotencyKey, sesion.actual());
        return ResponseEntity.status(HttpStatus.CREATED).body(salida(propuesta));
    }

    ResponseEntity<SalidaPublicacion> publicar(UUID propuestaId) {
        Traza.marcarCasoDeUso("CU-34", propuestaId.toString());
        var salida = cu34.publicar(propuestaId, sesion.actual());
        var respuesta = new SalidaPublicacion();
        respuesta.setTarifarioNuevoId(salida.tarifarioNuevoId());
        respuesta.setCambioId(salida.cambioId());
        respuesta.setVersion(salida.version());
        respuesta.setEstado(SalidaPublicacion.EstadoEnum.fromValue(salida.estado()));
        respuesta.setEntraEnVigencia(salida.entraEnVigencia());
        respuesta.setRequierePreaviso(salida.requierePreaviso());
        return ResponseEntity.status(HttpStatus.CREATED).body(respuesta);
    }

    ResponseEntity<PropuestaDeTarifario> devolver(UUID propuestaId, EntradaDevolucionDePropuesta cuerpo) {
        Traza.marcarCasoDeUso("CU-34", propuestaId.toString());
        return ResponseEntity.ok(salida(cu34.devolver(propuestaId, cuerpo.getMotivo(), sesion.actual())));
    }

    ResponseEntity<PaginaDePropuestas> listar(String estado, Integer limite, OffsetDateTime antesDe, UUID antesDeId) {
        Traza.marcarCasoDeUso("CU-34", "propuestas");
        var pagina = cu34.listar(
                estado, Optional.ofNullable(antesDe), Optional.ofNullable(antesDeId), limite, sesion.actual());
        var respuesta = new PaginaDePropuestas();
        respuesta.setItems(pagina.items().stream().map(PropuestasWeb::salida).toList());
        respuesta.setProximoAntesDe(pagina.proximoAntesDe().orElse(null));
        respuesta.setProximoAntesDeId(pagina.proximoAntesDeId().orElse(null));
        return ResponseEntity.ok(respuesta);
    }

    private static CU34PublicarTarifario.EntradaPublicacion entrada(EntradaPublicacion cuerpo) {
        return new CU34PublicarTarifario.EntradaPublicacion(
                cuerpo.getTarifarioBaseId(),
                cuerpo.getNombre(),
                cuerpo.getTipoCambio().getValue(),
                cuerpo.getDiasPreaviso(),
                null,
                cuerpo.getActaComite(),
                texto(cuerpo.getUrlPublicacion()),
                cuerpo.getHashDocumento(),
                cuerpo.getCanalAviso(),
                Boolean.TRUE.equals(cuerpo.getPermiteRescisionSinCosto()),
                "{}",
                "{}",
                cuerpo.getDeltaIngresoEstimado() == null
                        ? BigDecimal.ZERO
                        : new BigDecimal(cuerpo.getDeltaIngresoEstimado()),
                cuerpo.getUsuariosImpactados() == null ? 0 : cuerpo.getUsuariosImpactados(),
                // Opcional: si contradice la moneda del tarifario base, 400 AP-VAL-01.
                cuerpo.getMoneda() == null ? null : cuerpo.getMoneda().getValue());
    }

    private static String texto(URI uri) {
        return uri.toString();
    }

    private static PropuestaDeTarifario salida(Propuesta p) {
        var s = new PropuestaDeTarifario();
        s.setId(p.id());
        s.setTarifarioBaseId(p.tarifarioBaseId());
        s.setCodigo(p.codigo());
        s.setNombre(p.nombre());
        s.setTipoCambio(PropuestaDeTarifario.TipoCambioEnum.fromValue(p.tipoCambio()));
        s.setDiasPreaviso(p.diasPreaviso());
        s.setActaComite(p.actaComite());
        s.setUrlPublicacion(p.urlPublicacion());
        s.setHashDocumento(p.hashDocumento());
        s.setCanalAviso(p.canalAviso());
        s.setPermiteRescisionSinCosto(p.permiteRescisionSinCosto());
        s.setDeltaIngresoEstimado(p.deltaIngresoEstimado().setScale(2).toPlainString());
        s.setMoneda(PropuestaDeTarifario.MonedaEnum.fromValue(p.moneda()));
        s.setUsuariosImpactados(p.usuariosImpactados());
        s.setEstado(PropuestaDeTarifario.EstadoEnum.fromValue(p.estado()));
        s.setPropuestaPor(p.propuestaPor());
        s.setPropuestaEn(p.propuestaEn());
        s.setResueltaPor(p.resueltaPor());
        s.setResueltaEn(p.resueltaEn());
        s.setMotivoDevolucion(p.motivoDevolucion());
        s.setTarifarioId(p.tarifarioId());
        return s;
    }
}

package bo.aportaya.cumplimiento.web;

import bo.aportaya.cumplimiento.cribados.aplicacion.CU143ConsultarCribado;
import bo.aportaya.cumplimiento.cribados.aplicacion.CU143CribarContraparte;
import bo.aportaya.cumplimiento.cribados.aplicacion.CU143ResolverCribado;
import bo.aportaya.cumplimiento.cribados.aplicacion.ControlDePersonas;
import bo.aportaya.cumplimiento.cribados.aplicacion.LiberarSalidas;
import bo.aportaya.cumplimiento.cribados.dominio.FichaDeCribado;
import bo.aportaya.cumplimiento.cribados.dominio.FuenteDeListas;
import bo.aportaya.cumplimiento.cribados.dominio.SituacionDelControl.Estado;
import bo.aportaya.cumplimiento.web.generado.CribadosApi;
import bo.aportaya.cumplimiento.web.generado.modelo.ControlDePersonasVista;
import bo.aportaya.cumplimiento.web.generado.modelo.ControlDePersonasVista.EstadoEnum;
import bo.aportaya.cumplimiento.web.generado.modelo.Cribado;
import bo.aportaya.cumplimiento.web.generado.modelo.EntradaCribado;
import bo.aportaya.cumplimiento.web.generado.modelo.EntradaLiberacionDeSalidas;
import bo.aportaya.cumplimiento.web.generado.modelo.EntradaResolucionDeCribado;
import bo.aportaya.plataforma.web.errores.ErrorApi;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestController;

/**
 * MKT Ola 2 · CU-143 (lado cumplimiento): el cribado de contrapartes contra las listas restrictivas.
 *
 * <p>Cribar lo pide SOLO publicidad; consultar, publicidad o el oficial; resolver, SOLO el oficial de cumplimiento
 * (BFLA: el servicio que pidio el cribado no puede declararse limpio). La respuesta no lleva nombres, NIT ni el motivo
 * de la coincidencia (deber de reserva).
 *
 * <p>Listas no disponibles → {@code 503} AP-CU143-08 con {@code Retry-After} y sin fila: el cribado falla cerrado.
 */
@RestController
public class CribadosController implements CribadosApi {

    private final CU143CribarContraparte cribar;
    private static final String OFICIAL = "OFICIAL_CUMPLIMIENTO";

    private final CU143ConsultarCribado consultar;
    private final CU143ResolverCribado resolver;
    private final LiberarSalidas liberar;
    private final ControlDePersonas control;
    private final SesionDeLaPeticion sesion;

    public CribadosController(
            CU143CribarContraparte cribar,
            CU143ConsultarCribado consultar,
            CU143ResolverCribado resolver,
            LiberarSalidas liberar,
            ControlDePersonas control,
            SesionDeLaPeticion sesion) {
        this.cribar = cribar;
        this.consultar = consultar;
        this.resolver = resolver;
        this.liberar = liberar;
        this.control = control;
        this.sesion = sesion;
    }

    @Override
    @Permiso("SERVICIO_PUBLICIDAD")
    @PermisoAlternativo("OFICIAL_CUMPLIMIENTO")
    public ResponseEntity<Cribado> consultarCribado(UUID cribadoId) {
        return consultar
                .ejecutar(cribadoId, !esDeCumplimiento(), sesion.actual())
                .map(ficha -> ResponseEntity.ok(aContrato(ficha)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    private boolean esDeCumplimiento() {
        return OFICIAL.equals(sesion.actual().rol()) || sesion.permisos().contains(OFICIAL);
    }

    @Override
    @Permiso("SERVICIO_PUBLICIDAD")
    public ResponseEntity<Cribado> cribarContraparte(UUID idempotencyKey, EntradaCribado entrada) {
        FichaDeCribado ficha = cribar.ejecutar(
                idempotencyKey,
                new CU143CribarContraparte.Entrada(
                        entrada.getReferenciaId(),
                        entrada.getRazonSocial(),
                        entrada.getNit(),
                        entrada.getRepresentanteUsuarioId(),
                        entrada.getRepresentanteNombre(),
                        entrada.getRepresentanteDocumento()),
                sesion.actual());
        return ResponseEntity.status(HttpStatus.CREATED).body(aContrato(ficha));
    }

    @Override
    @Permiso("OFICIAL_CUMPLIMIENTO")
    public ResponseEntity<Cribado> resolverCribado(
            UUID cribadoId, UUID idempotencyKey, EntradaResolucionDeCribado entrada) {
        return resolver.ejecutar(cribadoId, entrada.getDecision().getValue(), entrada.getFundamento(), sesion.actual())
                .map(ficha -> ResponseEntity.ok(aContrato(ficha)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @Override
    @Permiso("OFICIAL_CUMPLIMIENTO")
    public ResponseEntity<Cribado> liberarSalidasDePersona(
            UUID cribadoId, UUID idempotencyKey, EntradaLiberacionDeSalidas entrada) {
        return liberar.ejecutar(cribadoId, entrada.getFundamento(), sesion.actual())
                .map(ficha -> ResponseEntity.ok(aContrato(ficha)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @Override
    @Permiso("OFICIAL_CUMPLIMIENTO")
    public ResponseEntity<ControlDePersonasVista> consultarControlDePersonas() {
        var v = control.ver(sesion.actual());
        var c = v.conteo();
        var salida = new ControlDePersonasVista()
                .estado(v.estado()
                        .filter(Estado::encendido)
                        .map(e -> e.aplica() ? EstadoEnum.APLICA : EstadoEnum.SOLO_CUENTA)
                        .orElse(EstadoEnum.APAGADO))
                .propuesto(v.estado()
                        .filter(e -> !e.aplica())
                        .flatMap(Estado::propuestoPor)
                        .isPresent())
                .personas(c.personas())
                .fuertes(c.fuertes())
                .aRevisar(c.aRevisar())
                .sinDocumento(c.sinDocumento())
                .esperando(c.esperando())
                .recorridoCompleto(c.recorridoCompleto());
        salida.setEsperandoDesde(c.esperandoDesde().orElse(null));
        salida.setEncendidoDesde(v.estado().flatMap(Estado::desde).orElse(null));
        salida.setPropuestoEn(v.estado().flatMap(Estado::propuestoEn).orElse(null));
        return ResponseEntity.ok(salida);
    }

    @Override
    @Permiso("OFICIAL_CUMPLIMIENTO")
    public ResponseEntity<Void> proponerControlDePersonas(UUID idempotencyKey, EntradaLiberacionDeSalidas entrada) {
        control.proponer(entrada.getFundamento(), sesion.actual());
        return ResponseEntity.noContent().build();
    }

    @Override
    @Permiso("OFICIAL_CUMPLIMIENTO")
    public ResponseEntity<Void> aprobarControlDePersonas(UUID idempotencyKey, EntradaLiberacionDeSalidas entrada) {
        control.aprobar(entrada.getFundamento(), sesion.actual());
        return ResponseEntity.noContent().build();
    }

    /** AP-CU143-10 / AP-CU143-11: el estado del cribado ya no admite la resolucion → 409 (no el 422 generico). */
    @ExceptionHandler(CU143ResolverCribado.Conflicto.class)
    ResponseEntity<ErrorApi> conflicto(CU143ResolverCribado.Conflicto e) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ErrorApi.de(e.codigo().valor(), e.getMessage(), Traza.actual()));
    }

    /** Las listas no respondieron: nada se registro y el llamador reintenta con la misma clave. */
    @ExceptionHandler(FuenteDeListas.ListasNoDisponibles.class)
    ResponseEntity<ErrorApi> listasNoDisponibles(FuenteDeListas.ListasNoDisponibles e) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .header("Retry-After", "30")
                .body(ErrorApi.de(
                        CU143CribarContraparte.DEPENDENCIA_NO_DISPONIBLE.valor(),
                        "Las listas restrictivas no estan disponibles: no se registro nada, reintenta con la misma clave.",
                        Traza.actual()));
    }

    private static Cribado aContrato(FichaDeCribado ficha) {
        return new Cribado()
                .cribadoId(ficha.cribadoId())
                .referenciaId(ficha.referenciaId())
                .resultado(Cribado.ResultadoEnum.fromValue(ficha.resultado()))
                .coincidencias(ficha.coincidencias())
                .versionesListas(ficha.versionesListas())
                .resueltoEn(ficha.resueltoEn())
                .creadoEn(ficha.creadoEn());
    }
}

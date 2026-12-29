package bo.aportaya.cumplimiento.web;

import bo.aportaya.cumplimiento.cribados.aplicacion.CU143ConsultarCribado;
import bo.aportaya.cumplimiento.cribados.aplicacion.CU143CribarContraparte;
import bo.aportaya.cumplimiento.cribados.aplicacion.CU143DecidirCoincidencia;
import bo.aportaya.cumplimiento.cribados.aplicacion.CU143ResolverCribado;
import bo.aportaya.cumplimiento.cribados.aplicacion.LiberarSalidas;
import bo.aportaya.cumplimiento.cribados.dominio.FichaDeCribado;
import bo.aportaya.cumplimiento.cribados.dominio.FuenteDeListas;
import bo.aportaya.cumplimiento.web.generado.CribadosApi;
import bo.aportaya.cumplimiento.web.generado.modelo.Cribado;
import bo.aportaya.cumplimiento.web.generado.modelo.DatoPedido;
import bo.aportaya.cumplimiento.web.generado.modelo.EntradaCribado;
import bo.aportaya.cumplimiento.web.generado.modelo.EntradaLiberacionDeCribado;
import bo.aportaya.cumplimiento.web.generado.modelo.EntradaLiberacionDeSalidas;
import bo.aportaya.cumplimiento.web.generado.modelo.EntradaPedidoDeDatos;
import bo.aportaya.cumplimiento.web.generado.modelo.EntradaResolucionDeCribado;
import bo.aportaya.cumplimiento.web.generado.modelo.FrenoDeContraparte;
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
    private final CU143ConsultarCribado consultar;
    private final CU143DecidirCoincidencia decidir;
    private final LiberarSalidas liberarSalidas;
    private final SesionDeLaPeticion sesion;

    public CribadosController(
            CU143CribarContraparte cribar,
            CU143ConsultarCribado consultar,
            CU143DecidirCoincidencia decidir,
            LiberarSalidas liberarSalidas,
            SesionDeLaPeticion sesion) {
        this.cribar = cribar;
        this.consultar = consultar;
        this.decidir = decidir;
        this.liberarSalidas = liberarSalidas;
        this.sesion = sesion;
    }

    @Override
    @Permiso("SERVICIO_PUBLICIDAD")
    @PermisoAlternativo("CRIBADO_VER")
    public ResponseEntity<Cribado> consultarCribado(UUID cribadoId) {
        return consultar
                .ejecutar(cribadoId, sesion.actual())
                .map(ficha -> ResponseEntity.ok(aContrato(ficha)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @Override
    @Permiso("SERVICIO_PUBLICIDAD")
    public ResponseEntity<FrenoDeContraparte> consultarFrenoDeContraparte(UUID referenciaId) {
        return ResponseEntity.ok(
                new FrenoDeContraparte(referenciaId, consultar.frenada(referenciaId, sesion.actual())));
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
                        entrada.getRepresentanteDocumento(),
                        entrada.getBeneficiario() == null
                                ? null
                                : new CU143CribarContraparte.Beneficiario(
                                        entrada.getBeneficiario().getNombre(),
                                        entrada.getBeneficiario().getDocumento())),
                sesion.actual());
        return ResponseEntity.status(HttpStatus.CREATED).body(aContrato(ficha));
    }

    @Override
    @Permiso("CRIBADO_RESOLVER")
    public ResponseEntity<Cribado> resolverCribado(
            UUID cribadoId, UUID idempotencyKey, EntradaResolucionDeCribado entrada) {
        return decidir.resolver(
                        cribadoId,
                        entrada.getDecision().getValue(),
                        entrada.getFundamento(),
                        entrada.getEvidencia(),
                        sesion.actual())
                .map(ficha -> ResponseEntity.ok(aContrato(ficha)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @Override
    @Permiso("CRIBADO_RESOLVER")
    public ResponseEntity<Cribado> pedirDatosDeCribado(
            UUID cribadoId, UUID idempotencyKey, EntradaPedidoDeDatos entrada) {
        return decidir.pedirDatos(
                        cribadoId,
                        entrada.getDatos().stream()
                                .map(DatoPedido::getValue)
                                .sorted()
                                .toList(),
                        entrada.getFundamento(),
                        sesion.actual())
                .map(ficha -> ResponseEntity.ok(aContrato(ficha)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @Override
    @Permiso("CRIBADO_RESOLVER")
    public ResponseEntity<Cribado> liberarSalidasDePersona(
            UUID cribadoId, UUID idempotencyKey, EntradaLiberacionDeSalidas entrada) {
        return liberarSalidas
                .ejecutar(cribadoId, entrada.getFundamento(), sesion.actual())
                .map(ficha -> ResponseEntity.ok(aContrato(ficha)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @Override
    @Permiso("CRIBADO_RESOLVER")
    public ResponseEntity<Cribado> liberarCribado(
            UUID cribadoId, UUID idempotencyKey, EntradaLiberacionDeCribado entrada) {
        return decidir.liberar(cribadoId, entrada.getFundamento(), entrada.getEvidencia(), sesion.actual())
                .map(ficha -> ResponseEntity.ok(aContrato(ficha)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @ExceptionHandler(CU143DecidirCoincidencia.Intervino.class)
    ResponseEntity<ErrorApi> intervino(CU143DecidirCoincidencia.Intervino e) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(ErrorApi.de(e.codigo().valor(), e.getMessage(), Traza.actual()));
    }

    @ExceptionHandler(CU143DecidirCoincidencia.NoSeSupoQuienIntervino.class)
    ResponseEntity<ErrorApi> sinSaberQuienIntervino(CU143DecidirCoincidencia.NoSeSupoQuienIntervino e) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .header("Retry-After", "30")
                .body(ErrorApi.de(e.codigo().valor(), e.getMessage(), Traza.actual()));
    }

    /** AP-CU143-10 / 11 / 16: el estado del cribado ya no admite la resolucion → 409 (no el 422 generico). */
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
                .listasSimuladas(ficha.listasSimuladas())
                .resueltoEn(ficha.resueltoEn())
                .creadoEn(ficha.creadoEn())
                .liberadoEn(ficha.liberadoEn());
    }
}

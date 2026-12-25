package bo.aportaya.cumplimiento.web;

import bo.aportaya.cumplimiento.cribados.aplicacion.ConsultarCribadosDePersonas;
import bo.aportaya.cumplimiento.cribados.dominio.CribadoDePersona;
import bo.aportaya.cumplimiento.cribados.dominio.CribadoDePersona.ConLaLista;
import bo.aportaya.cumplimiento.cribados.dominio.CribadoDePersona.Situacion;
import bo.aportaya.cumplimiento.dominio.Seudonimo;
import bo.aportaya.cumplimiento.web.generado.modelo.CoincidenciaConLista;
import bo.aportaya.cumplimiento.web.generado.modelo.CribadoDePersonaEnBandeja;
import bo.aportaya.cumplimiento.web.generado.modelo.DetalleDeCribadoDePersona;
import bo.aportaya.cumplimiento.web.generado.modelo.PaginaDeCribadosDePersonas;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

/** Lo que {@link CribadosController} delega para la bandeja y el detalle de personas (CU-06). */
@Component
class CribadosDePersonasWeb {

    private final ConsultarCribadosDePersonas consultas;

    CribadosDePersonasWeb(ConsultarCribadosDePersonas consultas) {
        this.consultas = consultas;
    }

    PaginaDeCribadosDePersonas bandeja(
            String situacion, int limite, OffsetDateTime despuesDe, UUID despuesDeId, ContextoSesion ctx) {
        var vistos = consultas.bandeja(
                Situacion.valueOf(situacion),
                Optional.ofNullable(despuesDe),
                Optional.ofNullable(despuesDeId),
                limite,
                ctx);
        var pagina = new PaginaDeCribadosDePersonas()
                .items(vistos.stream().map(CribadosDePersonasWeb::enBandeja).toList());
        if (vistos.size() == limite) {
            pagina.setProximoDespuesDeFecha(vistos.getLast().creadoEn());
            pagina.setProximoDespuesDeId(vistos.getLast().cribadoId());
        }
        return pagina;
    }

    ResponseEntity<DetalleDeCribadoDePersona> detalle(UUID cribadoId, boolean puedeDecidir, ContextoSesion ctx) {
        return consultas
                .detalle(cribadoId, puedeDecidir, ctx)
                .map(d -> {
                    var c = d.cribado();
                    var salida = new DetalleDeCribadoDePersona()
                            .cribado(enBandeja(c))
                            .usuarioId(c.usuarioId())
                            .versionesListas(c.versionesListas())
                            .puedeResolver(d.puedeResolver())
                            .puedeLiberar(d.puedeLiberar());
                    // Ausente y vacio no son lo mismo: ausente es que una fuente no contesto.
                    salida.setCoincidencias(d.coincidencias()
                            .map(x -> x.stream()
                                    .map(CribadosDePersonasWeb::coincidencia)
                                    .toList())
                            .orElse(null));
                    d.nombre().ifPresent(salida::setNombre);
                    c.resueltoEn().ifPresent(salida::setResueltoEn);
                    c.fundamento().ifPresent(salida::setFundamento);
                    return ResponseEntity.ok(salida);
                })
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    private static CoincidenciaConLista coincidencia(ConLaLista x) {
        return new CoincidenciaConLista()
                .nombreEnLista(x.nombreEnLista())
                .documento(CoincidenciaConLista.DocumentoEnum.fromValue(
                        x.documento().name()))
                .fecha(x.mismaFecha()
                        .map(igual ->
                                igual ? CoincidenciaConLista.FechaEnum.IGUAL : CoincidenciaConLista.FechaEnum.DISTINTA)
                        .orElse(CoincidenciaConLista.FechaEnum.SIN_DATO))
                .fuerza(CoincidenciaConLista.FuerzaEnum.fromValue(x.fuerza().name()));
    }

    private static CribadoDePersonaEnBandeja enBandeja(CribadoDePersona c) {
        var fila = new CribadoDePersonaEnBandeja()
                .cribadoId(c.cribadoId())
                .tipo(CribadoDePersonaEnBandeja.TipoEnum.fromValue(c.tipo()))
                .persona(Seudonimo.enmascarar(c.usuarioId().toString()))
                .situacion(CribadoDePersonaEnBandeja.SituacionEnum.fromValue(
                        c.situacion().name()))
                .resultado(CribadoDePersonaEnBandeja.ResultadoEnum.fromValue(c.resultado()))
                .documentoComparado(c.documentoComparado())
                .frenada(c.frenada())
                .creadoEn(c.creadoEn());
        c.fuerza().map(CribadoDePersonaEnBandeja.FuerzaEnum::fromValue).ifPresent(fila::setFuerza);
        return fila;
    }
}

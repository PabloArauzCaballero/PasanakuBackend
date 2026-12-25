package bo.aportaya.cumplimiento.web;

import bo.aportaya.cumplimiento.aplicacion.CU55AvisarALosAfectados;
import bo.aportaya.cumplimiento.aplicacion.CU55AvisarALosAfectados.ListaCargada;
import bo.aportaya.cumplimiento.aplicacion.CU55CerrarElAviso;
import bo.aportaya.cumplimiento.aplicacion.CU55EstimarAfectados;
import bo.aportaya.cumplimiento.dominio.AlcanceDelIncidente;
import bo.aportaya.cumplimiento.web.generado.modelo.AfectadoEnLista;
import bo.aportaya.cumplimiento.web.generado.modelo.AvisoALosAfectados;
import bo.aportaya.cumplimiento.web.generado.modelo.AvisoPorOtroMedio;
import bo.aportaya.cumplimiento.web.generado.modelo.CierreDelAviso;
import bo.aportaya.cumplimiento.web.generado.modelo.EntradaDeAfectados;
import bo.aportaya.cumplimiento.web.generado.modelo.EntradaDeEstimacion;
import bo.aportaya.cumplimiento.web.generado.modelo.EstimacionDeAfectados;
import bo.aportaya.cumplimiento.web.generado.modelo.ListaDeAfectados;
import bo.aportaya.cumplimiento.web.generado.modelo.MedioDeAviso;
import bo.aportaya.cumplimiento.web.generado.modelo.PaginaDeAfectados;
import bo.aportaya.cumplimiento.web.generado.modelo.PedidoDeCierreDelAviso;
import bo.aportaya.cumplimiento.web.generado.modelo.ResolucionDeAfectados;
import bo.aportaya.cumplimiento.web.generado.modelo.SituacionDelAviso;
import bo.aportaya.cumplimiento.web.generado.modelo.TipoDeDato;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

/** CU-55 · traduce el aviso a los afectados al contrato. El permiso lo declara {@link ColasDeCumplimientoWeb}. */
@Component
class AfectadosPorIncidenteWeb {

    private final CU55AvisarALosAfectados cu55;
    private final CU55CerrarElAviso cierre;
    private final CU55EstimarAfectados estimar;
    private final SesionDeLaPeticion sesion;

    AfectadosPorIncidenteWeb(
            CU55AvisarALosAfectados cu55,
            CU55CerrarElAviso cierre,
            CU55EstimarAfectados estimar,
            SesionDeLaPeticion sesion) {
        this.cu55 = cu55;
        this.cierre = cierre;
        this.estimar = estimar;
        this.sesion = sesion;
    }

    ResponseEntity<AvisoALosAfectados> consultar(UUID incidenteId) {
        Traza.marcarCasoDeUso("CU-55", String.valueOf(incidenteId));
        var e = cu55.consultar(incidenteId, sesion.actual());
        var salida = new AvisoALosAfectados(
                e.incidenteId(),
                e.codigo(),
                SituacionDelAviso.fromValue(e.situacion().name()),
                e.conteo().declarados(),
                e.conteo().afectados(),
                e.conteo().avisados(),
                e.conteo().porOtroMedio(),
                e.conteo().enCamino(),
                e.conteo().sinEntregar(),
                e.sePuedePedirElCierre(),
                e.estimaciones().stream().map(this::estimacion).toList());
        e.notificadoEn().ifPresent(salida::setNotificadoEn);
        e.porConfirmar().map(AfectadosPorIncidenteWeb::lista).ifPresent(salida::setListaPorConfirmar);
        e.cierre()
                .map(c -> new CierreDelAviso(
                        c.id(),
                        c.declarados(),
                        c.afectados(),
                        c.avisados(),
                        c.sinAvisar(),
                        c.motivo(),
                        c.pedidoPor(),
                        c.pedidoEn(),
                        e.notificadoEn().isEmpty()
                                && e.noAvisoAMano()
                                && !c.pedidoPor().equals(sesion.actual().usuarioId())))
                .ifPresent(salida::setCierre);
        return ResponseEntity.ok(salida);
    }

    ResponseEntity<Void> pedirCierre(UUID incidenteId, PedidoDeCierreDelAviso cuerpo) {
        Traza.marcarCasoDeUso("CU-55", String.valueOf(incidenteId));
        cierre.pedir(incidenteId, cuerpo.getMotivo(), sesion.actual());
        return ResponseEntity.noContent().build();
    }

    ResponseEntity<Void> resolverCierre(UUID incidenteId, UUID cierreId, ResolucionDeAfectados cuerpo) {
        Traza.marcarCasoDeUso("CU-55", String.valueOf(incidenteId));
        cierre.resolver(
                incidenteId,
                cierreId,
                cuerpo.getDecision() == ResolucionDeAfectados.DecisionEnum.CONFIRMAR,
                sesion.actual());
        return ResponseEntity.noContent().build();
    }

    ResponseEntity<Void> estimar(UUID incidenteId, EntradaDeEstimacion cuerpo) {
        Traza.marcarCasoDeUso("CU-55", String.valueOf(incidenteId));
        estimar.estimar(incidenteId, cuerpo.getCantidad(), cuerpo.getMotivo(), sesion.actual());
        return ResponseEntity.noContent().build();
    }

    ResponseEntity<Void> resolverEstimacion(UUID incidenteId, UUID estimacionId, ResolucionDeAfectados cuerpo) {
        Traza.marcarCasoDeUso("CU-55", String.valueOf(incidenteId));
        estimar.resolver(
                incidenteId,
                estimacionId,
                cuerpo.getDecision() == ResolucionDeAfectados.DecisionEnum.CONFIRMAR,
                sesion.actual());
        return ResponseEntity.noContent().build();
    }

    private EstimacionDeAfectados estimacion(bo.aportaya.cumplimiento.dominio.EstimacionDeAfectados e) {
        return new EstimacionDeAfectados(
                e.id(),
                e.anterior(),
                e.cantidad(),
                e.motivo(),
                EstimacionDeAfectados.EstadoEnum.fromValue(e.estado()),
                e.pedidaPor(),
                e.pedidaEn(),
                bo.aportaya.cumplimiento.dominio.EstimacionDeAfectados.PEDIDA.equals(e.estado())
                        && !e.pedidaPor().equals(sesion.actual().usuarioId()));
    }

    ResponseEntity<ListaDeAfectados> cargar(UUID incidenteId, EntradaDeAfectados cuerpo) {
        Traza.marcarCasoDeUso("CU-55", String.valueOf(incidenteId));
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(lista(cu55.cargar(
                        incidenteId,
                        cuerpo.getUsuarioIds(),
                        new AlcanceDelIncidente(
                                cuerpo.getDatos().stream()
                                        .map(TipoDeDato::getValue)
                                        .toList(),
                                Optional.ofNullable(cuerpo.getDesde())),
                        sesion.actual())));
    }

    ResponseEntity<Void> resolver(UUID incidenteId, UUID listaId, ResolucionDeAfectados cuerpo) {
        Traza.marcarCasoDeUso("CU-55", String.valueOf(incidenteId));
        cu55.resolver(
                incidenteId,
                listaId,
                cuerpo.getDecision() == ResolucionDeAfectados.DecisionEnum.CONFIRMAR,
                sesion.actual());
        return ResponseEntity.noContent().build();
    }

    ResponseEntity<Void> porOtroMedio(UUID incidenteId, UUID usuarioId, AvisoPorOtroMedio cuerpo) {
        Traza.marcarCasoDeUso("CU-55", String.valueOf(incidenteId));
        cu55.avisadoPorOtroMedio(
                incidenteId,
                usuarioId,
                new bo.aportaya.cumplimiento.dominio.AvisoPorOtroMedio(
                        cuerpo.getMedio().getValue(), cuerpo.getCuando()),
                sesion.actual());
        return ResponseEntity.noContent().build();
    }

    ResponseEntity<Void> cerrar(UUID incidenteId) {
        Traza.marcarCasoDeUso("CU-55", String.valueOf(incidenteId));
        cierre.cerrar(incidenteId, sesion.actual());
        return ResponseEntity.noContent().build();
    }

    ResponseEntity<PaginaDeAfectados> personas(UUID incidenteId, String situacion, int limite, UUID despuesDe) {
        Traza.marcarCasoDeUso("CU-55", String.valueOf(incidenteId));
        List<AfectadoEnLista> items = cu55
                .personas(
                        incidenteId,
                        situacion,
                        Optional.ofNullable(despuesDe),
                        limite,
                        OrigenDeLaPeticion.ip(),
                        sesion.actual())
                .stream()
                .map(a -> {
                    var f = new AfectadoEnLista(a.usuarioId());
                    a.avisadoEn().ifPresent(f::setAvisadoEn);
                    a.porOtroMedio()
                            .map(m -> new AvisoPorOtroMedio(MedioDeAviso.fromValue(m.medio()), m.cuando()))
                            .ifPresent(f::setPorOtroMedio);
                    return f;
                })
                .toList();
        var salida = new PaginaDeAfectados(items);
        if (items.size() == limite) {
            salida.setProximoDespuesDe(items.get(limite - 1).getUsuarioId());
        }
        return ResponseEntity.ok(salida);
    }

    private static ListaDeAfectados lista(ListaCargada l) {
        var salida = new ListaDeAfectados(
                l.alcance().tiposDeDato().stream().map(TipoDeDato::fromValue).toList(),
                l.listaId(),
                l.cantidad(),
                l.cargadaPor(),
                l.cargadaEn(),
                l.laPuedeConfirmar());
        l.alcance().desde().ifPresent(salida::setDesde);
        return salida;
    }
}

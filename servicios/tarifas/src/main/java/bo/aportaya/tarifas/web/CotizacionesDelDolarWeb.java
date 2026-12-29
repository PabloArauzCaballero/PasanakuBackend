package bo.aportaya.tarifas.web;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.web.seguridad.ActorAutenticado;
import bo.aportaya.plataforma.web.seguridad.CuatroOjos;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import bo.aportaya.tarifas.aplicacion.CargarCotizacionManual;
import bo.aportaya.tarifas.aplicacion.CargarCotizacionManual.CargadaAMano;
import bo.aportaya.tarifas.aplicacion.CargarCotizacionManual.Pedido;
import bo.aportaya.tarifas.dominio.CotizacionManual;
import bo.aportaya.tarifas.dominio.CotizacionManual.Correccion;
import bo.aportaya.tarifas.web.generado.modelo.CotizacionOficial;
import bo.aportaya.tarifas.web.generado.modelo.CotizacionesDelDolar;
import bo.aportaya.tarifas.web.generado.modelo.EntradaCotizacionManual;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Condicion 102 en el borde: {@code /tarifas/cotizaciones-del-dolar}. El {@code @Permiso} vive en {@link TarifasController}. Quien
 * pide y quien resuelve salen de su token; la segunda firma la compara {@link CuatroOjos} y el caso de uso la vuelve a exigir.
 */
@Component
class CotizacionesDelDolarWeb {

    private static final CodigoError MISMA_PERSONA = CodigoError.de(30, 10);

    private final CargarCotizacionManual cargar;
    private final SesionDeLaPeticion sesion;
    private final CuatroOjos cuatroOjos;

    CotizacionesDelDolarWeb(CargarCotizacionManual cargar, SesionDeLaPeticion sesion, CuatroOjos cuatroOjos) {
        this.cargar = cargar;
        this.sesion = sesion;
        this.cuatroOjos = cuatroOjos;
    }

    CotizacionesDelDolar panorama() {
        Traza.marcarCasoDeUso("CU-30", "cotizaciones-del-dolar");
        var ctx = sesion.actual();
        var p = cargar.panorama(ctx);
        var r = new CotizacionesDelDolar();
        p.oficial().ifPresent(o -> {
            var oficial = new CotizacionOficial();
            oficial.setFecha(o.fecha());
            oficial.setBolivianosPorDolar(o.tasa().toPlainString());
            oficial.setSirveHasta(o.fecha().plusDays(p.vigenciaEnDias()));
            r.setOficial(oficial);
        });
        r.setCargadas(
                p.cargadas().stream().map(c -> contrato(c, ctx.usuarioId())).toList());
        return r;
    }

    bo.aportaya.tarifas.web.generado.modelo.CotizacionManual pedir(UUID clave, EntradaCotizacionManual cuerpo) {
        Traza.marcarCasoDeUso("CU-30", cuerpo.getFecha().toString());
        cuatroOjos.actor();
        var ctx = sesion.actual();
        var pedido = new Pedido(
                cuerpo.getFecha(),
                new BigDecimal(cuerpo.getBolivianosPorDolar()),
                cuerpo.getFuenteNombre(),
                cuerpo.getFuenteUrl(),
                Optional.ofNullable(cuerpo.getCorrige())
                        .map(c -> new Correccion(
                                c.getCotizacionId(), c.getMotivo().strip())));
        return contrato(
                cargar.comparada(cargar.solicitar(pedido, cargar.diasEsperando(pedido), clave, ctx), ctx),
                ctx.usuarioId());
    }

    bo.aportaya.tarifas.web.generado.modelo.CotizacionManual autorizar(UUID id, String motivo) {
        var ctx = segundaFirma(id);
        return contrato(cargar.comparada(cargar.autorizar(id, Optional.ofNullable(motivo), ctx), ctx), ctx.usuarioId());
    }

    bo.aportaya.tarifas.web.generado.modelo.CotizacionManual rechazar(UUID id, String motivo) {
        var ctx = segundaFirma(id);
        return contrato(cargar.comparada(cargar.rechazar(id, motivo, ctx), ctx), ctx.usuarioId());
    }

    private ContextoSesion segundaFirma(UUID id) {
        Traza.marcarCasoDeUso("CU-30", id.toString());
        var ctx = sesion.actual();
        cuatroOjos.segundaFirma(ActorAutenticado.registrado(cargar.pedidaPor(id, ctx), null), MISMA_PERSONA);
        return ctx;
    }

    private static bo.aportaya.tarifas.web.generado.modelo.CotizacionManual contrato(CargadaAMano v, UUID quienMira) {
        CotizacionManual c = v.cotizacion();
        var r = new bo.aportaya.tarifas.web.generado.modelo.CotizacionManual();
        r.setId(c.id());
        r.setFecha(c.fecha());
        r.setBolivianosPorDolar(c.bolivianosPorDolar().toPlainString());
        r.setFuenteNombre(c.fuenteNombre());
        r.setFuenteUrl(c.fuenteUrl());
        r.setEstado(bo.aportaya.tarifas.web.generado.modelo.CotizacionManual.EstadoEnum.fromValue(c.estado()));
        r.setPedidaPor(c.pedidaPor());
        r.setPedidaEn(c.pedidaEn());
        r.setLaPediVos(c.laPidio(quienMira));
        r.setResueltaPor(c.resueltaPor().orElse(null));
        r.setResueltaEn(c.resueltaEn().orElse(null));
        r.setMotivoRechazo(c.motivoRechazo().orElse(null));
        r.setDesvioPorciento(v.desvioPorciento().map(BigDecimal::toPlainString).orElse(null));
        r.setExigeMotivo(v.exigeMotivo());
        r.setMotivoAutorizacion(c.motivoAutorizacion().orElse(null));
        r.setCorrigeId(c.corrige().map(Correccion::cotizacionId).orElse(null));
        r.setMotivoCorreccion(c.corrige().map(Correccion::motivo).orElse(null));
        r.setReemplazadaEn(c.reemplazadaEn().orElse(null));
        return r;
    }
}

package bo.aportaya.identidad.web;

import bo.aportaya.identidad.aplicacion.CU134GestionarMedida;
import bo.aportaya.identidad.dominio.AvisoDeMedida;
import bo.aportaya.identidad.dominio.LoQueLeeLaPersona;
import bo.aportaya.identidad.dominio.RegistroDeMedida;
import bo.aportaya.identidad.web.generado.modelo.EntradaNotificacionDeMedida;
import bo.aportaya.identidad.web.generado.modelo.EvidenciaDeMedida;
import bo.aportaya.identidad.web.generado.modelo.ExpedienteDeMedida;
import bo.aportaya.identidad.web.generado.modelo.HechosParaLaPersona;
import bo.aportaya.identidad.web.generado.modelo.HitoDeMedida;
import bo.aportaya.identidad.web.generado.modelo.MedidaSinAviso;
import bo.aportaya.identidad.web.generado.modelo.MedidasSinAviso;
import bo.aportaya.identidad.web.generado.modelo.TextoParaLaPersona;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.List;
import java.util.Optional;

/** CU-134 · del expediente al contrato. No decide que se ve: la vista ya viene recortada para la titular. */
final class TraductorDeMedida {

    private TraductorDeMedida() {}

    static List<CU134GestionarMedida.Evidencia> evidencias(List<EvidenciaDeMedida> lista) {
        return lista == null
                ? List.of()
                : lista.stream()
                        .map(ev -> new CU134GestionarMedida.Evidencia(ev.getDescripcion(), ev.getReferenciaId()))
                        .toList();
    }

    static ExpedienteDeMedida expediente(CU134GestionarMedida.Vista v) {
        ExpedienteDeMedida salida = resumen(v.expediente(), v.estadoCuenta());
        salida.lineaDeTiempo(v.lineaDeTiempo().stream()
                .map(h -> new HitoDeMedida()
                        .estadoAnterior(h.estadoAnterior())
                        .estado(h.estado())
                        .motivo(h.motivo())
                        .ocurridoEn(h.ocurridoEn()))
                .toList());
        salida.textosParaLaPersona(textos(v.textos()));
        v.apelacion().ifPresent(a -> {
            salida.apelacionEstado(ExpedienteDeMedida.ApelacionEstadoEnum.fromValue(a.estado()));
            salida.fechaLimiteResolucionApelacion(a.fechaLimiteResolucion());
        });
        return salida;
    }

    static ExpedienteDeMedida resumen(RegistroDeMedida.Expediente e, String estadoCuenta) {
        ExpedienteDeMedida s = new ExpedienteDeMedida()
                .expedienteId(e.id())
                .usuarioId(e.usuarioId())
                .causal(e.causal())
                .medida(e.medida())
                .cautelar(e.cautelar())
                .motivo(e.motivo())
                .estado(ExpedienteDeMedida.EstadoEnum.fromValue(e.estado()))
                .estadoCuenta(estadoCuenta)
                .propuestaEn(e.propuestaEn())
                .notificadaEn(e.notificadaEn())
                .fechaLimiteDescargo(e.fechaLimiteDescargo())
                .fundamentoDecision(e.fundamentoDecision())
                .fechaLimiteApelacion(e.fechaLimiteApelacion())
                .vigenteHasta(e.vigenteHasta())
                .prescribeEn(e.prescribeEn())
                .lineaDeTiempo(List.of());
        if (e.resultadoDecision() != null) {
            s.resultadoDecision(ExpedienteDeMedida.ResultadoDecisionEnum.fromValue(e.resultadoDecision()));
        }
        return s;
    }

    static Optional<LoQueLeeLaPersona.Hechos> hechos(HechosParaLaPersona e) {
        return Optional.ofNullable(e)
                .map(h -> new LoQueLeeLaPersona.Hechos(
                        LoQueLeeLaPersona.Relacion.valueOf(
                                h.getRelacionConCumplimiento().getValue()),
                        h.getTexto()));
    }

    static List<TextoParaLaPersona> textos(List<LoQueLeeLaPersona.Texto> textos) {
        return textos.stream()
                .map(t -> new TextoParaLaPersona()
                        .tipo(TextoParaLaPersona.TipoEnum.fromValue(t.tipo().name()))
                        .texto(t.texto())
                        .escritoEn(t.escritoEn())
                        .revision(t.revision())
                        .observacion(t.observacion()))
                .toList();
    }

    /** Sin el hecho o sin el mensaje no se sabe como se aviso: no se anota. */
    static AvisoDeMedida aviso(EntradaNotificacionDeMedida e) {
        if (e.getHecho() == null || e.getMensajeId() == null) {
            throw new ErrorDeNegocio(CodigoError.de(134, 13), "Falta decir que paso con el aviso y de que mensaje.");
        }
        boolean rechazado = e.getHecho() == EntradaNotificacionDeMedida.HechoEnum.CORREO_RECHAZADO;
        if (rechazado != (e.getFuente() != null)) {
            throw new ErrorDeNegocio(CodigoError.de(134, 13), "La fuente va solo con un correo rechazado.");
        }
        return new AvisoDeMedida(
                e.getMensajeId(),
                AvisoDeMedida.Hecho.valueOf(e.getHecho().getValue()),
                Optional.ofNullable(e.getFuente()).map(EntradaNotificacionDeMedida.FuenteEnum::getValue),
                e.getEntregadaEn());
    }

    static MedidasSinAviso sinAviso(List<AvisoDeMedida.SinAviso> casos, int limite) {
        var salida = new MedidasSinAviso()
                .medidas(casos.stream()
                        .map(c -> new MedidaSinAviso()
                                .expedienteId(c.expedienteId())
                                .cautelar(c.cautelar())
                                .esperaDesde(c.esperaDesde())
                                .dias(c.dias())
                                .situacion(MedidaSinAviso.SituacionEnum.fromValue(
                                        c.situacion().name())))
                        .toList());
        return casos.size() < limite ? salida : salida.siguiente(casos.getLast().expedienteId());
    }
}

package bo.aportaya.identidad.web;

import bo.aportaya.identidad.aplicacion.CU134GestionarMedida;
import bo.aportaya.identidad.dominio.LoQueLeeLaPersona;
import bo.aportaya.identidad.dominio.RegistroDeMedida;
import bo.aportaya.identidad.web.generado.modelo.EvidenciaDeMedida;
import bo.aportaya.identidad.web.generado.modelo.ExpedienteDeMedida;
import bo.aportaya.identidad.web.generado.modelo.HechosParaLaPersona;
import bo.aportaya.identidad.web.generado.modelo.HitoDeMedida;
import bo.aportaya.identidad.web.generado.modelo.TextoParaLaPersona;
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
}

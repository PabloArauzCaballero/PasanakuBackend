package bo.aportaya.transparencia.web;

import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.transparencia.aplicacion.CU70RegistrarEventoReputacion;
import bo.aportaya.transparencia.aplicacion.CU71RecalcularPuntaje;
import bo.aportaya.transparencia.aplicacion.CU72SellarBloque;
import bo.aportaya.transparencia.aplicacion.CU74EvaluarInsignias;
import bo.aportaya.transparencia.aplicacion.CU75EmitirCertificado;
import bo.aportaya.transparencia.aplicacion.CU76PublicarResena;
import bo.aportaya.transparencia.aplicacion.CU97EvaluarRiesgo;
import bo.aportaya.transparencia.aplicacion.ConsultarEtapasDePersonas;
import bo.aportaya.transparencia.dominio.CriterioDeInsignia;
import bo.aportaya.transparencia.dominio.EtapasDeReputacion;
import bo.aportaya.transparencia.dominio.IndicadoresDeReputacion;
import bo.aportaya.transparencia.web.generado.modelo.AlertaDeRiesgo;
import bo.aportaya.transparencia.web.generado.modelo.DesbloqueoDeEtapa;
import bo.aportaya.transparencia.web.generado.modelo.EntradaCertificado;
import bo.aportaya.transparencia.web.generado.modelo.EntradaEvaluacionInsignias;
import bo.aportaya.transparencia.web.generado.modelo.EntradaEvaluacionRiesgo;
import bo.aportaya.transparencia.web.generado.modelo.EntradaEventoReputacion;
import bo.aportaya.transparencia.web.generado.modelo.EntradaRecalculo;
import bo.aportaya.transparencia.web.generado.modelo.EntradaResena;
import bo.aportaya.transparencia.web.generado.modelo.EntradaSellado;
import bo.aportaya.transparencia.web.generado.modelo.EtapaDePersona;
import bo.aportaya.transparencia.web.generado.modelo.EtapaDelCatalogo;
import bo.aportaya.transparencia.web.generado.modelo.EtapaDelPuntaje;
import bo.aportaya.transparencia.web.generado.modelo.EtapaParaServicio;
import bo.aportaya.transparencia.web.generado.modelo.EtapaSiguiente;
import bo.aportaya.transparencia.web.generado.modelo.SalidaEventoReputacion;
import bo.aportaya.transparencia.web.generado.modelo.SalidaInsignia;
import bo.aportaya.transparencia.web.generado.modelo.SalidaResena;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** La traduccion de las doce operaciones de {@code /reputacion}. */
final class MapeoDeReputacion {

    private MapeoDeReputacion() {}

    static CU70RegistrarEventoReputacion.EntradaEvento evento(EntradaEventoReputacion cuerpo) {
        return new CU70RegistrarEventoReputacion.EntradaEvento(
                cuerpo.getUsuarioId(),
                cuerpo.getGrupoId(),
                cuerpo.getParticipanteId(),
                cuerpo.getTipo().getValue(),
                cuerpo.getReferenciaTipo().getValue(),
                cuerpo.getReferenciaId(),
                cuerpo.getDescripcion(),
                Boolean.TRUE.equals(cuerpo.getEsReversible()),
                cuerpo.getOcurridoEn());
    }

    static SalidaEventoReputacion evento(CU70RegistrarEventoReputacion.SalidaEvento salida) {
        var respuesta = new SalidaEventoReputacion();
        respuesta.setEventoId(salida.eventoId());
        respuesta.setImpacto(salida.impacto().toPlainString());
        respuesta.setFactorAfectado(salida.factorAfectado());
        respuesta.setEsNuevo(salida.esNuevo());
        return respuesta;
    }

    static CU71RecalcularPuntaje.EntradaPuntaje recalculo(EntradaRecalculo cuerpo) {
        var i = cuerpo.getIndicadores();
        return new CU71RecalcularPuntaje.EntradaPuntaje(
                cuerpo.getUsuarioId(),
                MapeoDeTransparencia.mediciones(cuerpo.getMediciones()),
                MapeoDeTransparencia.mediciones(cuerpo.getMedicionesAnteriores()),
                new IndicadoresDeReputacion(
                        new BigDecimal(i.getPuntualidad()),
                        new BigDecimal(i.getIncumplimiento()),
                        new BigDecimal(i.getMontoAportado()),
                        i.getGruposCompletados(),
                        i.getGruposAbandonados(),
                        i.getIncumplimientosAbiertos(),
                        i.getAntiguedadMeses()));
    }

    /** Los hechos que salen del mayor: sin el id de su asiento, el sello siguiente no los reconoceria y los repetiria. */
    private static final Set<String> CON_ASIENTO = Set.of("PAGO", "ENTREGA", "COBERTURA");

    private static final Pattern UUID_TEXTO = Pattern.compile("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}");

    static CU72SellarBloque.EntradaBloque sellado(EntradaSellado cuerpo) {
        for (var h : cuerpo.getHechos()) {
            if (CON_ASIENTO.contains(h.getTipoEntidad().getValue())
                    && !UUID_TEXTO
                            .matcher(h.getCampos().getOrDefault("asientoId", ""))
                            .matches()) {
                throw new ErrorDeNegocio(
                        CodigoError.de(72, 12),
                        "Un hecho PAGO, ENTREGA o COBERTURA lleva en campos.asientoId el asiento del mayor.");
            }
        }
        return new CU72SellarBloque.EntradaBloque(
                cuerpo.getGrupoId(),
                cuerpo.getMotivo().getValue(),
                cuerpo.getHechos().stream()
                        .map(h -> new CU72SellarBloque.Hecho(
                                h.getTipoEntidad().getValue(),
                                h.getEntidadId(),
                                new LinkedHashMap<>(h.getCampos()),
                                h.getOcurridoEn()))
                        .toList(),
                cuerpo.getDesde(),
                cuerpo.getHasta(),
                cuerpo.getExcepcionesDeConciliacionAbiertas());
    }

    static CU75EmitirCertificado.EntradaCertificado certificado(EntradaCertificado cuerpo) {
        // F1.L5.M21: `disponibles` e `identidadVerificada` del cuerpo se IGNORAN (deprecados): los pone el servidor.
        return new CU75EmitirCertificado.EntradaCertificado(
                cuerpo.getUsuarioId(),
                cuerpo.getSnapshotId(),
                new LinkedHashSet<>(cuerpo.getIncluir()),
                cuerpo.getVigenciaDias());
    }

    static CU76PublicarResena.EntradaResena resena(EntradaResena cuerpo) {
        return new CU76PublicarResena.EntradaResena(
                cuerpo.getGrupoId(),
                cuerpo.getAutorParticipanteId(),
                cuerpo.getEvaluadoUsuarioId(),
                cuerpo.getCalificacion(),
                cuerpo.getDimension().getValue(),
                cuerpo.getComentario(),
                Boolean.TRUE.equals(cuerpo.getCicloCerrado()),
                cuerpo.getCerradoEn(),
                cuerpo.getDiasDeVentana(),
                Boolean.TRUE.equals(cuerpo.getAutorFueExpulsado()),
                cuerpo.getResenasPreviasDelAutor());
    }

    static SalidaResena resena(CU76PublicarResena.SalidaResena salida) {
        var respuesta = new SalidaResena();
        respuesta.setResenaId(salida.resenaId());
        respuesta.setEstadoModeracion(SalidaResena.EstadoModeracionEnum.fromValue(salida.estadoModeracion()));
        respuesta.setPesoEnReputacion(salida.pesoEnReputacion().toPlainString());
        respuesta.setMotivoModeracion(salida.motivoModeracion());
        respuesta.setMarcas(
                salida.marcas().stream().map(SalidaResena.MarcasEnum::fromValue).toList());
        return respuesta;
    }

    /**
     * La evaluacion de insignias.
     *
     * <p>Cuando viene {@code tipoDeEvento}, CU-74 decide solas cuales insignias mirar:
     * la lista de codigos se ignora a proposito, porque quien dispara un evento no tiene
     * por que saber que insignias dependen de el.
     */
    static CU74EvaluarInsignias.EntradaEvaluacion evaluacion(EntradaEvaluacionInsignias cuerpo) {
        var h = cuerpo.getHechos();
        return new CU74EvaluarInsignias.EntradaEvaluacion(
                cuerpo.getUsuarioId(),
                cuerpo.getTipoDeEvento(),
                java.util.List.of(),
                new CriterioDeInsignia.Hechos(
                        h.getCiclosCompletados(),
                        h.getCiclosCompletadosSinCobertura(),
                        h.getAportesPuntualesConsecutivos(),
                        h.getDiasCorridosSinMora(),
                        h.getRegularizacionesCumplidasEnPlazo(),
                        h.getGruposCerradosComoOrganizador(),
                        h.getSancionesFirmesComoOrganizador(),
                        h.getEntregasFueraDePlazoComoOrganizador(),
                        h.getDesempenoComoOrganizador() == null
                                ? BigDecimal.ZERO
                                : new BigDecimal(h.getDesempenoComoOrganizador()),
                        h.getInvitadosQueCompletaronUnCiclo(),
                        h.getMesesDeAntiguedad(),
                        Boolean.TRUE.equals(h.getIdentidadVigente()),
                        Boolean.TRUE.equals(h.getTieneDeudaCastigada())));
    }

    static SalidaInsignia insignia(CU74EvaluarInsignias.Otorgamiento o) {
        var salida = new SalidaInsignia();
        salida.setOtorgadaId(o.otorgadaId());
        salida.setInsigniaCodigo(o.insigniaCodigo());
        salida.setOtorgadaEn(o.otorgadaEn());
        salida.setMotivoLegible(o.motivoLegible());
        salida.setRevocada(o.revocada());
        salida.setEsNueva(o.esNueva());
        return salida;
    }

    static CU97EvaluarRiesgo.EntradaRiesgo riesgo(EntradaEvaluacionRiesgo cuerpo) {
        Map<String, String> codigos = new LinkedHashMap<>();
        cuerpo.getCodigoDeAlerta().forEach((clave, valor) -> codigos.put(clave, valor.getValue()));

        return new CU97EvaluarRiesgo.EntradaRiesgo(
                cuerpo.getAmbito().getValue(),
                cuerpo.getAmbitoId(),
                cuerpo.getPeriodoId(),
                Boolean.TRUE.equals(cuerpo.getPeriodoCerrado()),
                MapeoDeTransparencia.metricas(cuerpo.getMetricas()),
                codigos,
                cuerpo.getObservaciones(),
                cuerpo.getPuntajeDeRiesgo() == null ? null : new BigDecimal(cuerpo.getPuntajeDeRiesgo()));
    }

    static AlertaDeRiesgo alerta(CU97EvaluarRiesgo.Alerta a) {
        var salida = new AlertaDeRiesgo();
        salida.setAlertaId(a.alertaId());
        salida.setCodigo(AlertaDeRiesgo.CodigoEnum.fromValue(a.codigo()));
        salida.setSeveridad(AlertaDeRiesgo.SeveridadEnum.fromValue(a.severidad()));
        salida.setDescripcion(a.descripcion());
        salida.setAccionSugerida(a.accionSugerida());
        salida.setMensajeAlUsuario(a.mensajeAlUsuario());
        return salida;
    }

    /**
     * Una etapa del catalogo. Los tramos y el aporte viajan como cadena con dos decimales
     * (schema {@code Decimal}): nunca como numero en coma flotante (regla 91.1.1).
     */
    static EtapaDelCatalogo etapa(EtapasDeReputacion.Etapa a) {
        var salida = new EtapaDelCatalogo();
        salida.setCodigo(a.codigo());
        salida.setNombre(a.nombre());
        salida.setOrden(a.orden());
        salida.setDesde(decimal(a.desde()));
        salida.setHasta(decimal(a.hasta()));
        if (a.desbloqueo() != null) {
            var d = a.desbloqueo();
            salida.setDesbloqueo(new DesbloqueoDeEtapa(
                    d.cuposMax(),
                    decimal(d.aporteMax()),
                    DesbloqueoDeEtapa.MonedaEnum.fromValue(d.moneda()),
                    DesbloqueoDeEtapa.EstadoEnum.fromValue(d.estado())));
        }
        return salida;
    }

    /** Donde cae el puntaje: la etapa, la siguiente (ausente en la ultima) y el progreso a cuatro decimales. */
    static EtapaDelPuntaje etapaDelPuntaje(EtapasDeReputacion.Ubicacion u) {
        var salida = new EtapaDelPuntaje();
        salida.setCodigo(u.etapa().codigo());
        salida.setNombre(u.etapa().nombre());
        salida.setOrden(u.etapa().orden());
        salida.setDesde(decimal(u.etapa().desde()));
        salida.setHasta(decimal(u.etapa().hasta()));
        salida.setProgreso(u.progreso().toPlainString());
        if (u.siguiente() != null) {
            var siguiente = new EtapaSiguiente();
            siguiente.setCodigo(u.siguiente().codigo());
            siguiente.setNombre(u.siguiente().nombre());
            siguiente.setDesde(decimal(u.siguiente().desde()));
            salida.setSiguiente(siguiente);
        }
        return salida;
    }

    /**
     * La etapa de una persona para un servicio: codigo, nombre, orden y el {@code desde} del tramo.
     * Nunca el puntaje ni el progreso (regla 90.2.8): con el progreso y el tramo se reconstruye el
     * puntaje, asi que tampoco viaja {@code hasta}.
     */
    static EtapaDePersona etapaDePersona(ConsultarEtapasDePersonas.EtapaDePersona e) {
        var salida = new EtapaDePersona(e.usuarioId(), e.tieneHistorial());
        if (e.etapa() != null) {
            salida.setEtapa(new EtapaParaServicio(
                    e.etapa().codigo(),
                    e.etapa().nombre(),
                    e.etapa().orden(),
                    decimal(e.etapa().desde())));
        }
        return salida;
    }

    /** {@code 500} y {@code 500.0} salen {@code "500.00"}: el patron del contrato exige dos decimales exactos. */
    private static String decimal(BigDecimal valor) {
        return valor.setScale(2, RoundingMode.UNNECESSARY).toPlainString();
    }
}

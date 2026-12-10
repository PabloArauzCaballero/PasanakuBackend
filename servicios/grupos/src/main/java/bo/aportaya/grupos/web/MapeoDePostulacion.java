package bo.aportaya.grupos.web;

import bo.aportaya.grupos.aplicacion.CU68Postular;
import bo.aportaya.grupos.aplicacion.Consultas;
import bo.aportaya.grupos.dominio.TraspasoAdmisible;
import bo.aportaya.grupos.dominio.puertos.HechosDeOtrosServicios;
import bo.aportaya.grupos.web.generado.modelo.EntradaPostulacion;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.math.BigDecimal;
import java.util.UUID;

/**
 * Como se arma la entrada de CU-68 con los cuatro hechos que vienen de afuera.
 *
 * <p>Aceptar a alguien en un grupo mira su restriccion (de {@code garantia}), su
 * reputacion (de {@code transparencia}), cuantos morosos ya tiene el grupo (de
 * {@code aportes}) y si su KYC alcanza. Los cuatro se preguntan antes de la
 * transaccion.
 *
 * <p>Las afinidades son **del emparejamiento**, no de nadie: miden que tan parecido es
 * este grupo a lo que la persona busca. Cuando no hay historial con que compararlas
 * valen lo que diga {@code aportaya.grupo.afinidad-neutra} —el punto medio, ni a favor
 * ni en contra—, y ese numero esta en configuracion porque mueve a quien entra en que
 * grupo: es una decision de producto, no una constante (invariante 10).
 */
final class MapeoDePostulacion {

    private MapeoDePostulacion() {}

    static CU68Postular.EntradaPostulacion entrada(
            UUID grupoId,
            EntradaPostulacion cuerpo,
            Consultas consultas,
            HechosDeOtrosServicios afuera,
            BigDecimal afinidadNeutra,
            ContextoSesion ctx) {

        var politica = consultas
                .politicaDelGrupo(grupoId, ctx)
                .orElseThrow(() -> new ErrorDeNegocio(CodigoError.de(68, 4), "Ese grupo no existe."));
        var restriccion = afuera.restriccion(ctx.usuarioId());
        var reputacion = afuera.reputacion(ctx.usuarioId());
        int moroso = afuera.morososDelGrupo(grupoId);

        return new CU68Postular.EntradaPostulacion(
                grupoId,
                cuerpo.getCuposSolicitados().shortValue(),
                cuerpo.getMensaje(),
                restriccion.vigente(),
                restriccion.montoQueLaLevanta(),
                // El nivel lo dice identidad (fuera de la transaccion); aca solo se compara con
                // el minimo del grupo. Sin respuesta vale NINGUNO: no se deja pasar por omision.
                TraspasoAdmisible.NivelDeKyc.suficiente(afuera.nivelDeKyc(ctx.usuarioId()), politica.kycMinimo()),
                reputacion.puntaje().intValue(),
                moroso,
                afinidadNeutra,
                afinidadNeutra,
                afinidadNeutra,
                reputacion.tieneHistorial() ? BigDecimal.ONE : afinidadNeutra,
                // Sin historial (o sin respuesta del servicio) no es reputacion cero: es SIN_DATOS y lo ve una persona.
                !reputacion.tieneHistorial(),
                moroso == HechosDeOtrosServicios.SIN_DATO_DE_MOROSOS);
    }

    /**
     * Etapa minima y desbloqueo (2026-10-30) de quien postula, canjea una invitacion o pide por el enlace del grupo.
     * Cada camino la llama DESPUES de descartar su reintento idempotente: repetir un ingreso ya hecho devuelve el
     * original aunque {@code transparencia} no conteste o el puntaje haya cambiado (regla 96.3.3).
     */
    static void exigirEtapa(UUID grupoId, Consultas consultas, HechosDeOtrosServicios afuera, ContextoSesion ctx) {
        reputacionAlIngresar(grupoId, consultas, afuera, ctx);
    }

    /**
     * Lo mismo que {@link #exigirEtapa} pero devuelve el piso de la etapa con la que se comparo: es la reputacion con la que
     * el sistema admite (H2.S1.M8). Cero si no se comparo nada (el grupo no existe o no recibe integrantes).
     */
    static BigDecimal reputacionAlIngresar(
            UUID grupoId, Consultas consultas, HechosDeOtrosServicios afuera, ContextoSesion ctx) {
        return EtapaDelIngreso.exigir(afuera, consultas.condicionesDeIngreso(grupoId, ctx), ctx.usuarioId())
                .map(bo.aportaya.grupos.dominio.Etapas.DeLaPersona::puntaje)
                .orElse(BigDecimal.ZERO);
    }

    /** El resultado del canje: la solicitud ya no queda pendiente de nadie, la resolvio el sistema (H2.S1.M8). */
    static bo.aportaya.grupos.web.generado.modelo.SalidaCanjeInvitacion resultadoDelCanje(
            bo.aportaya.grupos.aplicacion.CU68AceptarIngreso.Resultado r) {
        boolean admitido = "APROBADA".equals(r.estado());
        return new bo.aportaya.grupos.web.generado.modelo.SalidaCanjeInvitacion(
                        r.solicitudId(),
                        admitido
                                ? bo.aportaya.grupos.web.generado.modelo.SalidaCanjeInvitacion.EstadoEnum.ADMITIDO
                                : bo.aportaya.grupos.web.generado.modelo.SalidaCanjeInvitacion.EstadoEnum.RECHAZADO)
                .participanteId(r.participanteId())
                .cupoId(r.cupoId())
                .motivo(admitido ? null : MOTIVO_DEL_RECHAZO);
    }

    /** El sistema solo rechaza por una carrera: el grupo se lleno, inicio, o la persona llego al tope de grupos. */
    static final String MOTIVO_DEL_RECHAZO =
            "El grupo ya no tiene lugar para vos: se lleno, ya inicio o llegaste al maximo de grupos permitido.";
}

package bo.aportaya.grupos.web;

import bo.aportaya.grupos.aplicacion.CU20CrearGrupo;
import bo.aportaya.grupos.dominio.AdmisionSinConfirmar;
import bo.aportaya.grupos.dominio.Etapas;
import bo.aportaya.grupos.dominio.GrupoNuevo;
import bo.aportaya.grupos.dominio.TraspasoAdmisible;
import bo.aportaya.grupos.dominio.puertos.HechosDeOtrosServicios;
import bo.aportaya.grupos.web.generado.modelo.EntradaGrupo;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.math.BigDecimal;
import java.util.UUID;

/**
 * Como se arma la entrada de CU-20 con los tres hechos que no son de este servicio.
 *
 * <p>Un grupo no se abre si el organizador no esta habilitado, si no hay tarifario
 * vigente o si la licencia no cubre el servicio. Los tres los contestan otros
 * —{@code organizador}, {@code tarifas} y {@code cumplimiento}— y los tres se preguntan
 * **antes** de abrir la transaccion (invariante 6).
 *
 * <p>Cuando alguno no responde, la respuesta es la que no deja pasar. Abrir un pasanaku
 * porque el servicio que valida estaba caido es abrirlo sin precio congelado o sin
 * licencia, y eso lo paga la gente que entra.
 */
final class MapeoDeAltaDeGrupo {

    /** El mismo minimo con el que nace todo grupo (CreacionRepositorio). */
    private static final String KYC_MINIMO_DEL_CREADOR = "BASICO";

    private MapeoDeAltaDeGrupo() {}

    /**
     * Si {@code repeticion} dice que la clave ya creo un grupo de quien llama, no se le pregunta la etapa a
     * {@code transparencia}: el caso de uso devuelve el alta original si la huella coincide, y la etapa de hoy no
     * puede cambiar esa respuesta (regla 96.3.3). Se pregunta recien antes de la etapa, no al principio.
     */
    @SuppressWarnings("checkstyle:ParameterNumber")
    static CU20CrearGrupo.EntradaCreacion entrada(
            EntradaGrupo cuerpo,
            HechosDeOtrosServicios afuera,
            String codigoTarifario,
            String servicioDeLicencia,
            UUID usuarioId,
            UUID clave,
            java.util.function.BooleanSupplier repeticion) {

        // D25 (2026-12-09): ya no existe el organizador profesional. Quien crea el grupo es un participante con KYC
        // suficiente y queda como su administrador, sin custodia (regla 91.5).
        // Quien abre un grupo tiene que cumplir el minimo de verificacion que el grupo le va a exigir a
        // los demas (BASICO por omision, como lo fija el alta). Nivel dicho por identidad; sin
        // respuesta no se abre el grupo y se puede reintentar. Supuesto a confirmar con el oficial de cumplimiento.
        String nivel = afuera.nivelDeKycSiResponde(usuarioId).orElseThrow(AdmisionSinConfirmar::alCrear);
        if (!TraspasoAdmisible.NivelDeKyc.suficiente(nivel, KYC_MINIMO_DEL_CREADOR)) {
            throw new bo.aportaya.plataforma.dominio.ErrorDeNegocio(
                    bo.aportaya.plataforma.dominio.CodigoError.de(20, 5),
                    "Necesitas elevar tu nivel de verificacion antes de crear un grupo.");
        }

        var aporte = MapeoDeGrupos.dinero(cuerpo.getMontoAporte());
        return new CU20CrearGrupo.EntradaCreacion(
                new GrupoNuevo(
                        cuerpo.getNombre(),
                        aporte,
                        cuerpo.getPeriodicidad().getValue(),
                        cuerpo.getDiaCobro(),
                        cuerpo.getCupos(),
                        cuerpo.getFechaDeInicio()),
                afuera.tarifarioVigente(codigoTarifario),
                afuera.licenciaHabilita(servicioDeLicencia),
                clave,
                afuera.contactoDeLaSesion()
                        .map(HechosDeOtrosServicios.Contacto::nombre)
                        .orElse(null),
                repeticion.getAsBoolean() ? BigDecimal.ZERO : etapaMinima(cuerpo, afuera, usuarioId, aporte),
                cuerpo.getEtapaMinima(),
                java.util.Optional.ofNullable(cuerpo.getTopeRecargoMora()).map(MapeoDeGrupos::dinero));
    }

    /**
     * Etapa minima y desbloqueo al crear (2026-10-30). La etapa del organizador la dice {@code transparencia}; sin
     * respuesta no se crea (falla cerrado, regla 98.2.4). La minima pedida tiene que estar en el catalogo y no por
     * encima de la propia (AP-CU20-08); omitida, es la propia. El desbloqueo VIGENTE de su etapa limita los cupos y el
     * aporte del grupo (AP-CU20-07). Devuelve el {@code desde} de la etapa minima: lo que guarda {@code reputacion_minima}.
     */
    private static BigDecimal etapaMinima(
            EntradaGrupo cuerpo, HechosDeOtrosServicios afuera, UUID usuarioId, Dinero aporte) {
        Etapas.DeLaPersona organizador = afuera.etapaDe(usuarioId).orElseThrow(EtapaDelIngreso::sinEtapa);
        Etapas.excedido(
                        organizador.etapa(),
                        cuerpo.getCupos(),
                        aporte.monto(),
                        aporte.moneda().name())
                .ifPresent(d -> {
                    throw EtapaDelIngreso.excedido(
                            CodigoError.de(20, 7),
                            d,
                            "Tu etapa todavia no desbloquea un grupo de ese tamaño o ese aporte.");
                });
        if (cuerpo.getEtapaMinima() == null)
            return EtapaDelIngreso.comoMinima(organizador.etapa().desde());
        Etapas.Etapa pedida = Etapas.porCodigo(organizador.catalogo(), cuerpo.getEtapaMinima())
                .filter(a -> a.orden() <= organizador.etapa().orden())
                .orElseThrow(() ->
                        new ErrorDeNegocio(CodigoError.de(20, 8), "Esa etapa no existe o esta por encima de la tuya."));
        return EtapaDelIngreso.comoMinima(pedida.desde());
    }
}

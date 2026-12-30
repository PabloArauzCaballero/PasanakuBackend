package bo.aportaya.publicidad.socios.web;

import bo.aportaya.publicidad.socios.aplicacion.ExpedientesDeSocio;
import bo.aportaya.publicidad.socios.dominio.BeneficiarioFinal.Criterio;
import bo.aportaya.publicidad.socios.dominio.ControlEnListas;
import bo.aportaya.publicidad.socios.dominio.ExpedienteKyb.DatosDelNegocio;
import bo.aportaya.publicidad.socios.dominio.ExpedienteKyb.Documento;
import bo.aportaya.publicidad.socios.dominio.ExpedienteKyb.Ficha;
import bo.aportaya.publicidad.socios.dominio.PaqueteDeSocio;
import bo.aportaya.publicidad.web.generado.modelo.BeneficiarioFinal;
import bo.aportaya.publicidad.web.generado.modelo.CoincidenciaDelExpediente;
import bo.aportaya.publicidad.web.generado.modelo.CriterioDeBeneficiario;
import bo.aportaya.publicidad.web.generado.modelo.DocumentoDeSocio;
import bo.aportaya.publicidad.web.generado.modelo.EntradaBeneficiariosFinales;
import bo.aportaya.publicidad.web.generado.modelo.EntradaEdicionDeExpediente;
import bo.aportaya.publicidad.web.generado.modelo.ExpedienteDeSocio;
import bo.aportaya.publicidad.web.generado.modelo.ExpedienteDeSocioCribado;
import bo.aportaya.publicidad.web.generado.modelo.ExpedienteDeSocioCuentaBancaria;
import bo.aportaya.publicidad.web.generado.modelo.ExpedienteDeSocioPaquete;
import bo.aportaya.publicidad.web.generado.modelo.ExpedienteDeSocioRepresentanteLegal;
import bo.aportaya.publicidad.web.generado.modelo.PaginaDeExpedientes;
import bo.aportaya.publicidad.web.generado.modelo.PaginaDeExpedientesItemsInner;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * CU-143 · de la vista del caso de uso al contrato {@code publicidad.yaml} 1.4.0. Respuesta minima: del representante
 * solo su id, si tiene KYC y un nombre; de la cuenta, lo enmascarado y su verificacion.
 *
 * <p>El nombre del representante lo da identidad en cada lectura y no se guarda aca; si no responde, va
 * {@link #NOMBRE_NO_DISPONIBLE}. Del beneficiario final, el documento sale enmascarado.
 */
public final class MapeoDeExpedientes {

    public static final String NOMBRE_NO_DISPONIBLE = "Nombre no disponible";

    private MapeoDeExpedientes() {}

    private static CoincidenciaDelExpediente coincidencia(ControlEnListas c) {
        return new CoincidenciaDelExpediente(
                        c.cribadoId(),
                        c.delNegocio()
                                ? CoincidenciaDelExpediente.SobreEnum.NEGOCIO
                                : CoincidenciaDelExpediente.SobreEnum.BENEFICIARIO,
                        c.nombre(),
                        CoincidenciaDelExpediente.EstadoEnum.fromValue(
                                c.estado().name()),
                        c.vigente(),
                        c.hechoEn())
                .resueltaEn(c.resueltoEn())
                .liberadaEn(c.liberadoEn());
    }

    public static ExpedienteDeSocio expediente(ExpedientesDeSocio.Vista v) {
        Ficha f = v.ficha();
        var salida = new ExpedienteDeSocio(
                        f.socioId(),
                        f.razonSocial(),
                        ExpedienteDeSocio.EstadoSocioEnum.fromValue(f.estadoSocio()),
                        ExpedienteDeSocio.EstadoEnum.fromValue(f.estado()),
                        v.documentos().stream()
                                .map(MapeoDeExpedientes::documento)
                                .toList(),
                        v.faltantes().stream()
                                .map(ExpedienteDeSocio.FaltantesEnum::fromValue)
                                .toList(),
                        f.creadoEn())
                .nit(f.nit())
                .matriculaSeprec(f.matriculaSeprec())
                .domicilioLegal(f.domicilioLegal())
                .motivoDecision(f.motivoDecision())
                .abiertoPorMi(v.abiertoPorMi())
                .cargadoPorMi(v.cargadoPorMi())
                .version(f.version())
                .rubro(f.rubro())
                .emailContacto(f.emailContacto())
                .telefonoContacto(f.telefonoContacto())
                .umbralDeParticipacion(v.umbralDeParticipacion())
                .usuariosActivos(
                        v.paquete().map(PaqueteDeSocio.Vigente::usuarios).orElse(0))
                .pasoActual(ExpedienteDeSocio.PasoActualEnum.fromValue(v.pasoActual()))
                .beneficiarios(v.beneficiarios().stream()
                        .map(MapeoDeExpedientes::beneficiario)
                        .toList())
                .listasSimuladas(v.listasSimuladas())
                .coincidencias(v.controles().stream()
                        .map(MapeoDeExpedientes::coincidencia)
                        .toList())
                .resueltoEn(f.resueltoEn());
        if (f.representanteLegalId() != null) {
            var representante = new ExpedienteDeSocioRepresentanteLegal(
                    f.representanteLegalId(), v.nombreDelRepresentante().orElse(NOMBRE_NO_DISPONIBLE), f.kycAprobado());
            v.verificacionPendiente().ifPresent(representante::setVerificacionPendiente);
            salida.representanteLegal(representante);
        }
        if (f.cribadoId() != null) {
            salida.cribado(new ExpedienteDeSocioCribado(
                    f.cribadoId(), ExpedienteDeSocioCribado.ResultadoEnum.fromValue(f.resultadoCribado())));
        }
        v.cuenta()
                .ifPresent(c -> salida.cuentaBancaria(new ExpedienteDeSocioCuentaBancaria(
                        c.enmascarado(),
                        ExpedienteDeSocioCuentaBancaria.EstadoVerificacionEnum.fromValue(c.estadoVerificacion()))));
        v.paquete()
                .ifPresent(p -> salida.paquete(new ExpedienteDeSocioPaquete(
                        p.paquete().id(), p.paquete().nombre())));
        return salida;
    }

    private static BeneficiarioFinal beneficiario(bo.aportaya.publicidad.socios.dominio.BeneficiarioFinal b) {
        return new BeneficiarioFinal(
                        b.id(),
                        b.nombre(),
                        b.documentoEnmascarado(),
                        CriterioDeBeneficiario.fromValue(b.criterio().name()),
                        b.expuestoPoliticamente())
                .porcentaje(
                        b.porcentaje() == null
                                ? null
                                : b.porcentaje().stripTrailingZeros().toPlainString())
                .resultadoCribado(
                        b.resultadoCribado() == null
                                ? null
                                : BeneficiarioFinal.ResultadoCribadoEnum.fromValue(b.resultadoCribado()));
    }

    public static List<bo.aportaya.publicidad.socios.dominio.BeneficiarioFinal> declarados(
            EntradaBeneficiariosFinales e) {
        return e.getBeneficiarios().stream()
                .map(b -> new bo.aportaya.publicidad.socios.dominio.BeneficiarioFinal(
                        UUID.randomUUID(),
                        b.getNombre().trim(),
                        b.getDocumento().trim(),
                        Criterio.valueOf(b.getCriterio().getValue()),
                        b.getPorcentaje() == null ? null : new BigDecimal(b.getPorcentaje()),
                        b.getExpuestoPoliticamente(),
                        null))
                .toList();
    }

    public static DatosDelNegocio datos(EntradaEdicionDeExpediente e) {
        return new DatosDelNegocio(
                e.getRazonSocial(),
                e.getNit(),
                e.getMatriculaSeprec(),
                e.getDomicilioLegal(),
                e.getRubro(),
                e.getEmailContacto(),
                e.getTelefonoContacto());
    }

    public static DocumentoDeSocio documento(Documento d) {
        return new DocumentoDeSocio(
                d.id(),
                DocumentoDeSocio.TipoEnum.fromValue(d.tipo()),
                DocumentoDeSocio.TipoContenidoEnum.fromValue(d.tipoContenido()),
                d.tamanoBytes(),
                d.huella(),
                DocumentoDeSocio.EstadoEnum.fromValue(d.estado()),
                d.creadoEn(),
                d.reservado());
    }

    public static PaginaDeExpedientes pagina(ExpedientesDeSocio.Pagina p) {
        var salida = new PaginaDeExpedientes(p.filas().stream()
                .map(f -> new PaginaDeExpedientesItemsInner(
                        f.resumen().socioId(),
                        f.resumen().razonSocial(),
                        PaginaDeExpedientesItemsInner.EstadoEnum.fromValue(
                                f.resumen().estado()),
                        f.faltantes(),
                        f.resumen().creadoEn()))
                .toList());
        p.proximoCursor().ifPresent(salida::proximoCursor);
        return salida;
    }
}

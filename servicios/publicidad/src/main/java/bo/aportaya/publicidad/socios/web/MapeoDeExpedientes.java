package bo.aportaya.publicidad.socios.web;

import bo.aportaya.publicidad.socios.aplicacion.ExpedientesDeSocio;
import bo.aportaya.publicidad.socios.dominio.ExpedienteKyb.Documento;
import bo.aportaya.publicidad.socios.dominio.ExpedienteKyb.Ficha;
import bo.aportaya.publicidad.web.generado.modelo.DocumentoDeSocio;
import bo.aportaya.publicidad.web.generado.modelo.ExpedienteDeSocio;
import bo.aportaya.publicidad.web.generado.modelo.ExpedienteDeSocioCribado;
import bo.aportaya.publicidad.web.generado.modelo.ExpedienteDeSocioCuentaBancaria;
import bo.aportaya.publicidad.web.generado.modelo.ExpedienteDeSocioRepresentanteLegal;
import bo.aportaya.publicidad.web.generado.modelo.PaginaDeExpedientes;
import bo.aportaya.publicidad.web.generado.modelo.PaginaDeExpedientesItemsInner;

/**
 * CU-143 · de la vista del caso de uso al contrato {@code publicidad.yaml} 1.4.0. Respuesta minima: del representante
 * solo su id, si tiene KYC y un nombre; de la cuenta, lo enmascarado y su verificacion.
 *
 * <p>Brecha L1-B9: ningun contrato de identidad da el nombre de pila de una persona a publicidad; hasta que exista,
 * {@code nombre} lleva {@link #NOMBRE_NO_DISPONIBLE} (no se inventa un nombre ni se guarda uno en publicidad).
 */
public final class MapeoDeExpedientes {

    public static final String NOMBRE_NO_DISPONIBLE = "Nombre no disponible";

    private MapeoDeExpedientes() {}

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
                .resueltoEn(f.resueltoEn());
        if (f.representanteLegalId() != null) {
            salida.representanteLegal(new ExpedienteDeSocioRepresentanteLegal(
                    f.representanteLegalId(), NOMBRE_NO_DISPONIBLE, f.kycAprobado()));
        }
        if (f.cribadoId() != null) {
            salida.cribado(new ExpedienteDeSocioCribado(
                    f.cribadoId(), ExpedienteDeSocioCribado.ResultadoEnum.fromValue(f.resultadoCribado())));
        }
        v.cuenta()
                .ifPresent(c -> salida.cuentaBancaria(new ExpedienteDeSocioCuentaBancaria(
                        c.enmascarado(),
                        ExpedienteDeSocioCuentaBancaria.EstadoVerificacionEnum.fromValue(c.estadoVerificacion()))));
        return salida;
    }

    public static DocumentoDeSocio documento(Documento d) {
        return new DocumentoDeSocio(
                d.id(),
                DocumentoDeSocio.TipoEnum.fromValue(d.tipo()),
                DocumentoDeSocio.TipoContenidoEnum.fromValue(d.tipoContenido()),
                d.tamanoBytes(),
                d.huella(),
                DocumentoDeSocio.EstadoEnum.fromValue(d.estado()),
                d.creadoEn());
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

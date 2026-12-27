package bo.aportaya.nucleofinanciero.web;

import bo.aportaya.nucleofinanciero.aplicacion.ConsultarControlContable;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarControlContable.CasoConPasos;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarControlContable.UltimoControl;
import bo.aportaya.nucleofinanciero.aplicacion.ResolverCasoContable;
import bo.aportaya.nucleofinanciero.infraestructura.CasosContablesRepositorio.Desde;
import bo.aportaya.nucleofinanciero.infraestructura.CasosContablesRepositorio.Paso;
import bo.aportaya.nucleofinanciero.infraestructura.ControlContableRepositorio.Comparado;
import bo.aportaya.nucleofinanciero.web.generado.modelo.CasoContable;
import bo.aportaya.nucleofinanciero.web.generado.modelo.ComparacionContable;
import bo.aportaya.nucleofinanciero.web.generado.modelo.ControlContable;
import bo.aportaya.nucleofinanciero.web.generado.modelo.EntradaDevolucionDeCaso;
import bo.aportaya.nucleofinanciero.web.generado.modelo.EntradaExplicacionDeCaso;
import bo.aportaya.nucleofinanciero.web.generado.modelo.PaginaDeCasosContables;
import bo.aportaya.nucleofinanciero.web.generado.modelo.PasoDeCasoContable;
import bo.aportaya.nucleofinanciero.web.generado.modelo.ResultadoDeComparacion;
import bo.aportaya.nucleofinanciero.web.generado.modelo.SalidaControlContable;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

/** CU-230 · el control contable y sus casos. Por setter, como {@link RutasDeRetirosPendientes}. */
abstract class RutasDeDiferenciasContables extends RutasDeRetirosPendientes {

    private SesionDeLaPeticion sesionDelControl;
    private ObjectProvider<ConsultarControlContable> consultas;
    private ObjectProvider<ResolverCasoContable> resolver;

    @Autowired
    void conControlContable(
            SesionDeLaPeticion sesion,
            ObjectProvider<ConsultarControlContable> consultas,
            ObjectProvider<ResolverCasoContable> resolver) {
        this.sesionDelControl = sesion;
        this.consultas = consultas;
        this.resolver = resolver;
    }

    @Override
    @Permiso("AUDITORIA_LEER")
    @PermisoAlternativo({"CONTABILIDAD"})
    public ResponseEntity<SalidaControlContable> verControlContable() {
        Traza.marcarCasoDeUso("CU-230", "ultimo");
        var salida = new SalidaControlContable();
        consultas
                .getObject()
                .ultimo(OrigenDeLaPeticion.ip(), sesionDelControl.actual())
                .map(RutasDeDiferenciasContables::control)
                .ifPresent(salida::setControl);
        return ResponseEntity.ok(salida);
    }

    @Override
    @Permiso("AUDITORIA_LEER")
    @PermisoAlternativo({"CONTABILIDAD"})
    public ResponseEntity<PaginaDeCasosContables> listarCasosContables(
            Boolean soloSinCerrar, Integer limite, OffsetDateTime antesDe, UUID antesDeId) {
        Traza.marcarCasoDeUso("CU-230", "casos");
        if ((antesDe == null) != (antesDeId == null)) {
            throw new ErrorDeNegocio(CodigoError.de(230, 5), "Para seguir la lista hacen falta la fecha y el caso.");
        }
        var pagina = consultas
                .getObject()
                .casos(
                        Boolean.TRUE.equals(soloSinCerrar),
                        antesDe == null ? Optional.empty() : Optional.of(new Desde(antesDe, antesDeId)),
                        limite,
                        OrigenDeLaPeticion.ip(),
                        sesionDelControl.actual());
        var salida = new PaginaDeCasosContables();
        salida.setItems(
                pagina.items().stream().map(RutasDeDiferenciasContables::caso).toList());
        pagina.proximo().ifPresent(d -> {
            salida.setProximoAntesDe(d.abiertoEn());
            salida.setProximoAntesDeId(d.id());
        });
        return ResponseEntity.ok(salida);
    }

    @Override
    @Permiso("CONTABILIDAD")
    @PermisoAlternativo({"TESORERIA"})
    public ResponseEntity<Void> explicarCasoContable(UUID casoId, EntradaExplicacionDeCaso cuerpo) {
        Traza.marcarCasoDeUso("CU-230", casoId.toString());
        resolver.getObject().explicar(casoId, cuerpo.getExplicacion(), sesionDelControl.actual());
        return ResponseEntity.noContent().build();
    }

    @Override
    @Permiso("CONTABILIDAD")
    public ResponseEntity<Void> devolverCasoContable(UUID casoId, EntradaDevolucionDeCaso cuerpo) {
        Traza.marcarCasoDeUso("CU-230", casoId.toString());
        resolver.getObject().devolver(casoId, cuerpo.getMotivo(), sesionDelControl.actual());
        return ResponseEntity.noContent().build();
    }

    @Override
    @Permiso("CONTABILIDAD")
    public ResponseEntity<Void> cerrarCasoContable(UUID casoId) {
        Traza.marcarCasoDeUso("CU-230", casoId.toString());
        resolver.getObject().cerrar(casoId, sesionDelControl.actual());
        return ResponseEntity.noContent().build();
    }

    private static ControlContable control(UltimoControl u) {
        var salida = new ControlContable();
        salida.setCorridoEn(u.control().corridoEn());
        salida.setComparaciones(u.control().comparaciones());
        salida.setDistintas(u.control().distintas());
        salida.setSinDato(u.control().sinDato());
        salida.setResultados(
                u.resultados().stream().map(RutasDeDiferenciasContables::resultado).toList());
        return salida;
    }

    private static ResultadoDeComparacion resultado(Comparado c) {
        var salida = new ResultadoDeComparacion();
        salida.setComparacion(ComparacionContable.fromValue(c.comparacion()));
        salida.setClave(c.clave());
        salida.setMoneda(ResultadoDeComparacion.MonedaEnum.fromValue(c.moneda()));
        salida.setSegunLibro(importe(c.segunLibro()));
        c.segunOrigen().map(RutasDeDiferenciasContables::importe).ifPresent(salida::setSegunOrigen);
        c.fechaDelOrigen().ifPresent(salida::setFechaDelOrigen);
        salida.setResultado(ResultadoDeComparacion.ResultadoEnum.fromValue(c.resultado()));
        salida.setConfirmada(c.confirmada());
        return salida;
    }

    private static CasoContable caso(CasoConPasos x) {
        var c = x.caso();
        var salida = new CasoContable();
        salida.setCasoId(c.id());
        salida.setComparacion(ComparacionContable.fromValue(c.comparacion()));
        salida.setClave(c.clave());
        salida.setMoneda(CasoContable.MonedaEnum.fromValue(c.moneda()));
        salida.setDiferenciaAlAbrir(importe(c.diferenciaAlAbrir()));
        salida.setEstado(CasoContable.EstadoEnum.fromValue(c.estado()));
        salida.setAbiertoEn(c.abiertoEn());
        c.explicadoPor().ifPresent(salida::setExplicadoPor);
        salida.setPasos(x.pasos().stream().map(RutasDeDiferenciasContables::paso).toList());
        return salida;
    }

    private static PasoDeCasoContable paso(Paso p) {
        var salida = new PasoDeCasoContable();
        salida.setPaso(PasoDeCasoContable.PasoEnum.fromValue(p.paso()));
        p.hechoPor().ifPresent(salida::setHechoPor);
        p.nota().ifPresent(salida::setNota);
        salida.setOcurridoEn(p.ocurridoEn());
        return salida;
    }

    private static String importe(BigDecimal monto) {
        return monto.setScale(2, RoundingMode.UNNECESSARY).toPlainString();
    }
}

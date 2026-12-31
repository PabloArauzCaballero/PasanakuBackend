package bo.aportaya.nucleofinanciero.web;

import bo.aportaya.nucleofinanciero.aplicacion.ConsultarMasaDelGrupo;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarSaldoDelFondo;
import bo.aportaya.nucleofinanciero.web.generado.ContabilidadApi;
import bo.aportaya.nucleofinanciero.web.generado.modelo.Dinero;
import bo.aportaya.nucleofinanciero.web.generado.modelo.MasaDelGrupo;
import bo.aportaya.nucleofinanciero.web.generado.modelo.MasaEnUnaMoneda;
import bo.aportaya.nucleofinanciero.web.generado.modelo.SaldoDelPozo;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

/** Lo que {@code garantia} lee del libro, aparte de lo de {@code erp}. Por setter: el controlador no cambia. */
abstract class RutasDelLibroParaGarantia implements ContabilidadApi {

    private ObjectProvider<ConsultarMasaDelGrupo> masaDelGrupo;
    private ObjectProvider<ConsultarSaldoDelFondo> saldoDelFondo;

    private SesionDeLaPeticion sesionDeGarantia;

    @Autowired
    void conLoDeGarantia(
            SesionDeLaPeticion sesion,
            ObjectProvider<ConsultarMasaDelGrupo> masaDelGrupo,
            ObjectProvider<ConsultarSaldoDelFondo> saldoDelFondo) {
        this.sesionDeGarantia = sesion;
        this.masaDelGrupo = masaDelGrupo;
        this.saldoDelFondo = saldoDelFondo;
    }

    /** CU-67 (dec8): garantia pide la masa del grupo sumada desde el mayor. Solo {@code SERVICIO_GARANTIA}. */
    @Override
    @Permiso("SERVICIO_GARANTIA")
    public ResponseEntity<MasaDelGrupo> consultarMasaDelGrupo(UUID grupoId) {
        Traza.marcarCasoDeUso("CU-67", grupoId.toString());
        var salida =
                masaDelGrupo.getObject().de(grupoId, IdentidadDeServicio.como(sesionDeGarantia, "SERVICIO_GARANTIA"));
        var respuesta = new MasaDelGrupo();
        respuesta.setGrupoId(grupoId);
        respuesta.setPorMoneda(salida.stream()
                .map(m -> {
                    var b = new MasaEnUnaMoneda();
                    b.setMoneda(MasaEnUnaMoneda.MonedaEnum.fromValue(m.moneda()));
                    b.setMasa(importeDelLibro(m.masa()));
                    return b;
                })
                .toList());
        return ResponseEntity.ok(respuesta);
    }

    /** Modelo A: garantia pide el saldo del fondo de un grupo sumado desde el mayor. Solo {@code SERVICIO_GARANTIA}. */
    @Override
    @Permiso("SERVICIO_GARANTIA")
    public ResponseEntity<SaldoDelPozo> consultarSaldoDelFondo(UUID grupoId, String moneda) {
        Traza.marcarCasoDeUso("CU-31", grupoId.toString());
        var saldo = saldoDelFondo
                .getObject()
                .de(
                        grupoId,
                        ConsultarSaldoDelFondo.pedida(moneda),
                        IdentidadDeServicio.como(sesionDeGarantia, "SERVICIO_GARANTIA"));
        var respuesta = new SaldoDelPozo();
        respuesta.setGrupoId(grupoId);
        var dinero = new Dinero();
        dinero.setMonto(importeDelLibro(saldo.monto()));
        dinero.setMoneda(Dinero.MonedaEnum.fromValue(saldo.moneda().name()));
        respuesta.setSaldo(dinero);
        return ResponseEntity.ok(respuesta);
    }

    static String importeDelLibro(BigDecimal monto) {
        return monto.setScale(2, RoundingMode.UNNECESSARY).toPlainString();
    }
}

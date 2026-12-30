package bo.aportaya.nucleofinanciero.web;

import bo.aportaya.nucleofinanciero.aplicacion.ConsultarHechosDelGrupo;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarLibroDelPeriodo;
import bo.aportaya.nucleofinanciero.web.generado.ContabilidadApi;
import bo.aportaya.nucleofinanciero.web.generado.modelo.ConteoDeHechos;
import bo.aportaya.nucleofinanciero.web.generado.modelo.CuentaContableResumida;
import bo.aportaya.nucleofinanciero.web.generado.modelo.CuentaDeGasto;
import bo.aportaya.nucleofinanciero.web.generado.modelo.CuentasContables;
import bo.aportaya.nucleofinanciero.web.generado.modelo.CuentasDeGasto;
import bo.aportaya.nucleofinanciero.web.generado.modelo.Dinero;
import bo.aportaya.nucleofinanciero.web.generado.modelo.HechoDelMayor;
import bo.aportaya.nucleofinanciero.web.generado.modelo.HechosDelGrupo;
import bo.aportaya.nucleofinanciero.web.generado.modelo.HechosPorGrupo;
import bo.aportaya.nucleofinanciero.web.generado.modelo.PrimerHechoDelGrupo;
import bo.aportaya.nucleofinanciero.web.generado.modelo.SaldoDeCuentaContable;
import bo.aportaya.nucleofinanciero.web.generado.modelo.SaldosDelPeriodo;
import bo.aportaya.nucleofinanciero.web.generado.modelo.TotalDelPeriodo;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

/**
 * Lo que {@code erp} lee del libro (H4.S5.M1): agregados de un periodo y la marca de las cuentas de una plantilla, aparte
 * de {@link ContabilidadController}. Antes {@code erp} lo sumaba leyendo esta base; ahora pregunta por contrato con la
 * identidad {@code SERVICIO_ERP} (ADR-024). Solo identificadores en la traza (regla 90.2.1).
 *
 * <p>Por setter y con {@link ObjectProvider}: el constructor de {@link ContabilidadController} no cambia.
 */
abstract class RutasDelLibroParaErp implements ContabilidadApi {

    private static final String SERVICIO = "SERVICIO_ERP";

    private SesionDeLaPeticion sesionDelLibro;
    private ObjectProvider<ConsultarLibroDelPeriodo> libro;
    private ObjectProvider<ConsultarHechosDelGrupo> hechosDelGrupo;

    @Autowired
    void conLibroParaErp(
            SesionDeLaPeticion sesion,
            ObjectProvider<ConsultarLibroDelPeriodo> libro,
            ObjectProvider<ConsultarHechosDelGrupo> hechosDelGrupo) {
        this.sesionDelLibro = sesion;
        this.libro = libro;
        this.hechosDelGrupo = hechosDelGrupo;
    }

    private ObjectProvider<bo.aportaya.nucleofinanciero.aplicacion.ConsultarMasaDelGrupo> masaDelGrupo;

    @Autowired
    void conMasaDelGrupo(ObjectProvider<bo.aportaya.nucleofinanciero.aplicacion.ConsultarMasaDelGrupo> masaDelGrupo) {
        this.masaDelGrupo = masaDelGrupo;
    }

    /** CU-67 (dec8): garantia pide la masa del grupo sumada desde el mayor. Solo {@code SERVICIO_GARANTIA}. */
    @Override
    @Permiso("SERVICIO_GARANTIA")
    public ResponseEntity<bo.aportaya.nucleofinanciero.web.generado.modelo.MasaDelGrupo> consultarMasaDelGrupo(
            UUID grupoId) {
        Traza.marcarCasoDeUso("CU-67", grupoId.toString());
        var salida =
                masaDelGrupo.getObject().de(grupoId, IdentidadDeServicio.como(sesionDelLibro, "SERVICIO_GARANTIA"));
        var respuesta = new bo.aportaya.nucleofinanciero.web.generado.modelo.MasaDelGrupo();
        respuesta.setGrupoId(grupoId);
        respuesta.setPorMoneda(salida.stream()
                .map(m -> {
                    var b = new bo.aportaya.nucleofinanciero.web.generado.modelo.MasaEnUnaMoneda();
                    b.setMoneda(bo.aportaya.nucleofinanciero.web.generado.modelo.MasaEnUnaMoneda.MonedaEnum.fromValue(
                            m.moneda()));
                    b.setMasa(importe(m.masa()));
                    return b;
                })
                .toList());
        return ResponseEntity.ok(respuesta);
    }

    private ObjectProvider<bo.aportaya.nucleofinanciero.aplicacion.ConsultarSaldoDelFondo> saldoDelFondo;

    @Autowired
    void conSaldoDelFondo(
            ObjectProvider<bo.aportaya.nucleofinanciero.aplicacion.ConsultarSaldoDelFondo> saldoDelFondo) {
        this.saldoDelFondo = saldoDelFondo;
    }

    /** Modelo A: garantia pide el saldo del fondo de un grupo sumado desde el mayor. Solo {@code SERVICIO_GARANTIA}. */
    @Override
    @Permiso("SERVICIO_GARANTIA")
    public ResponseEntity<bo.aportaya.nucleofinanciero.web.generado.modelo.SaldoDelPozo> consultarSaldoDelFondo(
            UUID grupoId, String moneda) {
        Traza.marcarCasoDeUso("CU-31", grupoId.toString());
        bo.aportaya.plataforma.dominio.Moneda pedida;
        try {
            pedida = bo.aportaya.plataforma.dominio.Moneda.valueOf(moneda);
        } catch (IllegalArgumentException desconocida) {
            throw new bo.aportaya.plataforma.dominio.ErrorDeNegocio(
                    bo.aportaya.plataforma.dominio.CodigoError.de(132, 4), "La moneda pedida no es BOB ni USD.");
        }
        var saldo = saldoDelFondo
                .getObject()
                .de(grupoId, pedida, IdentidadDeServicio.como(sesionDelLibro, "SERVICIO_GARANTIA"));
        var dinero = new bo.aportaya.nucleofinanciero.web.generado.modelo.Dinero();
        dinero.setMonto(importe(saldo.monto()));
        dinero.setMoneda(bo.aportaya.nucleofinanciero.web.generado.modelo.Dinero.MonedaEnum.fromValue(
                saldo.moneda().name()));
        var respuesta = new bo.aportaya.nucleofinanciero.web.generado.modelo.SaldoDelPozo();
        respuesta.setGrupoId(grupoId);
        respuesta.setSaldo(dinero);
        return ResponseEntity.ok(respuesta);
    }

    /** CU-72: desde cuando hay hechos que sellar en el grupo. Solo {@code SERVICIO_TRANSPARENCIA}. */
    @Override
    @Permiso("SERVICIO_TRANSPARENCIA")
    public ResponseEntity<PrimerHechoDelGrupo> consultarPrimerHechoDelGrupo(UUID grupoId) {
        Traza.marcarCasoDeUso("CU-72", grupoId.toString());
        var respuesta = new PrimerHechoDelGrupo();
        respuesta.setGrupoId(grupoId);
        hechosDelGrupo
                .getObject()
                .primero(grupoId, IdentidadDeServicio.como(sesionDelLibro, "SERVICIO_TRANSPARENCIA"))
                .ifPresent(respuesta::setOcurridoEn);
        return ResponseEntity.ok(respuesta);
    }

    /** CU-72: cuantos hechos sellables tiene cada grupo. Solo {@code SERVICIO_TRANSPARENCIA}. */
    @Override
    @Permiso("SERVICIO_TRANSPARENCIA")
    public ResponseEntity<ConteoDeHechos> contarHechosPorGrupo(OffsetDateTime antesDe, UUID despuesDe, Integer limite) {
        Traza.marcarCasoDeUso("CU-72", "conteo");
        var grupos = hechosDelGrupo
                .getObject()
                .porGrupo(
                        antesDe,
                        java.util.Optional.ofNullable(despuesDe),
                        limite == null ? 500 : limite,
                        IdentidadDeServicio.como(sesionDelLibro, "SERVICIO_TRANSPARENCIA"));
        var respuesta = new ConteoDeHechos();
        respuesta.setGrupos(grupos.stream()
                .map(g -> {
                    var c = new HechosPorGrupo();
                    c.setGrupoId(g.grupoId());
                    c.setHechos(g.hechos());
                    return c;
                })
                .toList());
        return ResponseEntity.ok(respuesta);
    }

    /** F4.L5.M52: los asientos de un grupo para que transparencia los selle. Solo {@code SERVICIO_TRANSPARENCIA}. */
    @Override
    @Permiso("SERVICIO_TRANSPARENCIA")
    public ResponseEntity<HechosDelGrupo> consultarHechosDelGrupo(
            UUID grupoId, OffsetDateTime desde, OffsetDateTime hasta) {
        Traza.marcarCasoDeUso("CU-72", grupoId.toString());
        var asientos = hechosDelGrupo
                .getObject()
                .de(grupoId, desde, hasta, IdentidadDeServicio.como(sesionDelLibro, "SERVICIO_TRANSPARENCIA"));
        var respuesta = new HechosDelGrupo();
        respuesta.setGrupoId(grupoId);
        respuesta.setDesde(desde);
        respuesta.setHasta(hasta);
        respuesta.setHechos(asientos.stream()
                .map(a -> {
                    var campos = new LinkedHashMap<String, String>();
                    campos.put("numero", Long.toString(a.numero()));
                    campos.put("asientoId", a.id().toString());
                    campos.put("estado", a.estado());
                    a.porMoneda().forEach(p -> {
                        campos.put("debe." + p.moneda(), importe(p.debe()));
                        campos.put("haber." + p.moneda(), importe(p.haber()));
                    });
                    var hecho = new HechoDelMayor();
                    hecho.setTipoEntidad(HechoDelMayor.TipoEntidadEnum.fromValue(a.origenTipo()));
                    hecho.setEntidadId(a.origenId());
                    hecho.setOcurridoEn(a.fecha());
                    hecho.setCampos(campos);
                    return hecho;
                })
                .toList());
        return ResponseEntity.ok(respuesta);
    }

    private static String importe(BigDecimal monto) {
        return monto.setScale(2, RoundingMode.UNNECESSARY).toPlainString();
    }

    @Override
    @Permiso("SERVICIO_ERP")
    public ResponseEntity<SaldosDelPeriodo> consultarSaldosDelPeriodo(UUID periodoId) {
        Traza.marcarCasoDeUso("CU-100", periodoId.toString());
        var salida = libro.getObject().saldos(periodoId, IdentidadDeServicio.como(sesionDelLibro, SERVICIO));
        var respuesta = new SaldosDelPeriodo();
        respuesta.setPeriodoId(salida.periodoId());
        respuesta.setTotales(salida.totales().stream()
                .map(t -> {
                    var total = new TotalDelPeriodo();
                    total.setDebe(dinero(t.debe(), t.moneda()));
                    total.setHaber(dinero(t.haber(), t.moneda()));
                    return total;
                })
                .toList());
        respuesta.setSaldos(salida.saldos().stream()
                .map(s -> {
                    var saldo = new SaldoDeCuentaContable();
                    saldo.setCodigo(s.codigo());
                    saldo.setTipo(s.tipo());
                    saldo.setSaldo(dinero(s.saldo(), s.moneda()));
                    return saldo;
                })
                .toList());
        return ResponseEntity.ok(respuesta);
    }

    @Override
    @Permiso("SERVICIO_ERP")
    public ResponseEntity<CuentasContables> consultarCuentasContables(List<UUID> ids) {
        Traza.marcarCasoDeUso("CU-106", "cuentas-de-plantilla");
        var respuesta = new CuentasContables();
        respuesta.setCuentas(
                libro
                        .getObject()
                        .cuentas(new LinkedHashSet<>(ids), IdentidadDeServicio.como(sesionDelLibro, SERVICIO))
                        .stream()
                        .map(c -> {
                            var cuenta = new CuentaContableResumida();
                            cuenta.setId(c.id());
                            cuenta.setCodigo(c.codigo());
                            cuenta.setEsCuentaDeMovimiento(c.esCuentaDeMovimiento());
                            return cuenta;
                        })
                        .toList());
        return ResponseEntity.ok(respuesta);
    }

    /** CU-103: que cuentas de gasto puede ofrecer erp al cargar una factura. */
    @Override
    @Permiso("SERVICIO_ERP")
    public ResponseEntity<CuentasDeGasto> listarCuentasDeGasto(String moneda) {
        Traza.marcarCasoDeUso("CU-103", "cuentas-de-gasto");
        var respuesta = new CuentasDeGasto();
        respuesta.setCuentas(libro
                .getObject()
                .cuentasDeGasto(
                        bo.aportaya.plataforma.dominio.Moneda.valueOf(moneda),
                        IdentidadDeServicio.como(sesionDelLibro, SERVICIO))
                .stream()
                .map(c -> {
                    var cuenta = new CuentaDeGasto();
                    cuenta.setId(c.id());
                    cuenta.setCodigo(c.codigo());
                    cuenta.setNombre(c.nombre());
                    return cuenta;
                })
                .toList());
        return ResponseEntity.ok(respuesta);
    }

    private ObjectProvider<bo.aportaya.nucleofinanciero.aplicacion.ConsultarBancoPropio> bancoPropio;

    @Autowired
    void conBancoPropio(ObjectProvider<bo.aportaya.nucleofinanciero.aplicacion.ConsultarBancoPropio> bancoPropio) {
        this.bancoPropio = bancoPropio;
    }

    /** erp cruza el extracto del banco y arma el flujo de caja con el saldo del mayor (cuentas 1.1.04). */
    @Override
    @Permiso("SERVICIO_ERP")
    public ResponseEntity<bo.aportaya.nucleofinanciero.web.generado.modelo.BancoPropio> consultarBancoPropio(
            String moneda, java.time.LocalDate desde, java.time.LocalDate hasta) {
        Traza.marcarCasoDeUso("CU-106", "banco-propio");
        var banco =
                bancoPropio.getObject().de(moneda, desde, hasta, IdentidadDeServicio.como(sesionDelLibro, SERVICIO));
        var respuesta = new bo.aportaya.nucleofinanciero.web.generado.modelo.BancoPropio();
        respuesta.setSaldoInicial(dinero(banco.saldoInicial(), moneda));
        respuesta.setSaldoFinal(dinero(banco.saldoFinal(), moneda));
        respuesta.setTruncado(banco.truncado());
        respuesta.setMovimientos(banco.movimientos().stream()
                .map(m -> {
                    var x = new bo.aportaya.nucleofinanciero.web.generado.modelo.MovimientoDelBanco();
                    x.setAsientoId(m.asientoId());
                    x.setFecha(m.fecha());
                    x.setDebe(dinero(m.debe(), moneda));
                    x.setHaber(dinero(m.haber(), moneda));
                    return x;
                })
                .toList());
        return ResponseEntity.ok(respuesta);
    }

    /** Cadena con dos decimales y su moneda: un importe no viaja como number ni sin moneda (regla 91.1). */
    private static Dinero dinero(BigDecimal monto, String moneda) {
        var dinero = new Dinero();
        dinero.setMonto(monto.setScale(2, RoundingMode.UNNECESSARY).toPlainString());
        dinero.setMoneda(Dinero.MonedaEnum.fromValue(moneda));
        return dinero;
    }
}

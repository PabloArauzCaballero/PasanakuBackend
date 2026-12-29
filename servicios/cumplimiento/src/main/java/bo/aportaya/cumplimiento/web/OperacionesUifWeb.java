package bo.aportaya.cumplimiento.web;

import bo.aportaya.cumplimiento.aplicacion.ConsultarFormulariosDeOperaciones;
import bo.aportaya.cumplimiento.aplicacion.ConsultarFormulariosDeOperaciones.Pedido;
import bo.aportaya.cumplimiento.dominio.FormulariosDeOperaciones.Formulario;
import bo.aportaya.cumplimiento.web.generado.modelo.ControlDeOperaciones;
import bo.aportaya.cumplimiento.web.generado.modelo.Dinero;
import bo.aportaya.cumplimiento.web.generado.modelo.FormularioDeOperacion;
import bo.aportaya.cumplimiento.web.generado.modelo.OperacionSinFormulario;
import bo.aportaya.cumplimiento.web.generado.modelo.OperacionSinMedir;
import bo.aportaya.cumplimiento.web.generado.modelo.PaginaDeFormulariosDeOperacion;
import bo.aportaya.cumplimiento.web.generado.modelo.RegistroFueraDeReporte;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

/** Traduce los formularios de operaciones y su control al contrato. El permiso lo declara {@code UifController}. */
@Component
class OperacionesUifWeb {

    private final ConsultarFormulariosDeOperaciones consulta;
    private final SesionDeLaPeticion sesion;

    OperacionesUifWeb(ConsultarFormulariosDeOperaciones consulta, SesionDeLaPeticion sesion) {
        this.consulta = consulta;
        this.sesion = sesion;
    }

    ResponseEntity<PaginaDeFormulariosDeOperacion> formularios(
            String periodo,
            List<String> formularios,
            Boolean soloSinDeclaracion,
            Integer limite,
            OffsetDateTime antesDe,
            UUID antesDeId) {
        Traza.marcarCasoDeUso("CU-41", "listado");
        var pedido = new Pedido(
                Optional.ofNullable(periodo),
                formularios,
                Boolean.TRUE.equals(soloSinDeclaracion),
                Optional.ofNullable(antesDe),
                Optional.ofNullable(antesDeId),
                limite);
        var p = consulta.formularios(pedido, sesion.actual(), OrigenDeLaPeticion.ip());
        var salida = new PaginaDeFormulariosDeOperacion();
        salida.setItems(p.items().stream().map(OperacionesUifWeb::fila).toList());
        salida.setProximoAntesDe(p.proximoAntesDe().orElse(null));
        salida.setProximoAntesDeId(p.proximoAntesDeId().orElse(null));
        return ResponseEntity.ok(salida);
    }

    ResponseEntity<ControlDeOperaciones> control() {
        Traza.marcarCasoDeUso("CU-41", "control");
        var c = consulta.control(sesion.actual());
        var salida = new ControlDeOperaciones();
        salida.setDesde(c.desde());
        salida.setHasta(c.hasta());
        salida.setVigenciaDesde(c.vigenciaDesde().orElse(null));
        salida.setTotalAnteriores(c.totalAnteriores());
        salida.setTotalSinFormulario(c.totalSinFormulario());
        salida.setTotalSinMedir(c.totalSinMedir());
        salida.setSinFormulario(c.sinFormulario().stream()
                .map(o -> new OperacionSinFormulario()
                        .transaccionId(o.transaccionId())
                        .formulario(o.formulario())
                        .fechaOperacion(o.fecha()))
                .toList());
        salida.setSinMedir(c.sinMedir().stream()
                .map(o -> new OperacionSinMedir()
                        .transaccionId(o.transaccionId())
                        .motivo(OperacionSinMedir.MotivoEnum.fromValue(o.estado()))
                        .moneda(OperacionSinMedir.MonedaEnum.fromValue(o.moneda()))
                        .fechaOperacion(o.fecha())
                        .recibidaEn(o.recibidaEn()))
                .toList());
        salida.setTotalFueraDeReporte(c.totalFueraDeReporte());
        salida.setFueraDeReporte(c.fueraDeReporte().stream()
                .map(o -> new RegistroFueraDeReporte()
                        .registroId(o.registroId())
                        .formulario(o.formulario())
                        .periodo(o.periodo())
                        .registradaEn(o.registradaEn())
                        .reporteGeneradoEn(o.reporteGeneradoEn()))
                .toList());
        return ResponseEntity.ok(salida);
    }

    private static FormularioDeOperacion fila(Formulario f) {
        return new FormularioDeOperacion()
                .registroId(f.id())
                .titularEnmascarado(f.titularEnmascarado())
                .transaccionId(f.transaccionId())
                .formulario(f.formulario())
                .inciso(f.inciso())
                .concepto(f.concepto())
                .baseNormativa(f.baseNormativa())
                .acumulada(f.acumulada())
                .monto(dinero(f.monto(), f.moneda()))
                .montoUsd(dinero(f.montoUsd(), "USD"))
                .acumuladoUsd(dinero(f.acumuladoUsd(), "USD"))
                .umbralUsd(dinero(f.umbralUsd(), "USD"))
                .periodo(f.periodo())
                .fechaOperacion(f.fechaOperacion())
                .registradaEn(f.registradaEn())
                .declaracion(FormularioDeOperacion.DeclaracionEnum.fromValue(f.declaracion()));
    }

    private static Dinero dinero(BigDecimal monto, String moneda) {
        return new Dinero()
                .monto(monto.setScale(2, RoundingMode.UNNECESSARY).toPlainString())
                .moneda(Dinero.MonedaEnum.fromValue(moneda));
    }
}

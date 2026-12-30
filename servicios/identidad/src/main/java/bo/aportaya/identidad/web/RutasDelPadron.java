package bo.aportaya.identidad.web;

import bo.aportaya.identidad.aplicacion.CU134ConsultarParticipante;
import bo.aportaya.identidad.aplicacion.CU134ExplicarMedida;
import bo.aportaya.identidad.aplicacion.CU134ExportarPadron;
import bo.aportaya.identidad.aplicacion.CU134GestionarMedida;
import bo.aportaya.identidad.aplicacion.CU134LiberarEntrega;
import bo.aportaya.identidad.aplicacion.CU134ResolverApelacion;
import bo.aportaya.identidad.web.generado.modelo.EntradaExportacionParticipantes;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.web.errores.LimiteDeUsoExcedido;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Optional;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/** E13 H2.S1.M3 · la descarga del padron de participantes: enmascarada y con rastro por persona. */
abstract class RutasDelPadron extends RutasDeLaMedida {

    private final CU134ConsultarParticipante consulta;
    private final CU134ExportarPadron padron;
    private final SesionDeLaPeticion sesion;

    protected RutasDelPadron(
            CU134ConsultarParticipante consulta,
            CU134GestionarMedida medidas,
            CU134LiberarEntrega liberacion,
            CU134ExplicarMedida textos,
            CU134ResolverApelacion apelaciones,
            CU134ExportarPadron padron,
            SesionDeLaPeticion sesion,
            HttpServletRequest peticion) {
        super(consulta, medidas, liberacion, textos, apelaciones, sesion, peticion);
        this.consulta = consulta;
        this.padron = padron;
        this.sesion = sesion;
    }

    @Override
    @Permiso("PARTICIPANTES_LEER")
    public ResponseEntity<String> exportarParticipantes(EntradaExportacionParticipantes e) {
        ContextoSesion ctx = sesion.actual();
        var pedido = CU134ExportarPadron.pedido(
                Optional.ofNullable(e.getEstado()).map(Object::toString), e.getJustificacion(), e.getTicketSoporteId());
        padron.anotarDescarga(pedido, OrigenDeLaPeticion.ip(), ctx);
        String csv;
        try {
            csv = padron.exportar(pedido, OrigenDeLaPeticion.ip(), ctx);
        } catch (LimiteDeUsoExcedido frenada) {
            consulta.registrarFrenada(pedido, OrigenDeLaPeticion.ip(), ctx);
            throw frenada;
        }
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .header("Content-Disposition", "attachment; filename=\"padron-de-participantes.csv\"")
                .body(csv);
    }
}

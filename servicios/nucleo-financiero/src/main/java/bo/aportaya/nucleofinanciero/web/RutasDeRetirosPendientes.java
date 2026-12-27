package bo.aportaya.nucleofinanciero.web;

import bo.aportaya.nucleofinanciero.aplicacion.ConsultarRetirosPendientes;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarRetirosPendientes.Espera;
import bo.aportaya.nucleofinanciero.web.generado.modelo.PaginaDeRetirosPendientes;
import bo.aportaya.nucleofinanciero.web.generado.modelo.RetiroPendiente;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

/** CU-11 / CU-149 · los retiros que esperan, para Tesoreria. Por setter, como el libro de asientos. */
abstract class RutasDeRetirosPendientes extends RutasDelLibroDeAsientos {

    private SesionDeLaPeticion sesionDePendientes;
    private ObjectProvider<ConsultarRetirosPendientes> pendientes;

    @Autowired
    void conRetirosPendientes(SesionDeLaPeticion sesion, ObjectProvider<ConsultarRetirosPendientes> pendientes) {
        this.sesionDePendientes = sesion;
        this.pendientes = pendientes;
    }

    @Override
    @Permiso("AUDITORIA_LEER")
    public ResponseEntity<PaginaDeRetirosPendientes> listarRetirosPendientes(
            Integer limite, OffsetDateTime despuesDe, UUID despuesDeId) {
        Traza.marcarCasoDeUso("CU-11", "pendientes");
        var pagina = pendientes
                .getObject()
                .listar(
                        limite == null ? 25 : limite,
                        Optional.ofNullable(despuesDe),
                        Optional.ofNullable(despuesDeId),
                        sesionDePendientes.actual());
        var salida = new PaginaDeRetirosPendientes();
        salida.setItems(
                pagina.items().stream().map(RutasDeRetirosPendientes::pendiente).toList());
        pagina.ultimo().ifPresent(u -> {
            salida.setProximoDespuesDe(u.solicitadoEn());
            salida.setProximoDespuesDeId(u.ordenId());
        });
        return ResponseEntity.ok(salida);
    }

    private static RetiroPendiente pendiente(Espera e) {
        var r = e.retiro();
        var salida = new RetiroPendiente();
        salida.setOrdenId(r.ordenId());
        salida.setDe(r.deNegocio() ? RetiroPendiente.DeEnum.NEGOCIO : RetiroPendiente.DeEnum.PERSONA);
        salida.setEstado(RetiroPendiente.EstadoEnum.fromValue(r.estado()));
        salida.setNeto(MapeoDeBilletera.dinero(r.neto()));
        salida.setSolicitadoEn(r.solicitadoEn());
        salida.setHorasEsperando(e.horas());
        r.noAntesDe().ifPresent(salida::setNoAntesDe);
        return salida;
    }
}

package bo.aportaya.nucleofinanciero.web;

import bo.aportaya.nucleofinanciero.aplicacion.InteresEnLaBilletera;
import bo.aportaya.nucleofinanciero.aplicacion.ReclamosDeRestitucion;
import bo.aportaya.nucleofinanciero.dominio.AvisoDeRestitucion;
import bo.aportaya.nucleofinanciero.web.generado.modelo.CobroPorReclamar;
import bo.aportaya.nucleofinanciero.web.generado.modelo.Dinero;
import bo.aportaya.nucleofinanciero.web.generado.modelo.EntradaReclamoDeRestitucion;
import bo.aportaya.nucleofinanciero.web.generado.modelo.ListaDeCobrosPorReclamar;
import bo.aportaya.nucleofinanciero.web.generado.modelo.ReclamoDeRestitucion;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

/** CU-245 · quien debe reclama el cobro, desde su billetera. */
abstract class RutasDeReclamoPropio extends RutasDeRecargasSinAcreditar {

    private SesionDeLaPeticion sesionDelReclamo;
    private ObjectProvider<ReclamosDeRestitucion> reclamoPropio;
    private ObjectProvider<InteresEnLaBilletera> interes;

    @Autowired
    void conReclamoPropio(
            SesionDeLaPeticion sesion,
            ObjectProvider<ReclamosDeRestitucion> reclamos,
            ObjectProvider<InteresEnLaBilletera> interesEnLaBilletera) {
        this.interes = interesEnLaBilletera;
        this.sesionDelReclamo = sesion;
        this.reclamoPropio = reclamos;
    }

    @Override
    @Permiso("BILLETERA_VER")
    public ResponseEntity<ReclamoDeRestitucion> presentarReclamoDeRestitucion(
            UUID reversoId, EntradaReclamoDeRestitucion cuerpo) {
        Traza.marcarCasoDeUso("CU-245", reversoId.toString());
        return ResponseEntity.ok(
                RutasDeReclamos.mapear(reclamar(reversoId, cuerpo.getMotivo(), sesionDelReclamo.actual())));
    }

    @Override
    @Permiso("BILLETERA_VER")
    public ResponseEntity<ListaDeCobrosPorReclamar> listarMisCobrosPorReclamar() {
        Traza.marcarCasoDeUso("CU-245", "propios");
        var ctx = sesionDelReclamo.actual();
        var mios = reclamoPropio.getObject().propios(representados(Optional.empty(), ctx), ctx);
        return ResponseEntity.ok(new ListaDeCobrosPorReclamar(
                mios.stream().map(RutasDeReclamoPropio::mapear).toList()));
    }

    private AvisoDeRestitucion reclamar(UUID reversoId, String motivo, ContextoSesion ctx) {
        return reclamoPropio.getObject().reclamar(reversoId, motivo, representados(Optional.of(reversoId), ctx), ctx);
    }

    /** Se pregunta a {@code publicidad} fuera de la transaccion: no se la tiene abierta esperando a otro servicio. */
    private Set<UUID> representados(Optional<UUID> reversoId, ContextoSesion ctx) {
        var negocios = reclamoPropio.getObject().negociosPorComprobar(reversoId, ctx);
        return interes.getObject().representadosHoy(negocios, ctx.usuarioId());
    }

    private static CobroPorReclamar mapear(ReclamosDeRestitucion.Pendiente p) {
        var a = p.aviso();
        var plata = new Dinero(
                p.porCobrar().monto().toPlainString(),
                Dinero.MonedaEnum.fromValue(p.porCobrar().moneda().name()));
        var c = new CobroPorReclamar(a.reversoId(), plata, a.fechaLimite().orElseThrow(), p.delNegocio());
        a.estadoDelReclamo().ifPresent(e -> c.setEstado(CobroPorReclamar.EstadoEnum.fromValue(e)));
        a.reclamo().ifPresent(c::setMotivo);
        return c;
    }
}

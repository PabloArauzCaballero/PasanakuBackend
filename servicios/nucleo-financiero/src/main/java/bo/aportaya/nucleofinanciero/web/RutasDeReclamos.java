package bo.aportaya.nucleofinanciero.web;

import bo.aportaya.nucleofinanciero.aplicacion.InteresEnLaBilletera;
import bo.aportaya.nucleofinanciero.aplicacion.ReclamosDeRestitucion;
import bo.aportaya.nucleofinanciero.dominio.AvisoDeRestitucion;
import bo.aportaya.nucleofinanciero.web.generado.modelo.EntradaResolucionDeRestitucion;
import bo.aportaya.nucleofinanciero.web.generado.modelo.ListaDeReclamosDeRestitucion;
import bo.aportaya.nucleofinanciero.web.generado.modelo.ReclamoDeRestitucion;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

/** CU-245 · lo que Contabilidad ve y resuelve de los reclamos. */
abstract class RutasDeReclamos extends RutasDeRestituciones {

    private SesionDeLaPeticion sesionDeReclamos;
    private ObjectProvider<ReclamosDeRestitucion> reclamos;
    private ObjectProvider<InteresEnLaBilletera> interesDeQuienResuelve;

    @Autowired
    void conReclamos(
            SesionDeLaPeticion sesion,
            ObjectProvider<ReclamosDeRestitucion> reclamos,
            ObjectProvider<InteresEnLaBilletera> interes) {
        this.sesionDeReclamos = sesion;
        this.reclamos = reclamos;
        this.interesDeQuienResuelve = interes;
    }

    @Override
    @Permiso("RESTITUCION_AUTORIZAR")
    public ResponseEntity<ListaDeReclamosDeRestitucion> listarReclamosDeRestitucion(UUID reversoId) {
        Traza.marcarCasoDeUso("CU-245", reversoId.toString());
        var avisos = reclamos.getObject().delReverso(reversoId, sesionDeReclamos.actual());
        return ResponseEntity.ok(new ListaDeReclamosDeRestitucion(
                avisos.stream().map(RutasDeReclamos::mapear).toList()));
    }

    @Override
    @Permiso("RESTITUCION_AUTORIZAR")
    public ResponseEntity<ReclamoDeRestitucion> resolverReclamoDeRestitucion(
            UUID avisoId, EntradaResolucionDeRestitucion cuerpo) {
        Traza.marcarCasoDeUso("CU-245", avisoId.toString());
        var ctx = sesionDeReclamos.actual();
        var servicio = reclamos.getObject();
        var ajenos = interesDeQuienResuelve
                .getObject()
                .ajenosAlReverso(servicio.transaccionDe(avisoId, ctx), Set.of(ctx.usuarioId()), ctx);
        return ResponseEntity.ok(
                mapear(servicio.resolver(avisoId, cuerpo.getAceptado(), cuerpo.getMotivo(), ajenos, ctx)));
    }

    static ReclamoDeRestitucion mapear(AvisoDeRestitucion a) {
        var r = new ReclamoDeRestitucion(a.id(), a.reversoId());
        a.fechaLimite().ifPresent(r::setFechaLimite);
        a.estadoDelReclamo().ifPresent(e -> r.setEstado(ReclamoDeRestitucion.EstadoEnum.fromValue(e)));
        a.reclamo().ifPresent(r::setMotivo);
        a.reclamadoEn().ifPresent(r::setReclamadoEn);
        return r;
    }
}

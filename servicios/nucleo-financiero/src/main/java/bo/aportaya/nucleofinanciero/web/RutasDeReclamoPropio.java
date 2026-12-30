package bo.aportaya.nucleofinanciero.web;

import bo.aportaya.nucleofinanciero.aplicacion.ReclamosDeRestitucion;
import bo.aportaya.nucleofinanciero.web.generado.modelo.EntradaReclamoDeRestitucion;
import bo.aportaya.nucleofinanciero.web.generado.modelo.ReclamoDeRestitucion;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

/** CU-245 · quien debe reclama el cobro, desde su billetera. */
abstract class RutasDeReclamoPropio extends RutasDeRecargasSinAcreditar {

    private SesionDeLaPeticion sesionDelReclamo;
    private ObjectProvider<ReclamosDeRestitucion> reclamoPropio;

    @Autowired
    void conReclamoPropio(SesionDeLaPeticion sesion, ObjectProvider<ReclamosDeRestitucion> reclamos) {
        this.sesionDelReclamo = sesion;
        this.reclamoPropio = reclamos;
    }

    @Override
    @Permiso("BILLETERA_VER")
    public ResponseEntity<ReclamoDeRestitucion> presentarReclamoDeRestitucion(
            UUID reversoId, EntradaReclamoDeRestitucion cuerpo) {
        Traza.marcarCasoDeUso("CU-245", reversoId.toString());
        return ResponseEntity.ok(RutasDeReclamos.mapear(
                reclamoPropio.getObject().reclamar(reversoId, cuerpo.getMotivo(), sesionDelReclamo.actual())));
    }
}

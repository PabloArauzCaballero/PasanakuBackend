package bo.aportaya.identidad.web;

import bo.aportaya.identidad.aplicacion.CU08DarDeBaja;
import bo.aportaya.identidad.aplicacion.CU08InformeDeAccesos;
import bo.aportaya.identidad.aplicacion.CU08RevisarAccesos;
import bo.aportaya.identidad.aplicacion.GobiernoDeAccesos;
import bo.aportaya.identidad.dominio.RevisionDeAcceso;
import bo.aportaya.identidad.web.generado.modelo.EntradaRevisionDeAcceso;
import bo.aportaya.identidad.web.generado.modelo.RevisionesDeAcceso;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/** CU-08 · las constancias de revision de accesos. Mismos permisos que el informe y la gestion del personal. */
abstract class RutasDeRevisiones extends RutasDeAccesos {

    private final CU08RevisarAccesos revisiones;
    private final SesionDeLaPeticion deQuien;

    protected RutasDeRevisiones(
            GobiernoDeAccesos gobierno,
            CU08DarDeBaja baja,
            CU08InformeDeAccesos informe,
            CU08RevisarAccesos revisiones,
            SesionDeLaPeticion sesion) {
        super(gobierno, baja, informe, sesion);
        this.revisiones = revisiones;
        this.deQuien = sesion;
    }

    @Override
    @Permiso("ACCESOS_ADMINISTRAR")
    @PermisoAlternativo({"USUARIOS_INTERNOS_LEER", "LECTURA_GENERAL"})
    public ResponseEntity<RevisionesDeAcceso> listarRevisionesDeAcceso() {
        return ResponseEntity.ok(new RevisionesDeAcceso()
                .items(revisiones.ultimas(deQuien.actual()).stream()
                        .map(RutasDeRevisiones::aSalida)
                        .toList()));
    }

    @Override
    @Permiso("ACCESOS_ADMINISTRAR")
    @PermisoAlternativo("USUARIOS_INTERNOS_GESTIONAR")
    public ResponseEntity<bo.aportaya.identidad.web.generado.modelo.RevisionDeAcceso> registrarRevisionDeAcceso(
            UUID idempotencyKey, EntradaRevisionDeAcceso entrada) {
        var r = revisiones.registrar(
                Optional.ofNullable(entrada.getObservacion()), idempotencyKey.toString(), deQuien.actual());
        return ResponseEntity.status(r.esNueva() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(aSalida(r.revision()));
    }

    private static bo.aportaya.identidad.web.generado.modelo.RevisionDeAcceso aSalida(RevisionDeAcceso r) {
        return new bo.aportaya.identidad.web.generado.modelo.RevisionDeAcceso()
                .id(r.id())
                .revisadaPor(r.revisadaPor())
                .revisadaPorNombre(r.revisadaPorNombre().orElse(null))
                .revisadaEn(r.revisadaEn())
                .asignacionesVivas(r.asignacionesVivas())
                .asignacionesSinUso(r.asignacionesSinUso())
                .diasSinUso(r.diasSinUso())
                .observacion(r.observacion().orElse(null));
    }
}

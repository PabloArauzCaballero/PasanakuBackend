package bo.aportaya.auditoria.web;

import bo.aportaya.auditoria.aplicacion.CU159GestionarIncidente;
import bo.aportaya.auditoria.aplicacion.CU191AtenderColasMuertas;
import bo.aportaya.auditoria.dominio.MotivoDeFallo;
import bo.aportaya.auditoria.web.generado.modelo.BandejaDeColasMuertas;
import bo.aportaya.auditoria.web.generado.modelo.EntradaReprocesarCola;
import bo.aportaya.auditoria.web.generado.modelo.MensajeSinProcesar;
import bo.aportaya.auditoria.web.generado.modelo.ResultadoDeReproceso;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.time.ZoneOffset;
import java.util.UUID;
import org.springframework.http.ResponseEntity;

/** CU-191 · La bandeja de colas muertas: verla con el tablero de sistemas; reprocesar, con permiso de incidentes. */
abstract class RutasDeColasMuertas extends RutasDeIncidentes {

    private final CU191AtenderColasMuertas cu191;
    private final SesionDeLaPeticion sesion;

    RutasDeColasMuertas(CU191AtenderColasMuertas cu191, CU159GestionarIncidente cu159, SesionDeLaPeticion sesion) {
        super(cu159, sesion);
        this.cu191 = cu191;
        this.sesion = sesion;
    }

    @Override
    @Permiso("TABLERO_SISTEMAS_VER")
    @PermisoAlternativo({"AUDITORIA_LEER"})
    public ResponseEntity<BandejaDeColasMuertas> listarColasMuertas() {
        Traza.marcarCasoDeUso("CU-191", "listar");
        var bandeja = cu191.listar();
        var mensajes = bandeja.mensajes().stream()
                .map(m -> new MensajeSinProcesar(
                                m.topico(),
                                m.particion(),
                                m.posicion(),
                                MotivoDeFallo.enPalabras(m.causa()),
                                m.cayo().atOffset(ZoneOffset.UTC),
                                m.reprocesos(),
                                MensajeSinProcesar.SituacionEnum.fromValue(
                                        m.situacion().name()))
                        .eventoId(m.eventoId()))
                .toList();
        return ResponseEntity.ok(new BandejaDeColasMuertas(bandeja.disponible(), mensajes));
    }

    @Override
    @Permiso("INCIDENTE_GESTIONAR")
    public ResponseEntity<ResultadoDeReproceso> reprocesarColaMuerta(
            UUID idempotencyKey, String topico, EntradaReprocesarCola e) {
        Traza.marcarCasoDeUso("CU-191", topico);
        var r = cu191.reprocesar(topico, e.getMotivo().trim(), sesion.actual());
        return ResponseEntity.ok(new ResultadoDeReproceso(r.republicados(), r.estacionados()));
    }
}

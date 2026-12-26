package bo.aportaya.notificaciones.web;

import bo.aportaya.notificaciones.aplicacion.CU184LeerMisAvisos;
import bo.aportaya.notificaciones.dominio.AvisoRecibido;
import bo.aportaya.notificaciones.web.generado.BandejaApi;
import bo.aportaya.notificaciones.web.generado.modelo.EntradaLecturaDeAvisos;
import bo.aportaya.notificaciones.web.generado.modelo.GrupoDeAvisos;
import bo.aportaya.notificaciones.web.generado.modelo.MiAviso;
import bo.aportaya.notificaciones.web.generado.modelo.PaginaDeMisAvisos;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/** CU-184 · la bandeja de la persona. Ninguna operacion recibe de quien es: sale de la sesion. */
@RestController
public class BandejaController implements BandejaApi {

    private final CU184LeerMisAvisos avisos;
    private final SesionDeLaPeticion sesion;

    public BandejaController(CU184LeerMisAvisos avisos, SesionDeLaPeticion sesion) {
        this.avisos = avisos;
        this.sesion = sesion;
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<PaginaDeMisAvisos> listarMisAvisos(
            Integer limite, GrupoDeAvisos grupo, OffsetDateTime antesDe, UUID antesDeId) {
        Traza.marcarCasoDeUso("CU-184", "listar");
        var pagina = avisos.listar(comercial(grupo), limite == null ? 25 : limite, antesDe, antesDeId, sesion.actual());
        var salida = new PaginaDeMisAvisos()
                .items(pagina.avisos().stream().map(BandejaController::aviso).toList())
                .sinLeerDeCuenta(pagina.sinLeer().deCuenta())
                .sinLeerDePublicidad(pagina.sinLeer().comerciales());
        if (pagina.hayMas()) {
            var ultimo = pagina.avisos().getLast();
            salida.proximoAntesDe(ultimo.recibidoEn()).proximoAntesDeId(ultimo.id());
        }
        return ResponseEntity.ok(salida);
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<Void> marcarMiAvisoLeido(UUID avisoId) {
        Traza.marcarCasoDeUso("CU-184", avisoId.toString());
        avisos.marcarLeido(avisoId, sesion.actual());
        return ResponseEntity.noContent().build();
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<Void> marcarMisAvisosLeidos(EntradaLecturaDeAvisos entrada) {
        Traza.marcarCasoDeUso("CU-184", "leidos");
        avisos.marcarLeidos(comercial(entrada.getGrupo()), entrada.getHasta(), sesion.actual());
        return ResponseEntity.noContent().build();
    }

    private static Boolean comercial(GrupoDeAvisos grupo) {
        return grupo == null ? null : grupo == GrupoDeAvisos.PUBLICIDAD;
    }

    private static MiAviso aviso(AvisoRecibido a) {
        var salida = new MiAviso()
                .avisoId(a.id())
                .grupo(a.comercial() ? GrupoDeAvisos.PUBLICIDAD : GrupoDeAvisos.CUENTA)
                .titulo(a.titulo())
                .detalle(a.detalle())
                .recibidoEn(a.recibidoEn())
                .leido(a.leido());
        a.ruta().ifPresent(salida::ruta);
        return salida;
    }
}

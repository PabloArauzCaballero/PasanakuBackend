package bo.aportaya.notificaciones.web;

import bo.aportaya.notificaciones.aplicacion.CU180GestionarCampanaPush;
import bo.aportaya.notificaciones.aplicacion.CU182MedirCampanaPush;
import bo.aportaya.notificaciones.aplicacion.CambiarPoliticaDeAvisos;
import bo.aportaya.notificaciones.dominio.campanas.Campana;
import bo.aportaya.notificaciones.web.generado.CampanasPushApi;
import bo.aportaya.notificaciones.web.generado.modelo.CampanaPush;
import bo.aportaya.notificaciones.web.generado.modelo.EntradaAprobacionDeCampana;
import bo.aportaya.notificaciones.web.generado.modelo.EntradaCampanaPush;
import bo.aportaya.notificaciones.web.generado.modelo.EntradaEdicionDeCampana;
import bo.aportaya.notificaciones.web.generado.modelo.EntradaPoliticaDeCampanas;
import bo.aportaya.notificaciones.web.generado.modelo.EntradaRechazoDeCampana;
import bo.aportaya.notificaciones.web.generado.modelo.ListaDePublicos;
import bo.aportaya.notificaciones.web.generado.modelo.PaginaDeCampanasPush;
import bo.aportaya.notificaciones.web.generado.modelo.PoliticaDeCampanas;
import bo.aportaya.notificaciones.web.generado.modelo.PublicoDeCampana;
import bo.aportaya.notificaciones.web.generado.modelo.ResultadoDePruebaDeCampana;
import bo.aportaya.notificaciones.web.generado.modelo.ResultadosDeCampana;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.Function;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

/**
 * CU-180 a CU-182 · campanas push. Armar pide {@code PUSH_CAMPANA_GESTIONAR} y aprobar {@code PUSH_CAMPANA_APROBAR}, que
 * son incompatibles entre si; ademas la escritura impide que apruebe quien la creo.
 */
@RestController
public class CampanasPushController implements CampanasPushApi {

    private final CU180GestionarCampanaPush gestion;
    private final CU182MedirCampanaPush medicion;
    private final CambiarPoliticaDeAvisos politica;
    private final SesionDeLaPeticion sesion;

    public CampanasPushController(
            CU180GestionarCampanaPush gestion,
            CU182MedirCampanaPush medicion,
            CambiarPoliticaDeAvisos politica,
            SesionDeLaPeticion sesion) {
        this.gestion = gestion;
        this.medicion = medicion;
        this.politica = politica;
        this.sesion = sesion;
    }

    @Override
    @Permiso("PUSH_CAMPANA_GESTIONAR")
    @PermisoAlternativo("PUSH_CAMPANA_APROBAR")
    public ResponseEntity<PaginaDeCampanasPush> listarCampanasPush(
            Integer limite, OffsetDateTime antesDe, UUID antesDeId) {
        Traza.marcarCasoDeUso("CU-180", "listar");
        int tope = limite == null ? 25 : limite;
        var ctx = sesion.actual();
        // Una de mas: asi se sabe si hay otra pagina sin contar toda la tabla.
        var filas = gestion.listar(tope + 1, antesDe, antesDeId, ctx);
        var pagina = filas.subList(0, Math.min(tope, filas.size()));
        var salida = new PaginaDeCampanasPush()
                .items(pagina.stream()
                        .map(c -> MapeoDeCampanas.campana(c, ctx.usuarioId()))
                        .toList());
        if (filas.size() > tope) {
            var ultima = pagina.get(pagina.size() - 1);
            salida.proximoAntesDe(ultima.creadaEn()).proximoAntesDeId(ultima.id());
        }
        return ResponseEntity.ok(salida);
    }

    @Override
    @Permiso("PUSH_CAMPANA_GESTIONAR")
    public ResponseEntity<CampanaPush> crearCampanaPush(UUID idempotencyKey, EntradaCampanaPush e) {
        Traza.marcarCasoDeUso("CU-180", "crear");
        var ctx = sesion.actual();
        var creada = gestion.crear(MapeoDeCampanas.contenido(e), idempotencyKey, ctx);
        return ResponseEntity.status(HttpStatus.CREATED).body(MapeoDeCampanas.campana(creada, ctx.usuarioId()));
    }

    @Override
    @Permiso("PUSH_CAMPANA_GESTIONAR")
    @PermisoAlternativo("PUSH_CAMPANA_APROBAR")
    public ResponseEntity<ListaDePublicos> listarPublicosDeCampana() {
        Traza.marcarCasoDeUso("CU-180", "publicos");
        var ctx = sesion.actual();
        return ResponseEntity.ok(new ListaDePublicos()
                .items(Arrays.stream(PublicoDeCampana.CodigoEnum.values())
                        .map(p -> MapeoDeCampanas.publico(p, gestion.alcance(p.getValue(), ctx)))
                        .toList()));
    }

    @Override
    @Permiso("PUSH_CAMPANA_GESTIONAR")
    @PermisoAlternativo("PUSH_CAMPANA_APROBAR")
    public ResponseEntity<PoliticaDeCampanas> verPoliticaDeCampanas() {
        Traza.marcarCasoDeUso("CU-181", "politica");
        return politica(ctx -> politica.ver(ctx));
    }

    @Override
    @Permiso("PUSH_CAMPANA_GESTIONAR")
    @PermisoAlternativo("PUSH_CAMPANA_APROBAR")
    public ResponseEntity<PoliticaDeCampanas> proponerPoliticaDeCampanas(
            UUID idempotencyKey, EntradaPoliticaDeCampanas e) {
        Traza.marcarCasoDeUso("CU-181", "proponer-politica");
        return politica(ctx -> politica.proponer(MapeoDeCampanas.politica(e), idempotencyKey, ctx));
    }

    @Override
    @Permiso("PUSH_CAMPANA_APROBAR")
    public ResponseEntity<PoliticaDeCampanas> aprobarPoliticaDeCampanas(UUID propuestaId, UUID idempotencyKey) {
        Traza.marcarCasoDeUso("CU-181", "aprobar-politica");
        return politica(ctx -> politica.aprobar(propuestaId, ctx));
    }

    @Override
    @Permiso("PUSH_CAMPANA_GESTIONAR")
    @PermisoAlternativo("PUSH_CAMPANA_APROBAR")
    public ResponseEntity<PoliticaDeCampanas> rechazarPoliticaDeCampanas(UUID propuestaId, UUID idempotencyKey) {
        Traza.marcarCasoDeUso("CU-181", "rechazar-politica");
        return politica(ctx -> politica.rechazar(propuestaId, ctx));
    }

    @Override
    @Permiso("PUSH_CAMPANA_GESTIONAR")
    @PermisoAlternativo("PUSH_CAMPANA_APROBAR")
    public ResponseEntity<CampanaPush> verCampanaPush(UUID campanaId) {
        return sobre(campanaId, "ver", gestion::ver);
    }

    @Override
    @Permiso("PUSH_CAMPANA_GESTIONAR")
    public ResponseEntity<CampanaPush> editarCampanaPush(
            UUID campanaId, UUID idempotencyKey, EntradaEdicionDeCampana e) {
        return sobre(
                campanaId,
                "editar",
                (id, ctx) -> gestion.editar(id, e.getEdicion(), MapeoDeCampanas.contenido(e), ctx));
    }

    @Override
    @Permiso("PUSH_CAMPANA_GESTIONAR")
    public ResponseEntity<CampanaPush> pedirAprobacionDeCampanaPush(UUID campanaId, UUID idempotencyKey) {
        return sobre(campanaId, "pedir-aprobacion", gestion::pedirAprobacion);
    }

    @Override
    @Permiso("PUSH_CAMPANA_APROBAR")
    public ResponseEntity<CampanaPush> aprobarCampanaPush(
            UUID campanaId, UUID idempotencyKey, EntradaAprobacionDeCampana e) {
        return sobre(campanaId, "aprobar", (id, ctx) -> gestion.aprobar(id, e.getEdicion(), ctx));
    }

    @Override
    @Permiso("PUSH_CAMPANA_APROBAR")
    public ResponseEntity<CampanaPush> rechazarCampanaPush(
            UUID campanaId, UUID idempotencyKey, EntradaRechazoDeCampana e) {
        return sobre(campanaId, "rechazar", (id, ctx) -> gestion.rechazar(id, e.getEdicion(), e.getMotivo(), ctx));
    }

    @Override
    @Permiso("PUSH_CAMPANA_GESTIONAR")
    @PermisoAlternativo("PUSH_CAMPANA_APROBAR")
    public ResponseEntity<CampanaPush> pausarCampanaPush(UUID campanaId, UUID idempotencyKey) {
        return sobre(campanaId, "pausar", gestion::pausar);
    }

    @Override
    @Permiso("PUSH_CAMPANA_GESTIONAR")
    @PermisoAlternativo("PUSH_CAMPANA_APROBAR")
    public ResponseEntity<CampanaPush> reanudarCampanaPush(UUID campanaId, UUID idempotencyKey) {
        return sobre(campanaId, "reanudar", gestion::reanudar);
    }

    @Override
    @Permiso("PUSH_CAMPANA_GESTIONAR")
    @PermisoAlternativo("PUSH_CAMPANA_APROBAR")
    public ResponseEntity<CampanaPush> cancelarCampanaPush(UUID campanaId, UUID idempotencyKey) {
        return sobre(campanaId, "cancelar", gestion::cancelar);
    }

    @Override
    @Permiso("PUSH_CAMPANA_GESTIONAR")
    public ResponseEntity<ResultadoDePruebaDeCampana> probarCampanaPush(UUID campanaId, UUID idempotencyKey) {
        Traza.marcarCasoDeUso("CU-180", campanaId.toString());
        var resultado = gestion.probar(campanaId, sesion.actual());
        return ResponseEntity.ok(new ResultadoDePruebaDeCampana()
                .resultado(ResultadoDePruebaDeCampana.ResultadoEnum.fromValue(resultado.name())));
    }

    @Override
    @Permiso("PUSH_CAMPANA_GESTIONAR")
    @PermisoAlternativo("PUSH_CAMPANA_APROBAR")
    public ResponseEntity<ResultadosDeCampana> verResultadosDeCampanaPush(UUID campanaId) {
        Traza.marcarCasoDeUso("CU-182", campanaId.toString());
        return ResponseEntity.ok(new ResultadosDeCampana()
                .medidas(medicion.resultados(campanaId, sesion.actual()).stream()
                        .map(MapeoDeCampanas::medida)
                        .toList()));
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<Void> registrarToqueDeCampanaPush(UUID envioId) {
        Traza.marcarCasoDeUso("CU-182", envioId.toString());
        medicion.tocar(envioId, sesion.actual());
        return ResponseEntity.noContent().build();
    }

    private ResponseEntity<PoliticaDeCampanas> politica(
            Function<ContextoSesion, CambiarPoliticaDeAvisos.Vigente> accion) {
        var ctx = sesion.actual();
        return ResponseEntity.ok(MapeoDeCampanas.politica(accion.apply(ctx), ctx.usuarioId()));
    }

    private ResponseEntity<CampanaPush> sobre(
            UUID campanaId, String paso, BiFunction<UUID, ContextoSesion, Campana> accion) {
        Traza.marcarCasoDeUso("CU-180", paso);
        var ctx = sesion.actual();
        return ResponseEntity.ok(MapeoDeCampanas.campana(accion.apply(campanaId, ctx), ctx.usuarioId()));
    }
}

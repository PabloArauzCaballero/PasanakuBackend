package bo.aportaya.nucleofinanciero.web;

import bo.aportaya.nucleofinanciero.aplicacion.CU245CerrarRestitucion;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarRestituciones;
import bo.aportaya.nucleofinanciero.aplicacion.InteresEnLaBilletera;
import bo.aportaya.nucleofinanciero.aplicacion.ReclamosDeRestitucion;
import bo.aportaya.nucleofinanciero.dominio.ActoDeRestitucion.Tipo;
import bo.aportaya.nucleofinanciero.dominio.Ajenos;
import bo.aportaya.nucleofinanciero.web.generado.modelo.ActoDeRestitucion;
import bo.aportaya.nucleofinanciero.web.generado.modelo.EntradaActoDeRestitucion;
import bo.aportaya.nucleofinanciero.web.generado.modelo.EntradaRechazoDeActo;
import bo.aportaya.nucleofinanciero.web.generado.modelo.PaginaDeRestituciones;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;

/** CU-245 · cerrar una restitucion: la pide Tesoreria y la aprueba Contabilidad. Por setter, como el libro de asientos. */
abstract class RutasDeRestituciones extends RutasDelLibroDeAsientos {

    private SesionDeLaPeticion sesionDeRestituciones;
    private ObjectProvider<CU245CerrarRestitucion> cerrar;
    private ObjectProvider<ConsultarRestituciones> consulta;
    private ObjectProvider<InteresEnLaBilletera> interesDeQuienDecide;
    private ObjectProvider<ReclamosDeRestitucion> reclamosDelCobro;

    @Autowired
    void conRestituciones(
            SesionDeLaPeticion sesion,
            ObjectProvider<CU245CerrarRestitucion> cerrar,
            ObjectProvider<ConsultarRestituciones> consulta,
            ObjectProvider<InteresEnLaBilletera> interes,
            ObjectProvider<ReclamosDeRestitucion> reclamos) {
        this.reclamosDelCobro = reclamos;
        this.sesionDeRestituciones = sesion;
        this.cerrar = cerrar;
        this.consulta = consulta;
        this.interesDeQuienDecide = interes;
    }

    @Override
    @Permiso("TESORERIA_OPERAR")
    @PermisoAlternativo({"CONTABILIDAD_LIBRO_LEER", "RESTITUCION_ASUMIR"})
    public ResponseEntity<PaginaDeRestituciones> listarRestituciones(
            Boolean cerradas, Integer limite, OffsetDateTime despuesDe, UUID despuesDeId) {
        Traza.marcarCasoDeUso("CU-245", "listado");
        return ResponseEntity.ok(MapeoDeRestituciones.pagina(consulta.getObject()
                .listar(
                        Optional.ofNullable(cerradas),
                        Optional.ofNullable(despuesDe),
                        Optional.ofNullable(despuesDeId),
                        limite == null ? 25 : limite,
                        OrigenDeLaPeticion.ip(),
                        sesionDeRestituciones.actual())));
    }

    @Override
    @Permiso("TESORERIA_OPERAR")
    @PermisoAlternativo("RESTITUCION_AUTORIZAR")
    public ResponseEntity<ActoDeRestitucion> pedirActoDeRestitucion(
            UUID idempotencyKey, UUID reversoId, EntradaActoDeRestitucion cuerpo) {
        Traza.marcarCasoDeUso("CU-245", reversoId.toString());
        var ctx = sesionDeRestituciones.actual();
        // Dar por perdida la pide Contabilidad y la autoriza Direccion; todo lo demas lo pide Tesoreria.
        exigir(cuerpo.getTipo().getValue().equals("ASUMIDA") ? "RESTITUCION_AUTORIZAR" : "TESORERIA_OPERAR", ctx);
        var acto = cerrar.getObject()
                .pedir(MapeoDeRestituciones.pedido(reversoId, idempotencyKey, cuerpo), sinParte(reversoId, ctx), ctx);
        return ResponseEntity.status(HttpStatus.CREATED).body(MapeoDeRestituciones.acto(acto));
    }

    @Override
    @Permiso("RESTITUCION_AUTORIZAR")
    @PermisoAlternativo("RESTITUCION_ASUMIR")
    public ResponseEntity<ActoDeRestitucion> autorizarActoDeRestitucion(UUID actoId) {
        Traza.marcarCasoDeUso("CU-245", actoId.toString());
        var ctx = sesionDeRestituciones.actual();
        var pedido = cerrar.getObject().ver(actoId, ctx);
        exigir(pedido.tipo() == Tipo.ASUMIDA ? "RESTITUCION_ASUMIR" : "RESTITUCION_AUTORIZAR", ctx);
        var ajenos = sinParte(pedido.reversoId(), ctx);
        var vigentes = pedido.tipo().cobra() && pedido.pendiente()
                ? vigentes(pedido.reversoId(), ctx)
                : Map.<UUID, Set<UUID>>of();
        return ResponseEntity.ok(
                MapeoDeRestituciones.acto(cerrar.getObject().autorizar(actoId, ajenos, vigentes, ctx)));
    }

    @Override
    @Permiso("TESORERIA_OPERAR")
    @PermisoAlternativo({"RESTITUCION_AUTORIZAR", "RESTITUCION_ASUMIR"})
    public ResponseEntity<ActoDeRestitucion> rechazarActoDeRestitucion(UUID actoId, EntradaRechazoDeActo cuerpo) {
        Traza.marcarCasoDeUso("CU-245", actoId.toString());
        var ctx = sesionDeRestituciones.actual();
        var pedido = cerrar.getObject().ver(actoId, ctx);
        // Quien lo pidio puede retirarlo siempre; otra persona, solo con RESTITUCION_AUTORIZAR y sin parte.
        boolean propio = pedido.solicitadoPor().equals(ctx.usuarioId());
        if (!propio) {
            exigir(pedido.tipo() == Tipo.ASUMIDA ? "RESTITUCION_ASUMIR" : "RESTITUCION_AUTORIZAR", ctx);
        }
        var ajenos = propio ? Ajenos.NINGUNO : sinParte(pedido.reversoId(), ctx);
        return ResponseEntity.ok(
                MapeoDeRestituciones.acto(cerrar.getObject().rechazar(actoId, cuerpo.getMotivo(), ajenos, ctx)));
    }

    private void exigir(String permiso, ContextoSesion ctx) {
        if (!permiso.equals(ctx.rol()) && !sesionDeRestituciones.permisos().contains(permiso)) {
            throw new AccessDeniedException("falta " + permiso);
        }
    }

    /**
     * Quienes de los avisados por un negocio lo representan HOY; sin respuesta de {@code publicidad} no se autoriza. Si a un
     * negocio no le queda ninguno, se pide avisar a los de ahora.
     */
    private Map<UUID, Set<UUID>> vigentes(UUID reversoId, ContextoSesion ctx) {
        var avisados = reclamosDelCobro.getObject().representacionesDelReverso(reversoId, ctx);
        var vigentes = avisados.entrySet().stream()
                .collect(Collectors.toMap(
                        Map.Entry::getKey,
                        e -> interesDeQuienDecide.getObject().representadosHoy(e.getValue(), e.getKey())));
        reclamosDelCobro.getObject().volverAAvisar(reversoId, vigentes, ctx);
        return vigentes;
    }

    /** A los duenos de los negocios y grupos se les pregunta afuera de la transaccion que escribe. */
    private Ajenos sinParte(UUID reversoId, ContextoSesion ctx) {
        return interesDeQuienDecide
                .getObject()
                .ajenosAlReverso(cerrar.getObject().transaccionDe(reversoId, ctx), Set.of(ctx.usuarioId()), ctx);
    }
}

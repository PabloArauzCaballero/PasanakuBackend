package bo.aportaya.auditoria.web;

import bo.aportaya.auditoria.aplicacion.CU98AvisosDeUmbral;
import bo.aportaya.auditoria.aplicacion.CU98FijarMetas;
import bo.aportaya.auditoria.dominio.AreaDeTablero;
import bo.aportaya.auditoria.dominio.Meta;
import bo.aportaya.auditoria.dominio.Umbral;
import bo.aportaya.auditoria.web.generado.modelo.AvisoDeUmbral;
import bo.aportaya.auditoria.web.generado.modelo.EntradaAprobacionDeMeta;
import bo.aportaya.auditoria.web.generado.modelo.EntradaAvisoDeUmbral;
import bo.aportaya.auditoria.web.generado.modelo.EntradaMeta;
import bo.aportaya.auditoria.web.generado.modelo.PaginaDeAvisosDeUmbral;
import bo.aportaya.auditoria.web.generado.modelo.PaginaDeMetas;
import bo.aportaya.auditoria.web.generado.modelo.SentidoDeUmbral;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.traza.Traza;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;

/** CU-98 · las rutas de las metas y de los umbrales propios. Traduce y delega. */
abstract class RutasDeMetas extends RutasDeTableros {

    private ObjectProvider<CU98FijarMetas> fijarMetas;
    private ObjectProvider<CU98AvisosDeUmbral> umbrales;

    /** Por setter, como los tableros: las pruebas que montan este controlador quedan como estaban. */
    @Autowired
    void conMetas(ObjectProvider<CU98FijarMetas> fijarMetas, ObjectProvider<CU98AvisosDeUmbral> umbrales) {
        this.fijarMetas = fijarMetas;
        this.umbrales = umbrales;
    }

    @Override
    @Permiso("AUDITORIA_LEER")
    @PermisoAlternativo({
        "TABLERO_FINANCIERO_VER",
        "TABLERO_CONTABILIDAD_VER",
        "TABLERO_RIESGOS_VER",
        "TABLERO_CUMPLIMIENTO_VER",
        "TABLERO_OPERACIONES_VER",
        "TABLERO_SOPORTE_VER",
        "TABLERO_MARKETING_VER",
        "TABLERO_COMERCIAL_VER",
        "TABLERO_SISTEMAS_VER"
    })
    public ResponseEntity<PaginaDeMetas> listarMetas(Integer pagina, Integer limite) {
        Traza.marcarCasoDeUso("CU-98", "metas");
        var quien = lector();
        var hallado = fijarMetas.getObject().listar(quien.ctx(), quien.duenos(), pagina, limite);
        return ResponseEntity.ok(new PaginaDeMetas(
                hallado.items().stream()
                        .map(m -> aContrato(m, quien.ctx().usuarioId()))
                        .toList(),
                pagina,
                limite,
                hallado.total()));
    }

    /** Propone el dueño del area: el mismo permiso con que comparte sus tableros. */
    @Override
    @Permiso("TABLERO_COMPARTIR")
    public ResponseEntity<bo.aportaya.auditoria.web.generado.modelo.Meta> proponerMeta(
            UUID idempotencyKey, EntradaMeta e) {
        Traza.marcarCasoDeUso("CU-98", "meta " + e.getCodigo());
        MapeoDeTablero.exigirPeriodo(e.getPeriodo());
        var quien = lector();
        var propuesta = new CU98FijarMetas.Propuesta(
                e.getCodigo(), e.getUnidad(), e.getPeriodo(), new BigDecimal(e.getValor()));
        var meta = fijarMetas.getObject().proponer(propuesta, quien.ctx(), quien.duenos());
        return ResponseEntity.ok(aContrato(meta, quien.ctx().usuarioId()));
    }

    @Override
    @Permiso("TABLERO_META_APROBAR")
    public ResponseEntity<bo.aportaya.auditoria.web.generado.modelo.Meta> aprobarMeta(
            UUID metaId, UUID idempotencyKey, EntradaAprobacionDeMeta e) {
        Traza.marcarCasoDeUso("CU-98", "aprobar meta " + metaId);
        var quien = lector();
        var meta = fijarMetas.getObject().aprobar(metaId, e.getVersion(), quien.ctx(), quien.duenos());
        return ResponseEntity.ok(aContrato(meta, quien.ctx().usuarioId()));
    }

    @Override
    @Permiso("AUDITORIA_LEER")
    @PermisoAlternativo({
        "TABLERO_FINANCIERO_VER",
        "TABLERO_CONTABILIDAD_VER",
        "TABLERO_RIESGOS_VER",
        "TABLERO_CUMPLIMIENTO_VER",
        "TABLERO_OPERACIONES_VER",
        "TABLERO_SOPORTE_VER",
        "TABLERO_MARKETING_VER",
        "TABLERO_COMERCIAL_VER",
        "TABLERO_SISTEMAS_VER",
        // Quien perdio su area sigue siendo operador: puede ver su aviso y apagarlo.
        "BACKOFFICE",
        "OPERADOR"
    })
    public ResponseEntity<PaginaDeAvisosDeUmbral> listarAvisosDeUmbral(Integer pagina, Integer limite) {
        Traza.marcarCasoDeUso("CU-98", "avisos");
        var quien = lector();
        var hallado = umbrales.getObject().listar(quien.ctx(), pagina, limite);
        return ResponseEntity.ok(new PaginaDeAvisosDeUmbral(
                hallado.items().stream().map(RutasDeMetas::aContrato).toList(), pagina, limite, hallado.total()));
    }

    @Override
    @Permiso("AUDITORIA_LEER")
    @PermisoAlternativo({
        "TABLERO_FINANCIERO_VER",
        "TABLERO_CONTABILIDAD_VER",
        "TABLERO_RIESGOS_VER",
        "TABLERO_CUMPLIMIENTO_VER",
        "TABLERO_OPERACIONES_VER",
        "TABLERO_SOPORTE_VER",
        "TABLERO_MARKETING_VER",
        "TABLERO_COMERCIAL_VER",
        "TABLERO_SISTEMAS_VER",
        // Quien perdio su area sigue siendo operador: puede ver su aviso y apagarlo.
        "BACKOFFICE",
        "OPERADOR"
    })
    public ResponseEntity<AvisoDeUmbral> configurarAvisoDeUmbral(String codigo, EntradaAvisoDeUmbral e) {
        Traza.marcarCasoDeUso("CU-98", "aviso " + codigo);
        var quien = lector();
        if (e.getActivo()) {
            exigirAccesoATableros();
        }
        var pedido = new CU98AvisosDeUmbral.Pedido(
                codigo,
                e.getUnidad(),
                Umbral.Sentido.valueOf(e.getSentido().getValue()),
                new BigDecimal(e.getUmbral()),
                e.getActivo());
        return ResponseEntity.ok(aContrato(umbrales.getObject().configurar(pedido, quien.ctx(), quien.duenos())));
    }

    /** Encender un aviso pide lo mismo que ver tableros; la ruta queda abierta a todo operador solo para apagarlo. */
    private void exigirAccesoATableros() {
        var permisos = permisosDeLaSesion();
        boolean alguno = permisos.contains("AUDITORIA_LEER")
                || Arrays.stream(AreaDeTablero.values()).anyMatch(a -> permisos.contains(a.permiso()));
        if (!alguno) {
            throw new AccessDeniedException("falta un permiso de tablero");
        }
    }

    private static bo.aportaya.auditoria.web.generado.modelo.Meta aContrato(Meta m, UUID quien) {
        var salida = new bo.aportaya.auditoria.web.generado.modelo.Meta(
                m.id(),
                m.codigo(),
                m.unidad(),
                m.periodo(),
                m.valor().toPlainString(),
                m.aprobada(),
                m.propuestaPor().equals(quien),
                m.version(),
                m.propuestaEn());
        salida.setAprobadaEn(m.aprobadaEn());
        return salida;
    }

    private static AvisoDeUmbral aContrato(Umbral u) {
        var salida = new AvisoDeUmbral(
                u.codigo(),
                u.unidad(),
                SentidoDeUmbral.fromValue(u.sentido().name()),
                u.valor().toPlainString(),
                u.activo());
        u.ultimoAviso().ifPresent(e -> {
            salida.setUltimoAvisoDia(e.dia());
            salida.setUltimoAvisoPeriodo(e.periodo());
        });
        return salida;
    }
}

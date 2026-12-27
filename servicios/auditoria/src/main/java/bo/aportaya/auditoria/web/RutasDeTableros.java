package bo.aportaya.auditoria.web;

import bo.aportaya.auditoria.aplicacion.CU240ArmarTablero;
import bo.aportaya.auditoria.aplicacion.CU240ArmarTablero.Lector;
import bo.aportaya.auditoria.aplicacion.CU240ArmarTablero.Vista;
import bo.aportaya.auditoria.aplicacion.CU241CompartirTablero;
import bo.aportaya.auditoria.dominio.AreaDeTablero;
import bo.aportaya.auditoria.dominio.AreasVisibles;
import bo.aportaya.auditoria.dominio.Tablero.Armado;
import bo.aportaya.auditoria.dominio.Tablero.Tarjeta;
import bo.aportaya.auditoria.web.generado.IndicadoresApi;
import bo.aportaya.auditoria.web.generado.modelo.EntradaCompartirTablero;
import bo.aportaya.auditoria.web.generado.modelo.EntradaTableroCambiado;
import bo.aportaya.auditoria.web.generado.modelo.EntradaTableroNuevo;
import bo.aportaya.auditoria.web.generado.modelo.EntradaTarjeta;
import bo.aportaya.auditoria.web.generado.modelo.FormaDeTarjeta;
import bo.aportaya.auditoria.web.generado.modelo.GranularidadDeTablero;
import bo.aportaya.auditoria.web.generado.modelo.IndicadorDisponible;
import bo.aportaya.auditoria.web.generado.modelo.IndicadoresDisponibles;
import bo.aportaya.auditoria.web.generado.modelo.PaginaDeTableros;
import bo.aportaya.auditoria.web.generado.modelo.Tablero;
import bo.aportaya.auditoria.web.generado.modelo.TarjetaDeTablero;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermisoAlternativo;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/** CU-240 y CU-241 · las rutas de los tableros armados, aparte de {@link IndicadoresController}. Traduce y delega. */
abstract class RutasDeTableros implements IndicadoresApi {

    private ObjectProvider<CU240ArmarTablero> cu240;
    private ObjectProvider<CU241CompartirTablero> cu241;
    private SesionDeLaPeticion quien;
    private Set<String> cargosQueVenTodo = Set.of();

    @Autowired
    void conCargosQueVenTodo(@Value("${aportaya.indicadores.cargos-que-ven-todo}") Set<String> cargos) {
        this.cargosQueVenTodo = Set.copyOf(cargos);
    }

    /** Por setter, como la ficha de servicio: las pruebas que montan este controlador quedan como estaban. */
    @Autowired
    void conTableros(
            ObjectProvider<CU240ArmarTablero> cu240,
            ObjectProvider<CU241CompartirTablero> cu241,
            SesionDeLaPeticion quien) {
        this.cu240 = cu240;
        this.cu241 = cu241;
        this.quien = quien;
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
    public ResponseEntity<IndicadoresDisponibles> listarIndicadoresDisponibles() {
        Traza.marcarCasoDeUso("CU-240", "disponibles");
        return ResponseEntity.ok(new IndicadoresDisponibles(cu240.getObject().disponibles(lector()).stream()
                .map(d -> new IndicadorDisponible(
                        d.codigo(), d.familia(), areas(AreaDeTablero.queVen(d.duenoFamilia())), d.formula()))
                .toList()));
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
    public ResponseEntity<PaginaDeTableros> listarTableros(Integer pagina, Integer limite) {
        Traza.marcarCasoDeUso("CU-240", "listar");
        var hallados = cu240.getObject().listar(lector(), pagina, limite);
        return ResponseEntity.ok(new PaginaDeTableros(
                hallados.tableros().stream().map(RutasDeTableros::aContrato).toList(),
                pagina,
                limite,
                hallados.total()));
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
    public ResponseEntity<Tablero> crearTablero(UUID idempotencyKey, EntradaTableroNuevo e) {
        Traza.marcarCasoDeUso("CU-240", "crear");
        var creado = cu240.getObject()
                .crear(idempotencyKey, armado(e.getNombre(), e.getGranularidad(), e.getTarjetas()), lector());
        return ResponseEntity.status(HttpStatus.CREATED).body(aContrato(creado));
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
    public ResponseEntity<Tablero> verTablero(UUID tableroId) {
        Traza.marcarCasoDeUso("CU-240", tableroId.toString());
        return ResponseEntity.ok(aContrato(cu240.getObject().ver(tableroId, lector())));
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
    public ResponseEntity<Tablero> cambiarTablero(UUID tableroId, EntradaTableroCambiado e) {
        Traza.marcarCasoDeUso("CU-240", tableroId.toString());
        return ResponseEntity.ok(aContrato(cu240.getObject()
                .cambiar(
                        tableroId,
                        e.getVersion(),
                        armado(e.getNombre(), e.getGranularidad(), e.getTarjetas()),
                        lector())));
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
    public ResponseEntity<Void> borrarTablero(UUID tableroId, Integer version) {
        Traza.marcarCasoDeUso("CU-240", tableroId.toString());
        cu240.getObject().borrar(tableroId, version, lector());
        return ResponseEntity.noContent().build();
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
    public ResponseEntity<Tablero> copiarTablero(UUID tableroId, UUID idempotencyKey) {
        Traza.marcarCasoDeUso("CU-240", tableroId.toString());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(aContrato(cu240.getObject().copiar(tableroId, idempotencyKey, lector())));
    }

    @Override
    @Permiso("TABLERO_COMPARTIR")
    public ResponseEntity<Tablero> compartirTablero(UUID tableroId, EntradaCompartirTablero e) {
        Traza.marcarCasoDeUso("CU-241", tableroId.toString());
        var areas = EnumSet.noneOf(AreaDeTablero.class);
        e.getAreas().forEach(a -> areas.add(AreaDeTablero.valueOf(a.getValue())));
        return ResponseEntity.ok(aContrato(cu241.getObject().compartir(tableroId, e.getVersion(), areas, lector())));
    }

    @Override
    @Permiso("TABLERO_COMPARTIR")
    public ResponseEntity<Tablero> tomarTablero(UUID tableroId, Integer version) {
        Traza.marcarCasoDeUso("CU-241", tableroId.toString());
        return ResponseEntity.ok(aContrato(cu241.getObject().tomar(tableroId, version, lector())));
    }

    private static List<bo.aportaya.auditoria.web.generado.modelo.AreaDeTablero> areas(
            Collection<AreaDeTablero> cuales) {
        return cuales.stream()
                .sorted()
                .map(a -> bo.aportaya.auditoria.web.generado.modelo.AreaDeTablero.fromValue(a.name()))
                .toList();
    }

    /** Lo que puede ver lo dice el servidor con la sesion, nunca el pedido. */
    protected final Set<String> permisosDeLaSesion() {
        return quien.permisos();
    }

    protected final Lector lector() {
        var ctx = quien.actual();
        var permisos = quien.permisos();
        return new Lector(
                ctx,
                AreasVisibles.para(ctx.rol(), permisos, cargosQueVenTodo),
                AreaDeTablero.de(ctx.rol(), permisos, cargosQueVenTodo));
    }

    private static Armado armado(String nombre, GranularidadDeTablero granularidad, List<EntradaTarjeta> tarjetas) {
        return new Armado(
                nombre.strip(),
                granularidad.getValue(),
                tarjetas.stream()
                        .map(t -> new Tarjeta(t.getCodigo(), t.getForma().getValue()))
                        .toList());
    }

    private static Tablero aContrato(Vista v) {
        var t = v.tablero();
        return new Tablero(
                t.id(),
                t.armado().nombre(),
                GranularidadDeTablero.fromValue(t.armado().granularidad()),
                v.propio(),
                t.armado().tarjetas().stream()
                        .map(c -> new TarjetaDeTablero(
                                c.codigo(),
                                FormaDeTarjeta.fromValue(c.forma()),
                                v.sinPermiso().contains(c.codigo())))
                        .toList(),
                areas(t.areas()),
                t.version(),
                t.actualizadoEn());
    }
}

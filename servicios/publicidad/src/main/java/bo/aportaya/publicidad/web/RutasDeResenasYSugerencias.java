package bo.aportaya.publicidad.web;

import bo.aportaya.plataforma.web.errores.ErrorApi;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import bo.aportaya.publicidad.aplicacion.CU141CalificarCompra;
import bo.aportaya.publicidad.aplicacion.CU141CalificarCompra.ResenaVista;
import bo.aportaya.publicidad.aplicacion.CU141CalificarCompra.ResenasConResumen;
import bo.aportaya.publicidad.aplicacion.CU142SugerirAlSocio;
import bo.aportaya.publicidad.aplicacion.CU142SugerirAlSocio.SugerenciaVista;
import bo.aportaya.publicidad.aplicacion.ConsultarMisCompras;
import bo.aportaya.publicidad.aplicacion.ConsultarMisCompras.CompraPropia;
import bo.aportaya.publicidad.aplicacion.ConsultarMisCompras.Conflicto;
import bo.aportaya.publicidad.aplicacion.ConsultarMisCompras.CursorInvalido;
import bo.aportaya.publicidad.aplicacion.ConsultarMisCompras.NoEncontrado;
import bo.aportaya.publicidad.aplicacion.ConsultarMisCompras.Pagina;
import bo.aportaya.publicidad.socios.web.MapeoDeSucursales;
import bo.aportaya.publicidad.web.generado.modelo.AliadoDelCatalogo;
import bo.aportaya.publicidad.web.generado.modelo.CalificacionDetallada;
import bo.aportaya.publicidad.web.generado.modelo.CalificacionDetalladaDistribucion;
import bo.aportaya.publicidad.web.generado.modelo.EntradaDenuncia;
import bo.aportaya.publicidad.web.generado.modelo.EntradaResena;
import bo.aportaya.publicidad.web.generado.modelo.EntradaRespuestaResena;
import bo.aportaya.publicidad.web.generado.modelo.EntradaSugerencia;
import bo.aportaya.publicidad.web.generado.modelo.EntradaSugerenciasLeidas;
import bo.aportaya.publicidad.web.generado.modelo.MiCompra;
import bo.aportaya.publicidad.web.generado.modelo.PaginaDeMisCompras;
import bo.aportaya.publicidad.web.generado.modelo.PaginaDeResenas;
import bo.aportaya.publicidad.web.generado.modelo.PaginaDeSugerencias;
import bo.aportaya.publicidad.web.generado.modelo.PrecioDelCatalogo;
import bo.aportaya.publicidad.web.generado.modelo.ResenaPublica;
import bo.aportaya.publicidad.web.generado.modelo.SalidaDenuncia;
import bo.aportaya.publicidad.web.generado.modelo.SalidaSugerencia;
import bo.aportaya.publicidad.web.generado.modelo.SalidaSugerenciasLeidas;
import java.math.RoundingMode;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;

/**
 * CU-141 y CU-142 · resenas de compradores verificados, sugerencias al socio y «Mis compras» (MKT Ola 1, contrato
 * 1.4.0, lote L2). Aparte de {@link PublicidadController} para que el lote no toque el archivo de otro (regla 70.4.9).
 * Mismo patron que {@link RutasDeComprasAAliados}: traduce y delega, dependencias por setter. La identidad sale del
 * token, nunca del cuerpo; el control a nivel de objeto (BOLA) lo decide el caso de uso.
 *
 * <p>Los tres desenlaces que no son el 422 generico se traducen aca, con manejadores LOCALES del controlador (Spring
 * los prioriza sobre cualquier {@code @RestControllerAdvice}): 404 sin contar por que, 409 con el codigo del contrato
 * y 400 {@code AP-CU140-05} para el cursor que no es de esa lista.
 */
abstract class RutasDeResenasYSugerencias extends RutasDeLaTienda {

    private SesionDeLaPeticion sesionDeResenas;
    private ObjectProvider<CU141CalificarCompra> cu141;
    private ObjectProvider<CU142SugerirAlSocio> cu142;
    private ObjectProvider<ConsultarMisCompras> misCompras;

    /** Por {@link ObjectProvider}: los cortes web que no ejercitan estas rutas no declaran su doble. */
    @Autowired
    void conResenas(
            SesionDeLaPeticion sesion,
            ObjectProvider<CU141CalificarCompra> cu141,
            ObjectProvider<CU142SugerirAlSocio> cu142,
            ObjectProvider<ConsultarMisCompras> misCompras) {
        this.sesionDeResenas = sesion;
        this.cu141 = cu141;
        this.cu142 = cu142;
        this.misCompras = misCompras;
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<PaginaDeMisCompras> listarMisCompras(Integer limite, String cursor) {
        Pagina<CompraPropia> p = misCompras.getObject().listar(limite, cursor, sesionDeResenas.actual());
        var salida = new PaginaDeMisCompras();
        salida.setItems(
                p.items().stream().map(RutasDeResenasYSugerencias::miCompra).toList());
        salida.setProximoCursor(p.proximoCursor().orElse(null));
        return ResponseEntity.ok(salida);
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<ResenaPublica> calificarCompra(UUID compraId, UUID idempotencyKey, EntradaResena cuerpo) {
        Traza.marcarCasoDeUso("CU-141", compraId.toString());
        var entrada = new CU141CalificarCompra.EntradaResena(
                cuerpo.getEstrellasProducto(), cuerpo.getEstrellasSocio(), cuerpo.getTexto());
        var vista = cu141.getObject().calificar(compraId, idempotencyKey.toString(), entrada, sesionDeResenas.actual());
        return ResponseEntity.status(HttpStatus.CREATED).body(resena(vista));
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<PaginaDeResenas> listarResenasDePublicacion(
            UUID publicacionId, Integer limite, String cursor) {
        return ResponseEntity.ok(paginaDeResenas(
                cu141.getObject().deLaPublicacion(publicacionId, limite, cursor, sesionDeResenas.actual())));
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<PaginaDeResenas> listarResenasDeSocio(UUID socioId, Integer limite, String cursor) {
        return ResponseEntity.ok(
                paginaDeResenas(cu141.getObject().delSocio(socioId, limite, cursor, sesionDeResenas.actual())));
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<ResenaPublica> responderResena(
            UUID resenaId, UUID idempotencyKey, EntradaRespuestaResena cuerpo) {
        Traza.marcarCasoDeUso("CU-141", resenaId.toString());
        return ResponseEntity.ok(resena(cu141.getObject()
                .responder(resenaId, idempotencyKey.toString(), cuerpo.getTexto(), sesionDeResenas.actual())));
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<SalidaDenuncia> denunciarResena(UUID resenaId, UUID idempotencyKey, EntradaDenuncia cuerpo) {
        Traza.marcarCasoDeUso("CU-141", resenaId.toString());
        var d = cu141.getObject()
                .denunciar(
                        resenaId,
                        idempotencyKey.toString(),
                        cuerpo.getMotivo().getValue(),
                        cuerpo.getDetalle(),
                        sesionDeResenas.actual());
        var salida = new SalidaDenuncia();
        salida.setDenunciaId(d.denunciaId());
        salida.setResenaId(d.resenaId());
        salida.setEstado(SalidaDenuncia.EstadoEnum.fromValue(d.estado()));
        return ResponseEntity.status(HttpStatus.CREATED).body(salida);
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<SalidaSugerencia> sugerirAlSocio(
            UUID socioId, UUID idempotencyKey, EntradaSugerencia cuerpo) {
        Traza.marcarCasoDeUso("CU-142", socioId.toString());
        var entrada = new CU142SugerirAlSocio.EntradaSugerencia(
                cuerpo.getTipo().getValue(), cuerpo.getEstrellas(), cuerpo.getTexto());
        var vista = cu142.getObject().sugerir(socioId, idempotencyKey.toString(), entrada, sesionDeResenas.actual());
        return ResponseEntity.status(HttpStatus.CREATED).body(sugerencia(vista));
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<PaginaDeSugerencias> listarSugerenciasDelSocio(UUID socioId, Integer limite, String cursor) {
        return ResponseEntity.ok(
                paginaDeSugerencias(cu142.getObject().delSocio(socioId, limite, cursor, sesionDeResenas.actual())));
    }

    /**
     * 1.4.0 (R0 #613, hallazgo 9): marcar como leidas sale del GET a un POST idempotente por estado. Sin
     * {@code Idempotency-Key}: no crea filas y repetirlo responde {@code marcadas = 0}.
     */
    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<SalidaSugerenciasLeidas> marcarSugerenciasLeidas(
            UUID socioId, EntradaSugerenciasLeidas cuerpo) {
        Traza.marcarCasoDeUso("CU-142", socioId.toString());
        int marcadas = cu142.getObject()
                .marcarLeidas(socioId, List.copyOf(cuerpo.getSugerenciaIds()), sesionDeResenas.actual());
        var salida = new SalidaSugerenciasLeidas();
        salida.setMarcadas(marcadas);
        return ResponseEntity.ok(salida);
    }

    @Override
    @Permiso("PARTICIPANTE")
    public ResponseEntity<PaginaDeSugerencias> listarMisSugerencias(Integer limite, String cursor) {
        return ResponseEntity.ok(paginaDeSugerencias(cu142.getObject().mias(limite, cursor, sesionDeResenas.actual())));
    }

    // ------------------------------------------------------------------ desenlaces que no son 422

    @ExceptionHandler(NoEncontrado.class)
    ResponseEntity<ErrorApi> noEncontrado(NoEncontrado e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(ErrorApi.de("AP-VAL-05", "No existe o no esta disponible.", Traza.actual()));
    }

    @ExceptionHandler(Conflicto.class)
    ResponseEntity<ErrorApi> conflicto(Conflicto e) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ErrorApi.de(e.codigo().valor(), e.getMessage(), Traza.actual()));
    }

    @ExceptionHandler(CursorInvalido.class)
    ResponseEntity<ErrorApi> cursorInvalido(CursorInvalido e) {
        return ResponseEntity.badRequest()
                .body(ErrorApi.de("AP-CU140-05", "Ese cursor no corresponde a esta lista.", Traza.actual()));
    }

    // ------------------------------------------------------------------ traduccion al contrato

    private static MiCompra miCompra(CompraPropia c) {
        var socio = new AliadoDelCatalogo();
        socio.setSocioId(c.socioId());
        socio.setNombre(c.nombreDelSocio());
        socio.setLogoUrl(c.logoDelSocio().orElse(null));
        var monto = new PrecioDelCatalogo();
        monto.setMonto(c.monto().setScale(2, RoundingMode.UNNECESSARY).toPlainString());
        monto.setMoneda(PrecioDelCatalogo.MonedaEnum.fromValue(c.moneda()));
        var m = new MiCompra();
        m.setCompraId(c.compraId());
        m.setPublicacionId(c.publicacionId());
        m.setSocio(socio);
        m.setTitulo(c.titulo());
        m.setImagenUrl(c.imagenUrl().orElse(null));
        m.setMonto(monto);
        m.setEstado(MiCompra.EstadoEnum.fromValue(c.estado()));
        m.setCreadaEn(c.creadaEn());
        m.setPuedeCalificar(c.puedeCalificar());
        m.setResenaId(c.resenaId().orElse(null));
        m.setVenceEn(c.venceEn().orElse(null));
        m.setEntregadaEn(c.entregadaEn().orElse(null));
        m.setPuedeRetirar(c.puedeRetirar());
        m.setPagoRevertidoEn(c.pagoRevertidoEn().orElse(null));
        m.setCategoriaCodigo(c.categoriaCodigo().orElse(null));
        m.setSucursal(c.sucursal().map(MapeoDeSucursales::sucursal).orElse(null));
        m.setReclamo(c.reclamo().map(MapeoDelReclamoDeCompra::reclamo).orElse(null));
        return m;
    }

    private static PaginaDeResenas paginaDeResenas(ResenasConResumen r) {
        var resumen = new CalificacionDetallada();
        resumen.setPromedio(r.resumen().promedio().orElse(null));
        resumen.setCantidad(Math.toIntExact(r.resumen().cantidad()));
        var distribucion = new CalificacionDetalladaDistribucion();
        distribucion.set1(Math.toIntExact(r.resumen().uno()));
        distribucion.set2(Math.toIntExact(r.resumen().dos()));
        distribucion.set3(Math.toIntExact(r.resumen().tres()));
        distribucion.set4(Math.toIntExact(r.resumen().cuatro()));
        distribucion.set5(Math.toIntExact(r.resumen().cinco()));
        resumen.setDistribucion(distribucion);
        var salida = new PaginaDeResenas();
        salida.setItems(r.pagina().items().stream()
                .map(RutasDeResenasYSugerencias::resena)
                .toList());
        salida.setResumen(resumen);
        salida.setProximoCursor(r.pagina().proximoCursor().orElse(null));
        return salida;
    }

    static ResenaPublica resena(ResenaVista v) {
        var r = new ResenaPublica();
        r.setResenaId(v.resenaId());
        r.setPublicacionId(v.publicacionId());
        r.setSocioId(v.socioId());
        r.setAutor(v.autor());
        r.setEstrellasProducto(v.estrellasProducto());
        r.setEstrellasSocio(v.estrellasSocio());
        r.setTexto(v.texto().orElse(null));
        r.setTextoFiltrado(v.textoFiltrado());
        r.setEstado(ResenaPublica.EstadoEnum.fromValue(v.estado()));
        r.setRespuestaSocio(v.respuestaSocio().orElse(null));
        r.setRespondidaEn(v.respondidaEn().orElse(null));
        r.setCreadaEn(v.creadaEn());
        return r;
    }

    private static PaginaDeSugerencias paginaDeSugerencias(Pagina<SugerenciaVista> p) {
        var salida = new PaginaDeSugerencias();
        salida.setItems(
                p.items().stream().map(RutasDeResenasYSugerencias::sugerencia).toList());
        salida.setProximoCursor(p.proximoCursor().orElse(null));
        return salida;
    }

    static SalidaSugerencia sugerencia(SugerenciaVista v) {
        var s = new SalidaSugerencia();
        s.setSugerenciaId(v.sugerenciaId());
        s.setSocioId(v.socioId());
        s.setAutor(v.autor());
        s.setTipo(SalidaSugerencia.TipoEnum.fromValue(v.tipo()));
        s.setEstrellas(v.estrellas());
        s.setTexto(v.texto());
        s.setTextoFiltrado(v.textoFiltrado());
        s.setEstado(SalidaSugerencia.EstadoEnum.fromValue(v.estado()));
        s.setCreadaEn(v.creadaEn());
        return s;
    }
}

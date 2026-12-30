package bo.aportaya.identidad.web;

import bo.aportaya.identidad.aplicacion.CU134ConsultarParticipante;
import bo.aportaya.identidad.web.generado.modelo.DatoRevelado;
import bo.aportaya.identidad.web.generado.modelo.EntradaBusquedaParticipantes;
import bo.aportaya.identidad.web.generado.modelo.EntradaJustificacionDeLectura;
import bo.aportaya.identidad.web.generado.modelo.EntradaRevelacion;
import bo.aportaya.identidad.web.generado.modelo.FichaDeParticipante;
import bo.aportaya.identidad.web.generado.modelo.PaginaDeParticipantes;
import bo.aportaya.identidad.web.generado.modelo.ParticipanteResumen;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.web.errores.LimiteDeUsoExcedido;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.PermitidoEnRestriccion;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.ResponseEntity;

/**
 * CU-134 · traduce y delega, sin logica. El permiso de cada operacion lo fija el contrato aprobado
 * (D-5); descargo y apelacion los presenta el titular, que no necesita permiso de operador, y lo
 * verifica el organismo. La IP viaja solo al rastro de lectura (R-SEG-02), nunca a un log.
 *
 * <p>Vive bajo {@code /identidad}, asi que es parte de {@link IdentidadApi}: la atiende
 * {@link IdentidadController}, el unico controlador concreto de esa interfaz (dos beans que la
 * implementaran registrarian las mismas rutas dos veces).
 *
 * <p>D-6: consultar el expediente, el descargo y la apelacion son de la lista cerrada que una cuenta suspendida
 * alcanza con su sesion restringida ({@link PermitidoEnRestriccion}).
 */
abstract class RutasDeParticipantes extends RutasDeMiMedida {

    private final CU134ConsultarParticipante consulta;
    private final SesionDeLaPeticion sesion;
    private final HttpServletRequest peticion;

    protected RutasDeParticipantes(
            CU134ConsultarParticipante consulta, SesionDeLaPeticion sesion, HttpServletRequest peticion) {
        super(consulta, sesion);
        this.consulta = consulta;
        this.sesion = sesion;
        this.peticion = peticion;
    }

    @Override
    @Permiso("PARTICIPANTES_LEER")
    public ResponseEntity<PaginaDeParticipantes> buscarParticipantes(EntradaBusquedaParticipantes e) {
        ContextoSesion ctx = sesion.actual();
        var busqueda = new CU134ConsultarParticipante.Busqueda(
                Optional.ofNullable(e.getCodigoPublico()),
                Optional.ofNullable(e.getTelefonoE164()),
                Optional.ofNullable(e.getEstado()).map(Object::toString),
                e.getJustificacion(),
                e.getTicketSoporteId(),
                Optional.ofNullable(e.getAntesDe()),
                Optional.ofNullable(e.getAntesDeId()),
                e.getLimite() == null ? 20 : e.getLimite());
        List<CU134ConsultarParticipante.Resumen> filas;
        try {
            filas = consulta.buscar(busqueda, ip(), ctx);
        } catch (LimiteDeUsoExcedido frenada) {
            consulta.registrarFrenada(busqueda, ip(), ctx);
            throw frenada;
        }
        return ResponseEntity.ok(new PaginaDeParticipantes()
                .filas(filas.stream()
                        .map(r -> new ParticipanteResumen()
                                .usuarioId(r.fila().usuarioId())
                                .codigoPublico(r.fila().codigoPublico())
                                .nombreAbreviado(r.nombreAbreviado())
                                .estado(r.fila().estado())
                                .nivelKyc(r.fila().nivelKyc())
                                .fechaRegistro(r.fila().fechaRegistro())
                                .tieneRestriccion(r.fila().tieneRestriccion())
                                .tieneBloqueo(r.fila().tieneBloqueo())
                                .tieneMedidaEnCurso(r.fila().tieneMedidaEnCurso()))
                        .toList()));
    }

    @Override
    @Permiso("PARTICIPANTES_LEER")
    public ResponseEntity<FichaDeParticipante> abrirFichaDeParticipante(
            UUID usuarioId, EntradaJustificacionDeLectura e) {
        ContextoSesion ctx = sesion.actual();
        return consulta.ficha(usuarioId, e.getJustificacion(), e.getTicketSoporteId(), ip(), ctx)
                .map(f -> ResponseEntity.ok(new FichaDeParticipante()
                        .usuarioId(f.resumen().usuarioId())
                        .codigoPublico(f.resumen().codigoPublico())
                        .nombreCompleto(f.nombreCompleto())
                        .estado(f.resumen().estado())
                        .nivelKyc(f.resumen().nivelKyc())
                        .fechaRegistro(f.resumen().fechaRegistro())
                        .ultimoAcceso(f.ultimoAcceso())
                        .telefonoEnmascarado(f.telefonoEnmascarado())
                        .correoEnmascarado(f.correoEnmascarado())
                        .medidas(f.medidas().stream()
                                .map(m -> LoQueVeElPersonal.segun(
                                        TraductorDeMedida.resumen(m, f.resumen().estado()),
                                        ctx.usuarioId(),
                                        sesion.permisos()))
                                .toList())))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @Override
    @Permiso("DATOS_SENSIBLES_LEER")
    public ResponseEntity<DatoRevelado> revelarDatoDeParticipante(UUID usuarioId, EntradaRevelacion e) {
        ContextoSesion ctx = sesion.actual();
        String campo = e.getCampo().getValue();
        return consulta.revelar(usuarioId, campo, e.getJustificacion(), e.getEvidenciaMfa(), ip(), ctx)
                .map(dato -> ResponseEntity.ok(new DatoRevelado()
                        .campo(DatoRevelado.CampoEnum.fromValue(campo))
                        .valor(dato.valor())
                        .venceEn(dato.venceEn())
                        .vigenciaSegundos((int) CU134ConsultarParticipante.VIGENCIA_DE_LA_REVELACION.toSeconds())))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    private String ip() {
        return peticion.getRemoteAddr();
    }
}

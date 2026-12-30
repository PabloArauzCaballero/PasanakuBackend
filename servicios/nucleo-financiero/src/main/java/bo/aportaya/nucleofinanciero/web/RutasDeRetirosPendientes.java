package bo.aportaya.nucleofinanciero.web;

import bo.aportaya.nucleofinanciero.aplicacion.ConsultarRetirosPendientes;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarRetirosPendientes.Espera;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarTitularDeRetiro;
import bo.aportaya.nucleofinanciero.aplicacion.LiberarRetiros;
import bo.aportaya.nucleofinanciero.web.generado.modelo.EntradaLiberacionDeRetiros;
import bo.aportaya.nucleofinanciero.web.generado.modelo.PaginaDeRetirosPendientes;
import bo.aportaya.nucleofinanciero.web.generado.modelo.RetiroPendiente;
import bo.aportaya.nucleofinanciero.web.generado.modelo.SalidaLiberacionDeRetiros;
import bo.aportaya.nucleofinanciero.web.generado.modelo.TitularDeRetiroPendiente;
import bo.aportaya.plataforma.web.seguridad.CuatroOjos;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import jakarta.servlet.http.HttpServletRequest;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

/** CU-11 / CU-149 · los retiros que esperan, para Tesoreria. Por setter, como el libro de asientos. */
abstract class RutasDeRetirosPendientes extends RutasDePermisosDeDevolucion {

    private SesionDeLaPeticion sesionDePendientes;
    private ObjectProvider<ConsultarRetirosPendientes> pendientes;
    private ObjectProvider<LiberarRetiros> liberaciones;
    private CuatroOjos firma;
    private ObjectProvider<ConsultarTitularDeRetiro> titulares;
    private HttpServletRequest peticionDeTitular;

    @Autowired
    void conRetirosPendientes(
            SesionDeLaPeticion sesion,
            ObjectProvider<ConsultarRetirosPendientes> pendientes,
            ObjectProvider<LiberarRetiros> liberaciones,
            CuatroOjos firma,
            ObjectProvider<ConsultarTitularDeRetiro> titulares,
            HttpServletRequest peticion) {
        this.titulares = titulares;
        this.peticionDeTitular = peticion;
        this.liberaciones = liberaciones;
        this.firma = firma;
        this.sesionDePendientes = sesion;
        this.pendientes = pendientes;
    }

    @Override
    @Permiso("AUDITORIA_LEER")
    public ResponseEntity<PaginaDeRetirosPendientes> listarRetirosPendientes(
            Integer limite, OffsetDateTime despuesDe, UUID despuesDeId) {
        Traza.marcarCasoDeUso("CU-11", "pendientes");
        var pagina = pendientes
                .getObject()
                .listar(
                        limite == null ? 25 : limite,
                        Optional.ofNullable(despuesDe),
                        Optional.ofNullable(despuesDeId),
                        sesionDePendientes.actual());
        var salida = new PaginaDeRetirosPendientes();
        salida.setItems(
                pagina.items().stream().map(RutasDeRetirosPendientes::pendiente).toList());
        pagina.ultimo().ifPresent(u -> {
            salida.setProximoDespuesDe(u.solicitadoEn());
            salida.setProximoDespuesDeId(u.ordenId());
        });
        return ResponseEntity.ok(salida);
    }

    @Override
    @Permiso("TESORERIA_OPERAR")
    public ResponseEntity<TitularDeRetiroPendiente> consultarTitularDeRetiroPendiente(UUID ordenId) {
        Traza.marcarCasoDeUso("CU-149", "titular");
        var salida = new TitularDeRetiroPendiente();
        salida.setOrdenId(ordenId);
        var titular =
                titulares.getObject().ver(ordenId, peticionDeTitular.getRemoteAddr(), sesionDePendientes.actual());
        salida.setTitular(titular.nombre());
        salida.setSocioId(titular.negocio());
        return ResponseEntity.ok(salida);
    }

    @Override
    @Permiso("TESORERIA_OPERAR")
    public ResponseEntity<SalidaLiberacionDeRetiros> proponerLiberacionDeRetiros(
            UUID idempotencyKey, EntradaLiberacionDeRetiros cuerpo) {
        Traza.marcarCasoDeUso("CU-149", "liberacion");
        firma.actor();
        return firmados(liberaciones
                .getObject()
                .proponer(
                        cuerpo.getOrdenIds(),
                        Boolean.TRUE.equals(cuerpo.getDeclaroNoTenerParte()),
                        sesionDePendientes.actual()));
    }

    @Override
    @Permiso("TESORERIA_OPERAR")
    public ResponseEntity<SalidaLiberacionDeRetiros> autorizarLiberacionDeRetiros(
            UUID idempotencyKey, EntradaLiberacionDeRetiros cuerpo) {
        Traza.marcarCasoDeUso("CU-149", "liberacion");
        firma.actor();
        return firmados(liberaciones
                .getObject()
                .autorizar(
                        cuerpo.getOrdenIds(),
                        Boolean.TRUE.equals(cuerpo.getDeclaroNoTenerParte()),
                        sesionDePendientes.actual()));
    }

    private static ResponseEntity<SalidaLiberacionDeRetiros> firmados(int cuantos) {
        var salida = new SalidaLiberacionDeRetiros();
        salida.setFirmados(cuantos);
        return ResponseEntity.ok(salida);
    }

    private static RetiroPendiente pendiente(Espera e) {
        var r = e.retiro();
        var salida = new RetiroPendiente();
        salida.setOrdenId(r.ordenId());
        salida.setDe(r.deNegocio() ? RetiroPendiente.DeEnum.NEGOCIO : RetiroPendiente.DeEnum.PERSONA);
        salida.setEstado(RetiroPendiente.EstadoEnum.fromValue(r.estado()));
        salida.setNeto(MapeoDeBilletera.dinero(r.neto()));
        salida.setSolicitadoEn(r.solicitadoEn());
        salida.setHorasEsperando(e.horas());
        salida.setLiberacion(
                RetiroPendiente.LiberacionEnum.fromValue(e.liberacion().name()));
        r.noAntesDe().ifPresent(salida::setNoAntesDe);
        salida.setPropuestaPropia(e.propuestaPropia());
        return salida;
    }
}

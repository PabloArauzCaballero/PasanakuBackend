package bo.aportaya.nucleofinanciero.web;

import bo.aportaya.nucleofinanciero.aplicacion.BandejaDeRetiros;
import bo.aportaya.nucleofinanciero.web.generado.BilleteraApi;
import bo.aportaya.nucleofinanciero.web.generado.modelo.ItemRetiro;
import bo.aportaya.nucleofinanciero.web.generado.modelo.PaginaRetiros;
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

/** CU-11 · la bandeja de retiros para operacion. Solo lectura; aparte de {@link BilleteraController} por el limite de largo. */
abstract class RutasDeRetirosDeOperacion extends RutasDeRecargasDeLaBilletera implements BilleteraApi {

    private SesionDeLaPeticion sesionDeRetiros;
    private HttpServletRequest peticionDeRetiros;
    private ObjectProvider<BandejaDeRetiros> bandejaDeRetiros;

    /** Por {@link ObjectProvider}: los cortes web que no usan esta ruta no declaran su doble (como en las compras). */
    @Autowired
    void conBandejaDeRetiros(
            SesionDeLaPeticion sesion, HttpServletRequest peticion, ObjectProvider<BandejaDeRetiros> bandeja) {
        this.sesionDeRetiros = sesion;
        this.peticionDeRetiros = peticion;
        this.bandejaDeRetiros = bandeja;
    }

    @Override
    @Permiso("RETIRO_VER")
    public ResponseEntity<PaginaRetiros> listarRetiros(
            Integer limite,
            String estado,
            OffsetDateTime pedidoAntesDe,
            OffsetDateTime despuesDeFecha,
            UUID despuesDeId) {
        Traza.marcarCasoDeUso("CU-11", "bandeja");
        var pagina = bandejaDeRetiros
                .getObject()
                .listar(
                        new BandejaDeRetiros.Pedido(
                                Optional.ofNullable(estado),
                                Optional.ofNullable(pedidoAntesDe),
                                Optional.ofNullable(despuesDeFecha),
                                Optional.ofNullable(despuesDeId),
                                limite),
                        sesionDeRetiros.actual(),
                        peticionDeRetiros.getRemoteAddr());
        var respuesta = new PaginaRetiros();
        respuesta.setItems(
                pagina.items().stream().map(RutasDeRetirosDeOperacion::item).toList());
        respuesta.setTrabados(pagina.trabados());
        respuesta.setProximoFecha(pagina.proximoFecha().orElse(null));
        respuesta.setProximoId(pagina.proximoId().orElse(null));
        return ResponseEntity.ok(respuesta);
    }

    private static ItemRetiro item(BandejaDeRetiros.Fila fila) {
        var item = new ItemRetiro();
        item.setOrdenRetiroId(fila.id());
        item.setCuentaBilleteraId(fila.cuentaId());
        item.setEstado(ItemRetiro.EstadoEnum.fromValue(fila.estado()));
        item.setSolicitado(MapeoDeBilletera.dinero(fila.solicitado()));
        item.setCosto(MapeoDeBilletera.dinero(fila.costo()));
        item.setNeto(MapeoDeBilletera.dinero(fila.neto()));
        fila.alerta().ifPresent(item::setAlerta);
        item.setSolicitadaEn(fila.solicitadaEn());
        fila.pagadaEn().ifPresent(item::setPagadaEn);
        item.setTrabado(fila.trabado());
        return item;
    }
}

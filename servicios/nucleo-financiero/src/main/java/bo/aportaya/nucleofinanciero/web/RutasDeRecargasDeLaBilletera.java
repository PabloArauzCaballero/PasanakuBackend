package bo.aportaya.nucleofinanciero.web;

import bo.aportaya.nucleofinanciero.aplicacion.BandejaDeRecargas;
import bo.aportaya.nucleofinanciero.aplicacion.BandejaDeRecargas.Fila;
import bo.aportaya.nucleofinanciero.aplicacion.ConsultarRecarga;
import bo.aportaya.nucleofinanciero.web.generado.BilleteraApi;
import bo.aportaya.nucleofinanciero.web.generado.modelo.AsientoDeRecarga;
import bo.aportaya.nucleofinanciero.web.generado.modelo.CobroQrRecarga;
import bo.aportaya.nucleofinanciero.web.generado.modelo.CobroRecibidoDeRecarga;
import bo.aportaya.nucleofinanciero.web.generado.modelo.DiscrepanciaDeRecarga;
import bo.aportaya.nucleofinanciero.web.generado.modelo.ItemRecarga;
import bo.aportaya.nucleofinanciero.web.generado.modelo.LineaDeAsientoDeRecarga;
import bo.aportaya.nucleofinanciero.web.generado.modelo.PaginaRecargas;
import bo.aportaya.nucleofinanciero.web.generado.modelo.SalidaRecarga;
import bo.aportaya.nucleofinanciero.web.generado.modelo.VistaDeRecargaOperada;
import bo.aportaya.plataforma.web.seguridad.Permiso;
import bo.aportaya.plataforma.web.seguridad.SesionDeLaPeticion;
import bo.aportaya.plataforma.web.traza.Traza;
import jakarta.servlet.http.HttpServletRequest;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;

/**
 * CU-10 · leer las ordenes de recarga: la propia por id (H4.S1.M2) y, para operacion, la bandeja y la ficha (H4.S2.M1).
 * Aparte de {@link BilleteraController}, que ya esta al limite de largo del barrido (300 lineas).
 *
 * <p>Las dos lecturas de operacion exigen {@code RECARGA_VER}; la propia, {@code BILLETERA_VER} y ser el titular.
 */
abstract class RutasDeRecargasDeLaBilletera extends RutasDelMercadoDeLaBilletera implements BilleteraApi {

    private SesionDeLaPeticion sesionDeRecargas;
    private HttpServletRequest peticionDeRecargas;
    private ConsultarRecarga consultaDeRecarga;
    private BandejaDeRecargas bandejaDeRecargas;

    /** Por setter: el constructor de {@link BilleteraController} no cambia y Spring lo inyecta antes de atender. */
    @Autowired
    void conRecargas(
            SesionDeLaPeticion sesion,
            HttpServletRequest peticion,
            ConsultarRecarga consulta,
            BandejaDeRecargas bandeja) {
        this.sesionDeRecargas = sesion;
        this.peticionDeRecargas = peticion;
        this.consultaDeRecarga = consulta;
        this.bandejaDeRecargas = bandeja;
    }

    @Override
    @Permiso("RECARGA_VER")
    public ResponseEntity<PaginaRecargas> listarRecargas(
            Integer limite, String estado, OffsetDateTime despuesDeFecha, UUID despuesDeId) {
        Traza.marcarCasoDeUso("CU-10", "bandeja");
        var pagina = bandejaDeRecargas.listar(
                Optional.ofNullable(estado),
                Optional.ofNullable(despuesDeFecha),
                Optional.ofNullable(despuesDeId),
                limite,
                sesionDeRecargas.actual(),
                peticionDeRecargas.getRemoteAddr());
        var respuesta = new PaginaRecargas();
        respuesta.setItems(
                pagina.items().stream().map(RutasDeRecargasDeLaBilletera::item).toList());
        respuesta.setProximoFecha(pagina.proximoFecha().orElse(null));
        respuesta.setProximoId(pagina.proximoId().orElse(null));
        return ResponseEntity.ok(respuesta);
    }

    /** La IP va al rastro de la lectura (regla 90.2.7). */
    @Override
    @Permiso("RECARGA_VER")
    public ResponseEntity<VistaDeRecargaOperada> verRecargaParaOperacion(UUID ordenId) {
        Traza.marcarCasoDeUso("CU-10", ordenId.toString());
        var vista = bandejaDeRecargas.ficha(ordenId, peticionDeRecargas.getRemoteAddr(), sesionDeRecargas.actual());
        var respuesta = new VistaDeRecargaOperada();
        respuesta.setOrden(item(vista.orden()));
        respuesta.setAsientoContableId(vista.asientoId().orElse(null));
        if (vista.asientoId().isPresent()) {
            var asiento = new AsientoDeRecarga();
            asiento.setLineas(vista.lineas().stream()
                    .map(l -> {
                        var linea = new LineaDeAsientoDeRecarga();
                        linea.setCuenta(l.cuenta());
                        linea.setDebe(MapeoDeBilletera.dinero(l.debe()));
                        linea.setHaber(MapeoDeBilletera.dinero(l.haber()));
                        return linea;
                    })
                    .toList());
            respuesta.setAsiento(asiento);
        }
        respuesta.setDiscrepancias(vista.discrepancias().stream()
                .map(d -> {
                    var discrepancia = new DiscrepanciaDeRecarga();
                    discrepancia.setTipo(d.tipo());
                    discrepancia.setDetectadaEn(d.detectadaEn());
                    return discrepancia;
                })
                .toList());
        return ResponseEntity.ok(respuesta);
    }

    /** La orden propia: el QR solo viaja mientras esta PENDIENTE (lo decide el caso de uso). */
    @Override
    @Permiso("BILLETERA_VER")
    public ResponseEntity<SalidaRecarga> verRecarga(UUID ordenId) {
        Traza.marcarCasoDeUso("CU-10", ordenId.toString());
        var vista = consultaDeRecarga.ver(ordenId, sesionDeRecargas.actual());
        var respuesta = new SalidaRecarga();
        respuesta.setOrdenRecargaId(vista.ordenRecargaId());
        respuesta.setEstado(vista.estado());
        respuesta.setExpiraEn(vista.expiraEn());
        respuesta.setAcreditara(MapeoDeBilletera.dinero(vista.acreditara()));
        vista.qr().ifPresent(qr -> {
            var cobro = new CobroQrRecarga();
            cobro.setContenido(qr.contenido());
            cobro.setOrigen(CobroQrRecarga.OrigenEnum.fromValue(qr.origen()));
            respuesta.setCobroQr(cobro);
        });
        vista.cobro().ifPresent(c -> {
            var recibido = new CobroRecibidoDeRecarga();
            recibido.setEstado(
                    CobroRecibidoDeRecarga.EstadoEnum.fromValue(c.estado().name()));
            recibido.setMonto(MapeoDeBilletera.dinero(c.monto()));
            respuesta.setCobroRecibido(recibido);
        });
        return ResponseEntity.ok(respuesta);
    }

    private static ItemRecarga item(Fila fila) {
        var item = new ItemRecarga();
        item.setOrdenRecargaId(fila.id());
        item.setCuentaBilleteraId(fila.cuentaId());
        item.setEstado(fila.estado());
        item.setMedio(fila.medio());
        item.setBruto(MapeoDeBilletera.dinero(fila.bruto()));
        item.setAcreditara(MapeoDeBilletera.dinero(fila.acreditara()));
        item.setSolicitadaEn(fila.solicitadaEn());
        item.setExpiraEn(fila.expiraEn());
        item.setAcreditadaEn(fila.acreditadaEn().orElse(null));
        return item;
    }
}

package bo.aportaya.grupos.web;

import bo.aportaya.grupos.dominio.InvitacionVigente;
import bo.aportaya.grupos.web.generado.modelo.Dinero;
import bo.aportaya.grupos.web.generado.modelo.InvitacionPendiente;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.math.RoundingMode;

/** El puente entre el {@code Dinero} del contrato y el del dominio. */
final class MapeoDeGrupos {

    private MapeoDeGrupos() {}

    static bo.aportaya.plataforma.dominio.Dinero dinero(Dinero valor) {
        return bo.aportaya.plataforma.dominio.Dinero.de(
                new BigDecimal(valor.getMonto()),
                Moneda.valueOf(valor.getMoneda().getValue()));
    }

    static String importe(BigDecimal valor) {
        return valor.setScale(2, RoundingMode.HALF_EVEN).toPlainString();
    }

    /**
     * Un telefono enmascarado: los cuatro ultimos digitos y nada mas.
     *
     * <p>Va enmascarado hasta entre servicios. Un telefono en claro viajando por la red
     * interna queda en el log de cada salto del camino, y de ahi ya no se borra.
     */
    static String enmascarar(String telefono) {
        if (telefono == null || telefono.length() <= 4) {
            return "****";
        }
        return "*".repeat(telefono.length() - 4) + telefono.substring(telefono.length() - 4);
    }

    /** Una invitacion viva como la ve quien la puede anular: sin el celular completo ni el enlace. */
    static InvitacionPendiente pendiente(InvitacionVigente invitacion) {
        return new InvitacionPendiente(
                        invitacion.id(),
                        enmascarar(invitacion.telefono()),
                        InvitacionPendiente.CanalEnum.fromValue(invitacion.canal()),
                        invitacion.enviadaEn(),
                        invitacion.expiraEn())
                .nombreSugerido(invitacion.nombreSugerido());
    }

    /** El orden publicado del sorteo, que viaja como numeros de cupo. */
    static java.util.List<Integer> comoEnteros(java.util.List<String> crudos) {
        return crudos.stream()
                .map(String::trim)
                .filter(t -> t.matches("-?\\d+"))
                .map(Integer::valueOf)
                .toList();
    }

    /** El pedido de retiro de esa persona, con la clave que ampara el reintento. */
    static bo.aportaya.grupos.aplicacion.CU65Retirarse.EntradaRetiro pedidoDeRetiro(
            java.util.UUID participanteId,
            bo.aportaya.grupos.web.generado.modelo.EntradaRetiro cuerpo,
            java.util.UUID clave,
            bo.aportaya.grupos.dominio.puertos.HechosDeOtrosServicios.EstadoDePagos pagos,
            java.time.OffsetDateTime aportesLeidosEn) {
        return entradaDeRetiro(
                        participanteId,
                        cuerpo.getMotivo(),
                        java.util.Optional.ofNullable(cuerpo.getMontoQueVio()),
                        pagos,
                        aportesLeidosEn)
                .conClave(clave);
    }

    /**
     * El retiro, con la plata que ya puso y la que debe.
     *
     * <p>Los tres importes vienen de {@code aportes}, no de este esquema: quien se
     * retira se lleva lo suyo menos lo que debe, y ese calculo se hace con la verdad
     * del servicio que lleva los pagos.
     */
    static bo.aportaya.grupos.aplicacion.CU65Retirarse.EntradaRetiro entradaDeRetiro(
            java.util.UUID participanteId,
            String motivo,
            java.util.Optional<bo.aportaya.grupos.web.generado.modelo.Dinero> loQueVio,
            bo.aportaya.grupos.dominio.puertos.HechosDeOtrosServicios.EstadoDePagos pagos,
            java.time.OffsetDateTime aportesLeidosEn) {
        var moneda = bo.aportaya.plataforma.dominio.Moneda.valueOf(pagos.moneda());
        return new bo.aportaya.grupos.aplicacion.CU65Retirarse.EntradaRetiro(
                participanteId,
                motivo,
                aportesLeidosEn,
                bo.aportaya.plataforma.dominio.Dinero.de(pagos.totalAportado(), moneda),
                bo.aportaya.plataforma.dominio.Dinero.de(pagos.deudaVigente(), moneda),
                bo.aportaya.plataforma.dominio.Dinero.de(pagos.vencido(), moneda),
                bo.aportaya.plataforma.dominio.Dinero.de(pagos.porAportar(), moneda),
                pagos.pagoEnProceso(),
                loQueVio.map(d -> bo.aportaya.plataforma.dominio.Dinero.de(
                        d.getMonto(),
                        bo.aportaya.plataforma.dominio.Moneda.valueOf(
                                d.getMoneda().getValue()))));
    }

    static org.springframework.http.ResponseEntity<bo.aportaya.grupos.web.generado.modelo.SalidaRetiro> retirado(
            java.util.UUID solicitudId, String posicion) {
        var respuesta = new bo.aportaya.grupos.web.generado.modelo.SalidaRetiro();
        respuesta.setSolicitudId(solicitudId);
        respuesta.setPosicion(bo.aportaya.grupos.web.generado.modelo.SalidaRetiro.PosicionEnum.fromValue(posicion));
        return org.springframework.http.ResponseEntity.status(org.springframework.http.HttpStatus.CREATED)
                .body(respuesta);
    }

    /** Lee el campo deprecado solo para rechazarlo si nombra a otro; se borra con el campo (2027-02-28). */
    @SuppressWarnings("deprecation")
    static boolean otroTitularEnElCuerpo(
            bo.aportaya.grupos.web.generado.modelo.EntradaRetiro cuerpo, java.util.UUID participanteId) {
        return cuerpo.getParticipanteId() != null && !cuerpo.getParticipanteId().equals(participanteId);
    }

    /** El plazo habil, con los dias que salteo y por que los salteo. */
    static bo.aportaya.grupos.web.generado.modelo.SalidaPlazoHabil plazo(
            bo.aportaya.grupos.aplicacion.CU59CalcularPlazo.SalidaPlazo salida) {
        var respuesta = new bo.aportaya.grupos.web.generado.modelo.SalidaPlazoHabil();
        respuesta.setFechaLimite(salida.fechaLimite());
        respuesta.setDiasSalteados(salida.diasSalteados().stream()
                .map(d -> {
                    var salteado = new bo.aportaya.grupos.web.generado.modelo.DiaSalteado();
                    salteado.setFecha(d.fecha());
                    salteado.setDescripcion(d.descripcion());
                    return salteado;
                })
                .toList());
        return respuesta;
    }

    /** Las tres fechas y los dias que no contaron, tal cual las calculo el dominio. */
    static bo.aportaya.grupos.web.generado.modelo.SalidaVencimientoLocal vencimiento(
            bo.aportaya.grupos.aplicacion.CU59CalcularPlazo.SalidaVencimiento salida) {
        var respuesta = new bo.aportaya.grupos.web.generado.modelo.SalidaVencimientoLocal();
        respuesta.setInstanteUtc(salida.instanteUtc().atOffset(java.time.ZoneOffset.UTC));
        respuesta.setZonaHoraria(salida.zonaHoraria());
        respuesta.setFechaEnUtc(salida.fechaEnUtc());
        respuesta.setFechaContractual(salida.fechaContractual());
        respuesta.setFechaDeLiquidacion(salida.fechaDeLiquidacion());
        respuesta.setCorridaPorNoHabil(salida.corridaPorNoHabil());
        respuesta.setDiasSalteados(salida.diasSalteados().stream()
                .map(d -> {
                    var salteado = new bo.aportaya.grupos.web.generado.modelo.DiaSalteado();
                    salteado.setFecha(d.fecha());
                    salteado.setDescripcion(d.descripcion());
                    return salteado;
                })
                .toList());
        return respuesta;
    }
}

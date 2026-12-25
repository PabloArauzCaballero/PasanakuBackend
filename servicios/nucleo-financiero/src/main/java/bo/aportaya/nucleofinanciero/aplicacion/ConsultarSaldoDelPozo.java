package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.puertos.CuentasLogicas;
import bo.aportaya.nucleofinanciero.infraestructura.SaldoDelPozoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * H3.S1.M5 · el saldo del pozo de un grupo, leido del MAYOR (regla 91.1.5).
 *
 * <p>Lo pide {@code aportes} con la identidad {@code SERVICIO_APORTES} para que el «confirmado» que le informa a
 * {@code entregas} no dependa de {@code monto_pagado}: dos fuentes para el mismo numero terminan discrepando. La ruta lo
 * exige con {@code @Permiso} y esta clase lo vuelve a exigir por el rol del contexto (AP-CU132-01). El saldo es el de la
 * cuenta logica {@code SALDO_GRUPOS} (la que acreditan los aportes cobrados) en la moneda pedida; sin codigo en el plan
 * para esa moneda se rechaza (AP-CU24-02): no se inventa una cuenta.
 */
@Service
public class ConsultarSaldoDelPozo {

    static final String SERVICIO_APORTES = "SERVICIO_APORTES";

    private final Datos datos;
    private final SaldoDelPozoRepositorio saldos;
    private final CuentasLogicas logicas;

    public ConsultarSaldoDelPozo(Datos datos, SaldoDelPozoRepositorio saldos, CuentasLogicas logicas) {
        this.datos = datos;
        this.saldos = saldos;
        this.logicas = logicas;
    }

    @Transactional(readOnly = true)
    public Dinero de(UUID grupoId, Moneda moneda, ContextoSesion ctx) {
        ReglasDeEjecucion.exigirServicio(ctx, SERVICIO_APORTES, CodigoError.de(132, 1));
        String codigo = logicas.codigoDe(ConsumoDeAportes.SALDO_GRUPOS, moneda)
                .orElseThrow(() -> new ErrorDeNegocio(
                        CodigoError.de(24, 2),
                        "La cuenta logica «%s» no tiene codigo en el plan de cuentas para %s."
                                .formatted(ConsumoDeAportes.SALDO_GRUPOS, moneda),
                        Map.of("moneda", moneda.name())));
        return datos.conContexto(
                ctx, dsl -> Dinero.de(saldos.saldoAcreedor(dsl, grupoId, codigo, moneda.name()), moneda));
    }
}

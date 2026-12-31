package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.puertos.CuentasLogicas;
import bo.aportaya.nucleofinanciero.infraestructura.MasaDelGrupoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * El saldo del fondo de UN grupo, sumado desde el mayor (regla 91.1.5): el fondo menos lo que le deben, o sea la plata que
 * el fondo tiene de verdad despues de cubrir. Si falta el codigo de alguna de las cuentas se rechaza (AP-CU24-02): con una
 * de menos el saldo saldria mal. Solo la identidad {@code SERVICIO_GARANTIA}.
 */
@Service
public class ConsultarSaldoDelFondo {

    /** El fondo (aportes y coberturas), los recargos que entran a el y la cuenta por cobrar al moroso. */
    static final List<String> CUENTAS_LOGICAS =
            List.of("FONDO_DEL_GRUPO", "FONDO_DE_GARANTIA", "CUENTA_POR_COBRAR_AL_MOROSO");

    private final Datos datos;
    private final MasaDelGrupoRepositorio masas;
    private final CuentasLogicas cuentas;

    public ConsultarSaldoDelFondo(Datos datos, MasaDelGrupoRepositorio masas, CuentasLogicas cuentas) {
        this.datos = datos;
        this.masas = masas;
        this.cuentas = cuentas;
    }

    @Transactional(readOnly = true)
    public Dinero de(UUID grupoId, Moneda moneda, ContextoSesion ctx) {
        ReglasDeEjecucion.exigirServicio(ctx, ConsultarMasaDelGrupo.SERVICIO_GARANTIA, CodigoError.de(67, 23));
        var codigos = new LinkedHashSet<String>();
        for (String logica : CUENTAS_LOGICAS) {
            codigos.add(cuentas.codigoDe(logica, moneda)
                    .orElseThrow(() -> new ErrorDeNegocio(
                            CodigoError.de(24, 2),
                            "La cuenta logica «%s» no tiene codigo en el plan de cuentas para %s."
                                    .formatted(logica, moneda),
                            Map.of("cuentaLogica", logica, "moneda", moneda.name()))));
        }
        return datos.conContexto(
                ctx, dsl -> Dinero.de(masas.masa(dsl, grupoId, moneda.name(), List.copyOf(codigos)), moneda));
    }

    /** La moneda que llega por la ruta; una desconocida es un pedido invalido, no un 500. */
    public static Moneda pedida(String moneda) {
        try {
            return Moneda.valueOf(moneda);
        } catch (IllegalArgumentException desconocida) {
            throw new ErrorDeNegocio(CodigoError.de(132, 4), "La moneda pedida no es BOB ni USD.");
        }
    }
}

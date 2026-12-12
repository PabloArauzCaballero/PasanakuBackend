package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.dominio.puertos.CuentasLogicas;
import bo.aportaya.nucleofinanciero.infraestructura.MasaDelGrupoRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Moneda;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * La masa disponible de un grupo, sumada del mayor (CU-67 de {@code garantia}, dec8, decision de Pablo 2026-12-10):
 * nunca el saldo de la billetera (regla 91.1.5). Cuentas: las logicas {@code SALDO_GRUPOS} (donde se acreditan los
 * aportes cobrados) y {@code POZO_GRUPO} (donde se asienta lo desembolsado); AMBAS tienen que estar mapeadas a un codigo
 * del plan para esa moneda, porque con una sola la masa quedaria sobreestimada o subestimada. Una moneda sin mapeo no se
 * informa: inventar una cuenta es afirmar como hecho contable lo que es una pregunta abierta (A5, regla 97.5.4).
 *
 * <p>Solo la identidad de servicio {@code SERVICIO_GARANTIA} (o el propio backend).
 */
@Service
public class ConsultarMasaDelGrupo {

    static final String SERVICIO_GARANTIA = "SERVICIO_GARANTIA";
    static final List<String> CUENTAS_LOGICAS = List.of("SALDO_GRUPOS", "POZO_GRUPO");

    private final Datos datos;
    private final MasaDelGrupoRepositorio masas;
    private final CuentasLogicas cuentas;

    public ConsultarMasaDelGrupo(Datos datos, MasaDelGrupoRepositorio masas, CuentasLogicas cuentas) {
        this.datos = datos;
        this.masas = masas;
        this.cuentas = cuentas;
    }

    @Transactional(readOnly = true)
    public List<PorMoneda> de(UUID grupoId, ContextoSesion ctx) {
        ReglasDeEjecucion.exigirServicio(ctx, SERVICIO_GARANTIA, CodigoError.de(67, 23));
        var salida = new ArrayList<PorMoneda>();
        for (Moneda moneda : Moneda.values()) {
            var codigos = new ArrayList<String>();
            for (String logica : CUENTAS_LOGICAS) {
                cuentas.codigoDe(logica, moneda).ifPresent(codigos::add);
            }
            if (codigos.size() != CUENTAS_LOGICAS.size()) {
                continue; // sin mapeo definitivo de las dos cuentas no hay masa que afirmar
            }
            salida.add(new PorMoneda(
                    moneda.name(), datos.conContexto(ctx, dsl -> masas.masa(dsl, grupoId, moneda.name(), codigos))));
        }
        return List.copyOf(salida);
    }

    public record PorMoneda(String moneda, BigDecimal masa) {}
}

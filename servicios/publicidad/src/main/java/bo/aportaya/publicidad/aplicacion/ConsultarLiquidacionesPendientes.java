package bo.aportaya.publicidad.aplicacion;

import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.CodigoError;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.publicidad.dominio.ConsumoSinFacturar;
import bo.aportaya.publicidad.infraestructura.FacturacionRepositorio;
import bo.aportaya.publicidad.infraestructura.FacturacionRepositorio.Cobro;
import bo.aportaya.publicidad.infraestructura.FacturacionRepositorio.Consumo;
import bo.aportaya.publicidad.infraestructura.NotaDeCreditoRepositorio;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jooq.DSLContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * CU-114 · los meses terminados cuyo consumo y factura no coinciden: los que nadie liquido y los que recibieron consumo
 * despues de liquidados. Los segundos no se corrigen tocando la factura: entran en la siguiente (R-PUB-51). Tambien lista los
 * facturados de mas: esa cuenta no se liquida hasta que se corrija con una nota de credito.
 *
 * <p>Usa la misma cuenta que la factura ({@link ConsumoSinFacturar}) y corre como proceso del sistema por la misma razon que
 * {@link CU114LiquidarPublicidad}: la politica de fila de las impresiones esconderia lo gastado.
 */
@Service
public class ConsultarLiquidacionesPendientes {

    private static final Comparator<Pendiente> ORDEN =
            Comparator.comparing(Pendiente::mes).thenComparing(p -> p.cuentaId().toString());

    private final Datos datos;
    private final FacturacionRepositorio facturacion;
    private final Reloj reloj;
    private final NotaDeCreditoRepositorio notas = new NotaDeCreditoRepositorio();

    public ConsultarLiquidacionesPendientes(Datos datos, FacturacionRepositorio facturacion, Reloj reloj) {
        this.datos = datos;
        this.facturacion = facturacion;
        this.reloj = reloj;
    }

    /** Del mes mas viejo al mas nuevo; el cursor es el (mes, cuenta) de la ultima fila. */
    @Transactional(readOnly = true)
    public Pagina pendientes(
            int limite, Optional<String> despuesDeMes, Optional<UUID> despuesDeCuenta, ContextoSesion ctx) {
        if (despuesDeMes.isPresent() != despuesDeCuenta.isPresent()) {
            throw new ErrorDeNegocio(CodigoError.de(114, 10), "El cursor de liquidaciones pendientes esta a medias.");
        }
        Optional<String> desde = despuesDeMes.map(m -> CU114LiquidarPublicidad.mesDe(m) + "|" + despuesDeCuenta.get());
        var items =
                datos
                        .conContexto(CU114LiquidarPublicidad.comoProceso(ctx), dsl -> queNoCierran(dsl, consumos(dsl)))
                        .stream()
                        .filter(p -> desde.isEmpty() || (p.mes() + "|" + p.cuentaId()).compareTo(desde.get()) > 0)
                        .limit(limite + 1L)
                        .toList();
        return items.size() > limite
                ? new Pagina(items.subList(0, limite), Optional.of(items.get(limite - 1)))
                : new Pagina(items, Optional.empty());
    }

    /**
     * El control diario: cuantos meses y campanas no cierran. Compara dos escrituras independientes de lo mismo: lo cargado a
     * cada campana al entregar contra los costos guardados, y esos costos contra lo facturado.
     */
    @Transactional(readOnly = true)
    public Control controlar(ContextoSesion ctx) {
        return datos.conContexto(CU114LiquidarPublicidad.comoProceso(ctx), dsl -> {
            var consumos = consumos(dsl);
            var noCierran = queNoCierran(dsl, consumos);
            return new Control(
                    noCierran.stream()
                            .filter(p -> p.pendiente().signum() > 0 && !p.liquidado())
                            .toList(),
                    noCierran.stream()
                            .filter(p -> p.pendiente().signum() > 0 && p.liquidado())
                            .toList(),
                    noCierran.stream().filter(p -> p.pendiente().signum() < 0).toList(),
                    facturacion.campanasDescuadradas(dsl),
                    consumos.stream()
                            .filter(Consumo::enOtraMoneda)
                            .map(c -> c.deCampana().campanaId())
                            .distinct()
                            .toList());
        });
    }

    /** Correcciones aprobadas hace mas de {@code horas} que {@code erp} no confirmo. */
    @Transactional(readOnly = true)
    public List<UUID> correccionesSinConfirmar(int horas, ContextoSesion ctx) {
        var antesDe = reloj.ahora().atOffset(ZoneOffset.UTC).minusHours(horas);
        return datos.conContexto(CU114LiquidarPublicidad.comoProceso(ctx), dsl -> notas.sinConfirmar(dsl, antesDe));
    }

    private List<Consumo> consumos(DSLContext dsl) {
        return facturacion.consumos(dsl, null, CU114LiquidarPublicidad.ultimoMesTerminado(reloj));
    }

    private List<Pendiente> queNoCierran(DSLContext dsl, List<Consumo> consumos) {
        YearMonth ultimo = CU114LiquidarPublicidad.ultimoMesTerminado(reloj);
        Map<UUID, List<Consumo>> consumido = consumos.stream().collect(Collectors.groupingBy(Consumo::cuentaId));
        Map<UUID, List<Cobro>> cobrado =
                facturacion.facturados(dsl, null).stream().collect(Collectors.groupingBy(Cobro::cuentaId));
        Map<UUID, Cuenta> cuentas = new HashMap<>();
        consumos.forEach(c -> cuentas.putIfAbsent(c.cuentaId(), new Cuenta(c.razonSocial(), c.moneda())));
        cobrado.forEach((id, cobros) -> cuentas.putIfAbsent(
                id, new Cuenta(cobros.get(0).razonSocial(), cobros.get(0).moneda())));
        List<Pendiente> filas = new ArrayList<>();
        cuentas.forEach((id, cuenta) -> new ConsumoSinFacturar(
                        consumido.getOrDefault(id, List.of()).stream()
                                .map(Consumo::deCampana)
                                .toList(),
                        cobrado.getOrDefault(id, List.of()).stream()
                                .map(Cobro::facturado)
                                .toList())
                .queNoCierranHasta(ultimo)
                .forEach(m -> filas.add(new Pendiente(
                        id,
                        cuenta.razonSocial(),
                        m.mes(),
                        m.consumo(),
                        m.facturado(),
                        m.pendiente(),
                        cuenta.moneda(),
                        m.liquidado()))));
        return filas.stream().sorted(ORDEN).toList();
    }

    private record Cuenta(String razonSocial, String moneda) {}

    /** {@code pendiente} negativo es lo facturado de mas. */
    public record Pendiente(
            UUID cuentaId,
            String razonSocial,
            YearMonth mes,
            BigDecimal consumo,
            BigDecimal facturado,
            BigDecimal pendiente,
            String moneda,
            boolean liquidado) {}

    public record Pagina(List<Pendiente> items, Optional<Pendiente> ultima) {}

    public record Control(
            List<Pendiente> sinLiquidar,
            List<Pendiente> consumoPosterior,
            List<Pendiente> facturadoDeMas,
            List<UUID> campanasDescuadradas,
            List<UUID> campanasEnOtraMoneda) {}
}

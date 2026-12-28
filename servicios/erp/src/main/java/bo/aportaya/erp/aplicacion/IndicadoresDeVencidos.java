package bo.aportaya.erp.aplicacion;

import bo.aportaya.erp.infraestructura.IndicadoresDeVencidosRepositorio;
import bo.aportaya.erp.infraestructura.IndicadoresDeVencidosRepositorio.Vencido;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.Indicador;
import bo.aportaya.plataforma.dominio.Indicador.Definicion;
import bo.aportaya.plataforma.dominio.Indicador.Medicion;
import bo.aportaya.plataforma.dominio.Indicador.Motivo;
import bo.aportaya.plataforma.dominio.Indicador.Unidad;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.PeriodoDeTablero;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.CalculadorDeIndicadores;
import bo.aportaya.plataforma.mensajeria.PersonasDetras;
import java.util.ArrayList;
import java.util.List;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * Tableros · CONTABILIDAD de {@code erp}: facturas vencidas sin cobrar y sin pagar, del auxiliar. Es un saldo al cierre: se
 * muestra solo a quien ve el libro (ADR-098) y no se reconstruye hacia atras (las cuentas por cobrar no tienen fecha de alta),
 * asi que un periodo viejo sale SIN_HISTORIA.
 */
@Component
public class IndicadoresDeVencidos implements CalculadorDeIndicadores {

    private final IndicadoresDeVencidosRepositorio repositorio;
    private final Reloj reloj;

    public IndicadoresDeVencidos(IndicadoresDeVencidosRepositorio repositorio, Reloj reloj) {
        this.repositorio = repositorio;
        this.reloj = reloj;
    }

    @Override
    public List<Calculado> calcular(DSLContext dsl, PeriodoDeTablero periodo) {
        var cierre = periodo.rango().fin();
        var fin = cierre.plusDays(1).atStartOfDay(Reloj.ZONA).toOffsetDateTime();
        boolean vigente = !cierre.isBefore(reloj.hoy().minusDays(1));
        var cobrar = new Definicion("POR_COBRAR_VENCIDO", Unidad.DINERO, 0, false);
        var pagar = new Definicion("POR_PAGAR_VENCIDO", Unidad.DINERO, 0, false);
        if (!vigente) {
            return List.of(
                    new Calculado(Indicador.sinValor(cobrar, Motivo.SIN_HISTORIA), "Por cobrar vencido"),
                    new Calculado(Indicador.sinValor(pagar, Motivo.SIN_HISTORIA), "Por pagar vencido"));
        }
        var calculados = new ArrayList<Calculado>();
        for (Moneda moneda : Moneda.values()) {
            String m = moneda.name();
            calculados.add(saldo(
                    cobrar,
                    "Por cobrar vencido",
                    repositorio.porCobrar(dsl, cierre, fin, m),
                    repositorio.clientes(dsl, cierre, fin, m),
                    moneda));
            calculados.add(saldo(
                    pagar,
                    "Por pagar vencido",
                    repositorio.porPagar(dsl, cierre, fin, m),
                    repositorio.proveedores(dsl, cierre, fin, m),
                    moneda));
        }
        return List.copyOf(calculados);
    }

    private static Calculado saldo(
            Definicion definicion, String nombre, Vencido v, PersonasDetras terceros, Moneda moneda) {
        var indicador = Indicador.publicar(definicion, Medicion.de(Dinero.de(v.total(), moneda), v.documentos()), null);
        return new Calculado(indicador, nombre)
                .con(PersonasDetras.deUnSaldo(terceros, terceros))
                .soloParaElLibro();
    }
}

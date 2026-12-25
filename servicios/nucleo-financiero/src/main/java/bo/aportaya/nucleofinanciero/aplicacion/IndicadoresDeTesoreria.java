package bo.aportaya.nucleofinanciero.aplicacion;

import bo.aportaya.nucleofinanciero.infraestructura.SaldosDelMayorRepositorio;
import bo.aportaya.nucleofinanciero.infraestructura.SaldosDelMayorRepositorio.Saldo;
import bo.aportaya.plataforma.dominio.Indicador;
import bo.aportaya.plataforma.dominio.Indicador.Definicion;
import bo.aportaya.plataforma.dominio.Indicador.Medicion;
import bo.aportaya.plataforma.dominio.Indicador.Motivo;
import bo.aportaya.plataforma.dominio.Indicador.Unidad;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.PeriodoDeTablero;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.CalculadorDeIndicadores;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.jooq.DSLContext;
import org.springframework.stereotype.Component;

/**
 * Tableros · Tesoreria: cuanto se debe a los clientes, cuanto hay en custodia para responder, y lo que espera atencion. Los
 * saldos salen del mayor (regla 91.1.5), uno por moneda y sin sumarlas, y los ve solo quien ya ve el libro (ADR-098).
 */
@Component
public class IndicadoresDeTesoreria implements CalculadorDeIndicadores {

    /** Personas, grupos y fondo de garantia: lo que no es de la empresa. */
    private static final String[] DE_CLIENTES = {"2.1.01", "2.1.02", "2.1.03"};

    private static final String CUSTODIA = "1.1.01";

    /** Lo que se les debe a los negocios por lo que ya les compraron. */
    private static final String NEGOCIOS = "2.3.02";

    /** Cobrado y todavia en camino a la custodia: los aportes al fondo de garantia y lo que paga quien estaba en mora. */
    private static final String POR_LIQUIDAR = "1.1.02";

    /**
     * Todo lo ajeno. Una compra pasa plata de la persona al negocio sin que salga nada de la custodia, asi que mirar solo a los
     * clientes haria subir la cobertura con cada compra. 2.1.04 es lo recibido que todavia no se sabe de quien es.
     */
    private static final String[] AJENO = {"2.1.01", "2.1.02", "2.1.03", "2.1.04", NEGOCIOS};

    /**
     * Falta que Contabilidad diga si lo que va en camino respalda. Mientras tanto se dan las dos cuentas, cada una con su
     * nombre, y ninguna supone la respuesta.
     */
    private static final String[] CON_LO_EN_CAMINO = {CUSTODIA, POR_LIQUIDAR};

    /**
     * Comisiones e impuestos ya cobrados, que siguen en custodia: es de la empresa, pero tiene que estar. Sin contarlo, taparia un
     * faltante del mismo tamaño. Provisorio hasta Contabilidad; lo mismo hace fn_ops_diferencia_de_custodia para la alarma.
     */
    private static final String[] COBRADO = {"4.1.01", "4.1.02", "2.2.01", "2.2.02"};

    /** Devengado y todavia no cobrado: no entro a la custodia, asi que se resta de lo cobrado. */
    private static final String SIN_COBRAR = "1.2.01";

    /**
     * Lo que los morosos le deben al fondo de garantia. Garantia lo anota contra 2.1.03 en cada recargo y en cada cobertura: sube lo
     * ajeno sin que entre nada, asi que no se espera en custodia.
     */
    private static final String DEUDA_AL_FONDO = "1.2.02";

    /**
     * Cada cuenta ajena, por su nombre, para decir cual quedo en negativo: un fondo sobregirado se arregla distinto que un faltante en
     * el banco.
     */
    private enum Ajena {
        PERSONAS("2.1.01", "Personas, en negativo"),
        GRUPOS("2.1.02", "Grupos, en negativo"),
        FONDO("2.1.03", "Fondo de garantía, en negativo"),
        SIN_IDENTIFICAR("2.1.04", "Dinero sin identificar, en negativo"),
        NEGOCIOS("2.3.02", "Negocios, en negativo");

        private final String cuenta;
        private final String nombre;

        Ajena(String cuenta, String nombre) {
            this.cuenta = cuenta;
            this.nombre = nombre;
        }
    }

    private final SaldosDelMayorRepositorio saldos;
    private final Reloj reloj;

    public IndicadoresDeTesoreria(SaldosDelMayorRepositorio saldos, Reloj reloj) {
        this.saldos = saldos;
        this.reloj = reloj;
    }

    @Override
    public List<Calculado> calcular(DSLContext dsl, PeriodoDeTablero periodo) {
        LocalDate cierre = periodo.rango().fin();
        var calculados = new ArrayList<Calculado>();
        for (Moneda moneda : Moneda.values()) {
            calculados.add(soloLibro(
                    "DINERO_DE_CLIENTES", "Dinero de clientes", saldos.debido(dsl, cierre, moneda, DE_CLIENTES)));
            calculados.add(saldo(dsl, periodo, moneda, "DINERO_EN_CUSTODIA", "Dinero en custodia", CUSTODIA));
            calculados.add(saldo(dsl, periodo, moneda, "DINERO_POR_LIQUIDAR", "Dinero por liquidar", POR_LIQUIDAR));
            calculados.add(saldo(dsl, periodo, moneda, "DINERO_DE_NEGOCIOS", "Dinero de negocios", NEGOCIOS));
            calculados.add(retenido(dsl, periodo, moneda));
            calculados.add(saldo(
                    dsl, periodo, moneda, "DEUDA_AL_FONDO", "Lo que los morosos le deben al fondo", DEUDA_AL_FONDO));
            for (Ajena ajena : Ajena.values()) {
                calculados.add(soloLibro(
                        "NEGATIVO_" + ajena.name(), ajena.nombre, saldos.negativo(dsl, cierre, moneda, ajena.cuenta)));
            }
            calculados.add(entregado(dsl, periodo, moneda));
            calculados.add(diferencia(
                    dsl, periodo, moneda, "DIFERENCIA_DE_CUSTODIA", "Sin explicar, con lo ya en custodia", CUSTODIA));
            calculados.add(diferencia(
                    dsl,
                    periodo,
                    moneda,
                    "DIFERENCIA_CON_LO_EN_CAMINO",
                    "Sin explicar, contando lo que está en camino",
                    CON_LO_EN_CAMINO));
        }
        calculados.add(cobertura(dsl, periodo, "COBERTURA_DE_CUSTODIA", "Cobertura con lo ya en custodia", CUSTODIA));
        calculados.add(cobertura(
                dsl,
                periodo,
                "COBERTURA_CON_LO_EN_CAMINO",
                "Cobertura contando lo que está en camino",
                CON_LO_EN_CAMINO));
        calculados.add(diasEnCamino(dsl, cierre));
        calculados.add(retirosPendientes(dsl, cierre));
        calculados.add(new Calculado(
                Indicador.publicar(
                        new Definicion("DIFERENCIAS_CON_PROVEEDOR", Unidad.CONTEO, 0, true),
                        Medicion.conteo(saldos.diferenciasConProveedor(dsl, periodo.rango())),
                        null),
                "Diferencias con el proveedor"));
        return List.copyOf(calculados);
    }

    private Calculado saldo(
            DSLContext dsl, PeriodoDeTablero periodo, Moneda moneda, String codigo, String nombre, String... cuentas) {
        return soloLibro(codigo, nombre, saldos.al(dsl, periodo.rango().fin(), moneda, cuentas));
    }

    private static Calculado soloLibro(String codigo, String nombre, Saldo s) {
        return Calculado.reconstruible(
                        Indicador.publicar(
                                new Definicion(codigo, Unidad.DINERO, 0, false),
                                Medicion.de(s.monto(), s.asientos()),
                                null),
                        nombre)
                .soloParaElLibro();
    }

    /** El mayor sabe de que grupo salio, no a que persona fue: sin poder contarlas, va solo para el libro. */
    private Calculado entregado(DSLContext dsl, PeriodoDeTablero periodo, Moneda moneda) {
        Saldo s = saldos.entregado(dsl, periodo.rango(), moneda, CUSTODIA);
        return Calculado.reconstruible(
                        Indicador.publicar(
                                new Definicion("ENTREGADO_A_PARTICIPANTES", Unidad.DINERO, 0, false),
                                Medicion.de(s.monto(), s.asientos()),
                                null),
                        "Entregado a participantes")
                .soloParaElLibro();
    }

    /**
     * En veces: 1 es que hay exactamente lo que se debe. Con deuda en mas de una moneda no hay un solo numero honesto: ahi queda
     * la diferencia, que si va por moneda.
     */
    private Calculado cobertura(
            DSLContext dsl, PeriodoDeTablero periodo, String codigo, String nombre, String... respaldo) {
        var definicion = new Definicion(codigo, Unidad.RAZON, 0, false);
        LocalDate cierre = periodo.rango().fin();
        List<Moneda> conDeuda = Arrays.stream(Moneda.values())
                .filter(m -> !saldos.debido(dsl, cierre, m, AJENO).monto().esCero())
                .toList();
        if (conDeuda.size() != 1) {
            Motivo motivo = conDeuda.isEmpty() ? Motivo.SIN_DATOS : Motivo.NO_IMPLEMENTADO;
            return Calculado.reconstruible(Indicador.sinValor(definicion, motivo), nombre)
                    .soloParaElLibro();
        }
        Moneda moneda = conDeuda.getFirst();
        Saldo deuda = saldos.debido(dsl, cierre, moneda, AJENO);
        BigDecimal hay = saldos.al(dsl, cierre, moneda, respaldo).monto().monto();
        return Calculado.reconstruible(
                        Indicador.publicar(
                                definicion, new Medicion(hay, deuda.monto().monto(), null, deuda.asientos()), null),
                        nombre)
                .soloParaElLibro();
    }

    private Calculado retenido(DSLContext dsl, PeriodoDeTablero periodo, Moneda moneda) {
        Saldo s = retenidoAl(dsl, periodo.rango().fin(), moneda);
        return Calculado.reconstruible(
                        Indicador.publicar(
                                new Definicion("COMISIONES_RETENIDAS", Unidad.DINERO, 0, false),
                                Medicion.de(s.monto(), s.asientos()),
                                null),
                        "Comisiones e impuestos retenidos")
                .soloParaElLibro();
    }

    private Saldo retenidoAl(DSLContext dsl, LocalDate cierre, Moneda moneda) {
        Saldo cobrado = saldos.al(dsl, cierre, moneda, COBRADO);
        Saldo sinCobrar = saldos.al(dsl, cierre, moneda, SIN_COBRAR);
        return new Saldo(cobrado.monto().menos(sinCobrar.monto()), Math.max(cobrado.asientos(), sinCobrar.asientos()));
    }

    /**
     * Lo que hay menos lo que tiene que haber: lo ajeno y lo retenido, sin lo que los morosos le deben al fondo. Lo que sobra tampoco esta bien: puede tapar un faltante del
     * mismo tamaño.
     */
    private Calculado diferencia(
            DSLContext dsl, PeriodoDeTablero periodo, Moneda moneda, String codigo, String nombre, String... respaldo) {
        LocalDate cierre = periodo.rango().fin();
        Saldo hay = saldos.al(dsl, cierre, moneda, respaldo);
        Saldo deuda = saldos.debido(dsl, cierre, moneda, AJENO);
        Saldo retenido = retenidoAl(dsl, cierre, moneda);
        Saldo noEntro = saldos.al(dsl, cierre, moneda, DEUDA_AL_FONDO);
        return Calculado.reconstruible(
                        Indicador.publicar(
                                new Definicion(codigo, Unidad.DINERO, 0, false),
                                Medicion.de(
                                        hay.monto()
                                                .menos(deuda.monto())
                                                .menos(retenido.monto())
                                                .mas(noEntro.monto()),
                                        Math.max(hay.asientos(), Math.max(deuda.asientos(), retenido.asientos()))),
                                null),
                        nombre)
                .soloParaElLibro();
    }

    /** Lo que va en camino no puede crecer sin que nadie lo vea: cuantos dias hace que entro lo mas viejo que sigue ahi. */
    private Calculado diasEnCamino(DSLContext dsl, LocalDate cierre) {
        var definicion = new Definicion("DIAS_EN_CAMINO", Unidad.DIAS, 0, false);
        return Calculado.reconstruible(
                        saldos.diasDeLoMasViejo(dsl, cierre, POR_LIQUIDAR)
                                .map(dias -> Indicador.publicar(
                                        definicion, new Medicion(BigDecimal.valueOf(dias), null, null, 1), null))
                                .orElseGet(() -> Indicador.sinValor(definicion, Motivo.SIN_DATOS)),
                        "Días de lo más viejo en camino")
                .soloParaElLibro();
    }

    private Calculado retirosPendientes(DSLContext dsl, LocalDate cierre) {
        var definicion = new Definicion("RETIROS_PENDIENTES", Unidad.CONTEO, 0, true);
        return new Calculado(
                cierre.isBefore(reloj.hoy().minusDays(1))
                        ? Indicador.sinValor(definicion, Motivo.SIN_HISTORIA)
                        : Indicador.publicar(definicion, Medicion.conteo(saldos.retirosPendientes(dsl)), null),
                "Retiros pendientes");
    }
}

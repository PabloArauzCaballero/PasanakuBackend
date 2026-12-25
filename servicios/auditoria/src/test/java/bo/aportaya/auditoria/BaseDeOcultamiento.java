package bo.aportaya.auditoria;

import bo.aportaya.auditoria.aplicacion.CU98PublicarTablero;
import bo.aportaya.auditoria.aplicacion.CU98PublicarTablero.EntradaTablero;
import bo.aportaya.auditoria.aplicacion.CU98PublicarTablero.Indicador;
import bo.aportaya.auditoria.aplicacion.RegistroDeIndicadores;
import bo.aportaya.auditoria.aplicacion.RegistroDeIndicadores.Detras;
import bo.aportaya.auditoria.aplicacion.RegistroDeIndicadores.IndicadorCalculado;
import bo.aportaya.auditoria.dominio.FamiliasVisibles;
import bo.aportaya.auditoria.dominio.Publico;
import bo.aportaya.auditoria.infraestructura.IndicadorGuardadoRepositorio;
import bo.aportaya.auditoria.infraestructura.IndicadorRepositorio;
import bo.aportaya.auditoria.infraestructura.IndicadorSinValorRepositorio;
import bo.aportaya.auditoria.infraestructura.IndicadorVisibleRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;

/** Lo que comparten las pruebas del ocultamiento: valores que llegan y lo que cada publico ve, con el rol real. */
abstract class BaseDeOcultamiento extends BaseDeAuditoria {

    protected static final AtomicInteger SECUENCIA = new AtomicInteger();
    protected static final YearMonth MES = YearMonth.of(2044, 2);

    protected final RegistroDeIndicadores registro = new RegistroDeIndicadores(
            new Datos(dsl),
            new IndicadorGuardadoRepositorio(),
            new IndicadorSinValorRepositorio(),
            new IndicadorVisibleRepositorio(),
            Reloj.delSistema());
    /** Cuando ya no se recalcula nada de lo que usan estas pruebas. */
    protected OffsetDateTime calculo = OffsetDateTime.parse("2046-01-01T06:15:00Z");

    /** Cuantas operaciones trae cada valor, salvo que la prueba diga otra cosa. */
    protected long casos = 40;

    protected String codigo;

    @BeforeEach
    void definicion() {
        codigo = "OCULTO_" + SECUENCIA.incrementAndGet();
        fixtura.definicion(codigo, "RIESGO", "MENOR_ES_MEJOR", 5, "v1");
    }

    protected void llega(
            String periodo, String valor, String unidad, long personas, Set<String> ocultas, long enOcultas) {
        llega(periodo, valor, unidad, new Detras(personas, ocultas, enOcultas, false, false));
    }

    protected void llega(String periodo, String valor, String unidad, Detras detras) {
        transaccion.executeWithoutResult(t -> {
            dsl.execute("SET LOCAL ROLE svc_auditoria");
            registro.registrar(new IndicadorCalculado(
                    UUID.randomUUID(),
                    UUID.randomUUID(),
                    codigo,
                    "Prueba",
                    new BigDecimal(valor),
                    unidad,
                    periodo,
                    casos,
                    false,
                    true,
                    calculo,
                    detras));
        });
    }

    protected void tasa(String periodo, String valor, long personas) {
        llega(periodo, valor, "PORCENTAJE", personas, Set.of(), 0);
    }

    /** Todos los dias del mes con ocho personas, menos los que se piden con pocas. */
    protected void dias(Set<Integer> conPocas) {
        for (int d = 1; d <= MES.lengthOfMonth(); d++) {
            tasa(MES.atDay(d).toString(), "10", conPocas.contains(d) ? 1 : 8);
        }
    }

    protected Indicador ve(Publico publico, String periodo) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_auditoria");
            return new CU98PublicarTablero(
                            new Datos(dsl),
                            new IndicadorRepositorio(),
                            new IndicadorSinValorRepositorio(),
                            Reloj.fijo(calculo.toInstant()))
                            .ejecutar(
                                    new EntradaTablero(periodo, "GLOBAL", Optional.empty(), 6),
                                    contexto(),
                                    FamiliasVisibles.TODAS,
                                    publico)
                            .indicadores()
                            .stream()
                            .filter(i -> i.codigo().equals(codigo))
                            .findFirst()
                            .orElseThrow();
        });
    }
}

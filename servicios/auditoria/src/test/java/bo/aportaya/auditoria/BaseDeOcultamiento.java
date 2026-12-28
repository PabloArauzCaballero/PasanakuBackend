package bo.aportaya.auditoria;

import bo.aportaya.auditoria.aplicacion.CU98PublicarTablero.EntradaTablero;
import bo.aportaya.auditoria.aplicacion.CU98PublicarTablero.Indicador;
import bo.aportaya.auditoria.aplicacion.RegistroDeIndicadores;
import bo.aportaya.auditoria.aplicacion.RegistroDeIndicadores.Detras;
import bo.aportaya.auditoria.aplicacion.RegistroDeIndicadores.IndicadorCalculado;
import bo.aportaya.auditoria.aplicacion.RegistroDeIndicadores.IndicadorSinValor;
import bo.aportaya.auditoria.dominio.AreasVisibles;
import bo.aportaya.auditoria.dominio.Publico;
import bo.aportaya.auditoria.infraestructura.IndicadorGuardadoRepositorio;
import bo.aportaya.auditoria.infraestructura.IndicadorPublicadoRepositorio;
import bo.aportaya.auditoria.infraestructura.IndicadorSinValorRepositorio;
import bo.aportaya.auditoria.infraestructura.IndicadorSinValorRepositorio.Hueco;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.PeriodoDeTablero;
import bo.aportaya.plataforma.dominio.Reloj;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;

/** Lo que comparten las pruebas del ocultamiento: valores que llegan y lo que cada publico ve, con el rol real. */
abstract class BaseDeOcultamiento extends BaseDeAuditoria {

    /** Un margen con el que nadie domina. */
    protected static final BigDecimal HOLGADO = new BigDecimal("300");

    protected static final AtomicInteger SECUENCIA = new AtomicInteger();

    protected final RegistroDeIndicadores registro = new RegistroDeIndicadores(
            new Datos(dsl),
            new IndicadorGuardadoRepositorio(),
            new IndicadorSinValorRepositorio(),
            new IndicadorPublicadoRepositorio(),
            new bo.aportaya.auditoria.aplicacion.MargenMinimo(new java.math.BigDecimal("25")),
            new bo.aportaya.auditoria.aplicacion.EvaluarUmbrales(
                    new bo.aportaya.auditoria.infraestructura.AvisoDeUmbralRepositorio(),
                    new bo.aportaya.auditoria.infraestructura.IndicadorRepositorio(),
                    new bo.aportaya.auditoria.infraestructura.TableroRepositorio(),
                    new bo.aportaya.plataforma.mensajeria.Outbox("auditoria"),
                    bo.aportaya.plataforma.dominio.Reloj.delSistema(),
                    java.util.Set.of("AUDITOR_INTERNO")),
            Reloj.delSistema(),
            new bo.aportaya.auditoria.infraestructura.IndicadorEnCursoRepositorio());

    /** Cuando se calculo lo que llega; nulo: la ultima noche en que ese periodo se recalcula. */
    protected OffsetDateTime calculo;

    /** Cuantas operaciones trae cada valor, salvo que la prueba diga otra cosa. */
    protected long casos = 40;

    protected String codigo;

    @BeforeEach
    void definicion() {
        codigo = "OCULTO_" + SECUENCIA.incrementAndGet();
        fixtura.definicion(codigo, "RIESGO", "MENOR_ES_MEJOR", 5, "v1");
    }

    protected void llega(String periodo, String valor, String unidad, long personas) {
        llega(periodo, valor, unidad, new Detras(personas, false, HOLGADO), false);
    }

    protected void llega(String periodo, String valor, String unidad, Detras detras, boolean soloLibro) {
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
                    cuando(periodo),
                    detras,
                    soloLibro));
        });
        pasaLaSemana(periodo);
    }

    protected void sinDatos(String periodo, String unidad) {
        transaccion.executeWithoutResult(t -> {
            dsl.execute("SET LOCAL ROLE svc_auditoria");
            registro.registrarSinValor(new IndicadorSinValor(
                    UUID.randomUUID(),
                    UUID.randomUUID(),
                    new Hueco(codigo, periodo, unidad, "SIN_DATOS", true, cuando(periodo))));
        });
        pasaLaSemana(periodo);
    }

    /** La noche siguiente a la ultima en que el periodo se recalcula llega cualquier otra cosa del indicador. */
    private void pasaLaSemana(String periodo) {
        if (calculo == null) {
            calculo = cuando(periodo).plusDays(1);
            sinDatos(calculo.toLocalDate().minusDays(1).toString(), "USD");
            calculo = null;
        }
    }

    private OffsetDateTime cuando(String periodo) {
        return calculo != null
                ? calculo
                : PeriodoDeTablero.de(periodo)
                        .rango()
                        .fin()
                        .plusDays(7)
                        .atTime(6, 15)
                        .atOffset(ZoneOffset.UTC);
    }

    protected Indicador ve(Publico publico, String periodo) {
        return tablero(publico, periodo).stream()
                .filter(i -> i.codigo().equals(codigo))
                .findFirst()
                .orElseThrow();
    }

    protected List<Indicador> tablero(Publico publico, String periodo) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_auditoria");
            return tableroCU
                    .ejecutar(
                            new EntradaTablero(periodo, "GLOBAL", Optional.empty(), 24),
                            contexto(),
                            AreasVisibles.TODAS,
                            publico)
                    .indicadores();
        });
    }
}

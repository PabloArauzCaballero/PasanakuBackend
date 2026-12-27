package bo.aportaya.auditoria;

import bo.aportaya.auditoria.aplicacion.CU98PublicarTablero.EntradaTablero;
import bo.aportaya.auditoria.aplicacion.CU98PublicarTablero.Indicador;
import bo.aportaya.auditoria.aplicacion.CU98PublicarTablero.SalidaTablero;
import bo.aportaya.auditoria.aplicacion.RegistroDeIndicadores;
import bo.aportaya.auditoria.aplicacion.RegistroDeIndicadores.Detras;
import bo.aportaya.auditoria.aplicacion.RegistroDeIndicadores.IndicadorCalculado;
import bo.aportaya.auditoria.aplicacion.RegistroDeIndicadores.IndicadorSinValor;
import bo.aportaya.auditoria.aplicacion.RegistroDeIndicadores.Resultado;
import bo.aportaya.auditoria.dominio.AreasVisibles;
import bo.aportaya.auditoria.dominio.Publico;
import bo.aportaya.auditoria.infraestructura.IndicadorGuardadoRepositorio;
import bo.aportaya.auditoria.infraestructura.IndicadorSinValorRepositorio.Hueco;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.pruebas.SufijoUnico;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/** Lo que comparten las pruebas del registro de indicadores: cada calculo es mas nuevo que el anterior. */
abstract class BaseDeRegistroDeIndicadores extends BaseDeAuditoria {

    protected final RegistroDeIndicadores registro = new RegistroDeIndicadores(
            new Datos(dsl),
            new IndicadorGuardadoRepositorio(),
            new bo.aportaya.auditoria.infraestructura.IndicadorSinValorRepositorio(),
            new bo.aportaya.auditoria.infraestructura.IndicadorPublicadoRepositorio(),
            new bo.aportaya.auditoria.aplicacion.MargenMinimo(new java.math.BigDecimal("25")),
            new bo.aportaya.auditoria.aplicacion.EvaluarUmbrales(
                    new bo.aportaya.auditoria.infraestructura.AvisoDeUmbralRepositorio(),
                    new bo.aportaya.auditoria.infraestructura.IndicadorRepositorio(),
                    new bo.aportaya.auditoria.infraestructura.TableroRepositorio(),
                    new bo.aportaya.plataforma.mensajeria.Outbox("auditoria"),
                    bo.aportaya.plataforma.dominio.Reloj.delSistema(),
                    java.util.Set.of("AUDITOR_INTERNO")),
            bo.aportaya.plataforma.dominio.Reloj.delSistema(),
            new bo.aportaya.auditoria.infraestructura.IndicadorEnCursoRepositorio());

    /** Cada calculo es un segundo mas nuevo que el anterior. */
    protected static final AtomicInteger PASO = new AtomicInteger();

    protected static final OffsetDateTime AHORA = OffsetDateTime.parse("2026-12-01T06:15:00Z");

    protected static String codigoNuevo() {
        return "T_" + SufijoUnico.nuevo().toUpperCase(java.util.Locale.ROOT);
    }

    protected static IndicadorCalculado calculado(String codigo, String valor, String periodo) {
        return calculado(codigo, valor, "BOB", periodo, 6, false);
    }

    protected static IndicadorCalculado calculado(
            String codigo, String valor, String unidad, String periodo, long casos, boolean reconstruible) {
        return new IndicadorCalculado(
                UUID.randomUUID(),
                UUID.randomUUID(),
                codigo,
                "Saldo cargado",
                new BigDecimal(valor),
                unidad,
                periodo,
                casos,
                false,
                reconstruible,
                AHORA.plusSeconds(PASO.incrementAndGet()),
                Detras.SIN_CONTAR,
                false);
    }

    protected void sinValor(String codigo, String periodo, String motivo) {
        sinValor(codigo, periodo, null, motivo, false);
    }

    protected void sinValor(String codigo, String periodo, String unidad, String motivo, boolean reconstruible) {
        transaccion.executeWithoutResult(t -> registro.registrarSinValor(new IndicadorSinValor(
                UUID.randomUUID(),
                UUID.randomUUID(),
                new Hueco(codigo, periodo, unidad, motivo, reconstruible, AHORA.plusSeconds(PASO.incrementAndGet())))));
    }

    protected static SalidaTablero tableroDe(String periodo, Set<String> duenos) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_auditoria");
            return tableroCU.ejecutar(
                    new EntradaTablero(periodo, "GLOBAL", Optional.empty(), 6), contexto(), duenos, Publico.AREAS);
        });
    }

    protected static List<Indicador> publicados(String codigo, String periodo) {
        return tableroDe(periodo, AreasVisibles.TODAS).indicadores().stream()
                .filter(i -> i.codigo().equals(codigo))
                .toList();
    }

    protected Resultado registrar(IndicadorCalculado e) {
        return transaccion.execute(t -> registro.registrar(e));
    }

    protected int filas(String codigo) {
        return ((Number) dslFixtura
                        .fetchOne("SELECT count(*) FROM auditoria.indicador_kpi WHERE codigo = ?", codigo)
                        .get(0))
                .intValue();
    }
}

package bo.aportaya.auditoria.aplicacion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import bo.aportaya.auditoria.infraestructura.EjecutorDeConsulta;
import bo.aportaya.auditoria.infraestructura.ReporteRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.datos.TransaccionAparte;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;
import org.jooq.DSLContext;
import org.jooq.SQLDialect;
import org.jooq.exception.DataAccessException;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * L13 · CU-58 must not disguise a database failure as a timeout. Unit test with doubles of the data layer (it does
 * NOT prove persistence: `scripts/verificar_reportes_sql.sh` runs the definitions against PostgreSQL).
 */
class FalloDeLaConsultaDelReporteTest {

    private static final UUID DEFINICION = UUID.fromString("00000000-0000-4000-8000-0000000000d1");
    private static final ContextoSesion CTX = ContextoSesion.de(
            UUID.fromString("00000000-0000-4000-8000-0000000000a1"),
            "AUDITOR",
            new Traza("00000000-0000-4000-8000-0000000000f1"));

    private final ReporteRepositorio reportes = mock(ReporteRepositorio.class);
    private final EjecutorDeConsulta ejecutor = mock(EjecutorDeConsulta.class);
    private CU58EjecutarReporte cu58;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void armar() {
        Datos datos = mock(Datos.class);
        // A real context with no connection, not a mock: CU-58 only hands it to the doubles below. Mocking the
        // DSLContext interface costs ~1.6s on a cold JVM, which on CI pushed this setup past the 5s per-method limit.
        DSLContext dsl = DSL.using(SQLDialect.POSTGRES);
        when(datos.conContexto(any(), any()))
                .thenAnswer(i -> ((Function<DSLContext, Object>) i.getArgument(1)).apply(dsl));
        TransaccionAparte aparte = mock(TransaccionAparte.class);
        when(aparte.en(any())).thenAnswer(i -> ((Supplier<Object>) i.getArgument(0)).get());
        Reloj reloj = mock(Reloj.class);
        when(reloj.ahora()).thenReturn(Instant.parse("2026-12-12T12:00:00Z"));
        when(reportes.definicion(any(), eq(DEFINICION)))
                .thenReturn(Optional.of(new ReporteRepositorio.Definicion(
                        DEFINICION, "Sintetico", "AUDITORIA_LEER", false, true, "SELECT 1", List.of())));
        // The real repository returns the id of the row it inserted; the double does the same.
        when(reportes.registrarIntentoFallido(any(), any(), any(), anyMap(), anyString(), any()))
                .thenReturn(UUID.fromString("00000000-0000-4000-8000-0000000000e1"));
        cu58 = new CU58EjecutarReporte(datos, reportes, ejecutor, aparte, mock(Outbox.class), reloj, 72);
    }

    private CU58EjecutarReporte.EntradaReporte entrada() {
        return new CU58EjecutarReporte.EntradaReporte(
                DEFINICION, Map.of(), Optional.empty(), Optional.empty(), Set.of("AUDITORIA_LEER"));
    }

    private void laConsultaFallaCon(String sqlState) {
        when(ejecutor.correr(any(), anyString(), any(), anyMap()))
                .thenThrow(new DataAccessException("synthetic", new SQLException("synthetic", sqlState)));
    }

    @Test
    void sinPermisoSobreLaTablaNoSeInformaComoDemoraYQuedaElSqlstate() {
        laConsultaFallaCon("42501");

        assertThatThrownBy(() -> cu58.ejecutar(entrada(), CTX))
                .isInstanceOf(DataAccessException.class)
                .isNotInstanceOf(ErrorDeNegocio.class);
        verify(reportes)
                .registrarIntentoFallido(
                        any(), eq(DEFINICION), any(), anyMap(), eq("ERROR_DE_CONSULTA sqlstate=42501"), any());
    }

    @Test
    void soloLaCancelacionPorTiempoEsElAvisoDeAcotarElRango() {
        laConsultaFallaCon("57014");

        assertThatThrownBy(() -> cu58.ejecutar(entrada(), CTX))
                .isInstanceOfSatisfying(
                        ErrorDeNegocio.class,
                        e -> assertThat(e.codigo().toString()).isEqualTo("AP-CU58-04"));
        verify(reportes).registrarIntentoFallido(any(), eq(DEFINICION), any(), anyMap(), eq("TIEMPO_EXCEDIDO"), any());
    }
}

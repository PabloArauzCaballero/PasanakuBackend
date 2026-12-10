package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.cumplimiento.aplicacion.CU44DecidirComoRevisor;
import bo.aportaya.cumplimiento.aplicacion.CU44InvestigarYReportar.EntradaCaso;
import bo.aportaya.cumplimiento.aplicacion.DetectarOperacionInusual;
import bo.aportaya.cumplimiento.aplicacion.DetectarOperacionInusual.OperacionObservada;
import bo.aportaya.cumplimiento.aplicacion.DetectarOperacionInusual.Resultado;
import bo.aportaya.cumplimiento.aplicacion.HistorialDeOperaciones;
import bo.aportaya.cumplimiento.dominio.FraccionamientoDeOperaciones;
import bo.aportaya.cumplimiento.infraestructura.CasoLftRepositorio;
import bo.aportaya.cumplimiento.infraestructura.MonitoreoLftRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;

/**
 * H3.S5.M3 · La deteccion disparada por operaciones reales: un caso SINTETICO genera alerta, caso y reporte. El historial
 * de operaciones es un DOBLE declarado de {@link HistorialDeOperaciones} (regla 65): nucleo-financiero todavia no lo
 * expone. La regla y sus umbrales son datos SINTETICOS de la prueba, no parametros regulatorios (regla 97.5.4).
 */
class DeteccionDeFraccionamientoResilienciaTest extends BaseDeCumplimiento {

    private static final String CONCLUSION =
            "Tres operaciones justo debajo del umbral en dos dias, sin giro que las explique: se reporta.";

    private UUID titular;
    private UUID regla;
    private final MonitoreoLftRepositorio monitoreo = new MonitoreoLftRepositorio();

    @BeforeEach
    void escenario() {
        titular = fixtura.usuario();
        // Datos sinteticos: umbral 1000 USD, al menos 3 operaciones de al menos el 90 % del umbral, ventana de 3 dias.
        String codigo = "SINT-" + UUID.randomUUID().toString().substring(0, 8);
        regla = transaccion.execute(t -> new Datos(dsl).conContexto(contexto(titular), d -> {
            UUID id = monitoreo.crearRegla(
                    d,
                    codigo,
                    "Fraccionamiento sintetico",
                    "Regla sintetica de prueba",
                    "{\"tipo\":\"acumulado\",\"porcentaje_del_umbral\":0.9,\"minimo_operaciones\":3}",
                    "3 dias",
                    new BigDecimal("1000.00"),
                    3,
                    "ALTA",
                    "SOLO_ALERTAR",
                    "Fuente sintetica de prueba",
                    OffsetDateTime.now(ZoneOffset.UTC));
            monitoreo.activar(d, id, fixtura.usuario(), OffsetDateTime.now(ZoneOffset.UTC));
            return id;
        }));
    }

    private static ContextoSesion contexto(UUID usuario) {
        return ContextoSesion.de(
                usuario, "PARTICIPANTE", new Traza(UUID.randomUUID().toString()));
    }

    private DetectarOperacionInusual detector(HistorialDeOperaciones doble) {
        var fabrica = new StaticListableBeanFactory();
        if (doble != null) {
            fabrica.addBean("historial", doble);
        }
        return new DetectarOperacionInusual(
                new Datos(dsl),
                transaccion,
                monitoreo,
                fabrica.getBeanProvider(HistorialDeOperaciones.class),
                Reloj.delSistema());
    }

    private OperacionObservada operacion(String montoUsd) {
        return new OperacionObservada(
                UUID.randomUUID(),
                UUID.randomUUID(),
                titular,
                UUID.randomUUID(),
                new BigDecimal(montoUsd),
                OffsetDateTime.now(ZoneOffset.UTC));
    }

    private int alertasDeLaRegla() {
        return contar(
                "SELECT count(*)::int FROM cumplimiento.alerta_monitoreo_lft WHERE regla_monitoreo_id = ? AND usuario_id = ?",
                regla,
                titular);
    }

    @Test
    @DisplayName(
            "correcto · tres operaciones justo debajo del umbral que lo suman: alerta ABIERTA, y de ahi caso y reporte")
    void correcto() {
        var detector = detector(
                (u, desde, hasta, sin) -> Optional.of(List.of(new BigDecimal("950.00"), new BigDecimal("930.00"))));

        var salida = detector.procesar(operacion("960.00"));

        assertThat(salida.resultado()).isEqualTo(Resultado.ALERTAS_LEVANTADAS);
        // Otras reglas activas de la base compartida pueden levantar la suya: se mira la de ESTA regla.
        assertThat(alertasDeLaRegla()).isEqualTo(1);
        UUID alertaId = salida.alertas().stream()
                .filter(a -> contar(
                                "SELECT count(*)::int FROM cumplimiento.alerta_monitoreo_lft WHERE id = ? AND regla_monitoreo_id = ?",
                                a,
                                regla)
                        == 1)
                .findFirst()
                .orElseThrow();
        assertThat(contar(
                        "SELECT count(*)::int FROM cumplimiento.alerta_monitoreo_lft WHERE id = ? AND estado = 'ABIERTA' AND severidad = 'ALTA' AND monto_involucrado = 2840.00 AND jsonb_exists(detalle, 'patron')",
                        alertaId))
                .isEqualTo(1);

        // De la alerta al caso y al reporte, por el camino que ya existe (CU-44).
        UUID analista = fixtura.usuario();
        UUID revisor = fixtura.usuario();
        var caso = transaccion.execute(t ->
                casoCU.abrirCaso(new EntradaCaso(List.of(alertaId), "Fraccionamiento detectado"), contexto(analista)));
        UUID ros = gobiernoFixtura.reporteSospechoso(titular);
        var decision = new CU44DecidirComoRevisor(
                new Datos(dsl),
                new CasoLftRepositorio(),
                new MonitoreoLftRepositorio(),
                new Outbox("cumplimiento"),
                Reloj.delSistema());
        transaccion.execute(t -> decision.decidir(
                new CU44DecidirComoRevisor.Entrada(caso.casoId(), "REPORTAR", CONCLUSION, ros),
                ContextoSesion.de(
                        revisor, "BACKOFFICE", new Traza(UUID.randomUUID().toString()))));
        assertThat(contar(
                        "SELECT count(*)::int FROM cumplimiento.caso_investigacion_lft WHERE id = ? AND decision = 'REPORTAR' AND reporte_operacion_sospechosa_id = ?",
                        caso.casoId(),
                        ros))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "limite · el mismo evento dos veces no duplica; justo en el umbral no cuenta como «debajo»; dos operaciones no alcanzan el minimo")
    void limite() {
        var detector =
                detector((u, d, h, s) -> Optional.of(List.of(new BigDecimal("950.00"), new BigDecimal("930.00"))));
        var evento = operacion("960.00");

        var primera = detector.procesar(evento);
        var repetida = detector.procesar(evento);
        assertThat(primera.resultado()).isEqualTo(Resultado.ALERTAS_LEVANTADAS);
        assertThat(repetida.resultado()).isEqualTo(Resultado.DUPLICADO);
        assertThat(alertasDeLaRegla()).isEqualTo(1);

        // Dominio puro, en el borde exacto: el monto igual al umbral NO es «por debajo», y dos no llegan a tres.
        var unica = FraccionamientoDeOperaciones.evaluar(
                List.of(new BigDecimal("1000.00"), new BigDecimal("950.00"), new BigDecimal("950.00")),
                new BigDecimal("1000.00"),
                3,
                new BigDecimal("0.9"));
        assertThat(unica).isEmpty();
        var tres = FraccionamientoDeOperaciones.evaluar(
                List.of(new BigDecimal("900.00"), new BigDecimal("900.00"), new BigDecimal("900.00")),
                new BigDecimal("1000.00"),
                3,
                new BigDecimal("0.9"));
        assertThat(tres).isPresent();
        assertThat(FraccionamientoDeOperaciones.diasDeLaVentana("3 dias")).contains(3);
        assertThat(FraccionamientoDeOperaciones.diasDeLaVentana("1 mes")).contains(30);
    }

    @Test
    @DisplayName(
            "invalido · sin patron no hay alerta; sin historial (caido o sin adaptador) no se decide ni se consume el evento")
    void invalido() {
        var sinPatron = detector((u, d, h, s) -> Optional.of(List.of(new BigDecimal("10.00"))));
        assertThat(sinPatron.procesar(operacion("20.00")).resultado()).isEqualTo(Resultado.SIN_ALERTA);
        assertThat(alertasDeLaRegla()).isZero();

        var evento = operacion("960.00");
        var caido = detector((u, d, h, s) -> Optional.empty());
        assertThat(caido.procesar(evento).resultado()).isEqualTo(Resultado.SIN_HISTORIAL);
        var sinAdaptador = detector(null);
        assertThat(sinAdaptador.procesar(evento).resultado()).isEqualTo(Resultado.SIN_HISTORIAL);
        assertThat(alertasDeLaRegla()).isZero();

        // El evento no quedo consumido: cuando el historial vuelve, el MISMO evento se procesa.
        var vuelve = detector((u, d, h, s) -> Optional.of(List.of(new BigDecimal("950.00"), new BigDecimal("930.00"))));
        assertThat(vuelve.procesar(evento).resultado()).isEqualTo(Resultado.ALERTAS_LEVANTADAS);
        assertThat(alertasDeLaRegla()).isEqualTo(1);

        // Una regla con una ventana que no se entiende no se evalua: no se inventa su lectura.
        assertThat(FraccionamientoDeOperaciones.diasDeLaVentana("DIA")).isEmpty();
    }
}

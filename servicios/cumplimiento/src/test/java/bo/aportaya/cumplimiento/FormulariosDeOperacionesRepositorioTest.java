package bo.aportaya.cumplimiento;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.cumplimiento.aplicacion.CU41RegistrarPcc01;
import bo.aportaya.cumplimiento.aplicacion.ConsultarFormulariosDeOperaciones;
import bo.aportaya.cumplimiento.aplicacion.ConsultarFormulariosDeOperaciones.Pagina;
import bo.aportaya.cumplimiento.aplicacion.ConsultarFormulariosDeOperaciones.Pedido;
import bo.aportaya.cumplimiento.dominio.FormulariosDeOperaciones.Formulario;
import bo.aportaya.cumplimiento.infraestructura.FormulariosDeOperacionesRepositorio;
import bo.aportaya.cumplimiento.infraestructura.MedicionCorregidaRepositorio;
import bo.aportaya.cumplimiento.infraestructura.OperacionRelevanteRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Lo que lee Cumplimiento, contra la base real con {@code svc_cumplimiento}: formularios, rastro y control. */
class FormulariosDeOperacionesRepositorioTest extends EscenarioDeUmbrales {

    private static final String RASTROS =
            """
            SELECT count(*)::int FROM comun.registro_acceso_datos
             WHERE usuario_consultor_id = ? AND usuario_afectado_id = ?
            """;

    private ConsultarFormulariosDeOperaciones consulta;
    private UUID oficial;

    @BeforeEach
    void armarConsulta() {
        consulta = new ConsultarFormulariosDeOperaciones(
                new Datos(dsl),
                new FormulariosDeOperacionesRepositorio(),
                new MedicionCorregidaRepositorio(),
                Reloj.delSistema(),
                400,
                5);
        oficial = fixtura.usuario();
    }

    private static Pedido pedido(boolean sinDeclaracion, String formulario, int limite, Pagina previa) {
        return new Pedido(
                Optional.of("2026-11"),
                List.of(formulario),
                sinDeclaracion,
                previa == null ? Optional.empty() : previa.proximoAntesDe(),
                previa == null ? Optional.empty() : previa.proximoAntesDeId(),
                limite);
    }

    private Pagina leer(String rol, Pedido pedido) {
        var ctx = ContextoSesion.de(oficial, rol, new Traza(UUID.randomUUID().toString()));
        return transaccion.execute(t -> consulta.formularios(pedido, ctx, "127.0.0.1"));
    }

    private ConsultarFormulariosDeOperaciones.Control control(String rol) {
        var ctx = ContextoSesion.de(oficial, rol, new Traza(UUID.randomUUID().toString()));
        return transaccion.execute(t -> consulta.control(ctx, "127.0.0.1"));
    }

    private Optional<Formulario> elDe(Pagina pagina, UUID transaccion) {
        return pagina.items().stream()
                .filter(f -> f.transaccionId().equals(transaccion))
                .findFirst();
    }

    @Test
    @DisplayName("el oficial ve el formulario con su declaracion pendiente, el titular enmascarado y deja un rastro")
    void formularioConRastro() {
        UUID carga = confirmar("RECARGA", "1500.00", 0);
        avisar(carga);
        UUID segunda = confirmar("RECARGA", "1200.00", 1);
        avisar(segunda);

        var pagina = leer("BACKOFFICE", pedido(true, "PCC-01", 100, null));
        assertThat(elDe(pagina, carga)).hasValueSatisfying(f -> {
            assertThat(f.declaracion()).isEqualTo("PENDIENTE");
            assertThat(f.monto()).isEqualByComparingTo("1500.00");
            assertThat(f.moneda()).isEqualTo("USD");
            assertThat(f.periodo()).isEqualTo("2026-11");
            assertThat(f.titularEnmascarado())
                    .isEqualTo("****" + usuario.toString().substring(32));
        });
        assertThat(elDe(pagina, segunda)).isPresent();
        // Dos formularios de la misma persona en la pagina: una sola fila de rastro.
        assertThat(contar(RASTROS, oficial, usuario)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "la declaracion que llega despues no edita el registro: se une por la operacion y deja de estar pendiente")
    void declaracionPosterior() {
        UUID carga = confirmar("RECARGA", "1500.00", 0);
        avisar(carga);
        int antes = sinDeclaracion();
        assertThat(antes).isPositive();
        var u = new CU41RegistrarPcc01.EntradaUmbral(
                usuario,
                carga,
                "CARGA_BILLETERA",
                new java.math.BigDecimal("1500.00"),
                "USD",
                null,
                java.math.BigDecimal.ZERO,
                null,
                null,
                DIA,
                mediodia(0),
                false,
                null,
                null,
                null);
        var ctx = ContextoSesion.de(
                oficial, "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
        transaccion.execute(t -> pccCU.declarar(
                new CU41RegistrarPcc01.EntradaDeclaracion(u, "SALARIO", "Ahorro del grupo", "Dato sintetico"), ctx));

        assertThat(elDe(leer("BACKOFFICE", pedido(false, "PCC-01", 100, null)), carga))
                .hasValueSatisfying(f -> assertThat(f.declaracion()).isEqualTo("DECLARADA"));
        assertThat(sinDeclaracion()).isEqualTo(antes - 1);
        assertThat(registradas("PCC-01")).containsExactly(carga);
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM cumplimiento.declaracion_origen_fondos
                         WHERE transaccion_id = ? AND origen = 'SALARIO' AND destino = 'Ahorro del grupo'
                        """,
                        carga))
                .isEqualTo(1);
    }

    private int sinDeclaracion() {
        return transaccion.execute(
                t -> new OperacionRelevanteRepositorio().sinDeclaracion(dslFixtura, "2026-11", "PCC-01"));
    }

    @Test
    @DisplayName("limite: los ROG no exigen declaracion y no aparecen entre los pendientes; el cursor no repite")
    void rogYCursor() {
        UUID a = confirmar("TRANSFERENCIA_P2P", "1500.00", 0);
        UUID b = confirmar("TRANSFERENCIA_P2P", "1500.00", 1);
        avisar(a);
        avisar(b);
        assertThat(elDe(leer("BACKOFFICE", pedido(false, "ROG-03", 100, null)), a))
                .hasValueSatisfying(f -> assertThat(f.declaracion()).isEqualTo("NO_CORRESPONDE"));
        assertThat(elDe(leer("BACKOFFICE", pedido(true, "ROG-03", 100, null)), a))
                .isEmpty();

        var primera = leer("BACKOFFICE", pedido(false, "ROG-03", 1, null));
        var siguiente = leer("BACKOFFICE", pedido(false, "ROG-03", 1, primera));
        assertThat(primera.items()).hasSize(1);
        assertThat(siguiente.items()).hasSize(1).doesNotContainAnyElementsOf(primera.items());
    }

    @Test
    @DisplayName("rls: con la sesion de una persona no sale nada, ni aunque llegara al caso de uso, y no deja rastro")
    void unaPersonaNoVe() {
        avisar(confirmar("RECARGA", "1500.00", 0));
        UUID pendiente = confirmar("RECARGA", "9000.00", "BOB", mediodia(0));
        avisar(pendiente);
        assertThat(leer("PARTICIPANTE", pedido(false, "PCC-01", 100, null)).items())
                .isEmpty();
        assertThat(control("PARTICIPANTE").totalSinMedir()).isZero();
        assertThat(contar(RASTROS, oficial, usuario)).isZero();
        assertThat(control("BACKOFFICE").totalSinMedir()).isEqualTo(1);
    }

    @Test
    @DisplayName("si el rastro no se puede escribir no se muestra nada")
    void sinRastroNoHayLectura() {
        avisar(confirmar("RECARGA", "1500.00", 0));
        var ctx = ContextoSesion.de(
                oficial, "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
        assertThatThrownBy(() ->
                        transaccion.execute(t -> consulta.formularios(pedido(false, "PCC-01", 100, null), ctx, " ")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("el control dice que operacion no se pudo medir y por que, y se vacia al resolverse")
    void controlDePendientes() {
        UUID carga = confirmar("RECARGA", "9000.00", "BOB", mediodia(0));
        avisar(carga);
        assertThat(control("BACKOFFICE").sinMedir()).singleElement().satisfies(o -> {
            assertThat(o.transaccionId()).isEqualTo(carga);
            assertThat(o.estado()).isEqualTo("PENDIENTE_TIPO_CAMBIO");
        });
        cotizacion("2026-11-08", "6.96");
        puestaAlDia().ejecutar();
        assertThat(control("BACKOFFICE").totalSinMedir()).isZero();
        assertThat(control("BACKOFFICE").totalSinFormulario()).isZero();
    }

    @Test
    @DisplayName("lo anterior a la vigencia de los umbrales se cuenta aparte, con la fecha, y no como falla")
    void anterioresALaVigencia() {
        LocalDate vigencia = control("BACKOFFICE").vigenciaDesde().orElseThrow();
        UUID vieja = confirmar(
                "RECARGA", "9000.00", "USD", vigencia.minusDays(1).atTime(12, 0).atOffset(ZoneOffset.UTC));
        avisar(vieja);
        assertThat(estado(vieja)).isEqualTo("PENDIENTE_UMBRAL");
        assertThat(control("BACKOFFICE").totalAnteriores()).isEqualTo(1);
        assertThat(control("BACKOFFICE").totalSinMedir()).isZero();
        assertThat(control("BACKOFFICE").sinMedir()).isEmpty();
    }

    @Test
    @DisplayName("rechaza: periodo o formulario que no existen y un cursor a medias, con AP-CU41-05")
    void filtroInvalido() {
        for (Pedido malo : List.of(
                new Pedido(Optional.of("2026-13"), List.of(), false, Optional.empty(), Optional.empty(), 10),
                new Pedido(Optional.empty(), List.of("PCC-99"), false, Optional.empty(), Optional.empty(), 10),
                new Pedido(
                        Optional.empty(), List.of(), false, Optional.of(OffsetDateTime.now()), Optional.empty(), 10))) {
            assertThatThrownBy(() -> leer("BACKOFFICE", malo))
                    .isInstanceOfSatisfying(
                            ErrorDeNegocio.class,
                            e -> assertThat(e.codigo().toString()).isEqualTo("AP-CU41-05"));
        }
    }
}

package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.ApelacionDelDescargo.EntradaApelacion;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaDeclaracion;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaDescargo;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaResolucion;
import bo.aportaya.garantia.aplicacion.CU27RestringirDeudor.EntradaRestriccion;
import bo.aportaya.garantia.aplicacion.ConsultarExpediente.ExpedienteNoEncontrado;
import bo.aportaya.garantia.aplicacion.ConsultarMisExpedientes;
import bo.aportaya.garantia.aplicacion.RegistrarAvisoGuardado;
import bo.aportaya.garantia.aplicacion.VistoEnLaApp;
import bo.aportaya.garantia.dominio.AvisoGuardado;
import bo.aportaya.garantia.dominio.AvisoGuardado.Tipo;
import bo.aportaya.garantia.dominio.Firmeza.Situacion;
import bo.aportaya.garantia.dominio.PlazoDelExpediente;
import bo.aportaya.garantia.infraestructura.ApelacionRepositorio;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio;
import bo.aportaya.garantia.infraestructura.LecturaDeExpedientes;
import bo.aportaya.garantia.infraestructura.LecturaDeMisExpedientes;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Condicion 66 · la persona lee SUS expedientes, con el rol real del servicio (la politica de fila cuenta). */
class CU25MisExpedientesTest extends BaseDeGarantia {

    private ConsultarMisExpedientes mios;

    @BeforeEach
    void armarLectura() {
        var expedientes = new ExpedienteRepositorio();
        mios = new ConsultarMisExpedientes(
                new Datos(dsl),
                new LecturaDeMisExpedientes(expedientes),
                new LecturaDeExpedientes(),
                firmeza,
                RELOJ,
                new VistoEnLaApp(expedientes, firmeza, RELOJ, SIN_FERIADOS, 5, 5));
        RELOJ.desplazar(Duration.ZERO);
    }

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private UUID abrir(UUID usuario, CU25DeclararIncumplimiento cu) {
        var e = fixtura.escenario(usuario);
        return transaccion
                .execute(t -> cu.declarar(
                        new EntradaDeclaracion(
                                "EXP-" + UUID.randomUUID().toString().substring(0, 8),
                                usuario,
                                e.participanteId(),
                                e.grupoId(),
                                e.periodoId(),
                                e.cupoId(),
                                e.obligacionId(),
                                "APORTE_IMPAGO",
                                "GRAVE",
                                "AUTOMATICO_VENCIMIENTO",
                                Dinero.de("300.00", Moneda.BOB),
                                30,
                                true,
                                "LOG_SISTEMA",
                                "Vencido y sin pago",
                                null,
                                null),
                        ComoElServicio.operador(contextoDe(fixtura.usuario()))))
                .expedienteId();
    }

    private ConsultarMisExpedientes.MiCaso leer(UUID expediente, ContextoSesion quien) {
        return transaccion.execute(t -> mios.uno(expediente, quien));
    }

    @Test
    @DisplayName(
            "Dada una persona con un expediente abierto · Cuando consulta los suyos · Entonces ve el motivo, el monto, la fecha limite, la evidencia y la cuota para pagarla")
    void veElSuyo() {
        UUID yo = fixtura.usuario();
        UUID expediente = abrir(yo, expedienteCU);

        var caso = leer(expediente, contextoDe(yo));

        assertThat(caso.situacion()).isEqualTo(Situacion.EN_PLAZO_DE_DESCARGO);
        assertThat(caso.descargoHasta()).isNotNull();
        assertThat(caso.obligacionId()).isNotNull();
        assertThat(caso.evidencias()).singleElement().satisfies(x -> assertThat(x.descripcion())
                .isEqualTo("Vencido y sin pago"));
        assertThat(caso.descargo()).isEmpty();
    }

    @Test
    @DisplayName(
            "Dado un descargo rechazado y apelado · Cuando la persona vuelve a leer su expediente · Entonces ve lo que escribio y lo que le contestaron")
    void veLasRespuestas() {
        UUID yo = fixtura.usuario();
        ContextoSesion suyo = contextoDe(yo);
        UUID expediente = abrir(yo, expedienteCU);
        transaccion.execute(
                t -> expedienteCU.presentarDescargo(new EntradaDescargo(expediente, "Pague el lunes", "[]"), suyo));
        transaccion.execute(t -> expedienteCU.resolverDescargo(
                new EntradaResolucion(expediente, false, "No figura"),
                ComoElServicio.operador(contextoDe(fixtura.usuario()))));

        assertThat(leer(expediente, suyo)).satisfies(c -> {
            assertThat(c.situacion()).isEqualTo(Situacion.EN_PLAZO_DE_APELACION);
            assertThat(c.apelarHasta()).isNotNull();
            assertThat(c.descargo().orElseThrow().resolucion()).isEqualTo("No figura");
        });
        transaccion.execute(t -> apelacionCU.apelar(new EntradaApelacion(expediente, "Miren el extracto"), suyo));

        assertThat(leer(expediente, suyo)).satisfies(c -> {
            assertThat(c.situacion()).isEqualTo(Situacion.EN_APELACION);
            assertThat(c.apelacion().orElseThrow().argumento()).isEqualTo("Miren el extracto");
        });
    }

    @Test
    @DisplayName(
            "Dados varios expedientes de una persona, alguno sin constancia del aviso · Cuando los lista por paginas · Entonces vienen del mas nuevo al mas viejo y el que no tiene constancia va sin fecha limite")
    void sinFechaYPaginada() {
        UUID yo = fixtura.usuario();
        UUID viejo = abrir(yo, expedienteCU);
        UUID nuevo = abrir(yo, expedienteSinAvisoCU);
        ContextoSesion suyo = contextoDe(yo);

        var primera = transaccion.execute(t -> mios.listar(1, 1, suyo));
        assertThat(primera.items().get(0).descargoHasta())
                .as("ver la lista no es abrir el caso")
                .isNull();
        var segunda = transaccion.execute(t -> mios.listar(2, 1, suyo));
        assertThat(primera.total()).isEqualTo(2);
        assertThat(primera.items().get(0).expedienteId()).isEqualTo(nuevo);
        assertThat(segunda.items().get(0).expedienteId()).isEqualTo(viejo);
    }

    @Test
    @DisplayName(
            "Dado un expediente ajeno · Cuando otra persona, o un operador que ve todos, lo pide por la via de los propios · Entonces recibe 404 como si no existiera")
    void elAjenoNoExiste() {
        UUID ajeno = abrir(fixtura.usuario(), expedienteCU);
        UUID ajenoSinAviso = abrir(fixtura.usuario(), expedienteSinAvisoCU);
        ContextoSesion otra = contextoDe(fixtura.usuario());
        ContextoSesion operador = ComoElServicio.operador(contextoDe(fixtura.usuario()));

        for (ContextoSesion quien : new ContextoSesion[] {otra, operador}) {
            assertThatThrownBy(() -> leer(ajeno, quien)).isInstanceOf(ExpedienteNoEncontrado.class);
            assertThatThrownBy(() -> leer(ajenoSinAviso, quien)).isInstanceOf(ExpedienteNoEncontrado.class);
            assertThat(transaccion.execute(t -> mios.listar(1, 25, quien)).items())
                    .isEmpty();
        }
        assertThatThrownBy(() -> leer(UUID.randomUUID(), otra)).isInstanceOf(ExpedienteNoEncontrado.class);
        assertThat(constancias(ajenoSinAviso)).as("mirarlo otro no prueba nada").isZero();
    }

    private int constancias(UUID expediente) {
        return contar(
                "SELECT count(*)::int FROM garantia.constancia_aviso_expediente WHERE registro_id = ?", expediente);
    }

    @Test
    @DisplayName(
            "Dado un expediente sin constancia de su aviso · Cuando la persona abre su detalle en la app, dos veces a la vez y otra vez mas tarde · Entonces queda una sola constancia y el plazo corre entero desde la primera")
    void abrirloDejaConstancia() throws Exception {
        UUID yo = fixtura.usuario();
        ContextoSesion suyo = contextoDe(yo);
        UUID expediente = abrir(yo, expedienteSinAvisoCU);
        RELOJ.desplazar(Duration.ofDays(20));
        var esperado = PlazoDelExpediente.limite(RELOJ.ahora().atOffset(ZoneOffset.UTC), 5, SIN_FERIADOS);

        Callable<ConsultarMisExpedientes.MiCaso> mirar = () -> leer(expediente, suyo);
        try (var hilos = Executors.newFixedThreadPool(2)) {
            for (var caso : hilos.invokeAll(List.of(mirar, mirar))) {
                assertThat(caso.get().descargoHasta()).isEqualTo(esperado);
            }
        }
        RELOJ.desplazar(Duration.ofDays(22));
        assertThat(leer(expediente, suyo).descargoHasta())
                .as("volver a mirarlo no mueve la fecha")
                .isEqualTo(esperado);
        assertThat(constancias(expediente)).isEqualTo(1);
        assertThat(contar(
                        """
                        SELECT count(*)::int FROM garantia.historial_estado_incumplimiento
                         WHERE registro_id = ? AND ejecutado_por = ? AND motivo LIKE 'La persona abrio%'
                        """,
                        expediente, yo))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un descargo rechazado sin constancia de su aviso · Cuando la persona abre su expediente en la app · Entonces el plazo para apelar corre entero desde ahi")
    void abrirElRechazoDejaConstancia() {
        UUID yo = fixtura.usuario();
        ContextoSesion suyo = contextoDe(yo);
        UUID expediente = abrir(yo, expedienteSinAvisoCU);
        transaccion.execute(
                t -> expedienteSinAvisoCU.presentarDescargo(new EntradaDescargo(expediente, "Pague", "[]"), suyo));
        transaccion.execute(t -> expedienteSinAvisoCU.resolverDescargo(
                new EntradaResolucion(expediente, false, "No figura"),
                ComoElServicio.operador(contextoDe(fixtura.usuario()))));
        RELOJ.desplazar(Duration.ofDays(20));

        assertThat(leer(expediente, suyo)).satisfies(c -> {
            assertThat(c.situacion()).isEqualTo(Situacion.EN_PLAZO_DE_APELACION);
            assertThat(c.apelarHasta())
                    .isEqualTo(PlazoDelExpediente.limite(RELOJ.ahora().atOffset(ZoneOffset.UTC), 5, SIN_FERIADOS));
        });
    }

    private AvisoGuardado aviso(UUID expediente, UUID persona, OffsetDateTime cuando, OffsetDateTime mostrada) {
        return new AvisoGuardado(
                UUID.randomUUID(),
                UUID.randomUUID(),
                Tipo.DESCARGO_HABILITADO,
                expediente,
                persona,
                cuando,
                Optional.of(mostrada));
    }

    @Test
    @DisplayName(
            "Dada una persona que abrio su caso en la app y recibio el aviso tres dias despues, con una fecha posterior · Cuando presenta su descargo dentro de la fecha que le dijo el aviso · Entonces el descargo entra, antes no se la puede restringir y un aviso repetido no estira el plazo")
    void valeLaFechaMasTardia() {
        UUID yo = fixtura.usuario();
        ContextoSesion suyo = contextoDe(yo);
        UUID expediente = abrir(yo, expedienteSinAvisoCU);
        var limiteDeLaApp = leer(expediente, suyo).descargoHasta();
        var avisos = new RegistrarAvisoGuardado(
                new Datos(dsl), new ExpedienteRepositorio(), new ApelacionRepositorio(), RELOJ, SIN_FERIADOS, 5, 5);

        RELOJ.desplazar(Duration.ofDays(3));
        var tercerDia = RELOJ.ahora().atOffset(ZoneOffset.UTC);
        var mostrada = PlazoDelExpediente.limite(tercerDia, 5, SIN_FERIADOS);
        RegistrarAvisoGuardado.Resultado primero =
                transaccion.execute(t -> avisos.registrar(aviso(expediente, yo, tercerDia, mostrada)));
        assertThat(primero).isEqualTo(RegistrarAvisoGuardado.Resultado.REGISTRADO);
        RELOJ.desplazar(Duration.ofDays(6));
        var sextoDia = RELOJ.ahora().atOffset(ZoneOffset.UTC);
        RegistrarAvisoGuardado.Resultado repetido = transaccion.execute(t -> avisos.registrar(
                aviso(expediente, yo, sextoDia, PlazoDelExpediente.limite(sextoDia, 5, SIN_FERIADOS))));
        assertThat(repetido).isEqualTo(RegistrarAvisoGuardado.Resultado.YA_CONSTABA);

        RELOJ.desplazar(Duration.ofDays(7));
        assertThat(RELOJ.ahora().atOffset(ZoneOffset.UTC))
                .isAfter(limiteDeLaApp)
                .isBefore(mostrada);
        assertThat(leer(expediente, suyo).descargoHasta()).isEqualTo(mostrada);
        assertThatThrownBy(() -> transaccion.execute(t -> restriccionCU.restringir(
                        new EntradaRestriccion(expediente, "LIMITADO", "Cuota impaga", Optional.empty()),
                        ComoElServicio.operador(contextoDe(fixtura.usuario())))))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("todavia no esta firme");
        assertThat(rechazaLaBase(
                        """
                        INSERT INTO garantia.lista_restriccion_interna
                            (usuario_id, registro_origen_id, motivo, nivel_restriccion, monto_adeudado, incluido_en)
                        VALUES (?, ?, 'Directo', 'LIMITADO', 300.00, now() + interval '7 days')
                        """,
                        yo,
                        expediente))
                .as("en la base tambien vale la mas tardia, aunque la otra ya vencio")
                .contains("R-GAR-21");
        var tarde = new CU25DeclararIncumplimiento(
                new Datos(dsl), new ExpedienteRepositorio(), new Outbox("garantia"), RELOJ, SIN_FERIADOS, 5, 5);
        assertThat(transaccion
                        .execute(t -> tarde.presentarDescargo(new EntradaDescargo(expediente, "Pague", "[]"), suyo))
                        .esNuevo())
                .isTrue();
    }
}

package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaDeclaracion;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaDescargo;
import bo.aportaya.garantia.aplicacion.CU25DeclararIncumplimiento.EntradaResolucion;
import bo.aportaya.garantia.aplicacion.CU27RestringirDeudor.EntradaRestriccion;
import bo.aportaya.garantia.aplicacion.RegistrarAvisoGuardado.AvisoQueNoCorresponde;
import bo.aportaya.garantia.aplicacion.RegistrarAvisoGuardado.Resultado;
import bo.aportaya.garantia.dominio.AvisoGuardado;
import bo.aportaya.garantia.dominio.AvisoGuardado.Tipo;
import bo.aportaya.garantia.dominio.Firmeza.Situacion;
import bo.aportaya.garantia.dominio.PlazoDelExpediente;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Condicion 66 · R-GAR-21, contra Postgres real y con el rol del servicio: el plazo para defenderse corre desde que consta
 * que el aviso se guardo. Sin constancia nadie queda firme ni restringido, por mas tiempo que pase.
 */
class CU25ConstanciaDelAvisoTest extends BaseDeGarantia {

    private static final Duration UN_ANIO = Duration.ofDays(365);

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    private record Caso(UUID usuario, UUID expedienteId, ContextoSesion suyo, ContextoSesion gestor) {}

    private Caso sinAviso() {
        UUID usuario = fixtura.usuario();
        var e = fixtura.escenario(usuario);
        ContextoSesion gestor = contextoDe(fixtura.usuario());
        var salida = transaccion.execute(t -> expedienteSinAvisoCU.declarar(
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
                ComoElServicio.operador(gestor)));
        return new Caso(usuario, salida.expedienteId(), contextoDe(usuario), gestor);
    }

    private static AvisoGuardado aviso(Caso c, Tipo tipo, OffsetDateTime guardadoEn) {
        return new AvisoGuardado(
                UUID.randomUUID(),
                UUID.randomUUID(),
                tipo,
                c.expedienteId(),
                c.usuario(),
                guardadoEn,
                Optional.empty());
    }

    private Resultado registrar(AvisoGuardado a) {
        return transaccion.execute(t -> avisosCU.registrar(a));
    }

    private Situacion situacion(Caso c, Duration desdeAhora) {
        return transaccion.execute(t -> new Datos(dsl)
                .conContexto(
                        c.gestor(),
                        d -> Datos.comoSistema(
                                d,
                                () -> firmeza.de(
                                        d,
                                        new ExpedienteRepositorio()
                                                .ver(d, c.expedienteId())
                                                .orElseThrow(),
                                        ahora().plus(desdeAhora)))));
    }

    private static OffsetDateTime ahora() {
        return OffsetDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
    }

    private void rechazarElDescargo(Caso c) {
        transaccion.execute(t -> expedienteSinAvisoCU.presentarDescargo(
                new EntradaDescargo(c.expedienteId(), "Pague por otro medio", "[]"), c.suyo()));
        transaccion.execute(t -> expedienteSinAvisoCU.resolverDescargo(
                new EntradaResolucion(c.expedienteId(), false, "El comprobante no coincide"),
                ComoElServicio.operador(c.gestor())));
    }

    private int constancias(Caso c) {
        return contar(
                "SELECT count(*)::int FROM garantia.constancia_aviso_expediente WHERE registro_id = ?",
                c.expedienteId());
    }

    @Test
    @DisplayName(
            "Dado un expediente sin constancia de que el aviso a la persona se guardo · Cuando pasa un año · Entonces no queda firme, no se puede restringir a la persona y todavia puede responder")
    void sinConstanciaNoCorre() {
        Caso c = sinAviso();

        assertThat(situacion(c, UN_ANIO)).isEqualTo(Situacion.EN_PLAZO_DE_DESCARGO);
        RELOJ.desplazar(UN_ANIO);
        assertThatThrownBy(() -> transaccion.execute(t -> restriccionCU.restringir(
                        new EntradaRestriccion(c.expedienteId(), "LIMITADO", "Cuota impaga", Optional.empty()),
                        ComoElServicio.operador(c.gestor()))))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("todavia no esta firme");
        transaccion.execute(t -> expedienteSinAvisoCU.presentarDescargo(
                new EntradaDescargo(c.expedienteId(), "Recien me entero", "[]"), c.suyo()));
        assertThat(situacion(c, UN_ANIO)).isEqualTo(Situacion.DESCARGO_SIN_RESOLVER);
    }

    @Test
    @DisplayName(
            "Dado un aviso que se guardo tres dias despues de abrir el expediente · Cuando garantia recibe la constancia · Entonces los cinco dias habiles corren enteros desde que el aviso se guardo")
    void avisoTardio() {
        Caso c = sinAviso();
        var guardado = ahora().plusDays(3);

        assertThat(registrar(aviso(c, Tipo.DESCARGO_HABILITADO, guardado))).isEqualTo(Resultado.REGISTRADO);

        assertThat(situacion(c, Duration.ofDays(8).minusHours(1))).isEqualTo(Situacion.EN_PLAZO_DE_DESCARGO);
        assertThat(situacion(c, Duration.ofDays(9))).isEqualTo(Situacion.FIRME);
        assertThat(conLimite(c, PlazoDelExpediente.limite(guardado, 5, SIN_FERIADOS)))
                .isEqualTo(1);
    }

    private AvisoGuardado habilitado(UUID expediente, UUID usuario, OffsetDateTime mostrada) {
        return new AvisoGuardado(
                UUID.randomUUID(),
                UUID.randomUUID(),
                Tipo.DESCARGO_HABILITADO,
                expediente,
                usuario,
                ahora(),
                Optional.ofNullable(mostrada));
    }

    private int conLimite(Caso c, OffsetDateTime limite) {
        return contar(
                "SELECT count(*)::int FROM garantia.constancia_aviso_expediente WHERE registro_id = ? AND limite = ?::timestamptz",
                c.expedienteId(),
                limite.toString());
    }

    @Test
    @DisplayName(
            "Dado un aviso guardado que le mostro una fecha a la persona · Cuando esa fecha es distinta de la calculada · Entonces vale la mas tardia y nunca se le quitan dias")
    void valeLaFechaMasTarde() {
        var contado = PlazoDelExpediente.limite(ahora(), 5, SIN_FERIADOS);
        for (var mostrada : List.of(contado.plusDays(2), contado.minusDays(2))) {
            Caso c = sinAviso();
            registrar(habilitado(c.expedienteId(), c.usuario(), mostrada));
            assertThat(conLimite(c, mostrada.isAfter(contado) ? mostrada : contado))
                    .isEqualTo(1);
        }
    }

    @Test
    @DisplayName(
            "Dado un plazo de descargo vencido desde que el aviso se guardo · Cuando la persona presenta el descargo · Entonces se rechaza con AP-CU25-02")
    void descargoFueraDePlazo() {
        Caso c = sinAviso();
        registrar(aviso(c, Tipo.DESCARGO_HABILITADO, ahora().minusDays(7)));

        assertThatThrownBy(() -> transaccion.execute(t -> expedienteSinAvisoCU.presentarDescargo(
                        new EntradaDescargo(c.expedienteId(), "Tarde", "[]"), c.suyo())))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("vencio");
    }

    @Test
    @DisplayName(
            "Dado un descargo rechazado · Cuando todavia no consta que el aviso del rechazo se guardo · Entonces el plazo para apelar no corre y empieza recien con su constancia")
    void apelacionDesdeSuAviso() {
        Caso c = sinAviso();
        registrar(aviso(c, Tipo.DESCARGO_HABILITADO, ahora()));
        rechazarElDescargo(c);

        assertThat(situacion(c, UN_ANIO)).isEqualTo(Situacion.EN_PLAZO_DE_APELACION);

        assertThat(registrar(aviso(c, Tipo.DESCARGO_RESUELTO, ahora()))).isEqualTo(Resultado.REGISTRADO);
        assertThat(situacion(c, PLAZO_DE_APELACION.minusHours(1))).isEqualTo(Situacion.EN_PLAZO_DE_APELACION);
        assertThat(situacion(c, PLAZO_DE_APELACION.plusDays(1))).isEqualTo(Situacion.FIRME);
    }

    @Test
    @DisplayName(
            "Dada una constancia ya registrada · Cuando llega el mismo mensaje otra vez u otro mas tarde · Entonces la fecha limite no se mueve")
    void laPrimeraFijaLaFecha() {
        Caso c = sinAviso();
        var primero = aviso(c, Tipo.DESCARGO_HABILITADO, ahora());

        assertThat(registrar(primero)).isEqualTo(Resultado.REGISTRADO);
        assertThat(registrar(primero)).isEqualTo(Resultado.DUPLICADO);
        assertThat(registrar(aviso(c, Tipo.DESCARGO_HABILITADO, ahora().plusDays(30))))
                .isEqualTo(Resultado.YA_CONSTABA);
        assertThat(constancias(c)).isEqualTo(1);
        assertThat(situacion(c, PLAZO_DE_DESCARGO.plusDays(1))).isEqualTo(Situacion.FIRME);
    }

    @Test
    @DisplayName(
            "Dados dos avisos distintos del mismo expediente · Cuando garantia los procesa a la vez · Entonces queda una sola constancia")
    void aLaVez() throws Exception {
        Caso c = sinAviso();
        Callable<Resultado> uno = () -> registrar(aviso(c, Tipo.DESCARGO_HABILITADO, ahora()));
        try (var hilos = Executors.newFixedThreadPool(2)) {
            var salidas = hilos.invokeAll(List.of(uno, uno));
            assertThat(List.of(salidas.get(0).get(), salidas.get(1).get()))
                    .containsExactlyInAnyOrder(Resultado.REGISTRADO, Resultado.YA_CONSTABA);
        }
        assertThat(constancias(c)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un aviso guardado para otra persona o de un expediente que no existe · Cuando garantia lo procesa · Entonces no anota ninguna constancia")
    void avisoQueNoCorresponde() {
        Caso c = sinAviso();
        var deOtra = habilitado(c.expedienteId(), fixtura.usuario(), null);
        assertThatThrownBy(() -> registrar(deOtra)).isInstanceOf(AvisoQueNoCorresponde.class);
        var inexistente = habilitado(UUID.randomUUID(), c.usuario(), null);
        assertThatThrownBy(() -> registrar(inexistente)).isInstanceOf(AvisoQueNoCorresponde.class);
        assertThat(constancias(c)).isZero();
    }

    @Test
    @DisplayName(
            "Dado un expediente sin descargo rechazado · Cuando llega el aviso de descargo resuelto · Entonces no se abre ningun plazo de apelacion")
    void sinRechazoNoHayPlazo() {
        Caso c = sinAviso();
        assertThat(registrar(aviso(c, Tipo.DESCARGO_RESUELTO, ahora()))).isEqualTo(Resultado.SIN_PLAZO);
        assertThat(constancias(c)).isZero();
    }

    @Test
    @DisplayName("rls · la persona no puede anotarse, mover ni borrar su constancia; la base lo impide")
    void laPersonaNoLaEscribe() {
        Caso c = sinAviso();
        assertThatThrownBy(() -> transaccion.execute(t -> new Datos(dsl)
                        .conContexto(
                                c.suyo(),
                                d -> d.execute(
                                        """
                                INSERT INTO garantia.constancia_aviso_expediente
                                    (registro_id, tipo, guardado_en, limite, evento_id)
                                VALUES (?, 'DESCARGO_HABILITADO', now(), now() + interval '9 years', ?)
                                """,
                                        c.expedienteId(),
                                        UUID.randomUUID()))))
                .hasStackTraceContaining("row-level security");
        registrar(aviso(c, Tipo.DESCARGO_HABILITADO, ahora()));
        assertThat(rechazaLaBase(
                        """
                        UPDATE garantia.constancia_aviso_expediente
                        SET limite = limite + interval '1 day' WHERE registro_id = ?
                        """,
                        c.expedienteId()))
                .isNotEmpty();
        assertThat(rechazaLaBase(
                        "DELETE FROM garantia.constancia_aviso_expediente WHERE registro_id = ?", c.expedienteId()))
                .isNotEmpty();
    }
}

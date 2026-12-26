package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente.CuotaEnMora;
import bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente.Resultado;
import bo.aportaya.garantia.aplicacion.AvisarDeNuevo;
import bo.aportaya.garantia.aplicacion.ConsultarAtrasosDelGrupo;
import bo.aportaya.garantia.dominio.puertos.ObligacionesEnMora;
import bo.aportaya.garantia.infraestructura.ApelacionRepositorio;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio;
import bo.aportaya.garantia.infraestructura.ExpedientesDeAtrasoRepositorio;
import bo.aportaya.garantia.infraestructura.ExpedientesSinConstancia;
import bo.aportaya.garantia.infraestructura.LecturaDeMisExpedientes;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Dinero;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Moneda;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R-GAR-24 · el aviso de mora que no se pudo resolver al llegar no se pierde, y nadie se entera antes de confirmarlo. */
class CU25ColaDeAvisosDeMoraTest extends BaseDeAvisoDeMora {

    private static final ObligacionesEnMora CAIDO = id -> ObligacionesEnMora.Resultado.sinRespuesta();

    private static LocalDate hoy() {
        return Reloj.delSistema().hoy();
    }

    private static Reloj dentroDe(Duration tiempo) {
        return Reloj.fijo(Instant.now().plus(tiempo));
    }

    private static ContextoSesion sistema() {
        return ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
    }

    /** Se abrio, y aportes se cayo antes de poder confirmarlo. */
    private CuotaEnMora abiertoSinConfirmar(Caso c) {
        var cuota = cuota(c, UUID.randomUUID());
        var preguntas = new java.util.concurrent.atomic.AtomicInteger();
        assertThat(enDosTransacciones(
                        cuota, c, id -> (preguntas.getAndIncrement() == 0 ? seDebe(cuota) : CAIDO).de(id)))
                .isEqualTo(Resultado.EN_ESPERA);
        assertThat(expedientes(cuota.obligacionId())).isEqualTo(1);
        return cuota;
    }

    private AvisarDeNuevo avisarDeNuevo(Reloj reloj) {
        return new AvisarDeNuevo(
                new Datos(dsl),
                transaccion,
                new ExpedientesSinConstancia(),
                new ExpedienteRepositorio(),
                new ApelacionRepositorio(),
                firmeza,
                new Outbox("garantia"),
                reloj,
                SIN_FERIADOS,
                5,
                5,
                Duration.ofHours(6),
                50);
    }

    private static UUID expedienteDe(CuotaEnMora cuota) {
        return (UUID) dslFixtura.fetchValue(
                "SELECT id FROM garantia.registro_incumplimiento WHERE obligacion_id = ? ORDER BY detectado_en DESC LIMIT 1",
                cuota.obligacionId());
    }

    private long loQueVeLaPersona(Caso c) {
        var mios = new LecturaDeMisExpedientes(new ExpedienteRepositorio());
        return transaccion.execute(t -> new Datos(dsl).conContexto(contextoDe(c.usuario()), d -> {
            d.execute("SET LOCAL ROLE svc_garantia");
            return mios.contar(d, c.usuario())
                    + mios.pagina(d, c.usuario(), 10, 0).size();
        }));
    }

    private int loQueVeElGrupo(Caso c) {
        var atrasos = new ConsultarAtrasosDelGrupo(
                new Datos(dsl),
                new ExpedientesDeAtrasoRepositorio(new ExpedienteRepositorio()),
                firmeza,
                Reloj.delSistema());
        return transaccion.execute(
                t -> atrasos.de(c.escenario().grupoId(), sistema()).size());
    }

    @Test
    @DisplayName(
            "rechaza avisar sin confirmar: siete horas con aportes caido y no sale nada, ni a pedido, ni se muestra")
    void sieteHorasSinConfirmar() {
        var c = caso();
        var cuota = abiertoSinConfirmar(c);

        assertThat(retomarEn(7, c, CAIDO)).isEqualTo(1);
        avisarDeNuevo(dentroDe(Duration.ofHours(7))).correr(sistema());
        assertThatThrownBy(() -> avisarDeNuevo(Reloj.delSistema())
                        .aPedido(expedienteDe(cuota), ComoElServicio.operador(contextoDe(fixtura.usuario()))))
                .isInstanceOf(ErrorDeNegocio.class)
                .hasMessageContaining("Todavia no se confirmo");

        assertThat(avisos(c.usuario())).isZero();
        assertThat(loQueVeLaPersona(c)).isZero();
        assertThat(loQueVeElGrupo(c)).isZero();
        assertThat(esperaDe(cuota)).isEqualTo("POR_CONFIRMAR/SIN_RESPUESTA");
    }

    @Test
    @DisplayName(
            "cuadre: el que lleva mas de un dia sin confirmar aparece para que lo revise una persona, y en la alarma")
    void unDiaSinConfirmar() {
        var c = caso();
        var cuota = abiertoSinConfirmar(c);
        assertThat(demorados()).isZero();
        assertThat(avisarDeNuevo(dentroDe(Duration.ofDays(5))).correr(sistema()).paraRevisar())
                .isPositive();

        dslFixtura.execute(
                "UPDATE garantia.aviso_de_mora SET esperando_desde = now() - interval '25 hours' WHERE obligacion_id = ?",
                cuota.obligacionId());
        assertThat(demorados()).isEqualTo(1);
        assertThat(avisos(c.usuario())).isZero();
    }

    private static int demorados() {
        return (Integer) dslFixtura.fetchValue("SELECT aportes.fn_ops_avisos_de_mora_demorados()");
    }

    @Test
    @DisplayName("compensa: si pago mientras aportes estaba caido, el expediente se anula solo y nunca se le aviso")
    void pagoDuranteLaCaida() {
        var c = caso();
        var cuota = abiertoSinConfirmar(c);

        retomarEn(2, c, debiendo(cuota, Dinero.cero(Moneda.BOB)));
        retomarEn(4, c, seDebe(cuota));

        assertThat(anulados(cuota)).isEqualTo(1);
        assertThat(expedientes(cuota.obligacionId())).isEqualTo(1);
        assertThat(avisos(c.usuario())).isZero();
        assertThat(esperaDe(cuota)).isEqualTo("YA_NO_SE_DEBE/");
    }

    @Test
    @DisplayName("reintento: si sigue debiendo cuando aportes vuelve, sale un solo aviso y recien ahi se ve")
    void sigueDebiendo() {
        var c = caso();
        var cuota = abiertoSinConfirmar(c);

        assertThat(retomarEn(2, c, seDebe(cuota))).isEqualTo(1);
        assertThat(retomarEn(4, c, seDebe(cuota))).isZero();

        assertThat(avisos(c.usuario())).isEqualTo(1);
        assertThat(loQueVeLaPersona(c)).isEqualTo(2);
        assertThat(loQueVeElGrupo(c)).isEqualTo(1);
    }

    @Test
    @DisplayName("reintento: con un pago en curso no se abre nada; si el pago falla horas despues, se abre y se avisa")
    void elPagoFallaDespues() {
        var c = caso();
        var cuota = cuota(c, UUID.randomUUID());
        ObligacionesEnMora pagando = id -> {
            var l = seDebe(cuota).de(id).lectura().orElseThrow();
            return ObligacionesEnMora.Resultado.de(new ObligacionesEnMora.Lectura(
                    l.obligacionId(),
                    l.grupoId(),
                    l.periodoId(),
                    l.cupoId(),
                    l.participanteId(),
                    l.saldoPendiente(),
                    l.diasMora(),
                    l.finDeGracia(),
                    true));
        };

        assertThat(enDosTransacciones(cuota, c, pagando)).isEqualTo(Resultado.EN_ESPERA);
        retomarEn(5, c, pagando);
        assertThat(expedientes(cuota.obligacionId())).isZero();
        assertThat(esperaDe(cuota)).isEqualTo("PENDIENTE/PAGO_EN_CURSO");

        retomarEn(8, c, seDebe(cuota));
        assertThat(expedientes(cuota.obligacionId())).isEqualTo(1);
        assertThat(avisos(c.usuario())).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "compensa: si se reprograma mientras se abre, se anula; terminada la gracia nueva se abre el que lo reemplaza")
    void seReprograma() {
        var c = caso();
        var cuota = cuota(c, UUID.randomUUID());
        var preguntas = new java.util.concurrent.atomic.AtomicInteger();
        var nueva = debiendo(cuota, cuota.montoPendiente(), hoy().plusDays(3));
        assertThat(enDosTransacciones(
                        cuota, c, id -> (preguntas.getAndIncrement() == 0 ? seDebe(cuota) : nueva).de(id)))
                .isEqualTo(Resultado.ANULADO);
        UUID anulado = expedienteDe(cuota);
        assertThat(esperaDe(cuota)).isEqualTo("PENDIENTE/GRACIA");

        assertThat(retomarEn(48, c, nueva)).as("la gracia nueva corre").isZero();
        assertThat(retomarEn(24 * 5, c, nueva)).isEqualTo(1);

        assertThat(expedientes(cuota.obligacionId())).isEqualTo(2);
        assertThat(dslFixtura.fetchValue(
                        "SELECT reemplaza_a_id FROM garantia.registro_incumplimiento WHERE obligacion_id = ? AND id <> ?",
                        cuota.obligacionId(),
                        anulado))
                .isEqualTo(anulado);
        assertThat(avisos(c.usuario())).isEqualTo(1);
    }

    @Test
    @DisplayName("concurrencia: dos copias del trabajo a la vez no abren dos expedientes ni avisan dos veces")
    void dosCopias() throws Exception {
        var c = caso();
        var cuota = cuota(c, UUID.randomUUID());
        assertThat(enDosTransacciones(cuota, c, CAIDO)).isEqualTo(Resultado.EN_ESPERA);

        var hilos = Executors.newFixedThreadPool(2);
        try {
            Callable<Object> copia = () -> retomarEn(2, c, seDebe(cuota));
            Callable<Object> reentrega = () -> enDosTransacciones(cuota, c, seDebe(cuota));
            for (var f : hilos.invokeAll(List.of(copia, copia, reentrega), 60, TimeUnit.SECONDS)) {
                f.get();
            }
        } finally {
            hilos.shutdownNow();
        }
        retomarEn(6, c, seDebe(cuota));

        assertThat(expedientes(cuota.obligacionId())).isEqualTo(1);
        assertThat(avisos(c.usuario())).isEqualTo(1);
        assertThat(esperaDe(cuota)).isEqualTo("AVISADO/");
    }

    @Test
    @DisplayName("reintento: un aviso que falla no frena a los demas")
    void unoQueFalla() {
        var c = caso();
        var mala = cuota(c, UUID.randomUUID());
        var otro = caso();
        var buena = cuota(otro, UUID.randomUUID());
        enDosTransacciones(mala, c, CAIDO);
        enDosTransacciones(buena, otro, CAIDO);

        assertThat(retomarEn(2, otro, id -> {
                    if (id.equals(mala.obligacionId())) {
                        throw new IllegalStateException("algo que nadie previo");
                    }
                    return seDebe(buena).de(id);
                }))
                .isEqualTo(2);

        assertThat(expedientes(buena.obligacionId())).isEqualTo(1);
        assertThat(expedientes(mala.obligacionId())).isZero();
        assertThat(esperaDe(mala)).isEqualTo("PENDIENTE/FALLO");
    }

    @Test
    @DisplayName(
            "evento duplicado: el mensaje repetido de una cuota que se dejo de deber no la revive; un aviso nuevo, si")
    void avisadaOtraVez() {
        var c = caso();
        var primera = cuota(c, UUID.randomUUID());
        assertThat(enDosTransacciones(primera, c, debiendo(primera, Dinero.cero(Moneda.BOB))))
                .isEqualTo(Resultado.YA_NO_SE_DEBE);
        assertThat(enDosTransacciones(primera, c, seDebe(primera))).isEqualTo(Resultado.DUPLICADO);
        assertThat(expedientes(primera.obligacionId())).isZero();

        assertThat(enDosTransacciones(cuota(c, UUID.randomUUID()), c, seDebe(primera)))
                .isEqualTo(Resultado.ABIERTO);
    }
}

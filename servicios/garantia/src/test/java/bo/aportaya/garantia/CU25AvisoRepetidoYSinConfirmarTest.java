package bo.aportaya.garantia;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente.CuotaEnMora;
import bo.aportaya.garantia.aplicacion.AperturaAutomaticaDelExpediente.Resultado;
import bo.aportaya.garantia.aplicacion.AvisarDeNuevo;
import bo.aportaya.garantia.aplicacion.RegistrarCambioDeAcceso;
import bo.aportaya.garantia.dominio.CambioDeAcceso;
import bo.aportaya.garantia.dominio.CambioDeAcceso.Acceso;
import bo.aportaya.garantia.dominio.puertos.ObligacionesEnMora;
import bo.aportaya.garantia.infraestructura.ApelacionRepositorio;
import bo.aportaya.garantia.infraestructura.AvisosDeMoraRepositorio;
import bo.aportaya.garantia.infraestructura.AvisosDeMoraRepositorio.AvisoDeMora;
import bo.aportaya.garantia.infraestructura.ExpedienteRepositorio;
import bo.aportaya.garantia.infraestructura.ExpedientesSinConstancia;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** R-GAR-31 · otro aviso de la misma cuota no reinicia el que ya esta, y sin confirmar no se avisa ni al recuperar la cuenta. */
class CU25AvisoRepetidoYSinConfirmarTest extends BaseDeAvisoDeMora {

    private static final ObligacionesEnMora CAIDO = id -> ObligacionesEnMora.Resultado.sinRespuesta();

    /** Deja el aviso de la cuota en ese estado, por el mismo camino que en el servicio. */
    private CuotaEnMora avisoEn(String estado, Caso c) {
        var cuota = cuota(c, UUID.randomUUID());
        var preguntas = new AtomicInteger();
        enDosTransacciones(
                cuota,
                c,
                switch (estado) {
                    case AvisosDeMoraRepositorio.PENDIENTE -> CAIDO;
                    case AvisosDeMoraRepositorio.POR_CONFIRMAR ->
                        id -> (preguntas.getAndIncrement() == 0 ? seDebe(cuota) : CAIDO).de(id);
                    default -> seDebe(cuota);
                });
        assertThat(esperaDe(cuota)).startsWith(estado + "/");
        return cuota;
    }

    private static String fila(CuotaEnMora cuota) {
        return (String) dslFixtura.fetchValue(
                "SELECT to_jsonb(v)::text FROM garantia.aviso_de_mora v WHERE obligacion_id = ?", cuota.obligacionId());
    }

    /** Llega otro mensaje, con otro id, por la misma cuota. */
    private void llegaOtro(CuotaEnMora cuota) {
        var ctx = ContextoSesion.deSistema(
                UUID.randomUUID(), new Traza(UUID.randomUUID().toString()));
        var otro = new AvisoDeMora(
                UUID.randomUUID(),
                cuota.obligacionId(),
                UUID.randomUUID(),
                cuota.grupoId(),
                cuota.periodoId(),
                cuota.cupoId(),
                cuota.participanteId(),
                null,
                AvisosDeMoraRepositorio.PENDIENTE,
                0);
        transaccion.executeWithoutResult(t -> new Datos(dsl).conContexto(ctx, d -> {
            d.execute("SET LOCAL ROLE svc_garantia");
            new AvisosDeMoraRepositorio()
                    .recibir(d, otro, UUID.randomUUID(), Instant.now().atOffset(ZoneOffset.UTC));
            return null;
        }));
    }

    @ParameterizedTest
    @ValueSource(strings = {"PENDIENTE", "POR_CONFIRMAR", "AVISADO"})
    @DisplayName("evento duplicado: otro aviso de la misma cuota no reinicia uno abierto ni uno confirmado")
    void noReinicia(String estado) {
        var cuota = avisoEn(estado, caso());
        String antes = fila(cuota);

        llegaOtro(cuota);

        assertThat(fila(cuota)).isEqualTo(antes);
    }

    @Test
    @DisplayName("evento duplicado: con el expediente ya avisado, otro mensaje no abre otro ni avisa dos veces")
    void yaAvisado() {
        var c = caso();
        var cuota = avisoEn(AvisosDeMoraRepositorio.AVISADO, c);

        assertThat(enDosTransacciones(cuota(c, UUID.randomUUID()), c, seDebe(cuota)))
                .isEqualTo(Resultado.YA_EXISTIA);

        assertThat(expedientes(cuota.obligacionId())).isEqualTo(1);
        assertThat(avisos(c.usuario())).isEqualTo(1);
        assertThat(esperaDe(cuota)).isEqualTo("AVISADO/");
    }

    /** El expediente se abre con la persona sin poder entrar a su cuenta, y dos horas despues la recupera. */
    private CuotaEnMora seAbreSinAccesoYRecupera(String estado, Caso c) {
        cambia(c, Acceso.NINGUNO, Duration.ofHours(-1));
        var cuota = avisoEn(estado, c);
        cambia(c, Acceso.COMPLETO, Duration.ofHours(2));
        return cuota;
    }

    private void cambia(Caso c, Acceso acceso, Duration cuando) {
        var momento = Instant.now().plus(cuando);
        var reloj = Reloj.fijo(momento);
        var avisos = new AvisarDeNuevo(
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
        var registrar = new RegistrarCambioDeAcceso(
                new Datos(dsl), new ExpedienteRepositorio(), firmeza, avisos, new Outbox("garantia"), reloj);
        transaccion.execute(t -> registrar.registrar(new CambioDeAcceso(
                UUID.randomUUID(), UUID.randomUUID(), c.usuario(), acceso, momento.atOffset(ZoneOffset.UTC))));
    }

    @Test
    @DisplayName(
            "rechaza avisar sin confirmar: al recuperar la cuenta no sale nada; cuando se confirma, sale un solo aviso")
    void recuperaLaCuentaSinConfirmar() {
        var c = caso();
        var cuota = seAbreSinAccesoYRecupera(AvisosDeMoraRepositorio.POR_CONFIRMAR, c);
        assertThat(avisos(c.usuario())).isZero();

        retomarEn(3, c, seDebe(cuota));
        assertThat(avisos(c.usuario())).isEqualTo(1);
    }

    @Test
    @DisplayName("correcto: con el expediente confirmado, al recuperar la cuenta si se avisa de nuevo")
    void recuperaLaCuentaConfirmado() {
        var c = caso();
        seAbreSinAccesoYRecupera(AvisosDeMoraRepositorio.AVISADO, c);
        assertThat(avisos(c.usuario())).isEqualTo(2);
    }
}

package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.entregas.aplicacion.AvisarCobroSinCuenta;
import bo.aportaya.entregas.aplicacion.AvisarCobroSinCuenta.PeriodoAbierto;
import bo.aportaya.entregas.infraestructura.DesembolsoRepositorio;
import bo.aportaya.entregas.infraestructura.SeguimientoDelCobroRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Condicion 170: a quien le toca cobrar y no tiene cuenta se le avisa antes, cuando el pozo espera y una vez mas. */
class CobroSinCuentaRepositorioTest extends BaseDeSagaAutomatica {

    private static final String TIPO = "entregas.cobro_sin_cuenta";

    private AvisarCobroSinCuenta avisar;
    private Instant hora = Instant.now();

    @BeforeEach
    void armarElAviso() {
        avisar = new AvisarCobroSinCuenta(
                new Datos(dsl),
                transaccion,
                new SeguimientoDelCobroRepositorio(),
                new DesembolsoRepositorio(),
                titularesDoble,
                new Outbox("entregas"),
                () -> hora,
                5,
                3);
    }

    private PeriodoAbierto abierto(Caso c, int diasHastaElVencimiento) {
        var vence = LocalDate.ofInstant(hora, Reloj.ZONA).plusDays(diasHastaElVencimiento);
        return new PeriodoAbierto(UUID.randomUUID(), UUID.randomUUID(), c.e().periodoId(), "BOB", vence);
    }

    private Caso conPozoListo() {
        var c = conTurno();
        aportesConfirma(c, "6000.00");
        automatica.recibir(aviso(c, "COMPLETO"));
        avisar.abrir(abierto(c, 10));
        return c;
    }

    private void pasan(int dias) {
        hora = hora.plus(Duration.ofDays(dias));
    }

    /** Momento y causa de lo publicado para ese periodo, en orden. */
    private List<String> publicados(Caso c) {
        return dslFixtura
                .fetch(
                        """
                        SELECT (payload ->> 'momento') || ' ' || (payload ->> 'causa') FROM entregas.evento_dominio
                         WHERE tipo = ? AND agregado_id = ? ORDER BY ocurrido_en, id""",
                        TIPO,
                        c.e().periodoId())
                .getValues(0, String.class);
    }

    private JsonNode carga(Caso c) throws Exception {
        var json = new ObjectMapper();
        var carga = json.readTree(texto(
                "SELECT payload::text FROM entregas.evento_dominio WHERE tipo = ? AND agregado_id = ?",
                TIPO,
                c.e().periodoId()));
        var campos = json.readTree(Files.readString(Path.of("")
                        .toAbsolutePath()
                        .resolve("../../contratos/pactos/entregas-notificaciones-cobro-sin-cuenta.json")
                        .normalize()))
                .path("campos");
        assertThat(carga.fieldNames()).toIterable().containsExactlyInAnyOrderElementsOf(campos::fieldNames);
        return carga;
    }

    @Test
    @DisplayName("sin cuenta: unos dias antes, cuando el pozo espera y a los tres dias; despues, nada mas")
    void losTresMomentos() throws Exception {
        var c = conTurno();
        var evento = abierto(c, 6);
        assertThat(avisar.abrir(evento)).isTrue();
        assertThat(avisar.abrir(evento)).as("repetido").isFalse();
        assertThat(avisar.abrir(abierto(c, 6)))
                .as("el mismo periodo con otro id")
                .isFalse();

        assertThat(avisar.avisar(c.e().periodoId())).as("todavia es temprano").isFalse();
        pasan(1);
        assertThat(avisar.avisar(c.e().periodoId())).isTrue();
        assertThat(avisar.avisar(c.e().periodoId())).as("una vez").isFalse();
        assertThat(carga(c).path("usuarioId").asText()).isEqualTo(c.usuario().toString());
        assertThat(carga(c).path("saleDesde").asText()).isEmpty();

        aportesConfirma(c, "6000.00");
        automatica.recibir(aviso(c, "COMPLETO"));
        avisar.avisar(c.e().periodoId());
        avisar.avisar(c.e().periodoId());
        pasan(2);
        avisar.avisar(c.e().periodoId());
        assertThat(publicados(c)).containsExactly("ANTES FALTA", "RETENIDO FALTA");
        pasan(1);
        for (int i = 0; i < 5; i++) {
            avisar.avisar(c.e().periodoId());
            pasan(3);
        }
        assertThat(publicados(c)).containsExactly("ANTES FALTA", "RETENIDO FALTA", "RECORDATORIO FALTA");
        assertThat(avisar.esperandoCuenta()).isPositive();
    }

    @Test
    @DisplayName("la cuenta cargada y apta justo antes: no sale, ni antes ni con el pozo esperando")
    void conCuentaApta() {
        var c = conPozoListo();
        cuentaDelBeneficiario(c, true);

        assertThat(avisar.avisar(c.e().periodoId())).isFalse();
        pasan(9);
        assertThat(avisar.avisar(c.e().periodoId())).isFalse();
        assertThat(publicados(c)).isEmpty();
    }

    @Test
    @DisplayName("cuenta en la espera de seguridad: dice desde cuando sale, una vez, y no insiste")
    void enLaEsperaDeSeguridad() throws Exception {
        var c = conPozoListo();
        var cuenta = cuentaDelBeneficiario(c, false);

        assertThat(avisar.avisar(c.e().periodoId())).isTrue();

        assertThat(publicados(c)).containsExactly("RETENIDO EN_ESPERA");
        assertThat(java.time.OffsetDateTime.parse(carga(c).path("saleDesde").asText())
                        .toInstant())
                .isEqualTo(((java.time.OffsetDateTime) dslFixtura.fetchValue(
                                "SELECT bloqueada_hasta FROM entregas.cuenta_bancaria_beneficiario WHERE id = ?",
                                cuenta))
                        .toInstant());
        pasan(4);
        assertThat(avisar.avisar(c.e().periodoId())).isFalse();
    }

    @Test
    @DisplayName(
            "antes del turno, una espera que termina a tiempo no se avisa; cargada sin verificar se avisa con el pozo listo")
    void soloLoQueDemora() {
        var aTiempo = conTurno();
        avisar.abrir(abierto(aTiempo, 5));
        cuentaDelBeneficiario(aTiempo, false); // espera de 24 horas
        assertThat(avisar.avisar(aTiempo.e().periodoId())).isFalse();

        var c = conPozoListo();
        dslFixtura.execute(
                "UPDATE entregas.cuenta_bancaria_beneficiario SET estado_verificacion = 'PENDIENTE', bloqueada_hasta = NULL WHERE id = ?",
                cuentaDelBeneficiario(c, true));
        avisar.avisar(c.e().periodoId());
        assertThat(publicados(c)).containsExactly("RETENIDO SIN_VERIFICAR");
        // Se la rechazan: vuelve a faltar, y a los tres dias se le recuerda.
        dslFixtura.execute(
                "UPDATE entregas.cuenta_bancaria_beneficiario SET estado_verificacion = 'RECHAZADA' WHERE usuario_id = ?",
                c.usuario());
        pasan(3);
        avisar.avisar(c.e().periodoId());
        assertThat(publicados(c)).containsExactly("RETENIDO SIN_VERIFICAR", "RECORDATORIO FALTA");
    }

    @Test
    @DisplayName("con otra razon para la espera sale lo mismo que a cualquiera: ni callar ni decirlo la distingue")
    void otraRazonNoCambiaNada() throws Exception {
        var c = conPozoListo();
        medidaVigente.set(true);
        assertThat(avisar.avisar(c.e().periodoId())).isTrue();
        assertThat(publicados(c)).containsExactly("RETENIDO FALTA");
        assertThat(carga(c).fieldNames())
                .toIterable()
                .containsExactlyInAnyOrder("periodoId", "grupoId", "usuarioId", "momento", "causa", "saleDesde");

        var conCuenta = conPozoListo();
        cuentaDelBeneficiario(conCuenta, true);
        assertThat(avisar.avisar(conCuenta.e().periodoId())).isFalse();
    }

    @Test
    @DisplayName("si el pago ya se pidio, si el turno ya no es suyo o si grupos no responde, no sale; al responder, si")
    void cuandoNoSale() {
        var pagado = conTurno();
        aportesConfirma(pagado, "6000.00");
        var cuenta = cuentaDelBeneficiario(pagado, true);
        automatica.recibir(aviso(pagado, "COMPLETO"));
        avisar.abrir(abierto(pagado, 3));
        dslFixtura.execute(
                "UPDATE entregas.cuenta_bancaria_beneficiario SET estado_verificacion = 'RECHAZADA' WHERE id = ?",
                cuenta);
        assertThat(avisar.avisar(pagado.e().periodoId())).isFalse();

        var c = conPozoListo();
        titularesDoble.seFue();
        assertThat(avisar.avisar(c.e().periodoId())).isFalse();
        titularesDoble.vuelve();
        titularesDoble.seCae();
        assertThat(avisar.avisar(c.e().periodoId())).isFalse();
        titularesDoble.vuelve();
        assertThat(avisar.avisar(c.e().periodoId())).isTrue();
    }

    @Test
    @DisplayName("la vuelta encuentra los pozos que ya esperaban sin haber oido la apertura, y no repite")
    void losQueYaEsperaban() {
        var c = conTurno();
        aportesConfirma(c, "6000.00");
        automatica.recibir(aviso(c, "COMPLETO"));
        hora = Instant.now().plusSeconds(5);

        assertThat(avisar.correr(1000, Duration.ZERO)).isPositive();
        hora = hora.plusSeconds(5);
        avisar.correr(1000, Duration.ZERO);

        assertThat(publicados(c)).containsExactly("RETENIDO FALTA");
    }

    @Test
    @DisplayName("dos corridas a la vez publican uno solo")
    void dosALaVez() throws Exception {
        var c = conPozoListo();
        var barrera = new java.util.concurrent.CyclicBarrier(2);
        try (var hilos = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var intentos = java.util.stream.IntStream.range(0, 2)
                    .mapToObj(i -> hilos.submit(() -> {
                        barrera.await();
                        return avisar.avisar(c.e().periodoId());
                    }))
                    .toList();
            assertThat(List.of(intentos.get(0).get(), intentos.get(1).get())).containsExactlyInAnyOrder(true, false);
        }
        assertThat(publicados(c)).hasSize(1);
    }
}

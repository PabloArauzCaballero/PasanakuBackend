package bo.aportaya.identidad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import bo.aportaya.identidad.aplicacion.CU04StepUp;
import bo.aportaya.identidad.dominio.AtaduraDeEvidencia;
import bo.aportaya.identidad.dominio.puertos.DesafioDeFactor;
import bo.aportaya.identidad.infraestructura.AccesoRepositorio;
import bo.aportaya.identidad.infraestructura.EmisorDeAcceso;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.jooq.Record;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * REV-13 B4 (EJEC-13) · La emision de una evidencia step-up de OPERADOR deja rastro en {@code identidad.evento_dominio}
 * (outbox) con el ROL REAL del servicio ({@code svc_identidad}, RLS), en la misma transaccion; {@code auditoria} lo
 * consume ({@code aportaya.identidad.usuario_interno_*}) y lo escribe en {@code bitacora_evento}. El rastro lleva
 * identificadores; nunca el JWT, el monto ni la moneda.
 *
 * <p>Dobles declarados (regla 65): el factor (TOTP) y la lectura del factor activo; la base, el outbox y el emisor son
 * los reales.
 */
@org.junit.jupiter.api.Timeout(120)
class CU04StepUpBitacoraTest extends EscenarioDeCU134 {

    private static final String CODIGO = "123456";
    private static CU04StepUp stepUp;

    @BeforeAll
    static void armarStepUp() {
        var factor = mock(DesafioDeFactor.class);
        when(factor.emitir(any(), any())).thenAnswer(i -> UUID.randomUUID());
        when(factor.validarPara(any(), any(), any(), eq(CODIGO))).thenReturn(true);
        var accesos = mock(AccesoRepositorio.class);
        when(accesos.factorActivo(any(), any())).thenReturn(Optional.of("TOTP"));
        stepUp = new CU04StepUp(
                new Datos(dsl),
                accesos,
                factor,
                new EmisorDeAcceso("", ""),
                new Outbox("identidad"),
                Duration.ofMinutes(5),
                "aportaya-nucleo-financiero",
                Duration.ofHours(24),
                new bo.aportaya.identidad.infraestructura.DesafiosDeStepUpRepositorio(),
                bo.aportaya.plataforma.dominio.Reloj.delSistema(),
                org.mockito.Mockito.mock(bo.aportaya.identidad.infraestructura.CorreoDeAccesoRepositorio.class));
    }

    @Test
    @DisplayName("rls: con el rol real, emitir una evidencia v2 de operador deja su rastro sin token ni monto")
    void rastroDeLaV2() {
        UUID operador = persona();
        UUID entrega = UUID.randomUUID();
        var atadura = AtaduraDeEvidencia.de(
                "ADMIN", "aportaya-entregas", "AUTORIZAR_ENTREGA", entrega.toString(), "1500.00", "BOB");

        var e = comoServicio(() -> {
            var d = stepUp.abrir("ADMIN", atadura, como(operador));
            return stepUp.verificar(d.id(), CODIGO, como(operador));
        });

        Record fila = rastro(operador);
        String carga = fila.get("payload").toString();
        assertThat(carga)
                .contains(e.jti().toString(), "AUTORIZAR_ENTREGA", "aportaya-entregas", entrega.toString(), "v2")
                .doesNotContain(e.jwt(), "\"monto\"", "\"moneda\"", "BOB", "1500.00");
        assertThat(fila.get("agregado_id").toString()).isEqualTo(operador.toString());
    }

    @Test
    @DisplayName("rls: con el rol real, la v1 de operador tambien deja rastro; la de un participante (RETIRO) no")
    void rastroDeLaV1YNoDelRetiro() {
        UUID operador = persona();
        comoServicio(() -> {
            var d = stepUp.abrir("ADMIN", Optional.empty(), como(operador));
            return stepUp.verificar(d.id(), CODIGO, como(operador));
        });
        assertThat(rastro(operador).get("payload").toString()).contains("\"v1\"");

        UUID participante = persona();
        comoServicio(() -> {
            var d = stepUp.abrir("RETIRO", como(participante));
            return stepUp.verificar(d.id(), CODIGO, como(participante));
        });
        assertThat(cuantos(participante)).isZero();
    }

    private static Record rastro(UUID operador) {
        assertThat(cuantos(operador)).isEqualTo(1);
        return siembra.fetchOne(
                """
                SELECT agregado_id, payload::text AS payload FROM identidad.evento_dominio
                 WHERE tipo = 'identidad.usuario_interno_step_up_emitido' AND agregado_id = ?
                """,
                operador);
    }

    private static int cuantos(UUID usuario) {
        return (Integer) siembra.fetchValue(
                """
                SELECT count(*)::int FROM identidad.evento_dominio
                 WHERE tipo = 'identidad.usuario_interno_step_up_emitido' AND agregado_id = ?
                """,
                usuario);
    }

    private static <T> T comoServicio(Supplier<T> acto) {
        return transaccion.execute(estado -> {
            siembra.execute("SET LOCAL ROLE svc_identidad");
            return acto.get();
        });
    }
}

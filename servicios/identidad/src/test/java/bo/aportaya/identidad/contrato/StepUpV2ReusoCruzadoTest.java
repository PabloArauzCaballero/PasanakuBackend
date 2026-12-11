package bo.aportaya.identidad.contrato;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import bo.aportaya.identidad.aplicacion.CU04StepUp;
import bo.aportaya.identidad.dominio.ActoDeGobierno;
import bo.aportaya.identidad.dominio.AtaduraDeEvidencia;
import bo.aportaya.identidad.dominio.puertos.DesafioDeFactor;
import bo.aportaya.identidad.infraestructura.AccesoRepositorio;
import bo.aportaya.identidad.infraestructura.EmisorDeAcceso;
import bo.aportaya.identidad.infraestructura.EvidenciaDeStepUpJwt;
import bo.aportaya.identidad.infraestructura.EvidenciaStepUpConsumidaRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.Traza;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

/**
 * R10-15 (REV-10, EJEC-13) · REUSO CRUZADO con emision REAL: la evidencia que emite {@link CU04StepUp} y firma {@link
 * EmisorDeAcceso}, decodificada con su JWKS publico, presentada en el validador REAL de los actos de gobierno de
 * identidad ({@link EvidenciaDeStepUpJwt}) y, en sentido inverso, en la copia de referencia de los consumidores de
 * EJEC-10. Una evidencia vale solo para su servicio, su acto y su recurso.
 *
 * <p>Dobles declarados: factor y base (mocks) y el registro de {@code jti} consumidos de identidad (conjunto en memoria
 * con el contrato de {@code UNIQUE (jti)}).
 */
@Timeout(60)
class StepUpV2ReusoCruzadoTest {
    private static final String CODIGO = "123456";
    private static final String LEGADA = "aportaya-nucleo-financiero";
    private static EmisorDeAcceso emisor;
    private static JwtDecoder decodificador;

    private final UUID operador = UUID.randomUUID();
    private final UUID rolA = UUID.randomUUID();
    private final UUID rolB = UUID.randomUUID();
    private CU04StepUp stepUp;

    @BeforeAll
    static void clave() throws Exception {
        emisor = new EmisorDeAcceso("", "");
        RSAKey publica = (RSAKey) JWKSet.parse(emisor.jwks()).getKeys().get(0);
        decodificador = NimbusJwtDecoder.withPublicKey(publica.toRSAPublicKey()).build();
    }

    @BeforeEach
    @Timeout(60)
    @SuppressWarnings("unchecked")
    void armar() {
        var factor = mock(DesafioDeFactor.class);
        when(factor.emitir(any(), any())).thenReturn(UUID.randomUUID());
        when(factor.validar(any(), any(), eq(CODIGO))).thenReturn(true);
        var datos = mock(Datos.class);
        when(datos.conContexto(any(), any()))
                .thenAnswer(i -> ((Function<Object, Object>) i.getArgument(1)).apply(null));
        var accesos = mock(AccesoRepositorio.class);
        when(accesos.factorActivo(any(), eq(operador))).thenReturn(Optional.of("TOTP"));
        stepUp = new CU04StepUp(
                datos,
                accesos,
                factor,
                emisor,
                org.mockito.Mockito.mock(bo.aportaya.plataforma.mensajeria.Outbox.class),
                Duration.ofMinutes(5),
                LEGADA,
                Duration.ofHours(24),
                new bo.aportaya.identidad.DesafiosEnMemoria(),
                bo.aportaya.plataforma.dominio.Reloj.delSistema(),
                org.mockito.Mockito.mock(bo.aportaya.identidad.infraestructura.CorreoDeAccesoRepositorio.class));
    }

    private ContextoSesion como(UUID u) {
        return ContextoSesion.de(u, "BACKOFFICE", new Traza(UUID.randomUUID().toString()));
    }

    private String emitir(String aud, String acto, UUID recurso, String monto, String moneda) {
        var atadura =
                AtaduraDeEvidencia.de("ADMIN", aud, acto, recurso == null ? null : recurso.toString(), monto, moneda);
        var d = stepUp.abrir("ADMIN", atadura, como(operador));
        return stepUp.verificar(d.id(), CODIGO, como(operador)).jwt();
    }

    private String emitirV1() {
        var d = stepUp.abrir("ADMIN", como(operador));
        return stepUp.verificar(d.id(), CODIGO, como(operador)).jwt();
    }

    /** El validador real de identidad; {@code v1Hasta} decide si la v1 todavia convive. */
    private static EvidenciaDeStepUpJwt gobierno(String v1Hasta) {
        return new EvidenciaDeStepUpJwt(decodificador, new ConsumoEnMemoria(), LEGADA, v1Hasta, Clock.systemUTC());
    }

    private static String convivenciaVigente() {
        return OffsetDateTime.now().plusDays(1).toString();
    }

    @Test
    @DisplayName("R10-15 · la evidencia v2 de un retiro o de una entrega no sirve para ningun acto de gobierno")
    void retiroOEntregaNoGobiernan() {
        var g = gobierno(convivenciaVigente());
        String retiro = emitir(LEGADA, "APROBAR_RETIRO", rolA, "1500.00", "BOB");
        String entrega = emitir("aportaya-entregas", "AUTORIZAR_ENTREGA", rolA, "1500.00", "BOB");
        for (ActoDeGobierno acto : ActoDeGobierno.values()) {
            UUID recurso = acto.conRecurso() ? rolA : null;
            assertThat(g.consumir(operador, retiro, acto, recurso))
                    .as("retiro -> %s", acto)
                    .isFalse();
            assertThat(g.consumir(operador, entrega, acto, recurso))
                    .as("entrega -> %s", acto)
                    .isFalse();
        }
    }

    @Test
    @DisplayName("R10-15 · la v2 de identidad vale para su acto y su recurso, una vez; no para otro acto ni otro rol")
    void soloSuActoYSuRecurso() {
        var g = gobierno(convivenciaVigente());
        String retirarA = emitir(ActoDeGobierno.AUDIENCIA, "RETIRAR_ROL", rolA, null, null);
        assertThat(g.consumir(operador, retirarA, ActoDeGobierno.RETIRAR_ROL, rolB))
                .as("otro rol")
                .isFalse();
        assertThat(g.consumir(operador, retirarA, ActoDeGobierno.EDITAR_ROL, rolA))
                .as("otro acto")
                .isFalse();
        assertThat(g.consumir(UUID.randomUUID(), retirarA, ActoDeGobierno.RETIRAR_ROL, rolA))
                .as("otro usuario")
                .isFalse();
        assertThat(g.consumir(operador, retirarA, ActoDeGobierno.RETIRAR_ROL, rolA))
                .as("el suyo")
                .isTrue();
        assertThat(g.consumir(operador, retirarA, ActoDeGobierno.RETIRAR_ROL, rolA))
                .as("reusada")
                .isFalse();

        String alta = emitir(ActoDeGobierno.AUDIENCIA, "CREAR_ROL", null, null, null);
        assertThat(g.consumir(operador, alta, ActoDeGobierno.CREAR_USUARIO_INTERNO, null))
                .isFalse();
        assertThat(g.consumir(operador, alta, ActoDeGobierno.CREAR_ROL, null)).isTrue();
    }

    @Test
    @DisplayName("R10-15 · la v2 de identidad tampoco sirve en entregas ni en nucleo (copia de EJEC-10)")
    void gobiernoNoMuevePlata() {
        String retirarA = emitir(ActoDeGobierno.AUDIENCIA, "RETIRAR_ROL", rolA, null, null);
        var pedido = new VerificadoresDeReferencia.Atadura("RETIRAR_ROL", rolA, BigDecimal.ZERO, "BOB");
        assertThat(new VerificadoresDeReferencia.Entregas(decodificador).validar(operador, retirarA, pedido))
                .isEmpty();
        assertThat(new VerificadoresDeReferencia.Nucleo(decodificador).validar(operador, retirarA, pedido))
                .isEmpty();
    }

    @Test
    @DisplayName("R10-15 · la v1 (aud nucleo, sin acto) gobierna solo en convivencia; terminada, se rechaza")
    void v1SoloEnConvivencia() {
        assertThat(gobierno(convivenciaVigente()).consumir(operador, emitirV1(), ActoDeGobierno.RETIRAR_ROL, rolA))
                .isTrue();
        String yaTermino = OffsetDateTime.now().minusMinutes(1).toString();
        assertThat(gobierno(yaTermino).consumir(operador, emitirV1(), ActoDeGobierno.RETIRAR_ROL, rolA))
                .isFalse();
    }

    /** Doble declarado del registro de consumo: contrato de {@code UNIQUE (jti)}. */
    private static final class ConsumoEnMemoria extends EvidenciaStepUpConsumidaRepositorio {
        private final Set<UUID> usados = new HashSet<>();

        ConsumoEnMemoria() {
            super(null);
        }

        @Override
        public boolean consumir(
                UUID jti, UUID usuarioId, String proposito, OffsetDateTime ahora, OffsetDateTime vence) {
            return usados.add(jti);
        }
    }
}

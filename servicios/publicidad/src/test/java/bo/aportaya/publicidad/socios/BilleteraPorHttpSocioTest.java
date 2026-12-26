package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.plataforma.web.clientes.ConfiguracionDeCircuito;
import bo.aportaya.plataforma.web.clientes.CredencialDeServicio;
import bo.aportaya.publicidad.dominio.BilleteraDeCompras.Apartado;
import bo.aportaya.publicidad.dominio.BilleteraDeCompras.Resultado;
import bo.aportaya.publicidad.infraestructura.BilleteraPorHttp;
import bo.aportaya.publicidad.socios.dominio.SocioDeLaCompra;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * H2.S5.M5 · {@code BilleteraPorHttp.retener} manda {@code socioComercialId} (opcional en {@code EntradaRetencion} de
 * nucleo) contra un servidor HTTP de verdad (doble declarado de nucleo), en sus tres niveles: correcto (la compra tiene
 * socio → va en el cuerpo), limite (sin socio → el campo no va, como antes) e invalido (no se pudo leer el socio → la
 * retencion NO se pide: falla cerrado y CU-139 compensa, porque sin el socio el dinero quedaria atribuido a otra cuenta;
 * R0-641 #9, regla 91).
 */
class BilleteraPorHttpSocioTest {

    static final UUID SOCIO = UUID.fromString("5a000000-0000-4000-8000-0000000000f9");
    static final UUID RETENCION = UUID.fromString("5a000000-0000-4000-8000-0000000000fa");
    static final OffsetDateTime VENCE = OffsetDateTime.of(2026, 12, 12, 12, 0, 0, 0, ZoneOffset.UTC);
    static final String RESPUESTA = "{\"retencionId\":\"" + RETENCION + "\",\"expiraEn\":\"" + VENCE + "\"}";

    static BilleteraPorHttp billetera(ServidorHttpDePrueba s, SocioDeLaCompra socio) {
        return new BilleteraPorHttp(
                ServidorHttpDePrueba.cliente(),
                s.url(),
                ConfiguracionDeCircuito.porOmision(),
                CredencialDeServicio.fija("token-de-servicio-publicidad"),
                socio,
                new io.micrometer.core.instrument.simple.SimpleMeterRegistry());
    }

    static Apartado apartado(BigDecimal monto) {
        return new Apartado(
                UUID.randomUUID(),
                UUID.randomUUID(),
                monto,
                "BOB",
                VENCE,
                UUID.fromString("00000000-0000-4000-8000-00000000000a"),
                "clave-de-la-persona",
                java.util.Optional.of("evidencia-sintetica"));
    }

    @Test
    @DisplayName("correcto: la retención de una compra al socio lleva socioComercialId")
    void conSocio() throws Exception {
        try (var s = new ServidorHttpDePrueba(201, RESPUESTA, 0)) {
            var r = billetera(s, compra -> Optional.of(SOCIO)).retener(apartado(new BigDecimal("50.00")), "k");
            assertThat(r.resultado()).isEqualTo(Resultado.HECHO);
            assertThat(s.cuerpoRecibido.get()).contains("\"socioComercialId\":\"" + SOCIO + "\"");
            assertThat(s.cuerpoRecibido.get()).contains("\"monto\":\"50.00\"");
        }
    }

    @Test
    @DisplayName("límite: una compra sin socio (aliado que no es socio) retiene sin el campo, como antes")
    void sinSocio() throws Exception {
        try (var s = new ServidorHttpDePrueba(201, RESPUESTA, 0)) {
            var r = billetera(s, SocioDeLaCompra.ninguno()).retener(apartado(BigDecimal.TEN), "k");
            assertThat(r.resultado()).isEqualTo(Resultado.HECHO);
            assertThat(s.cuerpoRecibido.get()).doesNotContain("socioComercialId");
        }
    }

    @Test
    @DisplayName("inválido: si no se puede leer el socio de la compra, la retención NO se pide (falla cerrado, "
            + "NO_DISPONIBLE: CU-139 compensa) y el dinero nunca queda atribuido a otra cuenta (R0-641 #9, regla 91)")
    void siFallaLeerElSocioNoRetiene() throws Exception {
        try (var s = new ServidorHttpDePrueba(201, RESPUESTA, 0)) {
            var r = billetera(s, compra -> {
                        throw new IllegalStateException("base caida");
                    })
                    .retener(apartado(BigDecimal.TEN), "k");
            assertThat(r.resultado()).isEqualTo(Resultado.NO_DISPONIBLE);
            assertThat(s.cuerpoRecibido.get()).as("no hubo POST a nucleo").isNull();
        }
    }
}

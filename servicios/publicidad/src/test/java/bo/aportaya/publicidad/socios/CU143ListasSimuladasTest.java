package bo.aportaya.publicidad.socios;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.publicidad.socios.aplicacion.ConfiguracionDeSocios;
import bo.aportaya.publicidad.socios.aplicacion.ExpedientesDeSocio;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/** CU-143 · un control hecho contra listas inventadas queda dicho en el expediente y solo alcanza fuera de produccion. */
class CU143ListasSimuladasTest extends BaseDeSocios {

    private UUID cribado(boolean simuladas, UUID operador) {
        UUID socio = cu143.abrir(entradaSintetica(), UUID.randomUUID().toString(), sesionDe(operador))
                .ficha()
                .socioId();
        UUID representante = usuario();
        identidad.niveles.put(representante, "COMPLETO");
        designar(socio, representante, sesionDe(operador));
        beneficiarioUnico(socio, operador);
        cumplimiento.simuladas = simuladas;
        cribar(socio, UUID.randomUUID().toString(), sesionDe(operador));
        return socio;
    }

    /** La misma ficha, vista por el servicio con el perfil de produccion. */
    private ExpedientesDeSocio comoEnProduccion() {
        var config = new ConfiguracionDeSocios(
                List.of("NIT", "MATRICULA_SEPREC", "PODER_REPRESENTANTE"), "INTERMEDIO", new BigDecimal("20"), false);
        return new ExpedientesDeSocio(
                tx, expedientesRepo, cargaRepo, controlesRepo, paquetesRepo, accesos, nucleo, config);
    }

    @Test
    @DisplayName(
            "Dado un control en listas hecho contra listas simuladas · Cuando se revisa el expediente en producción · "
                    + "Entonces falta el CRIBADO y no se puede aprobar; en TEST alcanza, con el aviso a la vista")
    void simulado() {
        UUID operador = usuario();
        UUID socio = cribado(true, operador);
        var enTest = expedientes.ver(socio, sesionDe(operador));
        assertThat(enTest.listasSimuladas()).isTrue();
        assertThat(enTest.faltantes()).doesNotContain("CRIBADO");
        var enProduccion = comoEnProduccion().ver(socio, sesionDe(operador));
        assertThat(enProduccion.listasSimuladas()).isTrue();
        assertThat(enProduccion.faltantes()).contains("CRIBADO");
    }

    @Test
    @DisplayName(
            "rechaza también si lo único simulado es el control de un beneficiario, o si la fila no tiene la marca")
    void soloUnBeneficiario() {
        UUID operador = usuario();
        UUID socio = cribado(false, operador);
        assertThat(comoEnProduccion().ver(socio, sesionDe(operador)).faltantes())
                .doesNotContain("CRIBADO", "CRIBADO_BENEFICIARIOS");
        tx.en(sesionDe(operador), dsl -> {
            dsl.execute(
                    "UPDATE publicidad.beneficiario_final_socio SET listas_simuladas = NULL WHERE socio_comercial_id = ?::uuid",
                    socio);
            return null;
        });
        var v = comoEnProduccion().ver(socio, sesionDe(operador));
        assertThat(v.listasSimuladas()).isTrue();
        assertThat(v.faltantes()).contains("CRIBADO");
    }

    @Test
    @DisplayName("rechaza cambiar la razón social sin invalidar la marca: sin resultado no hay nada que avisar")
    void alInvalidar() {
        UUID operador = usuario();
        UUID socio = cribado(true, operador);
        tx.en(sesionDe(operador), dsl -> {
            cargaRepo.invalidarCribados(dsl, socio);
            return null;
        });
        assertThat(expedientes.ver(socio, sesionDe(operador)).listasSimuladas()).isFalse();
    }

    @Test
    @DisplayName("rechaza por perfil, no por variable: solo local y test admiten listas simuladas")
    void porPerfil() {
        String[] perfiles = {"local", "test", "production", "staging", "production,local"};
        boolean[] admite = {true, true, false, false, false};
        for (int i = 0; i < perfiles.length; i++) {
            boolean esperado = admite[i];
            new ApplicationContextRunner()
                    .withUserConfiguration(ConfiguracionDeSocios.class)
                    .withPropertyValues(
                            "spring.profiles.active=" + perfiles[i],
                            "aportaya.socios.kyb.documentos-obligatorios=NIT",
                            "aportaya.socios.kyb.nivel-kyc-minimo=BASICO",
                            "aportaya.socios.kyb.umbral-participacion=20")
                    .run(c -> assertThat(c.getBean(ConfiguracionDeSocios.class).admiteListasSimuladas())
                            .isEqualTo(esperado));
        }
    }
}

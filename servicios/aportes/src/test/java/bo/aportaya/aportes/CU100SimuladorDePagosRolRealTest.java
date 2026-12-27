package bo.aportaya.aportes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import bo.aportaya.plataforma.pruebas.BaseDePrueba;
import bo.aportaya.plataforma.pruebas.web.Sesiones;
import javax.sql.DataSource;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/**
 * {@code verSimuladorDePagos} con el proceso ENTERO y conectado como {@code svc_aportes}, el rol con el que corre
 * desplegado: la pregunta del menu tiene que contestar 200 ahi, no solo en el corte web.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CU100SimuladorDePagosRolRealTest {

    @DynamicPropertySource
    static void configuracion(DynamicPropertyRegistry registro) {
        var contenedor = BaseDePrueba.contenedor();
        registro.add("spring.datasource.url", contenedor::getJdbcUrl);
        registro.add("spring.datasource.username", contenedor::getUsername);
        registro.add("spring.datasource.password", contenedor::getPassword);
        registro.add("spring.datasource.hikari.connection-init-sql", () -> "SET ROLE svc_aportes");
        registro.add("spring.kafka.bootstrap-servers", () -> "localhost:9092");
        registro.add("aportaya.jwt.jwks-uri", () -> "http://identidad:8080/.well-known/jwks.json");
        registro.add("SEGURIDAD_PIMIENTA", () -> "pimienta-de-prueba");
        registro.add("APORTES_WEBHOOK_SECRETO", () -> "secreto-webhook-solo-para-el-arranque-de-prueba");
    }

    @Autowired
    private MockMvc mvc;

    @Autowired
    private DataSource base;

    @Test
    @DisplayName(
            "rls: con svc_aportes, quien opera recargas sabe si hay simulador; una persona recibe 403 y sin sesion 401")
    void conElRolDelServicio() throws Exception {
        assertThat(DSL.using(base, SQLDialect.POSTGRES).fetchValue("SELECT current_user"))
                .hasToString("svc_aportes");
        mvc.perform(get("/aportes/simulador-de-pagos").with(Sesiones.como("OPERADOR", "RECARGA_VER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.disponible").value(true));
        mvc.perform(get("/aportes/simulador-de-pagos").with(Sesiones.como("PARTICIPANTE", "BILLETERA_VER")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/aportes/simulador-de-pagos")).andExpect(status().isUnauthorized());
    }
}

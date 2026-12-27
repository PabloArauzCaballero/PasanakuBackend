package bo.aportaya.auditoria.dominio;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class AreasVisiblesTest {

    private static final Set<String> TODO = Set.of("EXECUTIVE_READONLY", "AUDITOR_INTERNO");

    private static Set<String> ve(String rol, String... permisos) {
        return AreasVisibles.para(rol, Set.of(permisos), TODO);
    }

    @Test
    @DisplayName("correcto: cada permiso habilita su area; Contabilidad no recibe Sistemas")
    void porPermiso() {
        assertThat(ve("TESORERIA", "TABLERO_FINANCIERO_VER"))
                .containsExactlyInAnyOrder("Tesorería", "Contabilidad", "Riesgos");
        assertThat(ve("CONTABILIDAD", "TABLERO_FINANCIERO_VER", "TABLERO_CONTABILIDAD_VER", "AUDITORIA_LEER"))
                .containsExactlyInAnyOrder("Tesorería", "Contabilidad", "Riesgos")
                .doesNotContain("Plataforma");
        assertThat(ve("SOPORTE", "TABLERO_SOPORTE_VER")).containsExactly("Soporte");
        assertThat(ve("OFICIAL_CUMPLIMIENTO", "TABLERO_CUMPLIMIENTO_VER", "AUDITORIA_LEER"))
                .containsExactly("Cumplimiento");
    }

    @Test
    @DisplayName("límite: Direccion y Auditoria ven todas las areas, y varios permisos suman")
    void todas() {
        assertThat(ve("EXECUTIVE_READONLY")).isEqualTo(AreasVisibles.TODAS);
        assertThat(ve("X", "TABLERO_COMERCIAL_VER", "TABLERO_MARKETING_VER"))
                .containsExactlyInAnyOrder("Comercial", "Marketing");
    }

    @Test
    @DisplayName("correcto: con el token real (rol BACKOFFICE u OPERADOR) el cargo viaja entre los permisos")
    void tokenReal() {
        assertThat(ve("BACKOFFICE", "AUDITORIA_LEER", "TABLERO_VER", "AUDITOR_INTERNO"))
                .isEqualTo(AreasVisibles.TODAS);
        assertThat(ve("OPERADOR", "TABLERO_VER", "EXECUTIVE_READONLY")).isEqualTo(AreasVisibles.TODAS);
        assertThat(AreaDeTablero.de("BACKOFFICE", Set.of("AUDITOR_INTERNO"), TODO))
                .hasSize(AreaDeTablero.values().length);
        assertThat(ve("BACKOFFICE", "AUDITORIA_LEER", "FRAUD_ANALYST")).isEmpty();
    }

    @Test
    @DisplayName("inválido: AUDITORIA_LEER solo, o ningún permiso de tablero, no abre ninguna area")
    void ninguna() {
        assertThat(ve("FRAUD_ANALYST", "AUDITORIA_LEER")).isEmpty();
        assertThat(ve("PARTICIPANTE", "BILLETERA_VER")).isEmpty();
    }

    @Test
    @DisplayName("límite: con quién se comparte cada area y qué areas tiene quien pregunta")
    void areas() {
        assertThat(AreaDeTablero.queVen("Riesgos")).containsExactly(AreaDeTablero.FINANCIERO, AreaDeTablero.RIESGOS);
        assertThat(AreaDeTablero.de("SOPORTE", Set.of("TABLERO_SOPORTE_VER"), TODO))
                .containsExactly(AreaDeTablero.SOPORTE);
        assertThat(AreaDeTablero.de("AUDITOR_INTERNO", Set.of(), TODO)).hasSize(AreaDeTablero.values().length);
        assertThat(AreaDeTablero.de("FRAUD_ANALYST", Set.of("AUDITORIA_LEER"), TODO))
                .isEmpty();
    }
}

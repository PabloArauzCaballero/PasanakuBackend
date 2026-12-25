package bo.aportaya.cumplimiento.cribados;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.cumplimiento.cribados.aplicacion.CribarPersonas;
import bo.aportaya.cumplimiento.cribados.dominio.FichaDeCribado;
import bo.aportaya.cumplimiento.cribados.infraestructura.CribadosRepositorio;
import bo.aportaya.cumplimiento.cribados.infraestructura.FuenteDeListasDoble;
import bo.aportaya.cumplimiento.cribados.infraestructura.PersonasPorCribarRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** R-UIF-22 · nadie de Cumplimiento ve ni decide lo suyo, y se le contesta que no existe. SINTETICO. */
class CasoPropioRepositorioTest extends BaseDeCribados {

    /** Una persona con una coincidencia fuerte y las salidas frenadas; devuelve su cribado. */
    private static UUID coincidenciaDe(UUID persona) {
        var fuentes = new DoblesDelCribado();
        fuentes.persona(persona, "Persona Sintetica Listada", "1234567 LP", null);
        new CribarPersonas(
                        new Datos(dslServicio),
                        transaccion,
                        new CribadosRepositorio(),
                        new PersonasPorCribarRepositorio(),
                        freno,
                        frenos,
                        bitacora,
                        control,
                        new FuenteDeListasDoble(true, "C-" + UUID.randomUUID(), "Persona Sintetica Listada|1234567 LP"),
                        fuentes,
                        fuentes,
                        Reloj.delSistema(),
                        "clave-sintetica-de-treinta-y-dos-o-mas",
                        0.9,
                        200,
                        50)
                .todas();
        return dslFixtura
                .fetchOne("SELECT id FROM cumplimiento.cribado_contraparte WHERE usuario_id = ?", persona)
                .get(0, UUID.class);
    }

    private static boolean frenada(UUID persona) {
        return dslFixtura
                .fetchOne(
                        "SELECT EXISTS (SELECT 1 FROM cumplimiento.freno_de_salidas WHERE usuario_id = ? AND liberado_en IS NULL)",
                        persona)
                .get(0, Boolean.class);
    }

    private static Optional<FichaDeCribado> enTransaccion(Supplier<Optional<FichaDeCribado>> acto) {
        return transaccion.execute(t -> acto.get());
    }

    private static void noExistePara(UUID quien, UUID cribado) {
        assertThat(enTransaccion(() -> consultar.ejecutar(cribado, false, oficial(quien))))
                .isEmpty();
        assertThat(enTransaccion(() -> resolver.ejecutar(cribado, "DESCARTADA", "no es, de verdad", oficial(quien))))
                .isEmpty();
        assertThat(enTransaccion(() -> liberar.ejecutar(cribado, "homonimo verificado", oficial(quien))))
                .isEmpty();
    }

    @Test
    @DisplayName("quien trabaja en Cumplimiento no ve, no resuelve ni libera lo suyo: para esa persona no existe")
    void loPropio() {
        UUID persona = usuario();
        UUID suyo = coincidenciaDe(persona);
        noExistePara(persona, suyo);
        resolverCon(suyo, "DESCARTADA", usuario());
        noExistePara(persona, suyo);
        assertThat(frenada(persona)).isTrue();
        // Quien consulta por los socios tampoco ve el de una persona.
        assertThat(enTransaccion(() -> consultar.ejecutar(suyo, true, publicidad())))
                .isEmpty();
    }
}

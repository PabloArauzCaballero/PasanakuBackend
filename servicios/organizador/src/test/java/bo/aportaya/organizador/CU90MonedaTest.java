package bo.aportaya.organizador;

import static org.assertj.core.api.Assertions.assertThat;

import bo.aportaya.organizador.aplicacion.CU90HabilitacionBasica;
import bo.aportaya.organizador.aplicacion.ConsultarHabilitacion;
import bo.aportaya.organizador.infraestructura.ContratoRepositorio;
import bo.aportaya.organizador.infraestructura.OrganizadorRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.mensajeria.Outbox;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * CU-90 · la moneda del limite inicial (EJEC-7b, B-10, regla 91.1.2), contra la base real.
 *
 * <p>El limite inicial del aprendiz sale de configuracion SIN moneda con procedencia: en que moneda se expresa es una
 * decision de negocio sin tomar (DECISION_REQUIRED). Hasta entonces la ficha nace con {@code moneda} NULL y la
 * habilitacion la devuelve null: ni BOB supuesto ni un literal. Datos sinteticos.
 */
class CU90MonedaTest extends BaseDeOrganizador {

    @AfterEach
    void limpiar() {
        fixtura.limpiar();
    }

    @Test
    @DisplayName(
            "Dado un participante que acepta el contrato Aprendiz · Cuando se consulta su habilitación recién creada · Entonces el límite de monto inicial no trae moneda supuesta: la moneda está vacía en la ficha y en la habilitación")
    void habilitacionRecienCreadaSinMonedaSupuesta() {
        var basica = new CU90HabilitacionBasica(
                new Datos(dsl),
                new OrganizadorRepositorio(),
                new ContratoRepositorio(),
                new Outbox("organizador"),
                Reloj.delSistema(),
                GRUPOS_APRENDIZ,
                MONTO_APRENDIZ);
        UUID usuario = fixtura.usuario();
        var ctx = contextoDe(usuario);

        var r = transaccion.execute(t -> basica.habilitar(true, CU90HabilitacionBasica.VERSION, ctx));

        assertThat(contar(
                        "SELECT count(*)::int FROM organizador.organizador WHERE id = ? AND moneda IS NULL",
                        r.organizadorId()))
                .isEqualTo(1);
        var habilitacion =
                transaccion.execute(t -> new ConsultarHabilitacion(new Datos(dsl)).ejecutar(r.organizadorId(), ctx));
        assertThat(habilitacion.limiteDeMonto()).isEqualByComparingTo(MONTO_APRENDIZ);
        assertThat(habilitacion.moneda()).isNull();
    }
}

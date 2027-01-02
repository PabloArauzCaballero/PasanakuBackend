package bo.aportaya.entregas;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.entregas.aplicacion.CU28EmitirDesembolso.SalidaOrden;
import bo.aportaya.entregas.dominio.ReenvioDeEntrega.Impedimento;
import bo.aportaya.plataforma.pruebas.ComoElServicio;
import java.util.Properties;
import java.util.UUID;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/** CU-28 · R-DES-11 · a que cuenta sale la plata, y que la referencia de la constancia no viaje en los errores de la base. */
class CU28ReenvioCuentaTest extends BaseDeReenvio {

    @Test
    @DisplayName(
            "Dada una orden rechazada por la cuenta · Cuando quien cobra no registró otra · Entonces no se puede volver a enviar a la misma")
    void aLaMismaCuentaNo() {
        Caso c = caso(true, true);
        SalidaOrden vieja = rechazadaSinOtraCuenta(c);

        var estado = encendido().consultar(vieja.ordenId(), IP, pide);

        assertThat(estado.impedimento()).isEqualTo(Impedimento.CUENTA_RECHAZADA);
        assertThat(estado.destino().yaRechazo()).isTrue();
        assertThat(codigoDe(() -> encendido().pedir(vieja.ordenId(), constancia(vieja.ordenId()), IP, pide)))
                .isEqualTo("AP-CU28-32");
        assertThat(ordenes(c.entregaId())).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dada otra cuenta verificada · Cuando se mira el reenvío · Entonces se ve el banco y solo los últimos dígitos, y la orden nueva sale a esa cuenta")
    void seVeLaCuenta() {
        Caso c = caso(true, true);
        SalidaOrden vieja = rechazadaSinOtraCuenta(c);
        UUID nueva = otraCuenta(c);

        var destino = encendido().consultar(vieja.ordenId(), IP, aprueba).destino();

        assertThat(destino.cuentaId()).isEqualTo(nueva);
        assertThat(destino.banco()).isEqualTo("Otro Banco de Prueba");
        assertThat(destino.numeroEnmascarado()).endsWith("7766").doesNotContain("5099887766");
        assertThat(destino.yaRechazo()).isFalse();
        var aprobado = encendido().aprobar(vieja.ordenId(), pedido(vieja.ordenId()), nueva, FIRMA, aprueba);
        assertThat(valor(
                        "SELECT cuenta_destino_id::text FROM entregas.orden_desembolso WHERE id = ?",
                        aprobado.ordenId()))
                .isEqualTo(nueva.toString());
    }

    @Test
    @DisplayName(
            "Dada la consulta de un reenvío · Cuando muestra la cuenta, también con el interruptor apagado · Entonces queda quién la leyó, de quién y desde dónde")
    void quedaRastroDeLaLectura() {
        Caso c = caso(true, true);
        SalidaOrden vieja = rechazada(c);
        String lecturas =
                """
                SELECT count(*)::int FROM comun.registro_acceso_datos
                 WHERE usuario_consultor_id = ? AND usuario_afectado_id = ? AND tipo_dato = 'CUENTA_BANCARIA'
                   AND operacion = 'LECTURA' AND host(ip_origen) = ?""";

        reenvio(desembolsoCU, false).consultar(vieja.ordenId(), IP, aprueba);
        assertThat(contar(lecturas, aprueba.usuarioId(), c.usuario(), IP)).isEqualTo(1);

        encendido().pedir(vieja.ordenId(), constancia(vieja.ordenId()), IP, pide);
        assertThat(contar(lecturas, pide.usuarioId(), c.usuario(), IP)).isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado que la cuenta cambió desde que se miró · Cuando se aprueba con la anterior · Entonces se rechaza con AP-CU28-34")
    void siLaCuentaCambioHayQueVolverAMirar() {
        Caso c = caso(true, true);
        SalidaOrden vieja = rechazada(c);
        UUID pedido = pedido(vieja.ordenId());

        assertThat(codigoDe(() -> encendido().aprobar(vieja.ordenId(), pedido, c.cuentaId(), FIRMA, aprueba)))
                .isEqualTo("AP-CU28-34");
        assertThat(ordenes(c.entregaId())).isEqualTo(1);
    }

    /** La propiedad se lee de la configuracion del servicio: sin ella el error de PostgreSQL repite la fila entera. */
    @Test
    @DisplayName(
            "Dada una orden con constancia · Cuando la base rechaza una escritura sobre ella · Entonces el error no repite la referencia del banco")
    void elErrorDeLaBaseNoRepiteLaReferencia() {
        Caso c = caso(true, true);
        SalidaOrden vieja = rechazada(c);
        pedido(vieja.ordenId());
        var yml = new YamlPropertiesFactoryBean();
        yml.setResources(new ClassPathResource("application.yml"));
        String detalle = String.valueOf(
                yml.getObject().get("spring.datasource.hikari.data-source-properties.logServerErrorDetail"));

        var fuente = (DriverManagerDataSource) ComoElServicio.conRol("svc_entregas");
        var propiedades = new Properties();
        propiedades.setProperty("logServerErrorDetail", detalle);
        fuente.setConnectionProperties(propiedades);

        assertThatThrownBy(() -> DSL.using(fuente, SQLDialect.POSTGRES)
                        .execute("UPDATE entregas.orden_desembolso SET monto = -1 WHERE id = ?", vieja.ordenId()))
                .rootCause()
                .hasMessageContaining("ck_orden_desembolso_monto")
                .message()
                .doesNotContain(REFERENCIA);
    }
}

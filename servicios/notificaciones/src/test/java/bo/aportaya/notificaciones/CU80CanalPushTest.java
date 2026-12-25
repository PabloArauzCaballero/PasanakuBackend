package bo.aportaya.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Alta, renovacion y baja del token push contra PostgreSQL real y con el ROL DE PRODUCCION ({@code svc_notificaciones},
 * politicas de fila encendidas): lo que se afirma es lo que ve el emisor de push (CU-80), no lo que dice el codigo.
 * Los tokens son sinteticos.
 */
class CU80CanalPushTest extends BaseDeCanalPush {

    @Test
    @DisplayName(
            "Dado un participante autenticado con un token de dispositivo nuevo · Cuando registra su canal push · Entonces queda un canal PUSH activo y verificado suyo y el emisor lo ve")
    void alta() {
        UUID ana = fixtura.usuario();

        var registrado = alta(ana, T1, "ANDROID");

        assertThat(filas(ana, "ACTIVO")).isEqualTo(1);
        assertThat(dslFixtura.fetchValue(
                        "SELECT plataforma || '|' || verificado FROM notificaciones.canal_vinculado WHERE id = ?",
                        registrado.id()))
                .isEqualTo("ANDROID|true");
        assertThat(tokenQueVeElEmisor(ana)).isEqualTo(T1);
    }

    @Test
    @DisplayName(
            "Dado un participante que ya registró su token · Cuando repite el mismo alta · Entonces es la misma fila y no se duplica nada")
    void idempotente() {
        UUID ana = fixtura.usuario();

        var primera = alta(ana, T1, "ANDROID");
        var segunda = alta(ana, T1, "ANDROID");

        assertThat(segunda.id()).isEqualTo(primera.id());
        assertThat(contar("SELECT count(*) FROM notificaciones.canal_vinculado WHERE usuario_id = ?", ana))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un participante con un token ya registrado · Cuando FCM lo rota y registra el token nuevo · Entonces el anterior queda dado de baja y el emisor ve solo el nuevo")
    void renovacion() {
        UUID ana = fixtura.usuario();
        alta(ana, T1, "ANDROID");

        alta(ana, T2, "ANDROID");

        assertThat(filas(ana, "ACTIVO")).isEqualTo(1);
        assertThat(filas(ana, "DADO_DE_BAJA")).isEqualTo(1);
        assertThat(tokenQueVeElEmisor(ana)).isEqualTo(T2);
    }

    @Test
    @DisplayName(
            "Dado un participante con canal push activo · Cuando cierra sesión y se da de baja el canal · Entonces el emisor ya no ve canal, repetir la baja no hace nada y volver a registrar reactiva la misma fila")
    void baja() {
        UUID ana = fixtura.usuario();
        var original = alta(ana, T1, "ANDROID");

        assertThat(baja(ana)).isEqualTo(1);
        assertThat(tokenQueVeElEmisor(ana)).isNull();
        assertThat(baja(ana)).isZero();

        var reactivado = alta(ana, T1, "ANDROID");
        assertThat(reactivado.id()).isEqualTo(original.id());
        assertThat(tokenQueVeElEmisor(ana)).isEqualTo(T1);
    }

    @Test
    @DisplayName(
            "rechaza: la baja de Beto no toca el canal de Ana, y el canal de Ana no es visible para Beto (autorizacion por objeto)")
    void unoNoTocaAlOtro() {
        UUID ana = fixtura.usuario();
        UUID beto = fixtura.usuario();
        alta(ana, T1, "ANDROID");

        assertThat(baja(beto)).isZero();

        assertThat(filas(ana, "ACTIVO")).isEqualTo(1);
        assertThat(tokenQueVeElEmisor(ana)).isEqualTo(T1);
        assertThat(tokenQueVeElEmisor(beto)).isNull();
    }

    @Test
    @DisplayName(
            "Dado un dispositivo cuya persona anterior no cerró sesión · Cuando otra persona registra el mismo token · Entonces el canal pasa a la persona nueva y la anterior queda sin push")
    void traspasoDeDispositivo() {
        UUID ana = fixtura.usuario();
        UUID beto = fixtura.usuario();
        var deAna = alta(ana, T1, "ANDROID");

        var deBeto = alta(beto, T1, "ANDROID");

        assertThat(deBeto.id()).isEqualTo(deAna.id());
        assertThat(contar("SELECT count(*) FROM notificaciones.canal_vinculado WHERE identificador = ?", T1))
                .isEqualTo(1);
        assertThat(tokenQueVeElEmisor(beto)).isEqualTo(T1);
        assertThat(tokenQueVeElEmisor(ana)).isNull();
    }

    @Test
    @DisplayName(
            "rechaza: token corto, con caracteres raros o plataforma fuera del catalogo es AP-CU80-06 y no deja fila")
    void invalidos() {
        UUID ana = fixtura.usuario();

        for (String malo : new String[] {"corto", "a".repeat(19), "a".repeat(256), "a".repeat(30) + " /x", null}) {
            assertThatThrownBy(() -> alta(ana, malo, "ANDROID")).isInstanceOfSatisfying(ErrorDeNegocio.class, e -> {
                assertThat(e.codigo().valor()).isEqualTo("AP-CU80-06");
                assertThat(e.getMessage()).doesNotContain(String.valueOf(malo == null ? "\u0000" : malo));
            });
        }
        assertThatThrownBy(() -> alta(ana, T1, "WEB")).isInstanceOfSatisfying(ErrorDeNegocio.class, e -> assertThat(
                        e.codigo().valor())
                .isEqualTo("AP-CU80-06"));
        assertThat(contar("SELECT count(*) FROM notificaciones.canal_vinculado WHERE usuario_id = ?", ana))
                .isZero();
    }

    @Test
    @DisplayName(
            "Dado tokens de 20 y de 255 caracteres, los extremos válidos · Cuando se registran · Entonces entran enteros y el emisor ve el último")
    void extremosValidos() {
        UUID ana = fixtura.usuario();
        String corto = "k".repeat(20);
        String largo = "x".repeat(255); // con VARCHAR(150) no habria entrado

        alta(ana, corto, "ANDROID");
        assertThat(tokenQueVeElEmisor(ana)).isEqualTo(corto);

        alta(ana, largo, "IOS");
        assertThat(tokenQueVeElEmisor(ana)).isEqualTo(largo);
    }

    @Test
    @DisplayName(
            "rechaza: si la persona pidio no recibir push (BLOQUEADO_POR_USUARIO) el alta es AP-CU80-07 y no se reactiva nada")
    void bloqueadoPorLaPersona() {
        UUID ana = fixtura.usuario();
        var original = alta(ana, T1, "ANDROID");
        dslFixtura.execute(
                "UPDATE notificaciones.canal_vinculado SET estado = 'BLOQUEADO_POR_USUARIO' WHERE id = ?",
                original.id());

        assertThatThrownBy(() -> alta(ana, T2, "ANDROID")).isInstanceOfSatisfying(ErrorDeNegocio.class, e -> assertThat(
                        e.codigo().valor())
                .isEqualTo("AP-CU80-07"));

        assertThat(filas(ana, "ACTIVO")).isZero();
        assertThat(contar("SELECT count(*) FROM notificaciones.canal_vinculado WHERE usuario_id = ?", ana))
                .isEqualTo(1);
    }

    @Test
    @DisplayName(
            "Dado un canal push registrado · Cuando el emisor consulta el canal verificado de la persona · Entonces ve el token y, tras la baja, ninguno")
    void laConsultaDelEmisorVeElCanalRegistrado() {
        UUID ana = fixtura.usuario();
        alta(ana, T1, "ANDROID");
        assertThat(tokenQueVeElEmisor(ana)).isEqualTo(T1);

        baja(ana);

        assertThat(tokenQueVeElEmisor(ana)).isNull();
    }

    @Test
    @DisplayName("reintento: la baja del push dos veces deja un canal dado de baja; la segunda no toca nada y no falla")
    void bajaDosVeces() {
        UUID ana = fixtura.usuario();
        alta(ana, T1, "ANDROID");

        int primera = baja(ana);
        int segunda = baja(ana);

        assertThat(primera).isEqualTo(1);
        assertThat(segunda).isZero();
        assertThat(filas(ana, "DADO_DE_BAJA")).isEqualTo(1);
        assertThat(filas(ana, "ACTIVO")).isZero();
    }

    @Test
    @DisplayName("rechaza (R-NOT-04): la base no deja dos avisos internos con la misma clave de idempotencia")
    void rechazaLaClaveRepetidaDelAvisoInterno() {
        String clave = UUID.randomUUID().toString();
        String insertar =
                """
                INSERT INTO notificaciones.aviso_interno (titulo, mensaje, tipo, clave_idempotencia)
                VALUES ('Uno', 'Mensaje de prueba', 'INFO', ?)
                """;
        dslFixtura.execute(insertar, clave);
        try {
            assertThatThrownBy(() -> dslFixtura.execute(insertar, clave))
                    .hasMessageContaining("uq_aviso_interno_clave");
        } finally {
            dslFixtura.execute("DELETE FROM notificaciones.aviso_interno WHERE clave_idempotencia = ?", clave);
        }
    }
}

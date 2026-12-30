package bo.aportaya.auditoria;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import bo.aportaya.auditoria.aplicacion.CU240ArmarTablero;
import bo.aportaya.auditoria.aplicacion.CU240ArmarTablero.Lector;
import bo.aportaya.auditoria.aplicacion.CU241CompartirTablero;
import bo.aportaya.auditoria.dominio.AreaDeTablero;
import bo.aportaya.auditoria.dominio.AreasVisibles;
import bo.aportaya.auditoria.dominio.Tablero.Armado;
import bo.aportaya.auditoria.dominio.Tablero.Tarjeta;
import bo.aportaya.auditoria.infraestructura.BitacoraRepositorio;
import bo.aportaya.auditoria.infraestructura.TableroRepositorio;
import bo.aportaya.plataforma.datos.Datos;
import bo.aportaya.plataforma.dominio.ContextoSesion;
import bo.aportaya.plataforma.dominio.ErrorDeNegocio;
import bo.aportaya.plataforma.dominio.Reloj;
import bo.aportaya.plataforma.dominio.Traza;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;

/** Dos indicadores financieros y uno comercial, y personas con el permiso que diga cada prueba. */
abstract class BaseDeTableros extends BaseDeAuditoria {

    protected static final int POR_PERSONA = 30;

    private static final AtomicInteger SECUENCIA = new AtomicInteger();

    protected final CU240ArmarTablero cu240 = new CU240ArmarTablero(
            new Datos(dsl), new TableroRepositorio(), new BitacoraRepositorio(), Reloj.delSistema(), POR_PERSONA);
    protected final CU241CompartirTablero cu241 =
            new CU241CompartirTablero(new Datos(dsl), cu240, new TableroRepositorio(), Reloj.delSistema());

    protected String saldo;
    protected String mora;
    protected String altas;

    @BeforeEach
    void indicadores() {
        int n = SECUENCIA.incrementAndGet();
        saldo = "ARMADOR_SALDO_" + n;
        mora = "ARMADOR_MORA_" + n;
        altas = "ARMADOR_ALTAS_" + n;
        fixtura.definicion(saldo, "FINANZAS", "MAYOR_ES_MEJOR", 5, "v1");
        fixtura.definicion(mora, "RIESGO", "MENOR_ES_MEJOR", 5, "v1");
        fixtura.definicion(altas, "NEGOCIO", "MAYOR_ES_MEJOR", 5, "v1");
    }

    protected static Lector con(UUID persona, String... permisos) {
        Set<String> suyos = Set.of(permisos);
        return new Lector(
                ContextoSesion.de(
                        persona, "TESORERIA", new Traza(UUID.randomUUID().toString())),
                AreasVisibles.para("TESORERIA", suyos, Set.of()),
                AreaDeTablero.de("TESORERIA", suyos, Set.of()));
    }

    protected static Lector financiera() {
        return con(fixtura.usuario(), "TABLERO_FINANCIERO_VER");
    }

    protected static Lector comercial() {
        return con(fixtura.usuario(), "TABLERO_COMERCIAL_VER");
    }

    protected static Armado armado(String nombre, String... codigos) {
        return new Armado(
                nombre,
                "MES",
                java.util.Arrays.stream(codigos)
                        .map(c -> new Tarjeta(c, "LINEA"))
                        .toList());
    }

    /** Con el rol del servicio, como corre de verdad: si le falta un permiso sobre la tabla, falla aca. */
    protected static <T> T en(Supplier<T> que) {
        return transaccion.execute(t -> {
            dsl.execute("SET LOCAL ROLE svc_auditoria");
            return que.get();
        });
    }

    protected static void rechaza(String codigo, int estado, Supplier<?> que) {
        assertThatThrownBy(() -> en(que)).isInstanceOfSatisfying(ErrorDeNegocio.class, e -> {
            org.assertj.core.api.Assertions.assertThat(e.codigo().valor()).isEqualTo(codigo);
            org.assertj.core.api.Assertions.assertThat(e.estadoHttp()).isEqualTo(estado);
        });
    }
}

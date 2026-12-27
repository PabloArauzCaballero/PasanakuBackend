package bo.aportaya.plataforma.pruebas;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * El final de un codigo de prueba que cae en una columna unica.
 *
 * <p>Sale de un contador y no de los primeros caracteres de un UUID: las filas de las fixturas no se borran, y con miles por
 * corrida esos caracteres chocan. La base es una por JVM ({@link BaseDePrueba#contenedor()}), asi que alcanza con contar aca.
 * Son 8 caracteres: con un prefijo de hasta 4 entra en {@code codigo_publico VARCHAR(12)}.
 */
public final class SufijoUnico {

    private static final AtomicInteger CONTADOR = new AtomicInteger();

    private SufijoUnico() {}

    public static String nuevo() {
        return String.format("%08x", CONTADOR.incrementAndGet());
    }
}

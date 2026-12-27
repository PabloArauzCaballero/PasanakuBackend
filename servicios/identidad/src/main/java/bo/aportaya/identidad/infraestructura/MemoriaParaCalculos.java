package bo.aportaya.identidad.infraestructura;

import java.lang.management.ManagementFactory;

/**
 * Cuanta memoria queda para calcular claves: la del contenedor, menos la que puede tomar Java ({@code -Xmx}) y un margen para
 * clases, hilos y conexiones. Cada calculo pide la suya fuera de Java.
 */
record MemoriaParaCalculos(long limiteMib, long javaMib, int margenMib) {

    private static final long MIB = 1024L * 1024L;

    static MemoriaParaCalculos delProceso(int margenMib) {
        // Dentro de un contenedor es el limite del contenedor, no la memoria de la maquina.
        var sistema = (com.sun.management.OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean();
        return new MemoriaParaCalculos(
                sistema.getTotalMemorySize() / MIB, Runtime.getRuntime().maxMemory() / MIB, margenMib);
    }

    long entran() {
        return Math.max(0, (limiteMib - javaMib - margenMib) / Argon2Hasheador.MEMORIA_MIB);
    }

    void exigirQueEntren(int simultaneos) {
        if (simultaneos > entran()) {
            throw new IllegalStateException("IDENTIDAD_INGRESOS_A_LA_VEZ=" + simultaneos + " no entra en la memoria: "
                    + this + ". Baja ese valor o dale mas memoria al contenedor.");
        }
    }

    @Override
    public String toString() {
        return "limite " + limiteMib + " MiB, Java hasta " + javaMib + ", margen " + margenMib + ": entran " + entran();
    }
}

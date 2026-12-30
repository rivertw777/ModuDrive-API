package com.moduDrive.common.infrastructure.observability;

import com.sun.management.OperatingSystemMXBean;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;

/** JVM 지표에 힙 밖 메모리가 빠져 있어 프로세스 RSS를 잰다 */
class MemoryMetrics implements MeterBinder {

    private static final Path STATUS = Path.of("/proc/self/status");

    @Override
    public void bindTo(MeterRegistry registry) {
        if (!Files.isReadable(STATUS)) {
            return; // Linux가 아니면 /proc이 없다
        }
        Gauge.builder("modudrive.memory.rss", () -> rss(read()))
                .baseUnit("bytes")
                .description("Resident memory of the process, off-heap included")
                .register(registry);
        // 컨테이너의 메모리 한도이며, 한도가 없으면 장비의 메모리다
        OperatingSystemMXBean os = (OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean();
        Gauge.builder("modudrive.memory.limit", os, OperatingSystemMXBean::getTotalMemorySize)
                .baseUnit("bytes")
                .description("Memory the container may use")
                .register(registry);
    }

    static double rss(String status) {
        return status.lines()
                .filter(line -> line.startsWith("VmRSS:"))
                .mapToDouble(line -> Long.parseLong(line.replaceAll("\\D", "")) * 1024)
                .findFirst()
                .orElse(Double.NaN);
    }

    private static String read() {
        try {
            return Files.readString(STATUS);
        } catch (IOException e) {
            return "";
        }
    }
}

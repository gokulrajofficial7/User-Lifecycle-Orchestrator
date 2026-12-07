package com.ulo.demo;

public record DemoSeedReport(
        int inserted,
        int existing,
        int skipped
) {
}

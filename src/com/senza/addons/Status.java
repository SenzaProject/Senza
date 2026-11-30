package com.senza.addons;

/** Status fitur sesuai prompt: Enabled, Disabled, Unsupported, Permission Denied, Apply Failed. */
enum Status {
    ENABLED("Enabled", 0xFF34C759),
    DISABLED("Disabled", 0xFF8E8E93),
    UNSUPPORTED("Unsupported", 0xFFFF9500),
    PERMISSION_DENIED("Permission Denied", 0xFFFF3B30),
    APPLY_FAILED("Apply Failed", 0xFFFF3B30);

    final String label;
    final int color;

    Status(String label, int color) {
        this.label = label;
        this.color = color;
    }
}

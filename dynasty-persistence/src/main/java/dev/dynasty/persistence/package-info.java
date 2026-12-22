/**
 * Versioned, crash-resistant campaign persistence.
 *
 * <p>Guarantees (see docs/TECHNICAL_ARCHITECTURE.md §6):
 * <ol>
 *   <li>Every save is written to a new <em>generation</em> directory; nothing is overwritten in place.</li>
 *   <li>A generation becomes visible only after its manifest (with SHA-256 per section) is atomically written,
 *       and then the {@code CURRENT} pointer is atomically switched.</li>
 *   <li>Loading verifies checksums and falls back to the newest older valid generation if needed.</li>
 *   <li>Every section carries a schema version; older data is migrated step by step; newer data is refused.</li>
 * </ol>
 *
 * <p>Pure Java: no Minecraft or Fabric imports (enforced by ArchUnit).
 */
package dev.dynasty.persistence;

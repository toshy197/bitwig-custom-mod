package modloader;

/**
 * Implemented by a mod's transformer class (declared via {@code transformer=...}
 * in {@code META-INF/mod.properties}) to rewrite Bitwig classes as they load.
 */
public interface ModTransformer {
    /**
     * @param className binary class name, e.g. {@code com.bitwig.flt.widget.core.timeline.QmE}
     * @param bytes     current class bytes (possibly already transformed by an earlier mod)
     * @return new class bytes, or {@code null} to leave the class unchanged
     */
    byte[] transform(String className, byte[] bytes);
}

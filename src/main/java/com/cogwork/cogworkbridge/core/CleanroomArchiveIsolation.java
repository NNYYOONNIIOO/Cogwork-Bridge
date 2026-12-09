package com.cogwork.cogworkbridge.core;

import com.google.common.collect.Multimap;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.jar.Attributes;

/** Optional early discovery adapter; stock Forge never loads any Cleanroom classes. */
final class CleanroomArchiveIsolation {
    private static final String DISCOVERER = "com.cleanroommc.discovery.CleanroomModDiscoverer";
    private static final String RECORD = "com.cleanroommc.discovery.DiscoveredMod";
    private final Class<?> discovererType;

    private CleanroomArchiveIsolation(Class<?> discovererType) {
        this.discovererType = discovererType;
    }

    static CleanroomArchiveIsolation detect() {
        try {
            Class<?> type = Class.forName(DISCOVERER, false, CleanroomArchiveIsolation.class.getClassLoader());
            return new CleanroomArchiveIsolation(type);
        } catch (ClassNotFoundException stockForge) {
            return null;
        }
    }

    void exclude(Set<File> archives, Set<String> ignoredNames) throws IOException {
        for (StackTraceElement frame : Thread.currentThread().getStackTrace()) {
            if (DISCOVERER.equals(frame.getClassName()) && "discoverCoreMods".equals(frame.getMethodName())) {
                excludeDuringCoremodDiscovery(archives, ignoredNames);
                return;
            }
        }
        throw new IOException("The early Cleanroom coremod discovery hook did not run");
    }

    @SuppressWarnings("unchecked")
    private void excludeDuringCoremodDiscovery(Set<File> archives, Set<String> ignoredNames) throws IOException {
        try {
            Object discoverer = discovererType.getMethod("instance").invoke(null);
            Map<File, Object> records = (Map<File, Object>) field("discoveredFiles", discoverer);
            Multimap<File, String> byFile = (Multimap<File, String>) field("fileToModIds", discoverer);
            Multimap<String, File> byId = (Multimap<String, File>) field("modIdToFiles", discoverer);
            Class<?> recordType = Class.forName(RECORD, false, discovererType.getClassLoader());
            Constructor<?> constructor = recordType.getConstructor(File.class, Attributes.class, List.class,
                    String.class, boolean.class, boolean.class, boolean.class, String.class, String.class);

            ForgeArchiveIsolation.checkCandidateNames(records.keySet(), archives, ignoredNames, "Cleanroom");
            Set<File> remaining = new HashSet<>(archives);
            Map<File, Object> replacements = new HashMap<>();
            for (File candidate : records.keySet()) {
                File canonical = candidate.getCanonicalFile();
                if (!archives.contains(canonical)) continue;
                remaining.remove(canonical);
                // No manifest startup attributes, mod IDs, coremod, tweaker or Mixin container.
                replacements.put(candidate, constructor.newInstance(candidate, null, Collections.emptyList(),
                        "JAR", false, false, false, null, null));
            }
            if (!remaining.isEmpty()) throw new IOException("Missing Cleanroom discovery records for " + remaining);
            // Cleanroom is iterating discoveredFiles: change the values, not the map's structure.
            for (Map.Entry<File, Object> entry : records.entrySet()) {
                File candidate = entry.getKey();
                Object replacement = replacements.get(candidate);
                if (replacement == null) continue;
                entry.setValue(replacement);
                for (String id : new ArrayList<>(byFile.removeAll(candidate))) byId.remove(id, candidate);
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            throw new IOException("Could not isolate Create in this Cleanroom discovery layout", failure);
        }
    }

    private Object field(String name, Object discoverer) throws ReflectiveOperationException {
        Field field = discovererType.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(discoverer);
    }
}

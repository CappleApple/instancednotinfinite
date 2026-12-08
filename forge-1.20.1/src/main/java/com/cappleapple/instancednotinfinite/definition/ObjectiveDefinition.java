package com.cappleapple.instancednotinfinite.definition;

/** An optional, shared completion condition snapshotted for each dungeon run. */
public record ObjectiveDefinition(Type type, String target, int count) {
    public static final int MAX_COUNT = 1_000_000;

    public enum Type { DEFEAT_TARGET, RETURN_ITEM }

    public ObjectiveDefinition {
        if (type == null) throw new IllegalArgumentException("objective.type is required");
        if (!DefinitionParser.isResourceId(target) || target.length() > 256) {
            throw new IllegalArgumentException("objective.target must be an exact resource location of at most 256 characters");
        }
        if (count < 1 || count > MAX_COUNT) {
            throw new IllegalArgumentException("objective.count must be between 1 and " + MAX_COUNT);
        }
    }
}

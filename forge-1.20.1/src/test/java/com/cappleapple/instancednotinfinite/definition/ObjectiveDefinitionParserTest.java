package com.cappleapple.instancednotinfinite.definition;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ObjectiveDefinitionParserTest {
    @Test
    void omittedObjectiveKeepsExistingDungeonsOptedOut() throws Exception {
        assertNull(parse(null).objective());
    }

    @Test
    void supportsBothKindsAndDefaultsCountToOne() throws Exception {
        var defeat = parse("""
            {"type":"defeat_target","target":"minecraft:zombie"}
            """).objective();
        assertEquals(ObjectiveDefinition.Type.DEFEAT_TARGET, defeat.type());
        assertEquals("minecraft:zombie", defeat.target());
        assertEquals(1, defeat.count());
        var returning = parse("""
            {"type":"return_item","target":"minecraft:diamond","count":3}
            """).objective();
        assertEquals(ObjectiveDefinition.Type.RETURN_ITEM, returning.type());
        assertEquals(3, returning.count());
    }

    @Test
    void environmentRefinementRetainsObjective() throws Exception {
        var definition = parse("""
            {"type":"defeat_target","target":"minecraft:zombie","count":2}
            """);
        assertEquals(definition.objective(), definition.withEnvironment(EnvironmentType.CAVE).objective());
    }

    @Test
    void rejectsUnsupportedKindsAndInvalidTargets() {
        for (String objective : new String[] {
            "{}",
            "{\"type\":\"unknown\",\"target\":\"minecraft:zombie\"}",
            "{\"type\":\"defeat_target\"}",
            "{\"type\":\"defeat_target\",\"target\":\"zombie\"}",
            "{\"type\":\"return_item\",\"target\":\"#minecraft:logs\"}",
            "{\"type\":false,\"target\":\"minecraft:zombie\"}",
            "{\"type\":\"return_item\",\"target\":123}"
        }) {
            assertThrows(DefinitionException.class, () -> parse(objective), objective);
        }
    }

    @Test
    void rejectsInvalidCountsRatherThanCoercingThem() {
        for (String count : new String[] {"0", "-1", "1000001", "1.5", "2147483648", "\"2\"", "null", "true"}) {
            String objective = "{\"type\":\"return_item\",\"target\":\"minecraft:diamond\",\"count\":" + count + "}";
            assertThrows(DefinitionException.class, () -> parse(objective), count);
        }
    }

    @Test
    void rejectsExplicitNullAndNonObjectObjectives() {
        for (String objective : new String[] {"null", "[]", "true", "\"defeat_target\""}) {
            assertThrows(DefinitionException.class, () -> parse(objective), objective);
        }
    }

    @Test
    void acceptsMaximumCount() throws Exception {
        assertEquals(1_000_000, parse("""
            {"type":"return_item","target":"minecraft:diamond","count":1000000}
            """).objective().count());
    }

    private static DungeonDefinition parse(String objective) throws DefinitionException {
        JsonObject root = JsonParser.parseString("""
            {"formatVersion":1,"structure":"minecraft:igloo","biomes":["minecraft:snowy_plains"],
             "environment":{"type":"surface"}}
            """).getAsJsonObject();
        if (objective != null) root.add("objective", JsonParser.parseString(objective));
        return DefinitionParser.parse("example:objective", root);
    }
}

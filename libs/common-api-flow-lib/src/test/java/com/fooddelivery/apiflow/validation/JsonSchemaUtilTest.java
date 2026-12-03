package com.fooddelivery.apiflow.validation;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Tests of {@link JsonSchemaUtil}: {@code loadSchema} with the schema files under {@code src/test/resources/schemas},
 * and {@code validate} with schemas written inline.
 */
class JsonSchemaUtilTest {
    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    private static JsonNode schema(String json) {
        return MAPPER.readTree(json);
    }

    @Test
    void loadSchemaAcceptsSupportedAndAnnotationKeywords() throws IOException {
        JsonNode schema = JsonSchemaUtil.loadSchema("schemas/supported.json");

        assertThat(JsonSchemaUtil.validate(schema, "{\"foodId\": 17290500003007, \"quantity\": 2, \"notes\": null}"))
                .isTrue();
        assertThat(JsonSchemaUtil.validate(schema, "{\"foodId\": 1, \"quantity\": 2, \"extra\": true}")).isFalse();
        assertThat(JsonSchemaUtil.validate(schema, "{\"foodId\": 1, \"quantity\": 1.5}")).isFalse();
        assertThat(JsonSchemaUtil.validate(schema, "{\"foodId\": 1, \"quantity\": 2, \"toppings\": [1]}")).isFalse();
    }

    // Every problem of the file is reported at once, with its location
    @Test
    void loadSchemaRejectsUnsupportedKeywordsAndTypes() {
        assertThatThrownBy(() -> JsonSchemaUtil.loadSchema("schemas/unsupported.json"))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("#: additionalProperties must be true or false")
                .hasMessageContaining("#/properties/username: unsupported keyword 'minLength'")
                .hasMessageContaining("#/properties/tags/items: unsupported keyword 'enum'")
                .hasMessageContaining("#/properties/tags/items: unknown type \"text\"");
    }

    @Test
    void loadSchemaRejectsANonObjectRoot() {
        assertThatThrownBy(() -> JsonSchemaUtil.loadSchema("schemas/util/array-root.json"))
                .isInstanceOf(IOException.class)
                .hasMessage("Schema file must be a JSON object: schemas/util/array-root.json");
    }

    @Test
    void loadSchemaRejectsInvalidJson() {
        assertThatThrownBy(() -> JsonSchemaUtil.loadSchema("schemas/util/invalid-json.json"))
                .isInstanceOf(IOException.class)
                .hasMessageStartingWith("Invalid JSON in schema file schemas/util/invalid-json.json: ");
    }

    @Test
    void loadSchemaRejectsAMissingFile() {
        assertThatThrownBy(() -> JsonSchemaUtil.loadSchema("schemas/util/missing.json"))
                .isInstanceOf(IOException.class);
    }

    @Test
    void loadSchemaRejectsUnknownTypesIncludingNonStringOnes() {
        assertThatThrownBy(() -> JsonSchemaUtil.loadSchema("schemas/util/unknown-type.json"))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("#/properties/count: unknown type 5")
                .hasMessageContaining("#/properties/tags: unknown type \"list\"")
                .hasMessageNotContaining("unknown type \"string\"");
    }

    @Test
    void loadSchemaRejectsAMalformedAdditionalProperties() {
        assertThatThrownBy(() -> JsonSchemaUtil.loadSchema("schemas/util/malformed-additional-properties.json"))
                .isInstanceOf(IOException.class)
                .hasMessage("#: additionalProperties must be true or false");
    }

    @Test
    void loadSchemaRejectsUnsupportedKeywordsDeepInsideNestedSchemas() {
        assertThatThrownBy(() -> JsonSchemaUtil.loadSchema("schemas/util/nested-unsupported.json"))
                .isInstanceOf(IOException.class)
                .hasMessage("#/properties/address/properties/lines/items: unsupported keyword 'maxLength'");
    }

    // The tuple form of "items" (an array of schemas) is not supported either
    @Test
    void loadSchemaRejectsSubschemasThatAreNotObjects() {
        assertThatThrownBy(() -> JsonSchemaUtil.loadSchema("schemas/util/non-object-subschema.json"))
                .isInstanceOf(IOException.class)
                .hasMessageContaining("#/properties/name: a schema must be a JSON object")
                .hasMessageContaining("#/properties/tags/items: a schema must be a JSON object");
    }

    // A "required" that is not an array would be silently ignored by validate, so the schema would look stricter
    // than what is checked
    @Test
    void loadSchemaRejectsARequiredThatIsNotAnArray() {
        assertThatThrownBy(() -> JsonSchemaUtil.loadSchema("schemas/util/required-not-array.json"))
                .isInstanceOf(IOException.class);
    }

    @Test
    void schemaWithoutTypeAcceptsAnyJsonValue() {
        JsonNode schema = schema("{}");

        assertThat(JsonSchemaUtil.validate(schema, "1")).isTrue();
        assertThat(JsonSchemaUtil.validate(schema, "\"a\"")).isTrue();
        assertThat(JsonSchemaUtil.validate(schema, "[1, \"a\"]")).isTrue();
        assertThat(JsonSchemaUtil.validate(schema, "null")).isTrue();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "string|\"a\"|true", "string|1|false",
            "boolean|true|true", "boolean|\"true\"|false",
            "number|2.5|true", "number|\"2.5\"|false",
            "array|[]|true", "array|{}|false",
            "object|{}|true", "object|[]|false",
            "null|null|true", "null|0|false"})
    void eachTypeMatchesOnlyItsOwnKindOfValue(String type, String body, boolean expected) {
        assertThat(JsonSchemaUtil.validate(schema("{\"type\": \"" + type + "\"}"), body)).isEqualTo(expected);
    }

    @ParameterizedTest
    @ValueSource(strings = {"2", "-3", "2.0", "1e2", "123456789012345678901234567890"})
    void integerAcceptsNumbersWithoutAFractionalPart(String body) {
        assertThat(JsonSchemaUtil.validate(schema("{\"type\": \"integer\"}"), body)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"2.5", "0.1", "\"2\"", "null"})
    void integerRejectsFractionsAndNonNumbers(String body) {
        assertThat(JsonSchemaUtil.validate(schema("{\"type\": \"integer\"}"), body)).isFalse();
    }

    // A number beyond the double range must give a yes/no answer, not an exception that becomes a 500
    @Test
    void integerCheckOfANumberBeyondTheDoubleRangeDoesNotThrow() {
        assertThatCode(() -> JsonSchemaUtil.validate(schema("{\"type\": \"integer\"}"), "1e400"))
                .doesNotThrowAnyException();
    }

    @Test
    void arrayOfTypesMatchesAnyOfThem() {
        JsonNode schema = schema("{\"type\": [\"string\", \"null\"]}");

        assertThat(JsonSchemaUtil.validate(schema, "\"a\"")).isTrue();
        assertThat(JsonSchemaUtil.validate(schema, "null")).isTrue();
        assertThat(JsonSchemaUtil.validate(schema, "1")).isFalse();
    }

    @Test
    void requiredFieldMustBePresent() {
        JsonNode schema = schema("{\"type\": \"object\", \"required\": [\"name\"],"
                + " \"properties\": {\"name\": {\"type\": \"string\"}}}");

        assertThat(JsonSchemaUtil.validate(schema, "{\"name\": \"Pho\"}")).isTrue();
        assertThat(JsonSchemaUtil.validate(schema, "{}")).isFalse();
    }

    // A required field may hold null only if its type allows "null"
    @Test
    void requiredFieldWithNullValueIsCheckedByItsType() {
        JsonNode strict = schema("{\"type\": \"object\", \"required\": [\"name\"],"
                + " \"properties\": {\"name\": {\"type\": \"string\"}}}");
        JsonNode nullable = schema("{\"type\": \"object\", \"required\": [\"name\"],"
                + " \"properties\": {\"name\": {\"type\": [\"string\", \"null\"]}}}");

        assertThat(JsonSchemaUtil.validate(strict, "{\"name\": null}")).isFalse();
        assertThat(JsonSchemaUtil.validate(nullable, "{\"name\": null}")).isTrue();
    }

    @Test
    void additionalPropertiesAreRejectedByDefaultAtEveryLevel() {
        JsonNode schema = schema("{\"type\": \"object\", \"properties\": {"
                + "\"address\": {\"type\": \"object\", \"properties\": {\"city\": {\"type\": \"string\"}}},"
                + "\"items\": {\"type\": \"array\", \"items\": {\"type\": \"object\","
                + " \"properties\": {\"id\": {\"type\": \"integer\"}}}}}}");

        assertThat(JsonSchemaUtil.validate(schema, "{\"address\": {\"city\": \"HN\"}, \"items\": [{\"id\": 1}]}"))
                .isTrue();
        assertThat(JsonSchemaUtil.validate(schema, "{\"extra\": 1}")).isFalse();
        assertThat(JsonSchemaUtil.validate(schema, "{\"address\": {\"city\": \"HN\", \"zip\": \"10000\"}}")).isFalse();
        assertThat(JsonSchemaUtil.validate(schema, "{\"items\": [{\"id\": 1, \"name\": \"x\"}]}")).isFalse();
    }

    @Test
    void additionalPropertiesTrueAllowsUnknownFieldsOnlyAtThatLevel() {
        JsonNode schema = schema("{\"type\": \"object\", \"additionalProperties\": true, \"properties\": {"
                + "\"address\": {\"type\": \"object\", \"properties\": {\"city\": {\"type\": \"string\"}}}}}");

        assertThat(JsonSchemaUtil.validate(schema, "{\"extra\": [1, 2]}")).isTrue();
        assertThat(JsonSchemaUtil.validate(schema, "{\"address\": {\"zip\": \"10000\"}}")).isFalse();
    }

    @Test
    void nestedObjectsAreCheckedRecursively() {
        JsonNode schema = schema("{\"type\": \"object\", \"properties\": {\"address\": {\"type\": \"object\","
                + " \"required\": [\"city\"], \"properties\": {\"city\": {\"type\": \"string\"}}}}}");

        assertThat(JsonSchemaUtil.validate(schema, "{\"address\": {\"city\": \"HN\"}}")).isTrue();
        assertThat(JsonSchemaUtil.validate(schema, "{\"address\": {}}")).isFalse();
        assertThat(JsonSchemaUtil.validate(schema, "{\"address\": {\"city\": 1}}")).isFalse();
        assertThat(JsonSchemaUtil.validate(schema, "{\"address\": \"HN\"}")).isFalse();
    }

    @Test
    void itemsSchemaAppliesToEveryElement() {
        JsonNode schema = schema("{\"type\": \"array\", \"items\": {\"type\": \"integer\"}}");

        assertThat(JsonSchemaUtil.validate(schema, "[]")).isTrue();
        assertThat(JsonSchemaUtil.validate(schema, "[1, 2, 3]")).isTrue();
        assertThat(JsonSchemaUtil.validate(schema, "[1, \"2\", 3]")).isFalse();
    }

    @Test
    void arrayWithoutItemsAcceptsAnyElement() {
        assertThat(JsonSchemaUtil.validate(schema("{\"type\": \"array\"}"), "[1, \"a\", {\"x\": null}]")).isTrue();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "{not json", "{\"a\": 1}garbage", "{\"a\": 1} {\"b\": 2}"})
    void emptyBlankInvalidOrTrailingGarbageBodiesAreRejected(String body) {
        JsonNode schema = schema("{\"type\": \"object\", \"additionalProperties\": true}");

        assertThat(JsonSchemaUtil.validate(schema, body)).isFalse();
    }
}

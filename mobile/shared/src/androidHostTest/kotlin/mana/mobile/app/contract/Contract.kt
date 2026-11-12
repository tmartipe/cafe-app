package mana.mobile.app.contract

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.node.ArrayNode
import com.fasterxml.jackson.databind.node.ObjectNode
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory
import com.networknt.schema.JsonSchemaFactory
import com.networknt.schema.SchemaValidatorsConfig
import com.networknt.schema.SpecVersion
import java.io.File
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import mana.mobile.app.data.network.ApiJson

/**
 * Acceso a los contratos OpenAPI de `api/` para validar los DTOs escritos a mano (SCRUM-23).
 *
 * Los DTOs se validan en las dos direcciones:
 * - **Decodificación estricta** de los ejemplos del contrato: si el contrato tiene un campo que el DTO no
 *   modela (o lo llama distinto), falla.
 * - **Serialización** del DTO validada contra el JSON Schema del contrato (2020-12, con formatos y
 *   `additionalProperties: false`): si el DTO manda algo que el contrato no acepta, falla.
 */
object Contract {

    const val MOBILE = "openapi-mobile.yaml"
    const val COMMON = "common.yaml"

    /** Igual que [ApiJson] pero sin ignorar campos desconocidos: un campo de más en el contrato rompe el test. */
    val strictJson = Json(ApiJson) { ignoreUnknownKeys = false }

    private val dir = File(System.getProperty("mana.contract.dir") ?: "../../api")
    private val yaml = ObjectMapper(YAMLFactory())
    private val json = ObjectMapper()
    private val docs = mutableMapOf<String, JsonNode>()
    private val schemaFactory = JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V202012)
    private val schemaConfig = SchemaValidatorsConfig.builder().formatAssertionsEnabled(true).build()

    fun doc(file: String): JsonNode = docs.getOrPut(file) {
        val f = File(dir, file)
        check(f.isFile) { "No encuentro el contrato ${f.absolutePath} (mana.contract.dir)" }
        yaml.readTree(f)
    }

    /** Esquema `components/schemas/<name>` con todos los `$ref` resueltos. */
    fun schema(file: String, name: String): JsonNode {
        val node = doc(file).at("/components/schemas/$name")
        check(!node.isMissingNode) { "$file no tiene el esquema $name" }
        return deref(node, file, stripExamples = true)
    }

    /** Ejemplo de la respuesta `status` de la operación `operationId`. */
    fun responseExample(file: String, operationId: String, status: String): JsonNode {
        val operation = operations(file)[operationId] ?: error("$file no tiene la operación $operationId")
        val response = deref(operation.path("responses").path(status), file)
        return firstExample(response) ?: error("$operationId $status no tiene ejemplo")
    }

    /** Ejemplo del request body de la operación `operationId`. */
    fun requestExample(file: String, operationId: String): JsonNode {
        val operation = operations(file)[operationId] ?: error("$file no tiene la operación $operationId")
        return firstExample(deref(operation.path("requestBody"), file)) ?: error("$operationId no tiene ejemplo de request")
    }

    /** Ejemplos de `components/responses/<name>` de un archivo. */
    fun componentResponseExamples(file: String): Map<String, JsonNode> =
        doc(file).path("components").path("responses").fields().asSequence()
            .mapNotNull { (name, response) -> firstExample(deref(response, file))?.let { name to it } }
            .toMap()

    /** Decodifica un ejemplo del contrato en el DTO, en modo estricto. */
    fun <T> decode(serializer: KSerializer<T>, example: JsonNode): T =
        try {
            strictJson.decodeFromString(serializer, example.toString())
        } catch (e: Exception) {
            fail("El ejemplo del contrato no se decodifica en ${serializer.descriptor.serialName}: ${e.message}\n$example")
        }

    /** Serializa el DTO como lo hace la app y lo valida contra el esquema. */
    fun <T> assertConforms(serializer: KSerializer<T>, value: T, file: String, schemaName: String) {
        val encoded = ApiJson.encodeToString(serializer, value)
        val errors = validate(encoded, file, schemaName)
        assertTrue(errors.isEmpty(), "${serializer.descriptor.serialName} no cumple $file#$schemaName:\n" +
            errors.joinToString("\n") + "\nJSON enviado: $encoded")
    }

    /** Errores de validación de `jsonText` contra el esquema (vacío si es válido). */
    fun validate(jsonText: String, file: String, schemaName: String): List<String> {
        val schemaNode = (schema(file, schemaName) as ObjectNode).deepCopy()
        schemaNode.put("\$schema", "https://json-schema.org/draft/2020-12/schema")
        val schema = schemaFactory.getSchema(schemaNode, schemaConfig)
        return schema.validate(json.readTree(jsonText)).map { it.message }.sorted()
    }

    private fun operations(file: String): Map<String, JsonNode> {
        val result = mutableMapOf<String, JsonNode>()
        doc(file).path("paths").fields().forEach { (_, pathItem) ->
            pathItem.fields().forEach { (_, op) ->
                op.path("operationId").takeIf { it.isTextual }?.let { result[it.asText()] = op }
            }
        }
        return result
    }

    private fun firstExample(node: JsonNode): JsonNode? =
        node.path("content").elements().asSequence()
            .mapNotNull { media -> media.get("example") ?: media.path("examples").elements().asSequence().firstOrNull()?.get("value") }
            .firstOrNull()

    /**
     * Copia del nodo con los `$ref` (internos o a otro archivo) reemplazados por su contenido.
     * Con [stripExamples] descarta `example`, que es de OpenAPI y no de JSON Schema: solo al armar un
     * esquema para validar; al buscar ejemplos de requests y respuestas hay que conservarlos.
     */
    private fun deref(node: JsonNode, file: String, depth: Int = 0, stripExamples: Boolean = false): JsonNode {
        check(depth < 64) { "ciclo de \$ref en $file" }
        return when {
            node.isObject && node.has("\$ref") -> {
                val ref = node.get("\$ref").asText()
                val (targetFile, pointer) = ref.split("#", limit = 2).let { (f, p) ->
                    (if (f.isBlank()) file else f.removePrefix("./")) to p
                }
                val target = doc(targetFile).at(pointer)
                check(!target.isMissingNode) { "\$ref roto: $ref (desde $file)" }
                deref(target, targetFile, depth + 1, stripExamples)
            }
            node.isObject -> {
                val copy = json.createObjectNode()
                node.fields().forEach { (k, v) ->
                    if (!(stripExamples && k == "example")) copy.set<JsonNode>(k, deref(v, file, depth + 1, stripExamples))
                }
                copy
            }
            node.isArray -> json.createArrayNode().also { arr ->
                node.forEach { arr.add(deref(it, file, depth + 1, stripExamples)) }
            } as ArrayNode
            else -> node
        }
    }
}

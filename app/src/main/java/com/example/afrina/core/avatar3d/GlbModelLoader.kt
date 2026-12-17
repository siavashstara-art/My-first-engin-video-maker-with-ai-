package com.example.afrina.core.avatar3d

import android.content.Context
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

data class MeshGeometry3D(
    val name: String,
    val positions: FloatArray,
    val normals: FloatArray,
    val indices: ShortArray,
    val baseColorRgb: Int = 0xCCCCCC,
) {
    val vertexCount: Int get() = positions.size / 3
    val triangleCount: Int get() = indices.size / 3
}

data class LoadedGlbModel(
    val assetPath: String,
    val gltfVersion: Int,
    val meshes: List<MeshGeometry3D>,
    val totalVertices: Int,
    val totalTriangles: Int,
)

@JsonClass(generateAdapter = true)
internal data class GltfDocumentJson(
    val bufferViews: List<GltfBufferViewJson>? = null,
    val accessors: List<GltfAccessorJson>? = null,
    val meshes: List<GltfMeshJson>? = null,
    val materials: List<GltfMaterialJson>? = null,
)

@JsonClass(generateAdapter = true)
internal data class GltfBufferViewJson(
    val buffer: Int = 0,
    val byteOffset: Int = 0,
    val byteLength: Int = 0,
    val byteStride: Int = 0,
)

@JsonClass(generateAdapter = true)
internal data class GltfAccessorJson(
    val bufferView: Int = 0,
    val byteOffset: Int = 0,
    val componentType: Int = 5126,
    val count: Int = 0,
    val type: String = "VEC3",
)

@JsonClass(generateAdapter = true)
internal data class GltfMeshJson(
    val name: String? = null,
    val primitives: List<GltfPrimitiveJson>? = null,
)

@JsonClass(generateAdapter = true)
internal data class GltfPrimitiveJson(
    val attributes: Map<String, Int> = emptyMap(),
    val indices: Int? = null,
    val material: Int? = null,
)

@JsonClass(generateAdapter = true)
internal data class GltfMaterialJson(
    val name: String? = null,
    val pbrMetallicRoughness: GltfPbrMetallicRoughnessJson? = null,
)

@JsonClass(generateAdapter = true)
internal data class GltfPbrMetallicRoughnessJson(
    val baseColorFactor: List<Double>? = null,
)

/**
 * Pure Kotlin binary glTF 2.0 (.glb) parser.
 * Reads standard GLB header (magic 0x46546C67), JSON chunk (0x4E4F534A), and BIN chunk (0x004E4942)
 * using Moshi so it executes identically on Android devices and JVM unit tests.
 */
object GlbModelLoader {

    private const val GLB_MAGIC = 0x46546C67 // "glTF"
    private const val CHUNK_JSON = 0x4E4F534A // "JSON"
    private const val CHUNK_BIN = 0x004E4942 // "BIN\0"

    private val moshi: Moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val gltfAdapter = moshi.adapter(GltfDocumentJson::class.java)

    fun loadFromAssets(context: Context, assetPath: String): Result<LoadedGlbModel> = runCatching {
        context.assets.open(assetPath).use { stream ->
            parseGlbStream(stream, assetPath).getOrThrow()
        }
    }

    fun parseGlbStream(input: InputStream, assetLabel: String = "stream.glb"): Result<LoadedGlbModel> = runCatching {
        val bytes = input.readBytes()
        require(bytes.size >= 12) { "GLB file too small (${bytes.size} bytes)" }

        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val magic = buf.getInt(0)
        require(magic == GLB_MAGIC) { "Invalid GLB magic header: 0x${magic.toString(16)}" }

        val version = buf.getInt(4)
        require(version == 2) { "Unsupported glTF version: $version (expected 2)" }

        val totalLength = buf.getInt(8)
        require(totalLength <= bytes.size && totalLength >= 12) {
            "Corrupt GLB declared length $totalLength vs actual ${bytes.size}"
        }

        var jsonText: String? = null
        var binBytes: ByteArray? = null
        var offset = 12

        while (offset + 8 <= totalLength) {
            val chunkLen = buf.getInt(offset)
            val chunkType = buf.getInt(offset + 4)
            offset += 8
            require(chunkLen >= 0 && offset + chunkLen <= totalLength) {
                "Corrupt GLB chunk bounds at $offset (len=$chunkLen)"
            }
            when (chunkType) {
                CHUNK_JSON -> {
                    jsonText = String(bytes, offset, chunkLen, Charsets.UTF_8).trimEnd('\u0000', ' ')
                }
                CHUNK_BIN -> {
                    binBytes = bytes.copyOfRange(offset, offset + chunkLen)
                }
            }
            offset += chunkLen
        }

        val root = gltfAdapter.fromJson(requireNotNull(jsonText) { "Missing JSON chunk in GLB" })
            ?: throw IllegalArgumentException("Failed to parse GLB JSON chunk")
        val bin = ByteBuffer.wrap(requireNotNull(binBytes) { "Missing BIN chunk in GLB" })
            .order(ByteOrder.LITTLE_ENDIAN)

        val bufferViews = root.bufferViews
            ?: throw IllegalArgumentException("GLB missing bufferViews")
        val accessors = root.accessors
            ?: throw IllegalArgumentException("GLB missing accessors")
        val meshesArr = root.meshes
            ?: throw IllegalArgumentException("GLB missing meshes")
        val materialsArr = root.materials.orEmpty()

        val parsedMeshes = mutableListOf<MeshGeometry3D>()

        meshesArr.forEachIndexed { mIdx, meshObj ->
            val meshName = meshObj.name ?: "mesh_$mIdx"
            val primitives = meshObj.primitives.orEmpty()

            primitives.forEachIndexed { pIdx, prim ->
                val posAccessorIdx = prim.attributes["POSITION"]
                    ?: throw IllegalArgumentException("GLB primitive missing POSITION attribute")
                val positions = readVec3FloatAccessor(accessors[posAccessorIdx], bufferViews, bin)

                val indices = prim.indices?.let { idxAccessor ->
                    readIndicesAccessor(accessors[idxAccessor], bufferViews, bin)
                } ?: ShortArray(positions.size / 3) { it.toShort() }

                val normals = prim.attributes["NORMAL"]?.let { normAccessor ->
                    readVec3FloatAccessor(accessors[normAccessor], bufferViews, bin)
                } ?: computeNormals(positions, indices)

                var baseColorRgb = 0xC89E72
                val matIdx = prim.material
                if (matIdx != null && matIdx in materialsArr.indices) {
                    val factor = materialsArr[matIdx].pbrMetallicRoughness?.baseColorFactor
                    if (factor != null && factor.size >= 3) {
                        val r = (factor[0].coerceIn(0.0, 1.0) * 255).toInt()
                        val g = (factor[1].coerceIn(0.0, 1.0) * 255).toInt()
                        val b = (factor[2].coerceIn(0.0, 1.0) * 255).toInt()
                        baseColorRgb = (r shl 16) or (g shl 8) or b
                    }
                }

                parsedMeshes.add(
                    MeshGeometry3D(
                        name = "${meshName}_p$pIdx",
                        positions = positions,
                        normals = normals,
                        indices = indices,
                        baseColorRgb = baseColorRgb,
                    )
                )
            }
        }

        require(parsedMeshes.isNotEmpty()) { "No valid mesh primitives found in GLB" }

        LoadedGlbModel(
            assetPath = assetLabel,
            gltfVersion = version,
            meshes = parsedMeshes,
            totalVertices = parsedMeshes.sumOf { it.vertexCount },
            totalTriangles = parsedMeshes.sumOf { it.triangleCount },
        )
    }

    private fun readVec3FloatAccessor(
        accessor: GltfAccessorJson,
        bufferViews: List<GltfBufferViewJson>,
        bin: ByteBuffer,
    ): FloatArray {
        val bv = bufferViews[accessor.bufferView]
        val count = accessor.count
        val byteOffset = bv.byteOffset + accessor.byteOffset
        val stride = if (bv.byteStride > 0) bv.byteStride else 12
        val out = FloatArray(count * 3)
        for (i in 0 until count) {
            val base = byteOffset + i * stride
            out[i * 3] = bin.getFloat(base)
            out[i * 3 + 1] = bin.getFloat(base + 4)
            out[i * 3 + 2] = bin.getFloat(base + 8)
        }
        return out
    }

    private fun readIndicesAccessor(
        accessor: GltfAccessorJson,
        bufferViews: List<GltfBufferViewJson>,
        bin: ByteBuffer,
    ): ShortArray {
        val bv = bufferViews[accessor.bufferView]
        val count = accessor.count
        val byteOffset = bv.byteOffset + accessor.byteOffset
        val out = ShortArray(count)
        when (accessor.componentType) {
            5123 -> { // UNSIGNED_SHORT
                for (i in 0 until count) {
                    out[i] = bin.getShort(byteOffset + i * 2)
                }
            }
            5125 -> { // UNSIGNED_INT
                for (i in 0 until count) {
                    out[i] = bin.getInt(byteOffset + i * 4).toShort()
                }
            }
            5121 -> { // UNSIGNED_BYTE
                for (i in 0 until count) {
                    out[i] = (bin.get(byteOffset + i).toInt() and 0xFF).toShort()
                }
            }
            else -> throw IllegalArgumentException("Unsupported GLB index componentType=${accessor.componentType}")
        }
        return out
    }

    private fun computeNormals(positions: FloatArray, indices: ShortArray): FloatArray {
        val normals = FloatArray(positions.size)
        var i = 0
        while (i + 2 < indices.size) {
            val i0 = (indices[i].toInt() and 0xFFFF) * 3
            val i1 = (indices[i + 1].toInt() and 0xFFFF) * 3
            val i2 = (indices[i + 2].toInt() and 0xFFFF) * 3
            val ax = positions[i1] - positions[i0]
            val ay = positions[i1 + 1] - positions[i0 + 1]
            val az = positions[i1 + 2] - positions[i0 + 2]
            val bx = positions[i2] - positions[i0]
            val by = positions[i2 + 1] - positions[i0 + 1]
            val bz = positions[i2 + 2] - positions[i0 + 2]
            val nx = ay * bz - az * by
            val ny = az * bx - ax * bz
            val nz = ax * by - ay * bx
            for (idx in intArrayOf(i0, i1, i2)) {
                normals[idx] += nx
                normals[idx + 1] += ny
                normals[idx + 2] += nz
            }
            i += 3
        }
        var v = 0
        while (v + 2 < normals.size) {
            val len = sqrt(normals[v] * normals[v] + normals[v + 1] * normals[v + 1] + normals[v + 2] * normals[v + 2])
            if (len > 1e-6f) {
                normals[v] /= len
                normals[v + 1] /= len
                normals[v + 2] /= len
            } else {
                normals[v + 1] = 1f
            }
            v += 3
        }
        return normals
    }
}

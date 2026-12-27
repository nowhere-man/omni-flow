package com.omniflow.core.data.local

import com.omniflow.core.domain.model.LedgerCoverSpec
import java.io.File
import java.io.OutputStream

class LedgerCovers(private val directory: File) {
    private var known: Set<String>? = null

    // 首次加载时检查中断保存留下的图片，之后只比较已提交的封面引用（包括恢复备份）。
    fun reconcile(keys: Set<String>) {
        val previous = known ?: directory.list().orEmpty().map { LedgerCoverSpec.Custom(it).encode() }.toSet()
        (previous - keys).forEach(::delete)
        known = keys
    }

    fun read(spec: LedgerCoverSpec.Custom): ByteArray =
        File(directory, spec.fileName).readBytes().also { require(it.isNotEmpty()) { "账本封面为空" } }

    fun write(encode: (OutputStream) -> Unit): String {
        directory.mkdirs()
        val file = File.createTempFile("cover_", ".jpg", directory)
        try {
            file.outputStream().use(encode)
            return LedgerCoverSpec.Custom(file.name).encode()
        } catch (e: Exception) {
            file.delete()
            throw e
        }
    }

    fun delete(key: String) {
        val spec = LedgerCoverSpec.parse(key) as? LedgerCoverSpec.Custom ?: return
        File(directory, spec.fileName).delete()
    }
}

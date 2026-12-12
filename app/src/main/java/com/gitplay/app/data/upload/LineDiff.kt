package com.gitplay.app.data.upload

/** One line of a rendered diff. [GAP] stands for a run of unchanged lines that is folded away. */
enum class DiffKind { CONTEXT, ADD, DEL, GAP }

class DiffLine(
    val kind: DiffKind,
    /** Line number in the repository's version (0 when the line is new). */
    val oldNo: Int,
    /** Line number in the uploaded version (0 when the line is removed). */
    val newNo: Int,
    /** The text, or for a [DiffKind.GAP] how many lines are folded. */
    val text: String,
    val folded: Int = 0,
)

class LineDiffResult(
    val lines: List<DiffLine>,
    val added: Int,
    val removed: Int,
) {
    val changed: Boolean get() = added + removed > 0
}

/**
 * A small line-by-line diff (longest common subsequence) for the upload preview.
 * Unchanged stretches are folded, keeping [CONTEXT] lines around every change, like a pull request does.
 * Line endings are ignored when comparing, so a CRLF-only difference doesn't light up the whole file.
 */
object LineDiff {
    /** LCS table size limit (cells). Beyond it the middle of the file is shown as one removed block and one added block. */
    private const val MAX_CELLS = 1_500_000L
    private const val CONTEXT = 3

    fun split(text: String): List<String> {
        if (text.isEmpty()) return emptyList()
        val parts = text.split('\n')
        val lines = if (parts.last().isEmpty()) parts.dropLast(1) else parts
        return lines.map { it.removeSuffix("\r") }
    }

    /** [old] null means the file is new, [new] null means it is being deleted. */
    fun compute(old: String?, new: String?, context: Int = CONTEXT): LineDiffResult {
        val a = split(old.orEmpty())
        val b = split(new.orEmpty())

        var head = 0
        while (head < a.size && head < b.size && a[head] == b[head]) head++
        var tail = 0
        while (tail < a.size - head && tail < b.size - head && a[a.size - 1 - tail] == b[b.size - 1 - tail]) tail++
        val aMid = a.subList(head, a.size - tail)
        val bMid = b.subList(head, b.size - tail)

        // ops: kind per output line with the indices it refers to.
        val ops = ArrayList<DiffLine>(a.size + b.size)
        for (i in 0 until head) ops += DiffLine(DiffKind.CONTEXT, i + 1, i + 1, a[i])
        middle(aMid, bMid, head, ops)
        for (k in 0 until tail) {
            val ai = a.size - tail + k
            val bi = b.size - tail + k
            ops += DiffLine(DiffKind.CONTEXT, ai + 1, bi + 1, a[ai])
        }

        val added = ops.count { it.kind == DiffKind.ADD }
        val removed = ops.count { it.kind == DiffKind.DEL }
        return LineDiffResult(fold(ops, context), added, removed)
    }

    private fun middle(a: List<String>, b: List<String>, offset: Int, out: MutableList<DiffLine>) {
        val n = a.size
        val m = b.size
        if (n == 0 && m == 0) return
        if (n == 0 || m == 0 || n.toLong() * m > MAX_CELLS) {
            a.forEachIndexed { i, s -> out += DiffLine(DiffKind.DEL, offset + i + 1, 0, s) }
            b.forEachIndexed { j, s -> out += DiffLine(DiffKind.ADD, 0, offset + j + 1, s) }
            return
        }
        // lcs[i][j] = length of the longest common subsequence of a[i..] and b[j..]
        val width = m + 1
        val lcs = IntArray((n + 1) * width)
        for (i in n - 1 downTo 0) {
            for (j in m - 1 downTo 0) {
                lcs[i * width + j] =
                    if (a[i] == b[j]) lcs[(i + 1) * width + j + 1] + 1
                    else maxOf(lcs[(i + 1) * width + j], lcs[i * width + j + 1])
            }
        }
        var i = 0
        var j = 0
        while (i < n && j < m) {
            when {
                a[i] == b[j] -> {
                    out += DiffLine(DiffKind.CONTEXT, offset + i + 1, offset + j + 1, a[i])
                    i++; j++
                }
                // Prefer showing removals before additions, the way git does.
                lcs[(i + 1) * width + j] >= lcs[i * width + j + 1] -> {
                    out += DiffLine(DiffKind.DEL, offset + i + 1, 0, a[i])
                    i++
                }
                else -> {
                    out += DiffLine(DiffKind.ADD, 0, offset + j + 1, b[j])
                    j++
                }
            }
        }
        while (i < n) { out += DiffLine(DiffKind.DEL, offset + i + 1, 0, a[i]); i++ }
        while (j < m) { out += DiffLine(DiffKind.ADD, 0, offset + j + 1, b[j]); j++ }
    }

    /** Keeps [context] unchanged lines around each change and folds the rest into one marker line. */
    private fun fold(ops: List<DiffLine>, context: Int): List<DiffLine> {
        if (ops.none { it.kind != DiffKind.CONTEXT }) return emptyList()
        val keep = BooleanArray(ops.size)
        ops.forEachIndexed { index, line ->
            if (line.kind != DiffKind.CONTEXT) {
                for (k in (index - context).coerceAtLeast(0)..(index + context).coerceAtMost(ops.lastIndex)) keep[k] = true
            }
        }
        val out = ArrayList<DiffLine>()
        var index = 0
        while (index < ops.size) {
            if (keep[index]) {
                out += ops[index]
                index++
            } else {
                var end = index
                while (end < ops.size && !keep[end]) end++
                val count = end - index
                // Folding a single line saves nothing, so just show it.
                if (count == 1) out += ops[index] else out += DiffLine(DiffKind.GAP, 0, 0, "", folded = count)
                index = end
            }
        }
        return out
    }
}

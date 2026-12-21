package me.rerere.rikkahub.data.ai.tools.local

import android.content.Context
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.JsonElement
import me.rerere.ai.core.InputSchema
import me.rerere.ai.core.Tool
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.utils.readClipboardText
import me.rerere.rikkahub.utils.writeClipboardText

internal fun clipboardWriteRequiresApproval(action: String): Boolean = action == "write"

internal fun requireClipboardWriteApproval(action: String, approved: Boolean) {
    check(!clipboardWriteRequiresApproval(action) || approved) {
        "Clipboard write requires explicit user approval"
    }
}

internal fun buildClipboardTool(context: Context): Tool {
    suspend fun executeClipboard(args: JsonElement, approved: Boolean): List<UIMessagePart> {
        val params = args.jsonObject
        val action = params["action"]?.jsonPrimitive?.contentOrNull ?: error("action is required")
        requireClipboardWriteApproval(action, approved)
        return when (action) {
            "read" -> listOf(UIMessagePart.Text(buildJsonObject {
                put("text", context.readClipboardText())
            }.toString()))
            "write" -> {
                val text = params["text"]?.jsonPrimitive?.contentOrNull ?: error("text is required")
                context.writeClipboardText(text)
                listOf(UIMessagePart.Text(buildJsonObject {
                    put("success", true)
                    put("text", text)
                }.toString()))
            }
            else -> error("unknown action: $action, must be one of [read, write]")
        }
    }
    return Tool(
    name = "clipboard_tool",
    description = """
        Read or write plain text from the device clipboard.
        Use action: read or write. For write, provide text.
        Do NOT write to the clipboard unless the user has explicitly requested it.
    """.trimIndent().replace("\n", " "),
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("action", buildJsonObject {
                    put("type", "string")
                    put(
                        "enum",
                        buildJsonArray {
                            add("read")
                            add("write")
                        }
                    )
                    put("description", "Operation to perform: read or write")
                })
                put("text", buildJsonObject {
                    put("type", "string")
                    put("description", "Text to write to the clipboard (required for write)")
                })
            },
            required = listOf("action")
        )
    },
    needsApproval = { args ->
        args.jsonObject["action"]?.jsonPrimitive?.contentOrNull == "write"
    },
    execute = { args -> executeClipboard(args, approved = false) },
    executeWithApproval = { args, approved -> executeClipboard(args, approved) },
)

}

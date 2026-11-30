package me.rerere.rikkahub.data.skills

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BuiltinSkillsTest {

    @Test
    fun `activation replaces builtin skills and removes backup`() {
        val root = kotlin.io.path.createTempDirectory("builtin-skills").toFile()
        try {
            val target = File(root, "builtin_skills").apply { mkdirs() }
            File(target, ".version").writeText("old")
            File(target, "old-skill").writeText("old")
            val staging = File(root, ".builtin_skills.staging").apply { mkdirs() }
            File(staging, ".version").writeText("new")
            File(staging, "new-skill").writeText("new")

            activateBuiltinSkills(staging, target)

            assertEquals("new", File(target, ".version").readText())
            assertTrue(File(target, "new-skill").isFile)
            assertFalse(File(target, "old-skill").exists())
            assertFalse(File(root, ".builtin_skills.backup").exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `activation failure restores previous builtin skills`() {
        val root = kotlin.io.path.createTempDirectory("builtin-skills-rollback").toFile()
        try {
            val target = File(root, "builtin_skills").apply { mkdirs() }
            File(target, ".version").writeText("old")
            File(target, "old-skill").writeText("preserve")
            val staging = File(root, ".builtin_skills.staging").apply { mkdirs() }
            File(staging, ".version").writeText("new")
            File(staging, "new-skill").writeText("new")

            var renameCalls = 0
            try {
                activateBuiltinSkills(staging, target, rename = { source, destination ->
                    renameCalls++
                    if (renameCalls == 2) false else source.renameTo(destination)
                })
                throw AssertionError("Expected activation to fail")
            } catch (expected: IllegalStateException) {
                assertEquals("preserve", File(target, "old-skill").readText())
                assertFalse(File(target, "new-skill").exists())
                assertFalse(File(root, ".builtin_skills.backup").exists())
            }
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `activation recovers backup left by interrupted replacement`() {
        val root = kotlin.io.path.createTempDirectory("builtin-skills-recovery").toFile()
        try {
            val target = File(root, "builtin_skills").apply { mkdirs() }
            File(target, ".version").writeText("old")
            File(target, "old-skill").writeText("preserve")
            val backup = File(root, ".builtin_skills.backup")
            assertTrue(target.renameTo(backup))
            val staging = File(root, ".builtin_skills.staging").apply { mkdirs() }
            File(staging, ".version").writeText("new")
            File(staging, "new-skill").writeText("new")

            activateBuiltinSkills(staging, target)

            assertEquals("new", File(target, ".version").readText())
            assertTrue(File(target, "new-skill").isFile)
            assertFalse(File(target, "old-skill").exists())
            assertFalse(backup.exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `local skill overrides builtin skill with same name`() {
        val local = SkillMetadata(name = "shared", description = "local", skillDir = File("skills/shared"))
        val merged = mergeWithBuiltinSkills(
            local = listOf(local),
            builtin = listOf(
                SkillMetadata(name = "shared", description = "builtin", skillDir = File("builtin/shared"), builtin = true),
                SkillMetadata(name = "only-builtin", description = "builtin", skillDir = File("builtin/only"), builtin = true),
            ),
        )

        assertEquals(listOf("shared", "only-builtin"), merged.map { it.name })
        assertEquals(local, merged.first())
    }

    @Test
    fun `builtin skills in assets are valid`() {
        // Android 单元测试的工作目录是模块根目录
        val root = File("src/main/assets/builtin_skills")
        val skillDirs = root.listFiles()?.filter { it.isDirectory }.orEmpty()
        assertTrue("No builtin skills found in ${root.absolutePath}", skillDirs.isNotEmpty())

        skillDirs.forEach { dir ->
            val skillFile = dir.resolve("SKILL.md")
            assertTrue("${dir.name}: missing SKILL.md", skillFile.exists())
            val content = skillFile.readText()
            val frontmatter = SkillFrontmatterParser.parse(content)
            assertEquals("${dir.name}: name must match directory name", dir.name, frontmatter["name"])
            val description = frontmatter["description"]
            assertTrue("${dir.name}: description is blank", !description.isNullOrBlank())
            assertTrue("${dir.name}: description exceeds 1024 chars", description!!.length <= 1024)

            // 正文中的相对链接必须指向技能目录内存在的文件（忽略代码块和行内代码中的示例）
            val body = SkillFrontmatterParser.extractBody(content)
                .replace(Regex("(?s)```.*?```"), "")
                .replace(Regex("`[^`]*`"), "")
            Regex("""\]\(([^)\s]+)\)""").findAll(body)
                .map { it.groupValues[1].substringBefore('#') }
                .filter { it.isNotBlank() && !it.contains("://") && !it.startsWith("/") }
                .forEach { link ->
                    assertTrue("${dir.name}: broken link $link", dir.resolve(link).exists())
                }
        }
    }
}

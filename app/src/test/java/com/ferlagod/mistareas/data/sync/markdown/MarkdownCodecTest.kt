// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 ferlagod
// Mis Tareas — https://github.com/MisApps-labs/mis_tareas

package com.ferlagod.mistareas.data.sync.markdown

import com.ferlagod.mistareas.data.model.ListColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class MarkdownCodecTest {

    @Test
    fun parsesObsidianTasksFormat() {
        val doc = MarkdownCodec.parse(
            """
            ---
            color: teal
            tags: [casa]
            ---

            # Compra

            Para el sábado.

            - [ ] Leche ⏫ 📅 2026-11-10 🆔 abc123
                Sin lactosa
                De la marca blanca
            - [x] Pan ✅ 2026-11-09 🆔 def456
            * [ ] Huevos
            """.trimIndent()
        )

        assertEquals("Compra", doc.title)
        assertEquals(ListColor.TEAL, doc.color)
        assertEquals(listOf("color: teal", "tags: [casa]"), doc.frontMatter)
        assertEquals(listOf("Para el sábado."), doc.extra)
        assertEquals(3, doc.tasks.size)

        val milk = doc.tasks[0]
        assertEquals("abc123", milk.id)
        assertEquals("Leche", milk.title)
        assertEquals("Sin lactosa\nDe la marca blanca", milk.notes)
        assertEquals(LocalDate.of(2026, 11, 10), milk.due)
        assertEquals(1, milk.priority)
        assertFalse(milk.done)

        val bread = doc.tasks[1]
        assertTrue(bread.done)
        assertEquals(LocalDate.of(2026, 11, 9), bread.doneDate)

        val eggs = doc.tasks[2]
        assertNull(eggs.id)
        assertEquals("Huevos", eggs.title)
    }

    @Test
    fun roundTripKeepsEverything() {
        val original = """
            ---
            color: teal
            tags: [casa]
            ---

            # Compra

            Para el sábado.

            - [ ] Leche ⏫ 📅 2026-11-10 🆔 abc123
                Sin lactosa
            - [x] Pan ✅ 2026-11-09 🆔 def456

        """.trimIndent()
        val doc = MarkdownCodec.parse(original)
        val written = MarkdownCodec.write("Compra", ListColor.TEAL, doc.tasks, doc)
        assertEquals(original, written)
    }

    @Test
    fun defaultColorWithoutFrontMatterWritesNoFrontMatter() {
        val text = MarkdownCodec.write("Casa", ListColor.DEFAULT, listOf(MdTask(id = "x1", title = "Barrer")))
        assertEquals("# Casa\n\n- [ ] Barrer 🆔 x1\n", text)
    }

    @Test
    fun notesWithBlankLinesSurvive() {
        val text = MarkdownCodec.write(
            "Casa", ListColor.DEFAULT,
            listOf(MdTask(id = "a", title = "Pintar", notes = "Comprar pintura\n\nY rodillo"), MdTask(id = "b", title = "Limpiar"))
        )
        val doc = MarkdownCodec.parse(text)
        assertEquals("Comprar pintura\n\nY rodillo", doc.tasks[0].notes)
        assertEquals("Limpiar", doc.tasks[1].title)
    }

    @Test
    fun cancelledAndInProgressCheckboxes() {
        val doc = MarkdownCodec.parse("- [-] Cancelada\n- [/] En curso")
        assertTrue(doc.tasks[0].done)
        assertFalse(doc.tasks[1].done)
    }

    @Test
    fun safeFileNames() {
        assertEquals("Compra.md", MarkdownCodec.fileNameFor("Compra", emptySet()))
        assertEquals("Compra 2.md", MarkdownCodec.fileNameFor("Compra", setOf("compra.md")))
        assertEquals("Casa trabajo.md", MarkdownCodec.fileNameFor("Casa/trabajo", emptySet()))
        assertEquals("Lista.md", MarkdownCodec.fileNameFor("///", emptySet()))
    }

    @Test
    fun windowsReservedNamesAreAvoided() {
        assertEquals("_CON.md", MarkdownCodec.fileNameFor("CON", emptySet()))
        assertEquals("_nul.md", MarkdownCodec.fileNameFor("nul", emptySet()))
        assertEquals("_Com1.txt.md", MarkdownCodec.fileNameFor("Com1.txt", emptySet()))
        assertEquals("Consola.md", MarkdownCodec.fileNameFor("Consola", emptySet()))
        assertEquals("COM10.md", MarkdownCodec.fileNameFor("COM10", emptySet()))
    }

    @Test
    fun reminders() {
        val doc = MarkdownCodec.parse("- [ ] Dentista 📅 2026-11-10 ⏰ 2026-11-10 09:30 🆔 d1")
        val task = doc.tasks.single()
        assertEquals("Dentista", task.title)
        assertEquals(LocalDate.of(2026, 11, 10).atTime(9, 30), task.reminder)
        assertEquals(LocalDate.of(2026, 11, 10), task.due)
        assertEquals("# L\n\n- [ ] Dentista 📅 2026-11-10 ⏰ 2026-11-10 09:30 🆔 d1\n", MarkdownCodec.write("L", ListColor.DEFAULT, doc.tasks))
    }

    @Test
    fun longTagLikeTokensAreParsedInLinearTime() {
        val start = System.nanoTime()
        MarkdownCodec.parse("- [ ] #" + "1".repeat(30_000) + "!")
        MarkdownCodec.parse("- [ ] Tarea #" + "a".repeat(30_000) + "!")
        val ms = (System.nanoTime() - start) / 1_000_000
        assertTrue("tardó $ms ms", ms < 500)
        assertEquals(listOf("casa", "x1"), MarkdownCodec.parse("- [ ] Leche #casa #x1 #123").tasks.single().tags)
    }

    @Test
    fun utf8BomDoesNotBreakFrontMatter() {
        val doc = MarkdownCodec.parse("\uFEFF---\ncolor: green\n---\n\n# Compra\n- [ ] Leche\n")
        assertEquals(com.ferlagod.mistareas.data.model.ListColor.GREEN, doc.color)
        assertEquals("Compra", doc.title)
        assertEquals(listOf("Leche"), doc.tasks.map { it.title })
        val out = MarkdownCodec.write("Compra", com.ferlagod.mistareas.data.model.ListColor.GREEN, doc.tasks, doc)
        assertEquals(1, Regex("^---$", RegexOption.MULTILINE).findAll(out).count() / 2)
    }

    @Test
    fun crlfFilesAreParsed() {
        val doc = MarkdownCodec.parse("# Casa\r\n- [ ] Barrer 🆔 a1\r\n    nota\r\n")
        assertEquals("nota", doc.tasks.single().notes)
    }

    @Test
    fun notesLookingLikeTasksRoundTrip() {
        val task = MdTask(id = "a1", title = "Mudanza", notes = "Pasos:\n- [ ] cajas\n\\otra")
        val out = MarkdownCodec.write("Casa", com.ferlagod.mistareas.data.model.ListColor.DEFAULT, listOf(task))
        val back = MarkdownCodec.parse(out).tasks
        assertEquals(1, back.size)
        assertEquals(task.notes, back.single().notes)
    }

    @Test
    fun multiParagraphNotesSurviveStrippedBlankLines() {
        val task = MdTask(id = "a1", title = "Receta", notes = "Primer párrafo\n\nSegundo párrafo")
        val written = MarkdownCodec.write("Cocina", com.ferlagod.mistareas.data.model.ListColor.DEFAULT, listOf(task, MdTask(id = "b2", title = "Otra")))
        // Un editor quita los espacios de la línea en blanco.
        val stripped = written.lines().joinToString("\n") { it.trimEnd() }
        val doc = MarkdownCodec.parse(stripped)
        assertEquals(listOf("Receta", "Otra"), doc.tasks.map { it.title })
        assertEquals(task.notes, doc.tasks.first().notes)
        assertTrue(doc.extra.isEmpty())
    }
}

// SPDX-License-Identifier: LGPL-3.0-or-later
// Copyright (C) 2026 Trivia contributors.

package com.tinkernorth.trivia.res

import com.tinkernorth.trivia.architecture.testing.appModuleDir
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Attr
import org.w3c.dom.Element
import org.xml.sax.InputSource
import java.io.File
import java.io.StringReader
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Resource invariants the design system states as rules. They are tests rather than review notes
 * because a layout is the one place a magic number, a hard-coded direction or a literal word can
 * land without a compiler or a linter objecting.
 */
class LayoutResourceRulesTest {
    private val resRoots = SOURCE_SETS.map { File(appModuleDir(), "src/$it/res") }

    private fun layouts(): List<File> =
        resRoots
            .filter { it.isDirectory }
            .flatMap { root -> root.listFiles().orEmpty().filter { it.name.startsWith("layout") } }
            .flatMap { it.listFiles().orEmpty().toList() }
            .filter { it.extension == "xml" }

    // Every values folder, not just dimens.xml: other token files may declare dimens too.
    private fun declaredDimens(): Set<String> =
        resRoots
            .filter { it.isDirectory }
            .flatMap { root -> root.listFiles().orEmpty().filter { it.name.startsWith("values") } }
            .flatMap { it.listFiles().orEmpty().filter { f -> f.extension == "xml" } }
            .flatMap { DIMEN_DECL.findAll(it.readText()).map { m -> m.groupValues[1] }.toList() }
            .toSet()

    private fun layoutElements(): List<LayoutElement> =
        layouts().flatMap { file ->
            elementsOf(file.readText()).map { LayoutElement(file, it) }
        }

    private fun offenders(rule: (Element) -> List<String>): List<String> =
        layoutElements().flatMap { (file, element) ->
            rule(element).map { "${file.parentFile?.name.orEmpty()}/${file.name}: <${element.tagName}> $it" }
        }

    // ── Sweep ───────────────────────────────────────────────────────────────

    @Test
    fun `the layouts are found, so an empty sweep cannot pass by accident`() {
        assertTrue("no layout files were read", layouts().size >= MIN_LAYOUTS)
        assertTrue("no dimens were read", declaredDimens().isNotEmpty())
        assertTrue("no focusable view was read", layoutElements().any { it.element.isTrue("focusable") })
    }

    // ── Sizes ───────────────────────────────────────────────────────────────

    @Test
    fun `the raw size rule catches every unit and sign a literal can take`() {
        for (literal in RAW_LITERALS) {
            assertEquals(literal, listOf("=\"$literal\""), rawSizes("android:layout_width=\"$literal\""))
        }
    }

    @Test
    fun `the raw size rule lets 0dp and a named dimen through`() {
        assertEquals(emptyList<String>(), rawSizes("""android:layout_width="0dp" android:padding="@dimen/space_2""""))
    }

    @Test
    fun `no layout carries a raw size, because every dimension is a named dimen`() {
        val offenders =
            layouts().flatMap { file ->
                rawSizes(file.readText()).map { "${file.name}: $it" }
            }
        assertEquals("a size in a layout must be a @dimen, not a literal", emptyList<String>(), offenders)
    }

    @Test
    fun `every dimen a layout references is declared`() {
        val declared = declaredDimens()
        val missing =
            layouts().flatMap { file ->
                DIMEN_REF
                    .findAll(file.readText())
                    .map { it.groupValues[1] }
                    .filterNot { it in declared }
                    .map { "${file.name}: @dimen/$it" }
            }
        assertEquals(emptyList<String>(), missing.distinct())
    }

    // ── Direction ───────────────────────────────────────────────────────────

    @Test
    fun `the direction rule catches every left and right form`() {
        for (attributes in LEFT_RIGHT_FORMS) {
            assertEquals(attributes, 1, leftRightUses(viewWith(attributes)).size)
        }
    }

    @Test
    fun `the direction rule lets start, end and the D-pad's own directions through`() {
        for (attributes in START_END_FORMS) {
            assertEquals(attributes, emptyList<String>(), leftRightUses(viewWith(attributes)))
        }
    }

    @Test
    fun `no layout positions by left or right, because start and end follow the reading direction`() {
        assertEquals(emptyList<String>(), offenders(::leftRightUses))
    }

    // ── Focus ───────────────────────────────────────────────────────────────

    @Test
    fun `the focus rule catches a clickable view that is not focusable`() {
        assertEquals(1, clickableButNotFocusable(viewWith("""android:clickable="true"""")).size)
        assertEquals(
            emptyList<String>(),
            clickableButNotFocusable(viewWith("""android:clickable="true" android:focusable="true"""")),
        )
    }

    @Test
    fun `every clickable view is focusable, so a D-pad can reach it`() {
        assertEquals(emptyList<String>(), offenders(::clickableButNotFocusable))
    }

    // ── Words, type and wiring ──────────────────────────────────────────────

    @Test
    fun `the text rule catches a literal word and lets a resource, an empty text or a preview through`() {
        assertEquals(1, literalText(viewWith("""android:text="Play"""")).size)
        assertEquals(1, literalText(viewWith("""android:contentDescription="Close"""")).size)
        assertEquals(
            emptyList<String>(),
            literalText(viewWith("""android:text="@string/action_play" android:hint="" tools:text="Play"""")),
        )
    }

    @Test
    fun `no layout carries literal text, because every word is a string resource`() {
        assertEquals(emptyList<String>(), offenders(::literalText))
    }

    @Test
    fun `the inline rules catch type, click handlers and inset fitting set in XML`() {
        for (attributes in INLINE_FORMS) {
            assertEquals(attributes, 1, inlineStyling(viewWith(attributes)).size + wiredInXml(viewWith(attributes)).size)
        }
    }

    @Test
    fun `no layout styles text inline, because type comes from the TextAppearance styles`() {
        assertEquals(emptyList<String>(), offenders(::inlineStyling))
    }

    @Test
    fun `no layout handles clicks or insets in XML, because screens wire both in code`() {
        assertEquals(emptyList<String>(), offenders(::wiredInXml))
    }

    // ── Ids ─────────────────────────────────────────────────────────────────

    @Test
    fun `the id rule catches an id that is not lowerCamelCase`() {
        assertEquals(1, nonCamelCaseIds(viewWith("""android:id="@+id/btn_start"""")).size)
        assertEquals(emptyList<String>(), nonCamelCaseIds(viewWith("""android:id="@+id/btnStart"""")))
    }

    @Test
    fun `every view id is lowerCamelCase`() {
        assertEquals(emptyList<String>(), offenders(::nonCamelCaseIds))
    }

    private fun rawSizes(xml: String): List<String> =
        RAW_SIZE
            .findAll(xml)
            .map { it.value }
            .toList()

    private fun viewWith(attributes: String): Element =
        elementsOf("""<View xmlns:android="$ANDROID_NS" xmlns:app="$APP_NS" xmlns:tools="$TOOLS_NS" $attributes />""").single()

    private data class LayoutElement(
        val file: File,
        val element: Element,
    )

    private companion object {
        const val MIN_LAYOUTS = 2

        val RAW_LITERALS = listOf("16dp", "-4dp", "0.5dp", ".5dp", "3dip", "14sp", "12px", "1pt", "2mm", "1in", "0px", "0sp")

        // 0dp is how a constrained or weighted child asks its parent for the size, not a magic
        // number, so it is the one literal allowed.
        val RAW_SIZE = Regex("""="(?!0dp")-?(?:\d+(?:\.\d+)?|\.\d+)(?:dp|dip|sp|px|pt|mm|in)"""")
        val DIMEN_REF = Regex("""@dimen/([a-zA-Z0-9_]+)""")
        val DIMEN_DECL = Regex("""<dimen name="([a-zA-Z0-9_]+)"""")

        val LEFT_RIGHT_FORMS =
            listOf(
                """android:layout_marginLeft="@dimen/x"""",
                """android:layout_marginRight="@dimen/x"""",
                """android:paddingLeft="@dimen/x"""",
                """android:paddingRight="@dimen/x"""",
                """android:layout_alignParentLeft="true"""",
                """android:layout_alignParentRight="true"""",
                """android:layout_alignLeft="@id/x"""",
                """android:layout_alignRight="@id/x"""",
                """android:layout_toLeftOf="@id/x"""",
                """android:layout_toRightOf="@id/x"""",
                """android:drawableLeft="@drawable/x"""",
                """android:drawableRight="@drawable/x"""",
                """app:drawableLeftCompat="@drawable/x"""",
                """app:layout_goneMarginLeft="@dimen/x"""",
                """app:layout_constraintLeft_toLeftOf="parent"""",
                """app:layout_constraintRight_toLeftOf="parent"""",
                """android:gravity="left"""",
                """android:layout_gravity="center_vertical|right"""",
            )

        val START_END_FORMS =
            listOf(
                """android:layout_marginStart="@dimen/x" android:paddingEnd="@dimen/x"""",
                """android:drawableStart="@drawable/x" app:layout_constraintStart_toEndOf="parent"""",
                """android:gravity="center_vertical|start" android:layout_gravity="end"""",
                """android:nextFocusLeft="@id/x" android:nextFocusRight="@id/x"""",
            )

        val INLINE_FORMS =
            listOf(
                """android:textSize="@dimen/x"""",
                """android:fontFamily="@font/x"""",
                """app:fontFamily="@font/x"""",
                """android:textAppearance="@style/x"""",
                """android:onClick="start"""",
                """android:fitsSystemWindows="true"""",
            )
    }
}

// Left and right stay put in a right-to-left language; start and end follow it. The D-pad's
// nextFocusLeft and nextFocusRight are physical key directions, so they are not positions.
private fun leftRightUses(element: Element): List<String> {
    val attributes = element.attributeList().filter { it.namespaceURI in LAYOUT_NAMESPACES }
    val namedByDirection =
        attributes
            .filter { LEFT_RIGHT_NAME.matches(it.localName) }
            .map { it.name }
    val gravityByDirection =
        attributes
            .filter { it.namespaceURI == ANDROID_NS && it.localName in GRAVITY_NAMES }
            .filter { it.value.split('|').any { flag -> flag.trim() in LEFT_RIGHT_FLAGS } }
            .map { "${it.name}=\"${it.value}\"" }
    return namedByDirection + gravityByDirection
}

private fun clickableButNotFocusable(element: Element): List<String> {
    val clickable = element.isTrue("clickable")
    val focusable = element.isTrue("focusable")
    return if (clickable && !focusable) listOf("android:clickable without android:focusable") else emptyList()
}

// tools:text is preview-only, and an empty text is a slot the screen fills in code.
private fun literalText(element: Element): List<String> =
    TEXT_ATTRIBUTES
        .map { name -> name to element.getAttributeNS(ANDROID_NS, name) }
        .filter { (_, value) -> value.isNotEmpty() && !value.startsWith("@") }
        .map { (name, value) -> "android:$name=\"$value\"" }

private fun inlineStyling(element: Element): List<String> =
    element
        .attributeList()
        .filter { it.namespaceURI in LAYOUT_NAMESPACES && it.localName in INLINE_TYPE_ATTRIBUTES }
        .map { it.name }

private fun wiredInXml(element: Element): List<String> =
    element
        .attributeList()
        .filter { it.namespaceURI == ANDROID_NS && it.localName in CODE_ONLY_ATTRIBUTES }
        .map { it.name }

private fun nonCamelCaseIds(element: Element): List<String> {
    val id = element.getAttributeNS(ANDROID_NS, "id")
    val newId = id.removePrefix(NEW_ID_PREFIX).takeIf { id.startsWith(NEW_ID_PREFIX) } ?: return emptyList()
    return if (CAMEL_CASE_ID.matches(newId)) emptyList() else listOf(id)
}

private fun Element.isTrue(androidAttribute: String): Boolean = getAttributeNS(ANDROID_NS, androidAttribute) == "true"

private fun Element.attributeList(): List<Attr> = List(attributes.length) { attributes.item(it) as Attr }

private fun elementsOf(xml: String): List<Element> {
    val factory =
        DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            setFeature(DISALLOW_DOCTYPE, true)
        }
    val document = factory.newDocumentBuilder().parse(InputSource(StringReader(xml)))
    val nodes = document.getElementsByTagName("*")
    return List(nodes.length) { nodes.item(it) as Element }
}

private const val ANDROID_NS = "http://schemas.android.com/apk/res/android"
private const val APP_NS = "http://schemas.android.com/apk/res-auto"
private const val TOOLS_NS = "http://schemas.android.com/tools"
private const val DISALLOW_DOCTYPE = "http://apache.org/xml/features/disallow-doctype-decl"
private const val NEW_ID_PREFIX = "@+id/"

private val SOURCE_SETS = listOf("main", "github", "play", "debug")
private val LAYOUT_NAMESPACES = setOf(ANDROID_NS, APP_NS)
private val GRAVITY_NAMES = setOf("gravity", "layout_gravity")
private val LEFT_RIGHT_FLAGS = setOf("left", "right")
private val LEFT_RIGHT_NAME =
    Regex(
        """^(?:layout_(?:margin|goneMargin|alignParent|align)|padding|drawable)(?:Left|Right)(?:Compat)?$""" +
            """|^layout_to(?:Left|Right)Of$|^layout_constraint(?:Left|Right)_to(?:Left|Right)Of$""",
    )
private val TEXT_ATTRIBUTES = listOf("text", "hint", "contentDescription")
private val INLINE_TYPE_ATTRIBUTES = setOf("textSize", "fontFamily", "textAppearance")
private val CODE_ONLY_ATTRIBUTES = setOf("onClick", "fitsSystemWindows")
private val CAMEL_CASE_ID = Regex("""^[a-z][a-zA-Z0-9]*$""")
